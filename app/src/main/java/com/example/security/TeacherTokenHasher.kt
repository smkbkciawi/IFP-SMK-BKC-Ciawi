package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Portable salted SHA-256 teacher token hasher shared identically with the CasaOS Node.js
 * server (`sha256(salt + ":" + token)`). Enables offline teacher-token verification on IFP
 * panels without storing plaintext tokens on disk.
 */
object TeacherTokenHasher {
    private val secureRandom = SecureRandom()

    data class HashedToken(
        val saltHex: String,
        val hashHex: String
    )

    fun generateSixDigitToken(): String {
        val num = secureRandom.nextInt(1_000_000)
        return "%06d".format(num)
    }

    fun hashToken(rawToken: String, saltHex: String = randomSaltHex()): HashedToken {
        val cleaned = rawToken.filter { it.isDigit() }
        val digest = sha256Hex("$saltHex:$cleaned")
        return HashedToken(saltHex = saltHex, hashHex = digest)
    }

    fun verifyToken(candidateToken: String, saltHex: String, expectedHashHex: String): Boolean {
        val cleaned = candidateToken.filter { it.isDigit() }
        if (cleaned.length != 6 || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actual = sha256Hex("$saltHex:$cleaned")
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashHex.lowercase().toByteArray(Charsets.UTF_8)
        )
    }

    fun normalizeRfidUid(rawUid: String): String {
        val cleaned = rawUid.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (cleaned.length < 4 || cleaned.length > 32) return ""
        val stripped = cleaned.trimStart('0')
        return if (stripped.isNotEmpty()) stripped else "0"
    }

    fun hashRfidUid(rawUid: String, saltHex: String): String {
        val norm = normalizeRfidUid(rawUid)
        if (norm.isEmpty() || saltHex.isBlank()) return ""
        return sha256Hex("rfid:$saltHex:$norm")
    }

    fun verifyRfidUid(candidateUid: String, saltHex: String, expectedHashHex: String): Boolean {
        val norm = normalizeRfidUid(candidateUid)
        if (norm.isEmpty() || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actual = sha256Hex("rfid:$saltHex:$norm")
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashHex.lowercase().toByteArray(Charsets.UTF_8)
        )
    }

    private fun randomSaltHex(): String {
        val bytes = ByteArray(12)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
