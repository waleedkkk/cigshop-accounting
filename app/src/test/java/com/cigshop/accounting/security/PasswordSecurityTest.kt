package com.cigshop.accounting.security

import com.cigshop.accounting.core.auth.UserAccount
import com.cigshop.accounting.core.auth.UserAccountStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class PasswordSecurityTest {

    @Test
    fun `hashPassword produces v3 PBKDF2 format`() {
        val hash = UserAccountStore.hashPassword("secret123")
        assertTrue("Hash should start with v3:120000:", hash.startsWith("v3:120000:"))
        val parts = hash.split(":")
        assertEquals("Should have 4 parts: v3, iterations, salt, hash", 4, parts.size)
        assertEquals("Salt should be 32 hex chars (16 bytes)", 32, parts[2].length)
        assertEquals("PBKDF2-SHA256 hash should be 64 hex chars (32 bytes)", 64, parts[3].length)
        assertTrue("Salt should be valid hex", parts[2].all { it in '0'..'9' || it in 'a'..'f' })
        assertTrue("Hash should be valid hex", parts[3].all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `hashPassword produces different hashes for same password due to random salt`() {
        val hash1 = UserAccountStore.hashPassword("my_password")
        val hash2 = UserAccountStore.hashPassword("my_password")
        assertNotEquals("Two hashes for the same password must differ because of salt", hash1, hash2)
    }

    @Test
    fun `verifyPassword validates v3 PBKDF2 hash correctly`() {
        val hash = UserAccountStore.hashPassword("password123")
        assertTrue(UserAccountStore.verifyPassword("password123", hash))
        assertFalse(UserAccountStore.verifyPassword("wrongpassword", hash))
    }

    @Test
    fun `verifyPassword rejects malformed v3 hash safely`() {
        val malformed = listOf(
            "v3:",
            "v3:120000",
            "v3:120000:abcd",
            "v3:120000:abcd:ef01:extra",
            "v3:notanumber:00112233445566778899aabbccddeeff:${"00".repeat(32)}",
            "v3:0:00112233445566778899aabbccddeeff:${"00".repeat(32)}",
            "v3:-1:00112233445566778899aabbccddeeff:${"00".repeat(32)}",
            "v3:120000:abc:${"00".repeat(32)}",
            "v3:120000:zz112233445566778899aabbccddeeff:${"00".repeat(32)}",
            "v3:120000:00112233445566778899aabbccddeeff:nothex",
            "v3:120000::${"00".repeat(32)}",
            "v3:120000:00112233445566778899aabbccddeeff:"
        )
        malformed.forEach { stored ->
            assertFalse("Malformed hash should be rejected: $stored", UserAccountStore.verifyPassword("password123", stored))
        }
    }

    @Test
    fun `verifyPassword still validates legacy v2 salted sha256 hash`() {
        val salt = "0123456789abcdef0123456789abcdef"
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        val hashHex = digest.digest("legacy_v2_pass".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val v2Stored = "v2:$salt:$hashHex"

        assertTrue(UserAccountStore.verifyPassword("legacy_v2_pass", v2Stored))
        assertFalse(UserAccountStore.verifyPassword("wrong_pass", v2Stored))
    }

    @Test
    fun `verifyPassword validates legacy unsalted sha256 hash`() {
        val digest = MessageDigest.getInstance("SHA-256")
        val legacyRaw = digest.digest("legacy_pass".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        val legacyStored = "sha256:$legacyRaw"

        assertTrue(UserAccountStore.verifyPassword("legacy_pass", legacyStored))
        assertFalse(UserAccountStore.verifyPassword("wrong_pass", legacyStored))
    }

    @Test
    fun `verifyPassword rejects legacy plain text password`() {
        val plainStored = "plain_secret"
        assertFalse(UserAccountStore.verifyPassword("plain_secret", plainStored))
        assertFalse(UserAccountStore.verifyPassword("wrong_secret", plainStored))
    }

    @Test
    fun `empty password behaves safely`() {
        assertEquals("", UserAccountStore.hashPassword(""))
        assertTrue(UserAccountStore.verifyPassword("", ""))
        assertFalse(UserAccountStore.verifyPassword("test", ""))
    }
}
