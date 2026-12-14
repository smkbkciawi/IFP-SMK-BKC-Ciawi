package com.example.security

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class ParsedQrChallenge(
    val deviceId: String,
    val timeSlot: Long,
    val signatureHex: String
)

/**
 * Generates and verifies rotating HMAC-SHA256 QR challenges for IFP lock screens.
 * Supports both Telegram Bot deep links (https://t.me/<bot>?start=u_<id>_<slot>_<sig>)
 * and LAN-only URIs (ifpguard://unlock?d=<id>&s=<slot>&k=<sig>).
 */
object QrChallengeEngine {
    const val QR_ROTATION_SECONDS = 90L

    fun buildPayload(
        deviceId: String,
        totpSecret: String,
        telegramBotUsername: String = "",
        timeMillis: Long = System.currentTimeMillis()
    ): String {
        val safeId = sanitizeId(deviceId)
        val slot = (timeMillis / 1000L) / QR_ROTATION_SECONDS
        val sig = computeSignatureHex(totpSecret, safeId, slot)
        val cleanBot = telegramBotUsername.trim().removePrefix("@").filter {
            it.isLetterOrDigit() || it == '_'
        }
        return if (cleanBot.isNotEmpty()) {
            "https://t.me/$cleanBot?start=u_${safeId}_${slot}_${sig}"
        } else {
            "ifpguard://unlock?d=$safeId&s=$slot&k=$sig"
        }
    }

    fun remainingSeconds(timeMillis: Long = System.currentTimeMillis()): Int {
        val elapsed = (timeMillis / 1000L) % QR_ROTATION_SECONDS
        return (QR_ROTATION_SECONDS - elapsed).toInt().coerceIn(1, QR_ROTATION_SECONDS.toInt())
    }

    fun parsePayload(raw: String): ParsedQrChallenge? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // Case 1: Telegram deep link https://t.me/<bot>?start=u_<deviceId>_<slot>_<sig>
        val startParamMatch = Regex("""[?&]start=u_([A-Za-z0-9-]+)_(\d+)_([0-9a-fA-F]{12,16})""")
            .find(trimmed)
        if (startParamMatch != null) {
            val deviceId = startParamMatch.groupValues[1]
            val slot = startParamMatch.groupValues[2].toLongOrNull() ?: return null
            val sig = startParamMatch.groupValues[3].lowercase()
            return ParsedQrChallenge(deviceId, slot, sig)
        }

        // Case 2: Direct LAN URI ifpguard://unlock?d=<deviceId>&s=<slot>&k=<sig>
        val lanMatch = Regex("""ifpguard://unlock\?d=([A-Za-z0-9-]+)&s=(\d+)&k=([0-9a-fA-F]{12,16})""")
            .find(trimmed)
        if (lanMatch != null) {
            val deviceId = lanMatch.groupValues[1]
            val slot = lanMatch.groupValues[2].toLongOrNull() ?: return null
            val sig = lanMatch.groupValues[3].lowercase()
            return ParsedQrChallenge(deviceId, slot, sig)
        }

        return null
    }

    fun verifyChallenge(
        challenge: ParsedQrChallenge,
        totpSecret: String,
        timeMillis: Long = System.currentTimeMillis(),
        driftSlots: Long = 1L
    ): Boolean {
        val normalizedSecret = TotpEngine.normalizeSecret(totpSecret)
        if (normalizedSecret.length < 16) return false
        val currentSlot = (timeMillis / 1000L) / QR_ROTATION_SECONDS
        if (kotlin.math.abs(currentSlot - challenge.timeSlot) > driftSlots) return false

        val expected = computeSignatureHex(normalizedSecret, sanitizeId(challenge.deviceId), challenge.timeSlot)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            challenge.signatureHex.lowercase().toByteArray(Charsets.UTF_8)
        )
    }

    fun computeSignatureHex(totpSecret: String, deviceId: String, timeSlot: Long): String {
        val keyBytes = TotpEngine.normalizeSecret(totpSecret).toByteArray(Charsets.UTF_8)
        if (keyBytes.isEmpty()) return "000000000000"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        val digest = mac.doFinal("$deviceId:$timeSlot".toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    fun renderQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(sizePx * sizePx)
            val dark = Color.parseColor("#0B1120")
            val light = Color.WHITE
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) dark else light
                }
            }
            bitmap.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            bitmap
        }.getOrNull()
    }

    private fun sanitizeId(raw: String): String {
        return raw.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "-").ifBlank { "IFP-7A" }
    }
}
