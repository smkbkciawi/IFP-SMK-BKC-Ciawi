package com.example.security

import android.view.KeyEvent

/**
 * Captures fast HID keyboard bursts emitted by 125 kHz USB RFID readers (EM4100/TK4100
 * keyboard emulation mode) on Android IFP panels without requiring a focused TextField.
 */
class RfidKeyboardBuffer(
    private val maxInterKeyGapMs: Long = 600L,
    private val minUidLength: Int = 4,
    private val maxUidLength: Int = 32,
    private val onUidScanned: (String) -> Unit
) {
    private val buffer = StringBuilder()
    private var lastKeyTimeMs: Long = 0L

    fun clear() {
        buffer.setLength(0)
        lastKeyTimeMs = 0L
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isSubmitKey = code == KeyEvent.KEYCODE_ENTER ||
            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            code == KeyEvent.KEYCODE_TAB

        val mappedChar = extractRfidChar(event)
        if (!isSubmitKey && mappedChar == null) {
            return false
        }

        // Consume ACTION_UP matching a buffered/submitted keystroke so it doesn't trigger focused buttons
        if (event.action == KeyEvent.ACTION_UP) {
            return isSubmitKey || buffer.isNotEmpty()
        }
        if (event.action != KeyEvent.ACTION_DOWN) {
            return false
        }

        val now = System.currentTimeMillis()
        if (lastKeyTimeMs > 0L && (now - lastKeyTimeMs) > maxInterKeyGapMs) {
            buffer.setLength(0)
        }
        lastKeyTimeMs = now

        if (isSubmitKey) {
            val scanned = buffer.toString().trim()
            buffer.setLength(0)
            lastKeyTimeMs = 0L
            if (scanned.length in minUidLength..maxUidLength) {
                onUidScanned(scanned)
                return true
            }
            return false
        }

        if (mappedChar != null) {
            if (buffer.length < maxUidLength) {
                buffer.append(mappedChar)
            }
            return true
        }
        return false
    }

    private fun extractRfidChar(event: KeyEvent): Char? {
        return when (event.keyCode) {
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> '0'
            KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> '1'
            KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> '2'
            KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> '3'
            KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> '4'
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> '5'
            KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> '6'
            KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> '7'
            KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> '8'
            KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> '9'
            else -> {
                val uni = event.unicodeChar
                if (uni in 0x30..0x39 || uni in 0x41..0x5A || uni in 0x61..0x7A) {
                    uni.toChar().uppercaseChar()
                } else {
                    null
                }
            }
        }
    }
}
