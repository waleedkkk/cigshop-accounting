package com.cigshop.accounting.core.persistence

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local storage encryption helper using AES-256-GCM.
 *
 * Wire format for encrypted bytes: `[12-byte IV][ciphertext + 128-bit GCM auth tag]`.
 * Stored file envelope format: `ENCv1:<base64(iv + ciphertext + tag)>`.
 *
 * Pure JVM overloads accept a [ByteArray] key or [SecretKey] so unit tests can run
 * without `AndroidKeyStore`.
 */
object LocalCrypto {
    const val ENVELOPE_PREFIX = "ENCv1:"

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_ALGORITHM = "AES"
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val KEY_SIZE_BITS = 256
    private const val ANDROID_KEY_STORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "cigshop_store_data_aes_key_v1"

    private val secureRandom = SecureRandom()

    fun encrypt(plainText: String, keyBytes: ByteArray): ByteArray =
        encrypt(plainText, SecretKeySpec(keyBytes, KEY_ALGORITHM))

    fun decrypt(cipherBytes: ByteArray, keyBytes: ByteArray): String =
        decrypt(cipherBytes, SecretKeySpec(keyBytes, KEY_ALGORITHM))

    fun encrypt(plainText: String, key: SecretKey): ByteArray {
        val iv = ByteArray(IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return iv + cipherText
    }

    fun decrypt(cipherBytes: ByteArray, key: SecretKey): String {
        require(cipherBytes.size > IV_LENGTH_BYTES) {
            "Encrypted payload is too short (${cipherBytes.size} bytes)"
        }
        val iv = cipherBytes.copyOfRange(0, IV_LENGTH_BYTES)
        val cipherText = cipherBytes.copyOfRange(IV_LENGTH_BYTES, cipherBytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val plainBytes = cipher.doFinal(cipherText)
        return String(plainBytes, Charsets.UTF_8)
    }

    fun encodeEnvelope(cipherBytes: ByteArray): String =
        ENVELOPE_PREFIX + Base64.getEncoder().encodeToString(cipherBytes)

    /**
     * Extracts raw ciphertext bytes from an `ENCv1:` envelope, or returns `null`
     * when [raw] does not carry the encrypted prefix (e.g. legacy plaintext JSON).
     */
    fun decodeEnvelope(raw: String): ByteArray? {
        if (!raw.startsWith(ENVELOPE_PREFIX)) return null
        val encoded = raw.removePrefix(ENVELOPE_PREFIX).trim()
        return Base64.getDecoder().decode(encoded)
    }

    /**
     * Encrypts [plainText] using the device's `AndroidKeyStore` AES-GCM key.
     * Lets KeyStore generate the random 12-byte IV so randomized encryption
     * enforcement remains enabled.
     */
    fun encryptWithKeystore(plainText: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        require(iv.size == IV_LENGTH_BYTES) {
            "Unexpected GCM IV length from AndroidKeyStore: ${iv.size}"
        }
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return iv + cipherText
    }

    fun decryptWithKeystore(cipherBytes: ByteArray): String =
        decrypt(cipherBytes, getOrCreateKey())

    @Synchronized
    fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
