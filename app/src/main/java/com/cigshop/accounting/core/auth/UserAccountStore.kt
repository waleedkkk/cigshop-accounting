package com.cigshop.accounting.core.auth

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object UserAccountStore {
    private const val STORE_KEY = "user_accounts"

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return null
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }

    private fun generateSaltBytes(): ByteArray {
        val random = java.security.SecureRandom()
        return ByteArray(SALT_BYTES).also { random.nextBytes(it) }
    }

    private fun pbkdf2(plain: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(
            plain.toCharArray(),
            salt,
            iterations,
            PBKDF2_KEY_LENGTH_BITS
        )
        return try {
            val factory = javax.crypto.SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun hashWithSaltBytes(plain: String, saltHex: String): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(saltHex.toByteArray(Charsets.UTF_8))
        return digest.digest(plain.toByteArray(Charsets.UTF_8))
    }

    private fun hashSha256RawBytes(plain: String): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        return digest.digest(plain.toByteArray(Charsets.UTF_8))
    }

    fun hashPassword(plain: String): String {
        if (plain.isBlank()) return ""
        val salt = generateSaltBytes()
        val hash = pbkdf2(plain, salt, PBKDF2_ITERATIONS)
        return "v3:$PBKDF2_ITERATIONS:${salt.toHex()}:${hash.toHex()}"
    }

    private fun isHashed(pw: String): Boolean =
        pw.startsWith("v3:") || pw.startsWith("v2:") || pw.startsWith("sha256:")

    fun verifyPassword(plain: String, stored: String): Boolean {
        if (stored.isBlank() && plain.isBlank()) return true
        if (stored.isBlank() || plain.isBlank()) return false
        if (stored.startsWith("v3:")) {
            val parts = stored.split(":")
            if (parts.size != 4) return false
            val iterations = parts[1].toIntOrNull() ?: return false
            if (iterations <= 0) return false
            val saltBytes = hexToBytes(parts[2]) ?: return false
            val expectedBytes = hexToBytes(parts[3]) ?: return false
            if (expectedBytes.size != PBKDF2_KEY_LENGTH_BITS / 8) return false
            return try {
                val computedBytes = pbkdf2(plain, saltBytes, iterations)
                java.security.MessageDigest.isEqual(computedBytes, expectedBytes)
            } catch (_: Exception) {
                false
            }
        }
        if (stored.startsWith("v2:")) {
            val parts = stored.split(":")
            if (parts.size != 3) return false
            val saltHex = parts[1]
            val expectedBytes = hexToBytes(parts[2]) ?: return false
            val computedBytes = hashWithSaltBytes(plain, saltHex)
            return java.security.MessageDigest.isEqual(computedBytes, expectedBytes)
        }
        if (stored.startsWith("sha256:")) {
            val expectedHex = stored.removePrefix("sha256:")
            val expectedBytes = hexToBytes(expectedHex) ?: return false
            val computedBytes = hashSha256RawBytes(plain)
            return java.security.MessageDigest.isEqual(computedBytes, expectedBytes)
        }
        return false
    }

    val users = mutableStateListOf<UserAccount>()

    // Migrate old role names to new system
    private fun migrateRole(role: String?): String = when (role) {
        "مسؤول عام", "مسؤول", "أدمن", "admin" -> "سوبر أدمن"
        "محاسب", "accountant" -> "محاسب"
        "بائع", "seller", "كاشير" -> "بائع"
        "مشاهد", "viewer" -> "مشاهد"
        "سوبر أدمن", "مدير" -> role
        null, "" -> "مشاهد"
        else -> role
    }

    /** Sanitize a UserAccount loaded via Gson to ensure no null fields cause NPEs */
    private fun UserAccount.safe() = copy(
        id         = id         ?: "",
        name       = name       ?: "",
        phone      = phone      ?: "",
        password   = password   ?: "",
        role       = migrateRole(role),
        ownerPhone = ownerPhone ?: ""
    )

    /**
     * Load users from local disk only (no network).
     * Returns HAS_USERS if local users found, or null if remote fetch needed.
     */
    fun loadFromDisk(): AuthStartState? {
        val saved = StorePersistence.load<List<UserAccount>>(STORE_KEY)
        if (saved != null && saved.isNotEmpty()) {
            // Apply safe() first to avoid Gson null-field issues on old data
            val safed = saved.map { it.safe() }
            val validUsers = safed.filter { it.phone.isNotBlank() }
            if (validUsers.isNotEmpty()) {
                users.clear()
                users.addAll(validUsers)
                // Persist if anything changed (role migration or null fixes)
                if (validUsers.zip(saved).any { (n, o) -> n.role != o.role || n.ownerPhone != (o.ownerPhone ?: "") }) persist()
                return AuthStartState.HAS_USERS
            }
        }
        return null // Need remote fetch
    }

    /**
     * Fetch users from Supabase on IO thread. Call only when loadFromDisk() returned null.
     */
    suspend fun fetchRemoteUsers(): AuthStartState = withContext(Dispatchers.IO) {
        val remoteResult = SupabaseSyncService.fetchAllUsersBlocking()
        when {
            remoteResult == null -> {
                users.clear()
                AuthStartState.NEEDS_INTERNET
            }
            remoteResult.isNotEmpty() -> {
                val validRemote = remoteResult.map { it.safe() }.filter { it.phone.isNotBlank() }
                if (validRemote.isNotEmpty()) {
                    users.clear()
                    users.addAll(validRemote.map { it.copy(role = migrateRole(it.role)) })
                    persist()
                    AuthStartState.HAS_USERS
                } else {
                    AuthStartState.FIRST_SETUP
                }
            }
            else -> {
                StorePersistence.save(STORE_KEY, emptyList<UserAccount>())
                users.clear()
                AuthStartState.FIRST_SETUP
            }
        }
    }

    fun persist() {
        StorePersistence.save(STORE_KEY, users.toList())
    }

    fun nextLocalId(): String =
        (users.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0).plus(1).toString()

    fun addLocalOnly(user: UserAccount): UserAccount {
        val safeUser = user.safe()
        users.removeAll { it.phone == safeUser.phone || (safeUser.id.isNotBlank() && it.id == safeUser.id) }
        users.add(safeUser)
        persist()
        return safeUser
    }

    fun updateLocalOnly(user: UserAccount): UserAccount {
        val safeUser = user.safe()
        val idx = users.indexOfFirst { it.id == safeUser.id }
        if (idx >= 0) {
            users[idx] = safeUser
        } else {
            users.add(safeUser)
        }
        persist()
        return safeUser
    }

    fun removeLocalOnly(id: String) {
        users.removeAll { it.id == id }
        persist()
    }

    fun replaceFromCloud(remoteUsers: List<UserAccount>) {
        val valid = remoteUsers.map { it.safe() }.filter { it.phone.isNotBlank() }
        users.clear()
        users.addAll(valid)
        persist()
    }

    fun add(name: String, phone: String, password: String, role: String, ownerPhone: String = ""): UserAccount {
        val id = nextLocalId()
        val op = ownerPhone.ifBlank { CurrentUser.ownerPhone }
        val user = UserAccount(id, name, phone, hashPassword(password), role, op)
        users.add(user)
        persist()
        SupabaseSyncService.upsertUser(user)
        return user
    }

    fun update(id: String, name: String, phone: String, password: String, role: String) {
        val idx = users.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val hashedPw = if (isHashed(password)) password else hashPassword(password)
            users[idx] = users[idx].copy(name = name, phone = phone, password = hashedPw, role = role, ownerPhone = users[idx].ownerPhone)
            persist()
            SupabaseSyncService.upsertUser(users[idx])
        }
    }

    fun remove(id: String) {
        users.removeAll { it.id == id }
        persist()
        SupabaseSyncService.deleteUser(id)
    }

    fun findByCredentials(phone: String, password: String): UserAccount? {
        val user = users.firstOrNull { (it.phone ?: "") == phone }
        if (user == null) return null
        val storedPw = user.password ?: ""
        if (!verifyPassword(password, storedPw)) return null

        // Auto-upgrade legacy v2 salted or unsalted sha256 hashes to PBKDF2 v3
        if (!storedPw.startsWith("v3:") && password.isNotBlank()) {
            val idx = users.indexOfFirst { it.id == user.id }
            if (idx >= 0) {
                val upgraded = users[idx].copy(password = hashPassword(password))
                users[idx] = upgraded
                persist()
                SupabaseSyncService.upsertUser(upgraded)
                return upgraded
            }
        }
        return user
    }

    fun phoneExists(phone: String): Boolean = users.any { it.phone == phone }

    /** Merge remote users into local store (used during periodic sync). */
    fun mergeRemote(remote: List<UserAccount>) {
        val safeRemote = remote.map { it.safe() }.filter { it.phone.isNotBlank() }
        val localMap = users.associateBy { it.id }.toMutableMap()
        var changed = false
        safeRemote.forEach { remoteUser ->
            val local = localMap[remoteUser.id]
            if (local == null) {
                // New user from remote — add it
                localMap[remoteUser.id] = remoteUser
                changed = true
            } else if (remoteUser.password.isNotBlank() && remoteUser.password != local.password) {
                // Password changed on another device — update
                localMap[remoteUser.id] = remoteUser
                changed = true
            }
        }
        if (changed) {
            users.clear()
            users.addAll(localMap.values)
            persist()
        }
    }
}
