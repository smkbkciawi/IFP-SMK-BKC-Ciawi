package com.example

import com.example.security.PinHasher
import com.example.security.QrChallengeEngine
import com.example.security.TeacherTokenHasher
import com.example.security.TotpEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpAndPinSecurityTest {

    @Test
    fun totpGeneratesAndVerifiesWithinDriftWindow() {
        val secret = TotpEngine.generateSecret()
        assertTrue(TotpEngine.isValidSecret(secret))

        val now = 1_750_000_000_000L
        val period = 900
        val code = TotpEngine.generateCode(secret, now, period)
        assertEquals(6, code.length)

        assertTrue(TotpEngine.verifyCode(secret, code, now, period, driftWindowSteps = 1))
        assertTrue(TotpEngine.verifyCode(secret, code, now + period * 1000L, period, driftWindowSteps = 1))
        assertFalse(TotpEngine.verifyCode(secret, code, now + period * 3000L, period, driftWindowSteps = 1))
        val wrong = if (code == "000000") "999999" else "000000"
        assertFalse(TotpEngine.verifyCode(secret, wrong, now, period, driftWindowSteps = 1))
    }

    @Test
    fun pinHasherUsesUniqueSaltAndVerifiesCorrectly() {
        val first = PinHasher.hashPin("246810")
        val second = PinHasher.hashPin("246810")

        assertNotEquals(first.saltHex, second.saltHex)
        assertNotEquals(first.hashHex, second.hashHex)
        assertTrue(PinHasher.verifyPin("246810", first.saltHex, first.hashHex))
        assertFalse(PinHasher.verifyPin("111111", first.saltHex, first.hashHex))
    }

    @Test
    fun teacherTokenHasherVerifiesSaltedSha256() {
        val raw = TeacherTokenHasher.generateSixDigitToken()
        assertEquals(6, raw.length)
        val hashed = TeacherTokenHasher.hashToken(raw)
        assertTrue(TeacherTokenHasher.verifyToken(raw, hashed.saltHex, hashed.hashHex))
        val wrong = if (raw == "123456") "654321" else "123456"
        assertFalse(TeacherTokenHasher.verifyToken(wrong, hashed.saltHex, hashed.hashHex))
    }

    @Test
    fun qrChallengeRoundTripsLanAndTelegramDeepLinks() {
        val secret = TotpEngine.generateSecret()
        val now = 1_750_000_000_000L

        val tgPayload = QrChallengeEngine.buildPayload("IFP-7A", secret, "IfpSekolahBot", now)
        assertTrue(tgPayload.startsWith("https://t.me/IfpSekolahBot?start=u_IFP-7A_"))
        val parsedTg = QrChallengeEngine.parsePayload(tgPayload)
        assertNotNull(parsedTg)
        assertTrue(QrChallengeEngine.verifyChallenge(parsedTg!!, secret, now))
        // Expired QR (+5 slots) must fail
        assertFalse(QrChallengeEngine.verifyChallenge(parsedTg, secret, now + 5 * QrChallengeEngine.QR_ROTATION_SECONDS * 1000L))

        val lanPayload = QrChallengeEngine.buildPayload("LAB-IPA", secret, "", now)
        assertTrue(lanPayload.startsWith("ifpguard://unlock?d=LAB-IPA&s="))
        val parsedLan = QrChallengeEngine.parsePayload(lanPayload)
        assertNotNull(parsedLan)
        assertEquals("LAB-IPA", parsedLan!!.deviceId)
        assertTrue(QrChallengeEngine.verifyChallenge(parsedLan, secret, now))
    }

    @Test
    fun casaOsServerAndWebPortalScriptsHaveValidJsSyntax() {
        val compose = com.example.casaos.CasaOsTemplates.buildDockerCompose(
            totpSecret = "JBSWY3DPEHPK3PXP",
            totpPeriodSeconds = 900,
            apiToken = "bkc-test-token"
        )
        assertTrue(compose.contains("cleanPath === '/guru'"))
        assertTrue(compose.contains("cleanPath === '/api/totp/current'"))
        assertTrue(compose.contains("OFFLINE_ALERT_MINUTES"))

        // Extract Node.js script body after "      - |\n"
        val marker = "      - |\n"
        val start = compose.indexOf(marker)
        assertTrue("Node script block missing", start > 0)
        val jsScript = compose.substring(start + marker.length)
            .lines()
            .joinToString("\n") { line -> if (line.startsWith("        ")) line.removePrefix("        ") else line }

        // Verify with node --check AND validate both ADMIN_HTML and TEACHER_HTML inline <script> blocks
        val tempServer = java.io.File.createTempFile("ifp_server_check_", ".js")
        val tempValidator = java.io.File.createTempFile("ifp_html_check_", ".js")
        try {
            tempServer.writeText(jsScript)
            val serverProc = ProcessBuilder("node", "--check", tempServer.absolutePath)
                .redirectErrorStream(true)
                .start()
            val serverOut = serverProc.inputStream.bufferedReader().readText()
            assertEquals("Node server JS syntax error:\n$serverOut", 0, serverProc.waitFor())

            // Also extract ADMIN_HTML & TEACHER_HTML strings to validate inline <script> blocks & zero green colors
            val extractAndCheck = """
                const fs = require('fs');
                const src = fs.readFileSync(process.argv[2], 'utf8');
                function checkHtmlConst(name) {
                  const re = new RegExp('const ' + name + ' = \\[([\\s\\S]*?)\\]\\.join\\(\\\'\\\'\\);');
                  const m = src.match(re);
                  if (!m) throw new Error('Missing ' + name);
                  const html = eval('[' + m[1] + '].join("")');
                  const sm = html.match(/<script>([\s\S]*?)<\/script>/);
                  if (!sm) throw new Error('Missing script in ' + name);
                  new Function(sm[1]);
                  if (/#(00a65a|008d4c|15803d|16a34a|22c55e|10b981|059669|2e7d32|28a745)/i.test(html)) {
                    throw new Error('Forbidden green color found in ' + name);
                  }
                }
                checkHtmlConst('ADMIN_HTML');
                checkHtmlConst('TEACHER_HTML');
            """.trimIndent()
            tempValidator.writeText(extractAndCheck)
            val htmlProc = ProcessBuilder("node", tempValidator.absolutePath, tempServer.absolutePath)
                .redirectErrorStream(true)
                .start()
            val htmlOut = htmlProc.inputStream.bufferedReader().readText()
            assertEquals("Web HTML/JS validation error:\n$htmlOut", 0, htmlProc.waitFor())
        } finally {
            tempServer.delete()
            tempValidator.delete()
        }
    }

    @Test
    fun standaloneInstallerScriptIsValidAndSecretFree() {
        val candidates = listOf(
            java.io.File("server/install-ifp.sh"),
            java.io.File("../server/install-ifp.sh")
        )
        val scriptFile = candidates.firstOrNull { it.exists() }
        assertNotNull("server/install-ifp.sh must exist", scriptFile)
        val content = scriptFile!!.readText()

        // 1. Must not hardcode real secrets
        assertFalse(content.contains("JBSWY3DPEHPK3PXP"))
        assertTrue(content.contains("secrets.token_hex"))

        // 2. Must pass bash -n syntax check
        val bashProc = ProcessBuilder("bash", "-n", scriptFile.absolutePath)
            .redirectErrorStream(true)
            .start()
        val bashOut = bashProc.inputStream.bufferedReader().readText()
        assertEquals("Bash syntax error in server/install-ifp.sh:\n$bashOut", 0, bashProc.waitFor())

        // 3. Extract embedded server.js and validate JS syntax + HTML scripts + zero green colors
        val startMarker = "cat << 'EOF_IFP_SERVER' > \"\${SERVER_JS_FILE}\"\n"
        val endMarker = "\nEOF_IFP_SERVER"
        val startIdx = content.indexOf(startMarker)
        val endIdx = content.indexOf(endMarker, startIdx + startMarker.length)
        assertTrue("Embedded server.js markers missing", startIdx > 0 && endIdx > startIdx)
        val serverJs = content.substring(startIdx + startMarker.length, endIdx)

        val tempJs = java.io.File.createTempFile("ifp_installer_srv_", ".js")
        val tempVal = java.io.File.createTempFile("ifp_installer_html_", ".js")
        try {
            tempJs.writeText(serverJs)
            val nodeProc = ProcessBuilder("node", "--check", tempJs.absolutePath)
                .redirectErrorStream(true)
                .start()
            val nodeOut = nodeProc.inputStream.bufferedReader().readText()
            assertEquals("Embedded server.js syntax error:\n$nodeOut", 0, nodeProc.waitFor())

            tempVal.writeText(
                """
                const fs = require('fs');
                const src = fs.readFileSync(process.argv[2], 'utf8');
                const vm = src.match(/const SERVER_VERSION\s*=\s*['"]([^'"]+)['"]/);
                const SERVER_VERSION = vm ? vm[1] : '3.9-switch';
                function checkHtmlConst(name) {
                  const re = new RegExp('const ' + name + ' = \\[([\\s\\S]*?)\\]\\.join\\(\\\'\\\'\\);');
                  const m = src.match(re);
                  if (!m) throw new Error('Missing ' + name);
                  const html = eval('[' + m[1] + '].join("")');
                  const sm = html.match(/<script>([\s\S]*?)<\/script>/);
                  if (!sm) throw new Error('Missing script in ' + name);
                  new Function(sm[1]);
                  if (/#(00a65a|008d4c|15803d|16a34a|22c55e|10b981|059669|2e7d32|28a745)/i.test(html)) {
                    throw new Error('Forbidden green color found in ' + name);
                  }
                }
                checkHtmlConst('ADMIN_HTML');
                checkHtmlConst('TEACHER_HTML');
                """.trimIndent()
            )
            val htmlProc = ProcessBuilder("node", tempVal.absolutePath, tempJs.absolutePath)
                .redirectErrorStream(true)
                .start()
            val htmlOut = htmlProc.inputStream.bufferedReader().readText()
            assertEquals("Embedded HTML/JS error:\n$htmlOut", 0, htmlProc.waitFor())
        } finally {
            tempJs.delete()
            tempVal.delete()
        }
    }
}

