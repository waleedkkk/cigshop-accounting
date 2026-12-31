package com.cigshop.accounting.persistence

import com.cigshop.accounting.core.persistence.LocalCrypto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec

class StorePersistenceTest {

    private fun randomAes256Key(): ByteArray =
        ByteArray(32).also { SecureRandom().nextBytes(it) }

    @Test
    fun `encrypt Arabic text does not contain plaintext`() {
        val key = randomAes256Key()
        val plain = """{"customer":"أحمد محمد","note":"فاتورة مبيعات - 1250.50 ₪"}"""

        val cipherBytes = LocalCrypto.encrypt(plain, key)
        val rawString = String(cipherBytes, Charsets.UTF_8)
        val envelope = LocalCrypto.encodeEnvelope(cipherBytes)

        assertTrue("Ciphertext must be longer than 12-byte IV + 16-byte GCM tag", cipherBytes.size > 28)
        assertFalse("Raw encrypted bytes must not contain Arabic plaintext", rawString.contains("أحمد محمد"))
        assertFalse("Raw encrypted bytes must not contain JSON field", rawString.contains("فاتورة مبيعات"))
        assertFalse("Envelope must not contain Arabic plaintext", envelope.contains("أحمد محمد"))
    }

    @Test
    fun `decrypt returns exact original Arabic text`() {
        val key = randomAes256Key()
        val plain = """{"store":"متجر الدخان","items":["مارلبورو أحمر","إل إم أزرق"],"balance":"340.75"}"""

        val cipherBytes = LocalCrypto.encrypt(plain, key)
        val decrypted = LocalCrypto.decrypt(cipherBytes, key)

        assertEquals(plain, decrypted)
    }

    @Test
    fun `encrypt uses random IV so repeated encryptions differ`() {
        val key = randomAes256Key()
        val plain = """{"name":"اختبار التكرار"}"""

        val first = LocalCrypto.encrypt(plain, key)
        val second = LocalCrypto.encrypt(plain, key)

        assertFalse("Two encryptions of the same plaintext must differ due to random IV", first.contentEquals(second))
        assertEquals(plain, LocalCrypto.decrypt(first, key))
        assertEquals(plain, LocalCrypto.decrypt(second, key))
    }

    @Test(expected = AEADBadTagException::class)
    fun `decrypt with wrong key throws AEADBadTagException`() {
        val key1 = randomAes256Key()
        val key2 = randomAes256Key()
        val cipherBytes = LocalCrypto.encrypt("""{"secret":"بيانات حساسة"}""", key1)

        LocalCrypto.decrypt(cipherBytes, key2)
    }

    @Test(expected = AEADBadTagException::class)
    fun `decrypt with tampered ciphertext throws AEADBadTagException`() {
        val key = randomAes256Key()
        val cipherBytes = LocalCrypto.encrypt("""{"amount":"100.00"}""", key)
        cipherBytes[cipherBytes.lastIndex] = (cipherBytes.last().toInt() xor 0xFF).toByte()

        LocalCrypto.decrypt(cipherBytes, key)
    }

    @Test
    fun `encodeEnvelope and decodeEnvelope round-trip with ENCv1 prefix`() {
        val key = randomAes256Key()
        val plain = """{"customer":"سليم","debt":"50.00"}"""
        val cipherBytes = LocalCrypto.encrypt(plain, key)

        val envelope = LocalCrypto.encodeEnvelope(cipherBytes)
        assertTrue("Envelope must start with ENCv1:", envelope.startsWith(LocalCrypto.ENVELOPE_PREFIX))

        val decoded = LocalCrypto.decodeEnvelope(envelope)
        assertNotNull("Decoded bytes must not be null for valid ENCv1 envelope", decoded)
        assertArrayEquals(cipherBytes, decoded)
        assertEquals(plain, LocalCrypto.decrypt(decoded!!, key))
    }

    @Test
    fun `decodeEnvelope returns null for legacy plaintext JSON`() {
        assertNull(LocalCrypto.decodeEnvelope("""{"legacy":true}"""))
        assertNull(LocalCrypto.decodeEnvelope("""[{"id":"1"}]"""))
        assertNull(LocalCrypto.decodeEnvelope(""))
    }

    @Test
    fun `SecretKey overload round-trips cleanly`() {
        val keySpec = SecretKeySpec(randomAes256Key(), "AES")
        val plain = """{"msg":"تشفير باستخدام SecretKey"}"""

        val cipherBytes = LocalCrypto.encrypt(plain, keySpec)
        val decrypted = LocalCrypto.decrypt(cipherBytes, keySpec)

        assertEquals(plain, decrypted)
    }
}
