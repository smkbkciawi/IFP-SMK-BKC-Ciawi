package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CasaOsApiClient
import com.example.data.ConfigRepository
import com.example.data.DeviceStatusDto
import com.example.data.GuardToggleResponse
import com.example.data.TeacherEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IfpSystemSwitchAndCleanDataTest {

    @Test
    fun freshInitializationHasZeroDummyTeachersZeroDummyClassesAndCleanDefaults() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ConfigRepository(context)

        val secret = repo.ensureTotpSecretInitialized()
        assertTrue("TOTP secret must be generated", secret.length >= 16)

        val cfg = repo.getCurrentConfig()
        assertEquals("Fresh install must have 0 classes", 0, cfg.classRooms.size)
        assertEquals("Fresh install must have 0 teachers", 0, cfg.teachers.size)
        assertEquals("Fresh deviceId must be empty", "", cfg.deviceId)
        assertEquals("Fresh roomName must be empty", "", cfg.roomName)
        assertFalse(
            "Legacy dummy cleanup todo must not exist",
            cfg.adminTodos.any { it.id == "todo_clean_dummy" }
        )
    }

    @Test
    fun legacyDummyTeachersAreAutoPurgedWhileRealTeachersRemain() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ConfigRepository(context)

        val seededLegacy = listOf(
            TeacherEntry(
                id = "t_demo_siti",
                name = "Ibu Siti Rahma",
                username = "busiti",
                tokenSalt = "s1",
                tokenHash = "h1",
                active = true
            ),
            TeacherEntry(
                id = "t_demo_budi",
                name = "Bpk. Budi Santoso",
                username = "pakbudi",
                tokenSalt = "s2",
                tokenHash = "h2",
                active = true
            ),
            TeacherEntry(
                id = "t_real_guru_01",
                name = "Asep Hidayat",
                username = "asephidayat",
                tokenSalt = "s3",
                tokenHash = "h3",
                active = true
            )
        )
        repo.replaceTeachersCache(seededLegacy)

        // Running initialization must auto-purge t_demo_* while keeping real teachers
        repo.ensureTotpSecretInitialized()
        val after = repo.getCurrentConfig()
        assertEquals(1, after.teachers.size)
        assertEquals("t_real_guru_01", after.teachers.first().id)
        assertEquals("Asep Hidayat", after.teachers.first().name)
    }

    @Test
    fun masterGuardSwitchTogglesOffIndefinitelyAndBackOnCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ConfigRepository(context)
        repo.ensureTotpSecretInitialized()

        // Default state: Guard Switch ON (not paused)
        val initial = repo.getCurrentConfig()
        assertFalse("Guard must be ON by default", initial.isMaintenancePausedNow())

        // Flip Switch OFF (indefinite mode: durationMinutes = 0)
        repo.setAppPaused(0)
        val turnedOff = repo.getCurrentConfig()
        assertTrue("isAppPaused must be true when switch is OFF", turnedOff.isAppPaused)
        assertEquals("Indefinite OFF must have appPausedUntilMillis = 0", 0L, turnedOff.appPausedUntilMillis)
        assertTrue("Guard must stay OFF now", turnedOff.isMaintenancePausedNow())
        assertTrue(
            "Guard must stay OFF even 24 hours later until turned ON",
            turnedOff.isMaintenancePausedNow(System.currentTimeMillis() + 86_400_000L)
        )

        // Flip Switch back ON
        repo.clearAppPaused()
        val turnedOn = repo.getCurrentConfig()
        assertFalse("isAppPaused must be false when switch is ON", turnedOn.isAppPaused)
        assertFalse("Guard must be ON again", turnedOn.isMaintenancePausedNow())
    }

    @Test
    fun deriveDeviceIdUsesNeutralFallbackAndCleanSlug() {
        assertEquals("IFP-UNIT", ConfigRepository.deriveDeviceIdFromClassName(""))
        assertEquals("IFP-UNIT", ConfigRepository.deriveDeviceIdFromClassName("   "))
        assertEquals("AULA-UTAMA", ConfigRepository.deriveDeviceIdFromClassName("Aula Utama"))
        assertEquals("LAB-KOMPUTER-2", ConfigRepository.deriveDeviceIdFromClassName("Lab Komputer 2"))
    }

    @Test
    fun casaOsApiClientParsesGuardSwitchFieldsCleanly() {
        val client = CasaOsApiClient()
        val statusJson = """
            {
              "deviceId": "AULA-UTAMA",
              "roomName": "Aula Utama",
              "locked": false,
              "guardEnabled": false,
              "guardUpdatedAtMillis": 1760000123456,
              "online": true,
              "activeTeacherName": null,
              "announcement": null
            }
        """.trimIndent()

        val status = client.parseJsonNullSafe(statusJson, DeviceStatusDto::class.java)
        assertNotNull(status)
        assertEquals("AULA-UTAMA", status!!.deviceId)
        assertFalse("guardEnabled=false must be parsed accurately", status.guardEnabled)
        assertEquals(1760000123456L, status.guardUpdatedAtMillis)

        val toggleJson = """
            {
              "ok": true,
              "deviceId": "AULA-UTAMA",
              "guardEnabled": true,
              "guardUpdatedAtMillis": 1760000999999
            }
        """.trimIndent()
        val toggle = client.parseJsonNullSafe(toggleJson, GuardToggleResponse::class.java)
        assertNotNull(toggle)
        assertTrue(toggle!!.ok)
        assertTrue(toggle.guardEnabled)
        assertEquals(1760000999999L, toggle.guardUpdatedAtMillis)
    }
}
