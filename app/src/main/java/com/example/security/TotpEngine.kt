package com.example.security

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin RFC 6238 TOTP (HMAC-SHA1) engine for offline dynamic teacher tokens.
 * Supports configurable rotation intervals (e.g., 60s, 300s, 900s, 3600s) and ±1 window
 * tolerance for minor clock drift between classroom IFP panels and teacher phones.
 */
object TotpEngine {
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val CODE_DIGITS = 6
    private const val MODULUS = 1_000_000
    private val secureRandom = SecureRandom()

    fun generateSecret(byteLength: Int = 20): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return encodeBase32(bytes)
    }

    fun normalizeSecret(input: String): String {
        return input.uppercase().filter { it in BASE32_ALPHABET }
    }

    fun isValidSecret(input: String): Boolean {
        val normalized = normalizeSecret(input)
        return normalized.length >= 16
    }

    fun generateCode(
        base32Secret: String,
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 900
    ): String {
        val safePeriod = periodSeconds.coerceAtLeast(30).toLong()
        val counter = (timeMillis / 1000L) / safePeriod
        return generateCodeForCounter(base32Secret, counter)
    }

    fun verifyCode(
        base32Secret: String,
        candidateCode: String,
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 900,
        driftWindowSteps: Int = 1
    ): Boolean {
        val cleanedCode = candidateCode.filter { it.isDigit() }
        if (cleanedCode.length != CODE_DIGITS) return false
        val normalizedSecret = normalizeSecret(base32Secret)
        if (normalizedSecret.length < 16) return false

        val safePeriod = periodSeconds.coerceAtLeast(30).toLong()
        val currentCounter = (timeMillis / 1000L) / safePeriod
        val candidateBytes = cleanedCode.toByteArray(Charsets.UTF_8)

        var matched = false
        for (offset in -driftWindowSteps..driftWindowSteps) {
            val expected = generateCodeForCounter(normalizedSecret, currentCounter + offset)
            val expectedBytes = expected.toByteArray(Charsets.UTF_8)
            if (MessageDigest.isEqual(candidateBytes, expectedBytes)) {
                matched = true
            }
        }
        return matched
    }

    fun remainingSeconds(
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 900
    ): Int {
        val safePeriod = periodSeconds.coerceAtLeast(30)
        val elapsed = ((timeMillis / 1000L) % safePeriod).toInt()
        return (safePeriod - elapsed).coerceIn(1, safePeriod)
    }

    fun formatCodeSpaced(code: String): String {
        val digits = code.filter { it.isDigit() }.padStart(CODE_DIGITS, '0')
        return "${digits.substring(0, 3)} ${digits.substring(3, 6)}"
    }

    private fun generateCodeForCounter(base32Secret: String, counter: Long): String {
        val keyBytes = decodeBase32(base32Secret)
        if (keyBytes.isEmpty()) return "000000"

        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(counterBytes)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary =
            ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)

        val otp = binary % MODULUS
        return otp.toString().padStart(CODE_DIGITS, '0')
    }

    internal fun encodeBase32(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val output = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (byte in data) {
            buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                val index = (buffer shr bitsLeft) and 0x1F
                output.append(BASE32_ALPHABET[index])
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            output.append(BASE32_ALPHABET[index])
        }
        return output.toString()
    }

    internal fun decodeBase32(input: String): ByteArray {
        val cleaned = normalizeSecret(input)
        if (cleaned.isEmpty()) return ByteArray(0)
        val out = ByteArray((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0
        for (ch in cleaned) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIndex == out.size) out else out.copyOf(outIndex)
    }
}
