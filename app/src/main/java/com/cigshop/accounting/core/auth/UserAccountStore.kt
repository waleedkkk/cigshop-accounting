package com.cigshop.accounting.core.auth

import androidx.compose.runtime.mutableStateListOf
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseSyncService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object UserAccountStore {
    private const val STORE_KEY = "user_accounts"

    private fun generateSalt(): String {
        val random = java.security.SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return salt.joinToString("") { "%02x".format(it) }
    }

    private fun hashWithSalt(plain: String, saltHex: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(saltHex.toByteArray(Charsets.UTF_8))
        val hash = digest.digest(plain.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    private fun hashSha256Raw(plain: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(plain.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(plain: String): String {
        if (plain.isBlank()) return ""
        val salt = generateSalt()
        val hash = hashWithSalt(plain, salt)
        return "v2:$salt:$hash"
    }

    private fun isHashed(pw: String): Boolean = pw.startsWith("v2:") || pw.startsWith("sha256:")

    fun verifyPassword(plain: String, stored: String): Boolean {
        if (stored.isBlank() && plain.isBlank()) return true
        if (stored.startsWith("v2:")) {
            val parts = stored.split(":")
            if (parts.size == 3) {
                val salt = parts[1]
                val expectedHash = parts[2]
                return hashWithSalt(plain, salt) == expectedHash
            }
            return false
        }
        if (stored.startsWith("sha256:")) {
            val legacy = "sha256:" + hashSha256Raw(plain)
            return stored == legacy
        }
        return stored == plain
    }

    val users = mutableStateListOf<UserAccount>()

    // Migrate old role names to new system
    private fun migrateRole(role: String?): String = when (role) {
        "مسؤول عام", "مسؤول", "أدمن", "admin" -> "سوبر أدمن"
        "محاسب", "accountant" -> "مدير"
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
                validUsers.forEach { SupabaseSyncService.upsertUser(it) }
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

    fun add(name: String, phone: String, password: String, role: String, ownerPhone: String = ""): UserAccount {
        val id = (users.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0).plus(1).toString()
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

        // Auto-upgrade plain text or unsalted legacy sha256 to salted v2 hash
        if (!storedPw.startsWith("v2:") && password.isNotBlank()) {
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
