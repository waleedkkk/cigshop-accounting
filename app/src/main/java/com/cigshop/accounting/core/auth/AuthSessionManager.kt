package com.cigshop.accounting.core.auth

import android.util.Log
import com.cigshop.accounting.core.persistence.StorePersistence
import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class AuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val tenantUid: String,
    val authUid: String,
    val ownerPhone: String,
    val userPhone: String
)

data class AuthResult(
    val ok: Boolean,
    val errorMessage: String = "",
    val statusCode: Int = 0,
    val session: AuthSession? = null,
    val user: UserAccount? = null,
    val shopUsers: List<UserAccount> = emptyList(),
    val isNetworkError: Boolean = false
)

data class StaffResult(
    val ok: Boolean,
    val errorMessage: String = "",
    val statusCode: Int = 0,
    val user: UserAccount? = null,
    val isNetworkError: Boolean = false
)

object AuthSessionManager {
    private const val TAG = "AuthSessionManager"
    private const val STORE_KEY = "auth_session"

    @Volatile
    var currentSession: AuthSession? = null
        private set

    val tenantUid: String
        get() = currentSession?.tenantUid.orEmpty()

    val isLoggedIn: Boolean
        get() = currentSession?.accessToken?.isNotBlank() == true

    fun phoneToInternalEmail(phone: String): String = "phone_${phone.trim()}@cigshop.app"

    fun isTokenExpiringSoon(
        expiresAtEpochSec: Long,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        bufferSec: Long = 60L
    ): Boolean {
        if (expiresAtEpochSec <= 0L) return true
        return expiresAtEpochSec - nowEpochSec <= bufferSec
    }

    private fun parseUser(obj: JsonObject): UserAccount = UserAccount(
        id = obj.get("id")?.takeIf { !it.isJsonNull }?.asString ?: "",
        name = obj.get("name")?.takeIf { !it.isJsonNull }?.asString ?: "",
        phone = obj.get("phone")?.takeIf { !it.isJsonNull }?.asString ?: "",
        password = obj.get("password")?.takeIf { !it.isJsonNull }?.asString ?: "",
        role = obj.get("role")?.takeIf { !it.isJsonNull }?.asString ?: "مشاهد",
        ownerPhone = obj.get("owner_phone")?.takeIf { !it.isJsonNull }?.asString ?: ""
    )

    private fun extractErrorMessage(responseBody: String, fallback: String): String {
        return try {
            val obj = JsonParser.parseString(responseBody).asJsonObject
            obj.get("error")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                ?: obj.get("msg")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                ?: obj.get("error_description")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun parseAuthResponse(statusCode: Int, responseBody: String): AuthResult {
        if (statusCode !in 200..299) {
            val fallback = when (statusCode) {
                401 -> "رقم الهاتف أو كلمة المرور غير صحيحة"
                403 -> "تم حذف هذا الحساب. تواصل مع المسؤول."
                409 -> "تعذر إتمام العملية — تحقق من حالة الحساب"
                else -> "فشل الاتصال بالخادم ($statusCode)"
            }
            return AuthResult(
                ok = false,
                errorMessage = extractErrorMessage(responseBody, fallback),
                statusCode = statusCode
            )
        }

        return try {
            val root = JsonParser.parseString(responseBody).asJsonObject
            val accessToken = root.get("access_token")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val refreshToken = root.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val expiresAt = root.get("expires_at")?.takeIf { !it.isJsonNull }?.asLong
                ?: run {
                    val expiresIn = root.get("expires_in")?.takeIf { !it.isJsonNull }?.asLong ?: 3600L
                    (System.currentTimeMillis() / 1000L) + expiresIn
                }
            val userObj = root.getAsJsonObject("user")
            val user = userObj?.let(::parseUser)
            val shopUsers = root.getAsJsonArray("shop_users")?.mapNotNull { el ->
                if (el.isJsonObject) parseUser(el.asJsonObject) else null
            } ?: emptyList()

            val tenantUid = root.get("tenant_uid")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val authUid = root.get("auth_uid")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val ownerPhone = root.get("owner_phone")?.takeIf { !it.isJsonNull }?.asString
                ?: user?.ownerPhone.orEmpty()
            val userPhone = user?.phone.orEmpty()

            if (accessToken.isBlank()) {
                return AuthResult(
                    ok = false,
                    errorMessage = "استجابة غير مكتملة من الخادم",
                    statusCode = statusCode
                )
            }

            val session = AuthSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = expiresAt,
                tenantUid = tenantUid,
                authUid = authUid,
                ownerPhone = ownerPhone,
                userPhone = userPhone
            )
            AuthResult(
                ok = true,
                statusCode = statusCode,
                session = session,
                user = user,
                shopUsers = shopUsers
            )
        } catch (e: Exception) {
            AuthResult(
                ok = false,
                errorMessage = "تعذر قراءة استجابة الخادم",
                statusCode = statusCode
            )
        }
    }

    fun parseStaffResponse(statusCode: Int, responseBody: String): StaffResult {
        if (statusCode !in 200..299) {
            return StaffResult(
                ok = false,
                errorMessage = extractErrorMessage(responseBody, "فشلت العملية ($statusCode)"),
                statusCode = statusCode
            )
        }
        return try {
            val root = JsonParser.parseString(responseBody).asJsonObject
            val user = root.getAsJsonObject("user")?.let(::parseUser)
            StaffResult(ok = true, statusCode = statusCode, user = user)
        } catch (_: Exception) {
            StaffResult(ok = true, statusCode = statusCode)
        }
    }

    fun buildStaffPayload(
        action: String,
        id: String? = null,
        name: String? = null,
        phone: String? = null,
        password: String? = null,
        role: String? = null,
        oldPassword: String? = null,
        newPassword: String? = null
    ): String {
        val obj = JsonObject()
        obj.addProperty("action", action)
        if (id != null) obj.addProperty("id", id)
        if (name != null) obj.addProperty("name", name)
        if (phone != null) obj.addProperty("phone", phone)
        if (password != null) obj.addProperty("password", password)
        if (role != null) obj.addProperty("role", role)
        if (oldPassword != null) obj.addProperty("oldPassword", oldPassword)
        if (newPassword != null) obj.addProperty("newPassword", newPassword)
        return obj.toString()
    }

    fun loadFromDisk() {
        val saved = StorePersistence.load<AuthSession>(STORE_KEY)
        if (saved != null && saved.accessToken.isNotBlank()) {
            currentSession = saved
            SupabaseClient.setAuthToken(saved.accessToken)
        }
    }

    fun saveSession(session: AuthSession) {
        currentSession = session
        SupabaseClient.setAuthToken(session.accessToken)
        try {
            StorePersistence.save(STORE_KEY, session)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist auth session: ${e.message}")
        }
    }

    fun clearSession() {
        currentSession = null
        SupabaseClient.clearAuthToken()
        try {
            StorePersistence.delete(STORE_KEY)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear auth session: ${e.message}")
        }
    }

    @Synchronized
    fun ensureValidTokenBlocking(): Boolean {
        val session = currentSession ?: return false
        if (session.accessToken.isBlank()) return false
        if (!isTokenExpiringSoon(session.expiresAtEpochSec)) {
            SupabaseClient.setAuthToken(session.accessToken)
            return true
        }
        if (session.refreshToken.isBlank()) return false

        val response = SupabaseClient.refreshAuthToken(session.refreshToken) ?: return false
        val (code, body) = response
        if (code !in 200..299) {
            Log.w(TAG, "Token refresh failed with HTTP $code")
            if (code == 400 || code == 401) {
                clearSession()
            }
            return false
        }

        return try {
            val root = JsonParser.parseString(body).asJsonObject
            val newAccess = root.get("access_token")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
            val newRefresh = root.get("refresh_token")?.takeIf { !it.isJsonNull }?.asString
                ?: session.refreshToken
            val expiresAt = root.get("expires_at")?.takeIf { !it.isJsonNull }?.asLong
                ?: run {
                    val expiresIn = root.get("expires_in")?.takeIf { !it.isJsonNull }?.asLong ?: 3600L
                    (System.currentTimeMillis() / 1000L) + expiresIn
                }
            if (newAccess.isBlank()) return false
            val updated = session.copy(
                accessToken = newAccess,
                refreshToken = newRefresh,
                expiresAtEpochSec = expiresAt
            )
            saveSession(updated)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse refreshed token: ${e.message}")
            false
        }
    }

    fun registerShopBlocking(name: String, phone: String, password: String): AuthResult {
        val payload = JsonObject().apply {
            addProperty("name", name.trim())
            addProperty("phone", phone.trim())
            addProperty("password", password)
        }.toString()
        val response = SupabaseClient.invokeEdgeFunction("auth-register", payload, useAuthToken = false)
            ?: return AuthResult(
                ok = false,
                errorMessage = "تعذر الاتصال بالخادم — تحقق من الإنترنت",
                isNetworkError = true
            )
        val result = parseAuthResponse(response.first, response.second)
        if (result.ok && result.session != null) {
            saveSession(result.session)
        }
        return result
    }

    fun loginBlocking(phone: String, password: String): AuthResult {
        val payload = JsonObject().apply {
            addProperty("phone", phone.trim())
            addProperty("password", password)
        }.toString()
        val response = SupabaseClient.invokeEdgeFunction("auth-login", payload, useAuthToken = false)
            ?: return AuthResult(
                ok = false,
                errorMessage = "تعذر الاتصال بالخادم — تحقق من الإنترنت",
                isNetworkError = true
            )
        val result = parseAuthResponse(response.first, response.second)
        if (result.ok && result.session != null) {
            saveSession(result.session)
        }
        return result
    }

    fun addStaffBlocking(id: String, name: String, phone: String, password: String, role: String): StaffResult {
        val payload = buildStaffPayload(action = "add", id = id, name = name, phone = phone, password = password, role = role)
        val response = SupabaseClient.invokeEdgeFunction("manage-staff", payload, useAuthToken = true)
            ?: return StaffResult(ok = false, errorMessage = "تعذر الاتصال بالخادم", isNetworkError = true)
        return parseStaffResponse(response.first, response.second)
    }

    fun updateStaffBlocking(id: String, name: String, phone: String, password: String, role: String): StaffResult {
        val payload = buildStaffPayload(action = "update", id = id, name = name, phone = phone, password = password, role = role)
        val response = SupabaseClient.invokeEdgeFunction("manage-staff", payload, useAuthToken = true)
            ?: return StaffResult(ok = false, errorMessage = "تعذر الاتصال بالخادم", isNetworkError = true)
        return parseStaffResponse(response.first, response.second)
    }

    fun deleteStaffBlocking(id: String): StaffResult {
        val payload = buildStaffPayload(action = "delete", id = id)
        val response = SupabaseClient.invokeEdgeFunction("manage-staff", payload, useAuthToken = true)
            ?: return StaffResult(ok = false, errorMessage = "تعذر الاتصال بالخادم", isNetworkError = true)
        return parseStaffResponse(response.first, response.second)
    }

    fun changeOwnPasswordBlocking(oldPassword: String, newPassword: String): AuthResult {
        val payload = buildStaffPayload(
            action = "change_own_password",
            oldPassword = oldPassword,
            newPassword = newPassword
        )
        val response = SupabaseClient.invokeEdgeFunction("manage-staff", payload, useAuthToken = true)
            ?: return AuthResult(ok = false, errorMessage = "تعذر الاتصال بالخادم", isNetworkError = true)
        val result = parseAuthResponse(response.first, response.second)
        if (result.ok && result.session != null) {
            val existing = currentSession
            val updated = result.session.copy(
                userPhone = result.session.userPhone.ifBlank { existing?.userPhone.orEmpty() },
                ownerPhone = result.session.ownerPhone.ifBlank { existing?.ownerPhone.orEmpty() },
                tenantUid = result.session.tenantUid.ifBlank { existing?.tenantUid.orEmpty() },
                authUid = result.session.authUid.ifBlank { existing?.authUid.orEmpty() }
            )
            saveSession(updated)
            return result.copy(session = updated)
        }
        return result
    }
}
