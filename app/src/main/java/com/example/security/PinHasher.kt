package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2WithHmacSHA256 PIN hasher with constant-time comparison so Admin PINs
 * are never stored in plaintext.
 */
object PinHasher {
    private const val ITERATIONS = 31_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val secureRandom = SecureRandom()

    data class HashedPin(
        val saltHex: String,
        val hashHex: String
    )

    fun hashPin(pin: String): HashedPin {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = deriveKey(pin, salt)
        return HashedPin(
            saltHex = salt.toHexString(),
            hashHex = hash.toHexString()
        )
    }

    fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (pin.isEmpty() || saltHex.isEmpty() || expectedHashHex.isEmpty()) return false
        val salt = hexToBytes(saltHex) ?: return false
        val expectedBytes = hexToBytes(expectedHashHex) ?: return false
        val actualBytes = deriveKey(pin, salt)
        return MessageDigest.isEqual(actualBytes, expectedBytes)
    }

    private fun deriveKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return try {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
