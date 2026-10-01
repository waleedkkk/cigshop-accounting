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
    fun `hashPassword produces v2 salted format`() {
        val hash = UserAccountStore.hashPassword("secret123")
        assertTrue("Hash should start with v2:", hash.startsWith("v2:"))
        val parts = hash.split(":")
        assertEquals("Should have 3 parts: v2, salt, hash", 3, parts.size)
        assertEquals("Salt should be 32 hex chars (16 bytes)", 32, parts[1].length)
        assertEquals("SHA-256 hash should be 64 hex chars (32 bytes)", 64, parts[2].length)
    }

    @Test
    fun `hashPassword produces different hashes for same password due to random salt`() {
        val hash1 = UserAccountStore.hashPassword("my_password")
        val hash2 = UserAccountStore.hashPassword("my_password")
        assertNotEquals("Two hashes for the same password must differ because of salt", hash1, hash2)
    }

    @Test
    fun `verifyPassword validates salted v2 hash correctly`() {
        val hash = UserAccountStore.hashPassword("password123")
        assertTrue(UserAccountStore.verifyPassword("password123", hash))
        assertFalse(UserAccountStore.verifyPassword("wrongpassword", hash))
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
    fun `verifyPassword validates legacy plain text password`() {
        val plainStored = "plain_secret"
        assertTrue(UserAccountStore.verifyPassword("plain_secret", plainStored))
        assertFalse(UserAccountStore.verifyPassword("wrong_secret", plainStored))
    }

    @Test
    fun `empty password behaves safely`() {
        assertEquals("", UserAccountStore.hashPassword(""))
        assertTrue(UserAccountStore.verifyPassword("", ""))
        assertFalse(UserAccountStore.verifyPassword("test", ""))
    }
}
