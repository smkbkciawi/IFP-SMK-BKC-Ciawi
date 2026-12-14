package com.example

import com.example.data.CasaOsApiClient
import com.example.data.FullSyncResponse
import com.example.data.HealthResponse
import com.example.data.PairingRedeemResponse
import com.example.data.TeacherSyncResponse
import com.example.data.TeachersListResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CasaOsSyncParsingTest {

    private val apiClient = CasaOsApiClient()

    @Test
    fun parseFullSyncResponse_stripsNullFieldsInTeachersAndTopLevel() {
        val dirtyJson = """
            {
              "synced": true,
              "totpSecret": "JBSWY3DPEHPK3PXP",
              "totpPeriodSeconds": 300,
              "botUsername": null,
              "announcement": null,
              "classes": [
                {"id": "X-FARMASI-1", "name": "X Farmasi 1"},
                null
              ],
              "teachers": [
                {
                  "id": "t_abc123",
                  "name": "Ibu Siti Rahma",
                  "username": null,
                  "telegramUserId": null,
                  "tokenSalt": "salt01",
                  "tokenHash": "hash01",
                  "active": true,
                  "expiresAtMillis": null
                },
                null
              ],
              "devices": []
            }
        """.trimIndent()

        val parsed = apiClient.parseJsonNullSafe(dirtyJson, FullSyncResponse::class.java)
        assertNotNull(parsed)
        assertTrue(parsed!!.synced)
        assertEquals("JBSWY3DPEHPK3PXP", parsed.totpSecret)
        assertEquals("", parsed.botUsername)
        assertEquals("", parsed.announcement)
        assertEquals(1, parsed.classes.size)
        assertEquals("X Farmasi 1", parsed.classes.first().name)
        assertEquals(1, parsed.teachers.size)
        assertEquals("Ibu Siti Rahma", parsed.teachers.first().name)
        assertEquals("", parsed.teachers.first().username)
        assertEquals("", parsed.teachers.first().telegramUserId)
        assertEquals(0L, parsed.teachers.first().expiresAtMillis)
    }

    @Test
    fun parseTeachersListResponse_handlesNullOptionalFields() {
        val dirtyJson = """
            {
              "teachers": [
                {
                  "id": "t_1",
                  "name": "Pak Budi Santoso",
                  "username": "budi",
                  "telegramUserId": null,
                  "tokenSalt": "s1",
                  "tokenHash": "h1",
                  "active": true,
                  "expiresAtMillis": null
                }
              ]
            }
        """.trimIndent()

        val parsed = apiClient.parseJsonNullSafe(dirtyJson, TeachersListResponse::class.java)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.teachers.size)
        assertEquals("Pak Budi Santoso", parsed.teachers[0].name)
        assertEquals("budi", parsed.teachers[0].username)
        assertEquals("", parsed.teachers[0].telegramUserId)
    }

    @Test
    fun parsePairingRedeemResponse_handlesNullOptionalFields() {
        val dirtyJson = """
            {
              "ok": true,
              "paired": true,
              "apiToken": "secret_permanent_token_1234567890",
              "deviceId": "XI-PERAWAT-2",
              "roomName": "XI Perawat 2",
              "totpSecret": "JBSWY3DPEHPK3PXP",
              "totpPeriodSeconds": 300,
              "botUsername": null,
              "announcement": null,
              "classes": [{"id": "XI-PERAWAT-2", "name": "XI Perawat 2"}],
              "teachers": [
                {
                  "id": "t_99",
                  "name": "Bu Ani",
                  "username": null,
                  "telegramUserId": null,
                  "tokenSalt": "x",
                  "tokenHash": "y",
                  "active": true,
                  "expiresAtMillis": null
                }
              ]
            }
        """.trimIndent()

        val parsed = apiClient.parseJsonNullSafe(dirtyJson, PairingRedeemResponse::class.java)
        assertNotNull(parsed)
        assertTrue(parsed!!.ok)
        assertEquals("secret_permanent_token_1234567890", parsed.apiToken)
        assertEquals(1, parsed.teachers.size)
        assertEquals("Bu Ani", parsed.teachers.first().name)
    }

    @Test
    fun parseTeacherSyncResponse_handlesNullTeacherAndNestedNulls() {
        val dirtyJson = """
            {
              "synced": true,
              "totpSecret": "JBSWY3DPEHPK3PXP",
              "totpPeriodSeconds": 300,
              "botUsername": null,
              "announcement": "Selamat belajar",
              "classes": [{"id": "X-TKJ-1", "name": "X TKJ 1"}],
              "devices": [],
              "teacher": null
            }
        """.trimIndent()

        val parsed = apiClient.parseJsonNullSafe(dirtyJson, TeacherSyncResponse::class.java)
        assertNotNull(parsed)
        assertTrue(parsed!!.synced)
        assertNull(parsed.teacher)
        assertEquals(1, parsed.classes.size)
        assertEquals("Selamat belajar", parsed.announcement)
    }

    @Test
    fun parseHealthResponse_readsServerVersionAndHandlesMissingVersion() {
        val withVersion = """{"ok": true, "serverVersion": "2.6-sync", "period": 300, "botUsername": "ifp_bkc_bot"}"""
        val parsedNew = apiClient.parseJsonNullSafe(withVersion, HealthResponse::class.java)
        assertNotNull(parsedNew)
        assertEquals("2.6-sync", parsedNew!!.serverVersion)

        val legacyHealth = """{"ok": true, "period": 300, "botUsername": null}"""
        val parsedOld = apiClient.parseJsonNullSafe(legacyHealth, HealthResponse::class.java)
        assertNotNull(parsedOld)
        assertTrue(parsedOld!!.ok)
        assertNull(parsedOld.serverVersion)
    }
}
