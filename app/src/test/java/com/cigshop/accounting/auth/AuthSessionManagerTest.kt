package com.cigshop.accounting.auth

import com.cigshop.accounting.core.auth.AuthSessionManager
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionManagerTest {

    @Test
    fun `phoneToInternalEmail formats trimmed phone deterministically`() {
        assertEquals("phone_0598096294@cigshop.app", AuthSessionManager.phoneToInternalEmail("0598096294"))
        assertEquals("phone_0598096294@cigshop.app", AuthSessionManager.phoneToInternalEmail("  0598096294  "))
    }

    @Test
    fun `isTokenExpiringSoon respects 60 second buffer and invalid timestamps`() {
        assertFalse(AuthSessionManager.isTokenExpiringSoon(expiresAtEpochSec = 10_000L, nowEpochSec = 9_000L))
        assertTrue(AuthSessionManager.isTokenExpiringSoon(expiresAtEpochSec = 9_050L, nowEpochSec = 9_000L))
        assertTrue(AuthSessionManager.isTokenExpiringSoon(expiresAtEpochSec = 9_060L, nowEpochSec = 9_000L))
        assertTrue(AuthSessionManager.isTokenExpiringSoon(expiresAtEpochSec = 8_999L, nowEpochSec = 9_000L))
        assertTrue(AuthSessionManager.isTokenExpiringSoon(expiresAtEpochSec = 0L, nowEpochSec = 9_000L))
    }

    @Test
    fun `parseAuthResponse parses valid 200 payload with session user and shop users`() {
        val body = """
            {
              "ok": true,
              "access_token": "jwt-access-123",
              "refresh_token": "jwt-refresh-456",
              "expires_at": 1800000000,
              "tenant_uid": "tenant-uuid-1",
              "auth_uid": "auth-uuid-1",
              "owner_phone": "0598096294",
              "user": {
                "id": "1",
                "name": "وليد",
                "phone": "0598096294",
                "password": "v3:120000:salt:hash",
                "role": "سوبر أدمن",
                "owner_phone": "0598096294"
              },
              "shop_users": [
                {
                  "id": "1",
                  "name": "وليد",
                  "phone": "0598096294",
                  "password": "v3:120000:salt:hash",
                  "role": "سوبر أدمن",
                  "owner_phone": "0598096294"
                },
                {
                  "id": "2",
                  "name": "محمد",
                  "phone": "0599999999",
                  "password": "v3:120000:salt2:hash2",
                  "role": "بائع",
                  "owner_phone": "0598096294"
                }
              ]
            }
        """.trimIndent()

        val result = AuthSessionManager.parseAuthResponse(200, body)
        assertTrue(result.ok)
        assertEquals(200, result.statusCode)
        assertNotNull(result.session)
        assertEquals("jwt-access-123", result.session!!.accessToken)
        assertEquals("jwt-refresh-456", result.session!!.refreshToken)
        assertEquals(1800000000L, result.session!!.expiresAtEpochSec)
        assertEquals("tenant-uuid-1", result.session!!.tenantUid)
        assertEquals("auth-uuid-1", result.session!!.authUid)
        assertEquals("0598096294", result.session!!.ownerPhone)
        assertEquals("0598096294", result.session!!.userPhone)
        assertNotNull(result.user)
        assertEquals("وليد", result.user!!.name)
        assertEquals("سوبر أدمن", result.user!!.role)
        assertEquals(2, result.shopUsers.size)
        assertEquals("0599999999", result.shopUsers[1].phone)
    }

    @Test
    fun `parseAuthResponse extracts custom and fallback Arabic errors`() {
        val custom401 = AuthSessionManager.parseAuthResponse(401, """{"error":"كلمة المرور غير صحيحة"}""")
        assertFalse(custom401.ok)
        assertEquals(401, custom401.statusCode)
        assertEquals("كلمة المرور غير صحيحة", custom401.errorMessage)

        val fallback401 = AuthSessionManager.parseAuthResponse(401, "")
        assertFalse(fallback401.ok)
        assertEquals("رقم الهاتف أو كلمة المرور غير صحيحة", fallback401.errorMessage)

        val fallback403 = AuthSessionManager.parseAuthResponse(403, "")
        assertFalse(fallback403.ok)
        assertEquals("تم حذف هذا الحساب. تواصل مع المسؤول.", fallback403.errorMessage)

        val fallback409 = AuthSessionManager.parseAuthResponse(409, "")
        assertFalse(fallback409.ok)
        assertEquals("تعذر إتمام العملية — تحقق من حالة الحساب", fallback409.errorMessage)
    }

    @Test
    fun `parseAuthResponse rejects missing access token and malformed json`() {
        val missingToken = AuthSessionManager.parseAuthResponse(200, """{"ok":true,"tenant_uid":"t1"}""")
        assertFalse(missingToken.ok)
        assertNull(missingToken.session)
        assertEquals("استجابة غير مكتملة من الخادم", missingToken.errorMessage)

        val malformed = AuthSessionManager.parseAuthResponse(200, "{not valid json")
        assertFalse(malformed.ok)
        assertNull(malformed.session)
        assertEquals("تعذر قراءة استجابة الخادم", malformed.errorMessage)
    }

    @Test
    fun `parseStaffResponse handles success with user and 409 conflict error`() {
        val okBody = """
            {
              "ok": true,
              "user": {
                "id": "3",
                "name": "أحمد",
                "phone": "0591112233",
                "password": "v3:120000:s:h",
                "role": "محاسب",
                "owner_phone": "0598096294"
              }
            }
        """.trimIndent()
        val okRes = AuthSessionManager.parseStaffResponse(200, okBody)
        assertTrue(okRes.ok)
        assertNotNull(okRes.user)
        assertEquals("3", okRes.user!!.id)
        assertEquals("محاسب", okRes.user!!.role)

        val conflictRes = AuthSessionManager.parseStaffResponse(409, """{"error":"رقم الهاتف مستخدم مسبقاً"}""")
        assertFalse(conflictRes.ok)
        assertEquals(409, conflictRes.statusCode)
        assertEquals("رقم الهاتف مستخدم مسبقاً", conflictRes.errorMessage)
    }

    @Test
    fun `buildStaffPayload emits expected fields for each action`() {
        val addObj = JsonParser.parseString(
            AuthSessionManager.buildStaffPayload(
                action = "add",
                id = "3",
                name = "سالم",
                phone = "0592223344",
                password = "password123",
                role = "بائع"
            )
        ).asJsonObject
        assertEquals("add", addObj.get("action").asString)
        assertEquals("3", addObj.get("id").asString)
        assertEquals("سالم", addObj.get("name").asString)
        assertEquals("0592223344", addObj.get("phone").asString)
        assertEquals("password123", addObj.get("password").asString)
        assertEquals("بائع", addObj.get("role").asString)
        assertFalse(addObj.has("oldPassword"))

        val updateObj = JsonParser.parseString(
            AuthSessionManager.buildStaffPayload(
                action = "update",
                id = "3",
                name = "سالم الجديد",
                phone = "0592223344",
                password = "v3:120000:salt:hash",
                role = "محاسب"
            )
        ).asJsonObject
        assertEquals("update", updateObj.get("action").asString)
        assertEquals("سالم الجديد", updateObj.get("name").asString)
        assertEquals("محاسب", updateObj.get("role").asString)

        val deleteObj = JsonParser.parseString(
            AuthSessionManager.buildStaffPayload(action = "delete", id = "3")
        ).asJsonObject
        assertEquals("delete", deleteObj.get("action").asString)
        assertEquals("3", deleteObj.get("id").asString)
        assertFalse(deleteObj.has("name"))

        val pwObj = JsonParser.parseString(
            AuthSessionManager.buildStaffPayload(
                action = "change_own_password",
                oldPassword = "oldPassword1",
                newPassword = "newPassword2"
            )
        ).asJsonObject
        assertEquals("change_own_password", pwObj.get("action").asString)
        assertEquals("oldPassword1", pwObj.get("oldPassword").asString)
        assertEquals("newPassword2", pwObj.get("newPassword").asString)
        assertFalse(pwObj.has("id"))
    }
}
