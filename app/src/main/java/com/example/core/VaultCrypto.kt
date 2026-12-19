package com.example.core

import android.util.Base64
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-JVM AES-256-GCM encryption & SHA-256 integrity engine for files and Lua scripts.
 * Uses PBKDF2WithHmacSHA256 with random 16-byte salt and 12-byte GCM IV.
 */
object VaultCrypto {
    private const val MAGIC = "VLENC1"
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGO = "AES/GCM/NoPadding"
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptBytes(plainBytes: ByteArray, passphrase: String): ByteArray {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        val envelope = JSONObject().apply {
            put("v", MAGIC)
            put("alg", "AES-256-GCM")
            put("iter", ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            put("sha", sha256Hex(plainBytes))
        }
        return envelope.toString().toByteArray(Charsets.UTF_8)
    }

    fun decryptBytes(envelopeBytes: ByteArray, passphrase: String): Result<ByteArray> = runCatching {
        val text = envelopeBytes.toString(Charsets.UTF_8)
        val json = JSONObject(text)
        require(json.optString("v") == MAGIC) { "Invalid VaultLoader encryption envelope." }
        val salt = Base64.decode(json.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(json.getString("iv"), Base64.NO_WRAP)
        val ct = Base64.decode(json.getString("ct"), Base64.NO_WRAP)
        val expectedSha = json.optString("sha", "")

        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plain = cipher.doFinal(ct)

        if (expectedSha.isNotBlank()) {
            val actualSha = sha256Hex(plain)
            require(actualSha == expectedSha) { "Integrity check failed (SHA-256 mismatch)." }
        }
        plain
    }

    fun encryptTextToEnvelope(plainText: String, passphrase: String): String =
        encryptBytes(plainText.toByteArray(Charsets.UTF_8), passphrase).toString(Charsets.UTF_8)

    fun decryptEnvelopeToText(envelope: String, passphrase: String): Result<String> =
        decryptBytes(envelope.toByteArray(Charsets.UTF_8), passphrase).map { it.toString(Charsets.UTF_8) }

    fun isEncryptedEnvelope(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith("{") && trimmed.contains("\"$MAGIC\"") && trimmed.contains("\"ct\"")
    }

    fun encodeBase64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun decodeBase64(b64: String): ByteArray = Base64.decode(b64, Base64.NO_WRAP)
}
