package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.security.PinHasher
import com.example.security.TeacherTokenHasher
import com.example.security.TotpEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.ifpGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ifp_guard_prefs"
)

class ConfigRepository(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val classesAdapter = moshi.adapter<List<ClassRoomEntry>>(
        Types.newParameterizedType(List::class.java, ClassRoomEntry::class.java)
    )
    private val teachersAdapter = moshi.adapter<List<TeacherEntry>>(
        Types.newParameterizedType(List::class.java, TeacherEntry::class.java)
    )
    private val alertsAdapter = moshi.adapter<List<SecurityAlertEvent>>(
        Types.newParameterizedType(List::class.java, SecurityAlertEvent::class.java)
    )
    private val todosAdapter = moshi.adapter<List<AdminTodoItem>>(
        Types.newParameterizedType(List::class.java, AdminTodoItem::class.java)
    )
    private val stringListAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    private object Keys {
        val SETUP_COMPLETE = booleanPreferencesKey("setup_complete")
        val ROLE = stringPreferencesKey("role")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val ROOM_NAME = stringPreferencesKey("room_name")
        val CASAOS_URL = stringPreferencesKey("casaos_url")
        val CASAOS_API_TOKEN = stringPreferencesKey("casaos_api_token")
        val TELEGRAM_BOT_USERNAME = stringPreferencesKey("telegram_bot_username")
        val TOTP_SECRET = stringPreferencesKey("totp_secret")
        val TOTP_PERIOD_SECONDS = intPreferencesKey("totp_period_seconds")
        val DEFAULT_SESSION_MINUTES = intPreferencesKey("default_session_minutes")
        val LOCK_ON_SCREEN_OFF = booleanPreferencesKey("lock_on_screen_off")
        val ADMIN_PIN_SALT = stringPreferencesKey("admin_pin_salt")
        val ADMIN_PIN_HASH = stringPreferencesKey("admin_pin_hash")
        val IS_LOCKED = booleanPreferencesKey("is_locked")
        val UNLOCK_EXPIRES_AT = longPreferencesKey("unlock_expires_at")
        val UNLOCK_SOURCE = stringPreferencesKey("unlock_source")
        val ACTIVE_TEACHER_ID = stringPreferencesKey("active_teacher_id")
        val ACTIVE_TEACHER_NAME = stringPreferencesKey("active_teacher_name")
        val LOGGED_IN_TEACHER_NAME = stringPreferencesKey("logged_in_teacher_name")
        val LOGGED_IN_TEACHER_USERNAME = stringPreferencesKey("logged_in_teacher_username")
        val REMEMBER_TEACHER_LOGIN = booleanPreferencesKey("remember_teacher_login")
        val REMEMBERED_TEACHER_USERNAME = stringPreferencesKey("remembered_teacher_username")
        val TEACHER_SESSION_TOKEN = stringPreferencesKey("teacher_session_token")
        val FAILED_ATTEMPTS = intPreferencesKey("failed_attempts")
        val COOLDOWN_UNTIL = longPreferencesKey("cooldown_until")
        val CLASSES_JSON = stringPreferencesKey("classes_json")
        val TEACHERS_JSON = stringPreferencesKey("teachers_json")
        val PENDING_TEACHER_IDS_JSON = stringPreferencesKey("pending_teacher_ids_json")
        val PENDING_ALERTS_JSON = stringPreferencesKey("pending_alerts_json")
        val ADMIN_TODOS_JSON = stringPreferencesKey("admin_todos_json")
        val SCHOOL_ANNOUNCEMENT = stringPreferencesKey("school_announcement")
        val DEMO_SEEDED = booleanPreferencesKey("demo_seeded_v1")
        val PENDING_SERVER_LOCK_SYNC = booleanPreferencesKey("pending_server_lock_sync")
        val LAST_KNOWN_BOOT_COUNT = intPreferencesKey("last_known_boot_count")
        val APP_PAUSED = booleanPreferencesKey("app_paused")
        val APP_PAUSED_UNTIL = longPreferencesKey("app_paused_until")
        val APP_PAUSED_AT = longPreferencesKey("app_paused_at")
    }

    val configFlow: Flow<AppConfig> = context.ifpGuardDataStore.data.map { prefs ->
        val role = AppRole.IFP

        val sourceName = prefs[Keys.UNLOCK_SOURCE] ?: UnlockSource.OFFLINE_TOTP.name
        val source = runCatching { UnlockSource.valueOf(sourceName) }.getOrDefault(UnlockSource.OFFLINE_TOTP)

        val classes = decodeClasses(prefs[Keys.CLASSES_JSON])
        val teachers = decodeTeachers(prefs[Keys.TEACHERS_JSON])
        val pendingTeacherIds = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON])
        val alerts = decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON])
        val todos = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }

        AppConfig(
            isSetupComplete = prefs[Keys.SETUP_COMPLETE] ?: false,
            role = role,
            deviceId = prefs[Keys.DEVICE_ID] ?: "X-FARMASI-1",
            roomName = prefs[Keys.ROOM_NAME] ?: "X Farmasi 1",
            casaOsUrl = prefs[Keys.CASAOS_URL] ?: DEFAULT_SCHOOL_SERVER_URL,
            casaOsApiToken = prefs[Keys.CASAOS_API_TOKEN] ?: "",
            teacherSessionToken = prefs[Keys.TEACHER_SESSION_TOKEN] ?: "",
            telegramBotUsername = prefs[Keys.TELEGRAM_BOT_USERNAME] ?: "",
            totpSecret = prefs[Keys.TOTP_SECRET] ?: "",
            totpPeriodSeconds = prefs[Keys.TOTP_PERIOD_SECONDS] ?: 900,
            defaultSessionMinutes = prefs[Keys.DEFAULT_SESSION_MINUTES] ?: 0,
            lockOnScreenOff = prefs[Keys.LOCK_ON_SCREEN_OFF] ?: true,
            adminPinSalt = prefs[Keys.ADMIN_PIN_SALT] ?: "",
            adminPinHash = prefs[Keys.ADMIN_PIN_HASH] ?: "",
            isLocked = prefs[Keys.IS_LOCKED] ?: true,
            unlockExpiresAtMillis = prefs[Keys.UNLOCK_EXPIRES_AT] ?: 0L,
            unlockSource = source,
            activeTeacherId = prefs[Keys.ACTIVE_TEACHER_ID] ?: "",
            activeTeacherName = prefs[Keys.ACTIVE_TEACHER_NAME] ?: "",
            loggedInTeacherName = prefs[Keys.LOGGED_IN_TEACHER_NAME] ?: "",
            loggedInTeacherUsername = prefs[Keys.LOGGED_IN_TEACHER_USERNAME] ?: "",
            rememberTeacherLogin = prefs[Keys.REMEMBER_TEACHER_LOGIN] ?: true,
            rememberedTeacherUsername = prefs[Keys.REMEMBERED_TEACHER_USERNAME] ?: "",
            failedAttempts = prefs[Keys.FAILED_ATTEMPTS] ?: 0,
            cooldownUntilMillis = prefs[Keys.COOLDOWN_UNTIL] ?: 0L,
            classRooms = classes,
            teachers = teachers,
            pendingTeacherIds = pendingTeacherIds,
            pendingAlerts = alerts,
            adminTodos = todos,
            schoolAnnouncement = prefs[Keys.SCHOOL_ANNOUNCEMENT]?.takeIf { it.isNotBlank() }
                ?: DEFAULT_SCHOOL_ANNOUNCEMENT,
            pendingServerLockSync = prefs[Keys.PENDING_SERVER_LOCK_SYNC] ?: false,
            lastKnownBootCount = prefs[Keys.LAST_KNOWN_BOOT_COUNT] ?: -1,
            isAppPaused = prefs[Keys.APP_PAUSED] ?: false,
            appPausedUntilMillis = prefs[Keys.APP_PAUSED_UNTIL] ?: 0L,
            appPausedAtMillis = prefs[Keys.APP_PAUSED_AT] ?: 0L
        )
    }

    suspend fun getCurrentConfig(): AppConfig = configFlow.first()

    suspend fun ensureTotpSecretInitialized(): String {
        var secret = ""
        context.ifpGuardDataStore.edit { prefs ->
            val existing = prefs[Keys.TOTP_SECRET].orEmpty()
            secret = if (TotpEngine.isValidSecret(existing)) {
                existing
            } else {
                TotpEngine.generateSecret().also { prefs[Keys.TOTP_SECRET] = it }
            }

            if (prefs[Keys.DEMO_SEEDED] != true) {
                val existingClasses = decodeClasses(prefs[Keys.CLASSES_JSON])
                if (existingClasses.isEmpty()) {
                    val demoClasses = listOf(
                        ClassRoomEntry(id = "X-FARMASI-1", name = "X Farmasi 1"),
                        ClassRoomEntry(id = "X-FARMASI-2", name = "X Farmasi 2"),
                        ClassRoomEntry(id = "XI-FARMASI-1", name = "XI Farmasi 1"),
                        ClassRoomEntry(id = "XI-KEPERAWATAN-1", name = "XI Keperawatan 1"),
                        ClassRoomEntry(id = "XII-FARMASI-1", name = "XII Farmasi 1"),
                        ClassRoomEntry(id = "XII-KEPERAWATAN-1", name = "XII Keperawatan 1"),
                        ClassRoomEntry(id = "LAB-FARMASI", name = "Lab Farmasi"),
                        ClassRoomEntry(id = "LAB-KOMPUTER", name = "Lab Komputer")
                    )
                    prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(demoClasses)
                }

                val existingTeachers = decodeTeachers(prefs[Keys.TEACHERS_JSON])
                if (existingTeachers.isEmpty()) {
                    val sitiHash = TeacherTokenHasher.hashToken("123456")
                    val budiHash = TeacherTokenHasher.hashToken("654321")
                    val dewiHash = TeacherTokenHasher.hashToken("112233")
                    val demoTeachers = listOf(
                        TeacherEntry(
                            id = "t_demo_siti",
                            name = "Ibu Siti Rahma, S.Pd.",
                            username = "busiti",
                            telegramUserId = "",
                            tokenSalt = sitiHash.saltHex,
                            tokenHash = sitiHash.hashHex,
                            active = true,
                            expiresAtMillis = 0L
                        ),
                        TeacherEntry(
                            id = "t_demo_budi",
                            name = "Bpk. Budi Santoso, S.Kom.",
                            username = "pakbudi",
                            telegramUserId = "",
                            tokenSalt = budiHash.saltHex,
                            tokenHash = budiHash.hashHex,
                            active = true,
                            expiresAtMillis = 0L
                        ),
                        TeacherEntry(
                            id = "t_demo_dewi",
                            name = "Ibu Dewi Lestari, S.Farm.",
                            username = "budewi",
                            telegramUserId = "",
                            tokenSalt = dewiHash.saltHex,
                            tokenHash = dewiHash.hashHex,
                            active = true,
                            expiresAtMillis = 0L
                        )
                    )
                    prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(demoTeachers)
                }

                if (prefs[Keys.ADMIN_PIN_HASH].isNullOrBlank()) {
                    val demoPin = PinHasher.hashPin("1234")
                    prefs[Keys.ADMIN_PIN_SALT] = demoPin.saltHex
                    prefs[Keys.ADMIN_PIN_HASH] = demoPin.hashHex
                }

                prefs[Keys.DEMO_SEEDED] = true
            }

            // If teacher logged in with "Ingat saya" unchecked, require fresh login on next app start
            if (prefs[Keys.ROLE] == AppRole.TEACHER.name &&
                prefs[Keys.SETUP_COMPLETE] == true &&
                prefs[Keys.REMEMBER_TEACHER_LOGIN] == false
            ) {
                prefs[Keys.SETUP_COMPLETE] = false
                prefs[Keys.LOGGED_IN_TEACHER_NAME] = ""
                prefs[Keys.LOGGED_IN_TEACHER_USERNAME] = ""
                prefs[Keys.TEACHER_SESSION_TOKEN] = ""
            }
        }
        return secret
    }

    suspend fun completeInitialSetup(
        role: AppRole,
        deviceId: String? = null,
        roomName: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        telegramBotUsername: String,
        totpSecret: String,
        totpPeriodSeconds: Int,
        defaultSessionMinutes: Int,
        adminPin: String,
        syncedClasses: List<ClassRoomEntry> = emptyList(),
        syncedTeachers: List<TeacherEntry> = emptyList()
    ) {
        val hashed = PinHasher.hashPin(adminPin)
        val normalizedSecret = TotpEngine.normalizeSecret(totpSecret)
            .ifBlank { TotpEngine.generateSecret() }
        val cleanRoom = roomName.trim().ifBlank { "Kelas 7A" }
        val derivedId = deviceId?.trim()?.takeIf { it.isNotBlank() }?.let { deriveDeviceIdFromClassName(it) }
            ?: deriveDeviceIdFromClassName(cleanRoom)

        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.SETUP_COMPLETE] = true
            prefs[Keys.ROLE] = role.name
            prefs[Keys.DEVICE_ID] = derivedId
            prefs[Keys.ROOM_NAME] = cleanRoom
            prefs[Keys.CASAOS_URL] = casaOsUrl.trim().trimEnd('/')
            prefs[Keys.CASAOS_API_TOKEN] = casaOsApiToken.trim()
            prefs[Keys.TELEGRAM_BOT_USERNAME] = sanitizeBotUsername(telegramBotUsername)
            prefs[Keys.TOTP_SECRET] = normalizedSecret
            prefs[Keys.TOTP_PERIOD_SECONDS] = totpPeriodSeconds.coerceIn(60, 3600)
            prefs[Keys.DEFAULT_SESSION_MINUTES] = defaultSessionMinutes.coerceAtLeast(0)
            prefs[Keys.ADMIN_PIN_SALT] = hashed.saltHex
            prefs[Keys.ADMIN_PIN_HASH] = hashed.hashHex
            prefs[Keys.IS_LOCKED] = true
            prefs[Keys.UNLOCK_EXPIRES_AT] = 0L
            prefs[Keys.ACTIVE_TEACHER_ID] = ""
            prefs[Keys.ACTIVE_TEACHER_NAME] = ""
            prefs[Keys.FAILED_ATTEMPTS] = 0
            prefs[Keys.COOLDOWN_UNTIL] = 0L

            val baseClasses = syncedClasses.ifEmpty {
                decodeClasses(prefs[Keys.CLASSES_JSON])
            }.toMutableList()
            if (baseClasses.none { it.id == derivedId }) {
                baseClasses.add(0, ClassRoomEntry(id = derivedId, name = cleanRoom))
            }
            prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(baseClasses)

            if (syncedTeachers.isNotEmpty()) {
                prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(syncedTeachers)
            }
        }
    }

    suspend fun updateSettings(
        role: AppRole,
        deviceId: String? = null,
        roomName: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        telegramBotUsername: String,
        totpSecret: String,
        totpPeriodSeconds: Int,
        defaultSessionMinutes: Int,
        newAdminPin: String?
    ) {
        val cleanRoom = roomName.trim().ifBlank { "Kelas 7A" }
        val derivedId = deviceId?.trim()?.takeIf { it.isNotBlank() }?.let { deriveDeviceIdFromClassName(it) }
            ?: deriveDeviceIdFromClassName(cleanRoom)

        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.ROLE] = role.name
            prefs[Keys.DEVICE_ID] = derivedId
            prefs[Keys.ROOM_NAME] = cleanRoom
            prefs[Keys.CASAOS_URL] = casaOsUrl.trim().trimEnd('/')
            prefs[Keys.CASAOS_API_TOKEN] = casaOsApiToken.trim()
            prefs[Keys.TELEGRAM_BOT_USERNAME] = sanitizeBotUsername(telegramBotUsername)
            val normalizedSecret = TotpEngine.normalizeSecret(totpSecret)
            if (TotpEngine.isValidSecret(normalizedSecret)) {
                prefs[Keys.TOTP_SECRET] = normalizedSecret
            }
            prefs[Keys.TOTP_PERIOD_SECONDS] = totpPeriodSeconds.coerceIn(60, 3600)
            prefs[Keys.DEFAULT_SESSION_MINUTES] = defaultSessionMinutes.coerceAtLeast(0)
            if (!newAdminPin.isNullOrBlank() && newAdminPin.length >= 4) {
                val hashed = PinHasher.hashPin(newAdminPin)
                prefs[Keys.ADMIN_PIN_SALT] = hashed.saltHex
                prefs[Keys.ADMIN_PIN_HASH] = hashed.hashHex
            }
            val currentClasses = decodeClasses(prefs[Keys.CLASSES_JSON]).toMutableList()
            if (currentClasses.none { it.id == derivedId }) {
                currentClasses.add(0, ClassRoomEntry(id = derivedId, name = cleanRoom))
                prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(currentClasses)
            }
        }
    }

    suspend fun logoutToRoleSelector() {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.SETUP_COMPLETE] = false
            prefs[Keys.IS_LOCKED] = true
            prefs[Keys.UNLOCK_EXPIRES_AT] = 0L
            prefs[Keys.ACTIVE_TEACHER_ID] = ""
            prefs[Keys.ACTIVE_TEACHER_NAME] = ""
            prefs[Keys.LOGGED_IN_TEACHER_NAME] = ""
            prefs[Keys.LOGGED_IN_TEACHER_USERNAME] = ""
            prefs[Keys.TEACHER_SESSION_TOKEN] = ""
        }
    }

    suspend fun saveTeacherLoginSession(
        teacherName: String,
        username: String,
        rememberMe: Boolean = true,
        sessionToken: String = "",
        syncedBotUsername: String = "",
        syncedTotpSecret: String = "",
        syncedTotpPeriodSeconds: Int = 0,
        syncedClasses: List<ClassRoomEntry> = emptyList(),
        syncedTeachers: List<TeacherEntry> = emptyList()
    ) {
        val cleanUser = username.trim().lowercase()
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.SETUP_COMPLETE] = true
            prefs[Keys.ROLE] = AppRole.TEACHER.name
            prefs[Keys.LOGGED_IN_TEACHER_NAME] = teacherName.trim()
            prefs[Keys.LOGGED_IN_TEACHER_USERNAME] = cleanUser
            prefs[Keys.REMEMBER_TEACHER_LOGIN] = rememberMe
            prefs[Keys.REMEMBERED_TEACHER_USERNAME] = if (rememberMe) cleanUser else ""
            if (sessionToken.isNotBlank()) {
                prefs[Keys.TEACHER_SESSION_TOKEN] = sessionToken.trim()
            }
            if (syncedBotUsername.isNotBlank()) {
                prefs[Keys.TELEGRAM_BOT_USERNAME] = sanitizeBotUsername(syncedBotUsername)
            }
            val normSecret = TotpEngine.normalizeSecret(syncedTotpSecret)
            if (TotpEngine.isValidSecret(normSecret)) {
                prefs[Keys.TOTP_SECRET] = normSecret
            }
            if (syncedTotpPeriodSeconds in 60..3600) {
                prefs[Keys.TOTP_PERIOD_SECONDS] = syncedTotpPeriodSeconds
            }
            if (syncedClasses.isNotEmpty()) {
                prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(syncedClasses)
            }
            if (syncedTeachers.isNotEmpty()) {
                val merged = decodeTeachers(prefs[Keys.TEACHERS_JSON]).toMutableList()
                syncedTeachers.forEach { incoming ->
                    val idx = merged.indexOfFirst { it.id == incoming.id || it.username.equals(incoming.username, ignoreCase = true) }
                    if (idx >= 0) merged[idx] = incoming else merged.add(0, incoming)
                }
                prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(merged)
            }
        }
    }

    suspend fun setInitialAdminPin(pin: String) {
        val hashed = PinHasher.hashPin(pin)
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN_SALT] = hashed.saltHex
            prefs[Keys.ADMIN_PIN_HASH] = hashed.hashHex
        }
    }

    suspend fun setLockOnScreenOff(enabled: Boolean) {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.LOCK_ON_SCREEN_OFF] = enabled
        }
    }

    suspend fun setSchoolAnnouncement(text: String) {
        val clean = text.trim().take(200)
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.SCHOOL_ANNOUNCEMENT] = clean.ifBlank { DEFAULT_SCHOOL_ANNOUNCEMENT }
        }
    }

    suspend fun selectActiveClassRoom(entry: ClassRoomEntry) {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.DEVICE_ID] = entry.id.ifBlank { deriveDeviceIdFromClassName(entry.name) }
            prefs[Keys.ROOM_NAME] = entry.name.trim().ifBlank { "Kelas 7A" }
        }
    }

    suspend fun upsertClassRoom(entry: ClassRoomEntry) {
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeClasses(prefs[Keys.CLASSES_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == entry.id }
            if (idx >= 0) current[idx] = entry else current.add(0, entry)
            prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(current)
        }
    }

    suspend fun upsertClassRoomsBulk(entries: List<ClassRoomEntry>): Int {
        if (entries.isEmpty()) return 0
        var addedOrUpdated = 0
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeClasses(prefs[Keys.CLASSES_JSON]).toMutableList()
            entries.forEach { entry ->
                val idx = current.indexOfFirst { it.id == entry.id }
                if (idx >= 0) {
                    current[idx] = entry
                } else {
                    current.add(entry)
                }
                addedOrUpdated++
            }
            prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(current)
        }
        return addedOrUpdated
    }

    suspend fun upsertTeachersBulk(entries: List<TeacherEntry>, markPending: Boolean = true): Int {
        if (entries.isEmpty()) return 0
        var count = 0
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTeachers(prefs[Keys.TEACHERS_JSON]).toMutableList()
            val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
            entries.forEach { entry ->
                val idx = current.indexOfFirst {
                    it.id == entry.id || it.name.equals(entry.name, ignoreCase = true)
                }
                if (idx >= 0) {
                    current[idx] = entry
                } else {
                    current.add(entry)
                }
                if (markPending) pending.add(entry.id)
                count++
            }
            prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(current)
            prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
        }
        return count
    }

    suspend fun removeClassRoom(classId: String) {
        context.ifpGuardDataStore.edit { prefs ->
            val updated = decodeClasses(prefs[Keys.CLASSES_JSON]).filterNot { it.id == classId }
            prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(updated)
        }
    }

    suspend fun replaceClassRoomsCache(classes: List<ClassRoomEntry>) {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(classes)
        }
    }

    suspend fun unlockScreen(
        durationMinutes: Int,
        source: UnlockSource,
        teacherName: String = "",
        teacherId: String = "",
        customExpiresAtMillis: Long? = null
    ) {
        val now = System.currentTimeMillis()
        val expiresAt = when {
            customExpiresAtMillis != null && customExpiresAtMillis > now -> customExpiresAtMillis
            durationMinutes > 0 -> now + durationMinutes * 60_000L
            else -> 0L
        }
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.IS_LOCKED] = false
            prefs[Keys.UNLOCK_EXPIRES_AT] = expiresAt
            prefs[Keys.UNLOCK_SOURCE] = source.name
            prefs[Keys.ACTIVE_TEACHER_ID] = teacherId.trim()
            prefs[Keys.ACTIVE_TEACHER_NAME] = teacherName.trim()
            prefs[Keys.FAILED_ATTEMPTS] = 0
            prefs[Keys.COOLDOWN_UNTIL] = 0L
            prefs[Keys.PENDING_SERVER_LOCK_SYNC] = false
        }
    }

    suspend fun extendSession(extraMinutes: Int) {
        context.ifpGuardDataStore.edit { prefs ->
            val currentExpires = prefs[Keys.UNLOCK_EXPIRES_AT] ?: 0L
            val base = maxOf(currentExpires, System.currentTimeMillis())
            prefs[Keys.UNLOCK_EXPIRES_AT] = base + extraMinutes * 60_000L
        }
    }

    suspend fun lockScreen(pendingServerSync: Boolean = false) {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.IS_LOCKED] = true
            prefs[Keys.UNLOCK_EXPIRES_AT] = 0L
            prefs[Keys.ACTIVE_TEACHER_ID] = ""
            prefs[Keys.ACTIVE_TEACHER_NAME] = ""
            if (pendingServerSync) {
                prefs[Keys.PENDING_SERVER_LOCK_SYNC] = true
            }
        }
    }

    suspend fun clearPendingServerLockSync() {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.PENDING_SERVER_LOCK_SYNC] = false
        }
    }

    suspend fun saveBootCount(bootCount: Int) {
        if (bootCount < 0) return
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.LAST_KNOWN_BOOT_COUNT] = bootCount
        }
    }

    suspend fun setAppPaused(durationMinutes: Int) {
        val now = System.currentTimeMillis()
        val until = if (durationMinutes > 0) now + durationMinutes * 60_000L else 0L
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.APP_PAUSED] = true
            prefs[Keys.APP_PAUSED_AT] = now
            prefs[Keys.APP_PAUSED_UNTIL] = until
            prefs[Keys.PENDING_SERVER_LOCK_SYNC] = false
        }
    }

    suspend fun clearAppPaused() {
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.APP_PAUSED] = false
            prefs[Keys.APP_PAUSED_AT] = 0L
            prefs[Keys.APP_PAUSED_UNTIL] = 0L
        }
    }

    suspend fun applyZeroTouchProvisioning(
        serverUrl: String,
        apiToken: String,
        roomName: String,
        deviceId: String? = null,
        adminPin: String? = null
    ) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        val cleanToken = apiToken.trim()
        val cleanRoom = roomName.trim().ifBlank { "X Farmasi 1" }
        val derivedId = deviceId?.trim()?.takeIf { it.isNotBlank() }?.let { deriveDeviceIdFromClassName(it) }
            ?: deriveDeviceIdFromClassName(cleanRoom)
        val cleanPin = adminPin?.filter { it.isDigit() }?.takeIf { it.length >= 4 }

        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.SETUP_COMPLETE] = true
            prefs[Keys.ROLE] = AppRole.IFP.name
            prefs[Keys.DEVICE_ID] = derivedId
            prefs[Keys.ROOM_NAME] = cleanRoom
            if (cleanUrl.isNotBlank()) {
                prefs[Keys.CASAOS_URL] = cleanUrl
            }
            if (cleanToken.isNotBlank()) {
                prefs[Keys.CASAOS_API_TOKEN] = cleanToken
            }
            if (cleanPin != null) {
                val hashed = PinHasher.hashPin(cleanPin)
                prefs[Keys.ADMIN_PIN_SALT] = hashed.saltHex
                prefs[Keys.ADMIN_PIN_HASH] = hashed.hashHex
            }
            prefs[Keys.IS_LOCKED] = true
            prefs[Keys.UNLOCK_EXPIRES_AT] = 0L
            prefs[Keys.ACTIVE_TEACHER_ID] = ""
            prefs[Keys.ACTIVE_TEACHER_NAME] = ""
            prefs[Keys.FAILED_ATTEMPTS] = 0
            prefs[Keys.COOLDOWN_UNTIL] = 0L
            prefs[Keys.APP_PAUSED] = false
            prefs[Keys.APP_PAUSED_AT] = 0L
            prefs[Keys.APP_PAUSED_UNTIL] = 0L
            prefs[Keys.PENDING_SERVER_LOCK_SYNC] = false

            val currentClasses = decodeClasses(prefs[Keys.CLASSES_JSON]).toMutableList()
            if (currentClasses.none { it.id == derivedId }) {
                currentClasses.add(0, ClassRoomEntry(id = derivedId, name = cleanRoom))
                prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(currentClasses)
            }
        }
    }

    suspend fun upsertTeacher(entry: TeacherEntry, markPending: Boolean = true) {
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTeachers(prefs[Keys.TEACHERS_JSON]).toMutableList()
            val idx = current.indexOfFirst { it.id == entry.id }
            if (idx >= 0) current[idx] = entry else current.add(0, entry)
            prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(current)
            if (markPending) {
                val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
                pending.add(entry.id)
                prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
            }
        }
    }

    suspend fun removeTeacher(teacherId: String) {
        context.ifpGuardDataStore.edit { prefs ->
            val updated = decodeTeachers(prefs[Keys.TEACHERS_JSON]).filterNot { it.id == teacherId }
            prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(updated)
            val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
            if (pending.remove(teacherId)) {
                prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
            }
        }
    }

    suspend fun clearPendingTeacherIds(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.ifpGuardDataStore.edit { prefs ->
            val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
            pending.removeAll(ids.toSet())
            prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
        }
    }

    suspend fun replaceTeachersCache(
        teachers: List<TeacherEntry>,
        confirmedPendingIds: Set<String> = emptySet()
    ) {
        context.ifpGuardDataStore.edit { prefs ->
            val localCurrent = decodeTeachers(prefs[Keys.TEACHERS_JSON])
            val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
            val serverIds = teachers.map { it.id }.toSet()
            val serverUsers = teachers.map { it.username.lowercase() }.filter { it.isNotBlank() }.toSet()
            pending.removeAll(confirmedPendingIds)
            // Also clear any pending IDs that are already present in the authoritative server list
            pending.removeAll { pid -> pid in serverIds }
            val merged = mergeServerWithPendingLocalTeachers(
                serverTeachers = teachers,
                localTeachers = localCurrent,
                remainingPendingIds = pending,
                serverIds = serverIds,
                serverUsers = serverUsers
            )
            prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(merged)
            prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
        }
    }

    suspend fun applyServerSyncSnapshot(
        totpSecret: String? = null,
        totpPeriodSeconds: Int? = null,
        botUsername: String? = null,
        announcement: String? = null,
        classes: List<ClassRoomEntry>? = null,
        teachers: List<TeacherEntry>? = null,
        confirmedPendingTeacherIds: Set<String> = emptySet()
    ) {
        context.ifpGuardDataStore.edit { prefs ->
            val normSecret = TotpEngine.normalizeSecret(totpSecret.orEmpty())
            if (TotpEngine.isValidSecret(normSecret)) {
                prefs[Keys.TOTP_SECRET] = normSecret
            }
            if (totpPeriodSeconds != null && totpPeriodSeconds in 60..3600) {
                prefs[Keys.TOTP_PERIOD_SECONDS] = totpPeriodSeconds
            }
            if (botUsername != null) {
                val cleanBot = sanitizeBotUsername(botUsername)
                if (cleanBot.isNotBlank()) {
                    prefs[Keys.TELEGRAM_BOT_USERNAME] = cleanBot
                }
            }
            val cleanAnn = announcement?.trim()?.take(200).orEmpty()
            if (cleanAnn.isNotBlank()) {
                prefs[Keys.SCHOOL_ANNOUNCEMENT] = cleanAnn
            }
            if (classes != null) {
                prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(classes)
            }
            if (teachers != null) {
                val localCurrent = decodeTeachers(prefs[Keys.TEACHERS_JSON])
                val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
                val serverIds = teachers.map { it.id }.toSet()
                val serverUsers = teachers.map { it.username.lowercase() }.filter { it.isNotBlank() }.toSet()
                pending.removeAll(confirmedPendingTeacherIds)
                pending.removeAll { pid -> pid in serverIds }
                val merged = mergeServerWithPendingLocalTeachers(
                    serverTeachers = teachers,
                    localTeachers = localCurrent,
                    remainingPendingIds = pending,
                    serverIds = serverIds,
                    serverUsers = serverUsers
                )
                prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(merged)
                prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
            }
        }
    }

    suspend fun saveServerConnectionAndSnapshot(
        casaOsUrl: String,
        casaOsApiToken: String,
        totpSecret: String? = null,
        totpPeriodSeconds: Int? = null,
        botUsername: String? = null,
        announcement: String? = null,
        classes: List<ClassRoomEntry>? = null,
        teachers: List<TeacherEntry>? = null
    ) {
        val cleanUrl = casaOsUrl.trim().trimEnd('/')
        val cleanToken = casaOsApiToken.trim()
        context.ifpGuardDataStore.edit { prefs ->
            if (cleanUrl.isNotBlank()) {
                prefs[Keys.CASAOS_URL] = cleanUrl
            }
            if (cleanToken.isNotBlank()) {
                prefs[Keys.CASAOS_API_TOKEN] = cleanToken
            }
            val normSecret = TotpEngine.normalizeSecret(totpSecret.orEmpty())
            if (TotpEngine.isValidSecret(normSecret)) {
                prefs[Keys.TOTP_SECRET] = normSecret
            }
            if (totpPeriodSeconds != null && totpPeriodSeconds in 60..3600) {
                prefs[Keys.TOTP_PERIOD_SECONDS] = totpPeriodSeconds
            }
            if (!botUsername.isNullOrBlank()) {
                val cleanBot = sanitizeBotUsername(botUsername)
                if (cleanBot.isNotBlank()) {
                    prefs[Keys.TELEGRAM_BOT_USERNAME] = cleanBot
                }
            }
            val cleanAnn = announcement?.trim()?.take(200).orEmpty()
            if (cleanAnn.isNotBlank()) {
                prefs[Keys.SCHOOL_ANNOUNCEMENT] = cleanAnn
            }
            if (classes != null) {
                prefs[Keys.CLASSES_JSON] = classesAdapter.toJson(classes)
            }
            if (teachers != null) {
                val localCurrent = decodeTeachers(prefs[Keys.TEACHERS_JSON])
                val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
                val serverIds = teachers.map { it.id }.toSet()
                val serverUsers = teachers.map { it.username.lowercase() }.filter { it.isNotBlank() }.toSet()
                pending.removeAll { pid -> pid in serverIds }
                val merged = mergeServerWithPendingLocalTeachers(
                    serverTeachers = teachers,
                    localTeachers = localCurrent,
                    remainingPendingIds = pending,
                    serverIds = serverIds,
                    serverUsers = serverUsers
                )
                prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(merged)
                prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
            }
        }
    }

    suspend fun verifyOfflineTeacherToken(candidateCode: String, nowMillis: Long = System.currentTimeMillis()): TeacherEntry? {
        val teachers = getCurrentConfig().teachers
        return teachers.firstOrNull { teacher ->
            val notExpired = teacher.expiresAtMillis == 0L || teacher.expiresAtMillis > nowMillis
            teacher.active && notExpired && TeacherTokenHasher.verifyToken(
                candidateToken = candidateCode,
                saltHex = teacher.tokenSalt,
                expectedHashHex = teacher.tokenHash
            )
        }
    }

    suspend fun verifyOfflineTeacherRfid(candidateUid: String, nowMillis: Long = System.currentTimeMillis()): TeacherEntry? {
        val norm = TeacherTokenHasher.normalizeRfidUid(candidateUid)
        if (norm.isEmpty()) return null
        val teachers = getCurrentConfig().teachers
        return teachers.firstOrNull { teacher ->
            val notExpired = teacher.expiresAtMillis == 0L || teacher.expiresAtMillis > nowMillis
            teacher.active && notExpired && teacher.rfidUidHash.isNotBlank() && TeacherTokenHasher.verifyRfidUid(
                candidateUid = norm,
                saltHex = teacher.tokenSalt,
                expectedHashHex = teacher.rfidUidHash
            )
        }
    }

    suspend fun verifyOfflineTeacherLogin(
        usernameOrName: String,
        passwordOrToken: String,
        nowMillis: Long = System.currentTimeMillis()
    ): TeacherEntry? {
        val cleanInput = usernameOrName.trim().removePrefix("@").lowercase()
        val cleanPass = passwordOrToken.trim()
        if (cleanInput.isBlank() || cleanPass.isBlank()) return null

        val teachers = getCurrentConfig().teachers
        return teachers.firstOrNull { teacher ->
            val notExpired = teacher.expiresAtMillis == 0L || teacher.expiresAtMillis > nowMillis
            val derivedUser = deriveUsernameFromName(teacher.name)
            val matchesIdentity = teacher.username.equals(cleanInput, ignoreCase = true) ||
                teacher.name.equals(cleanInput, ignoreCase = true) ||
                derivedUser.equals(cleanInput, ignoreCase = true)
            teacher.active && notExpired && matchesIdentity && TeacherTokenHasher.verifyToken(
                candidateToken = cleanPass,
                saltHex = teacher.tokenSalt,
                expectedHashHex = teacher.tokenHash
            )
        }
    }

    suspend fun enqueueAlert(
        type: String,
        actorName: String,
        detail: String
    ): SecurityAlertEvent {
        val cfg = getCurrentConfig()
        val event = SecurityAlertEvent(
            id = UUID.randomUUID().toString().take(12),
            deviceId = cfg.deviceId,
            roomName = cfg.roomName,
            type = type,
            actorName = actorName,
            detail = detail,
            occurredAtMillis = System.currentTimeMillis()
        )
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON]).toMutableList()
            current.add(event)
            val trimmed = if (current.size > 50) current.takeLast(50) else current
            prefs[Keys.PENDING_ALERTS_JSON] = alertsAdapter.toJson(trimmed)
        }
        return event
    }

    suspend fun clearSyncedAlerts(syncedIds: Set<String>) {
        if (syncedIds.isEmpty()) return
        context.ifpGuardDataStore.edit { prefs ->
            val remaining = decodeAlerts(prefs[Keys.PENDING_ALERTS_JSON]).filterNot { it.id in syncedIds }
            prefs[Keys.PENDING_ALERTS_JSON] = alertsAdapter.toJson(remaining)
        }
    }

    suspend fun recordFailedAttempt(maxAttemptsBeforeCooldown: Int = 5, cooldownSeconds: Int = 30): Boolean {
        var triggeredCooldown = false
        context.ifpGuardDataStore.edit { prefs ->
            val nextAttempts = (prefs[Keys.FAILED_ATTEMPTS] ?: 0) + 1
            if (nextAttempts >= maxAttemptsBeforeCooldown) {
                prefs[Keys.FAILED_ATTEMPTS] = 0
                prefs[Keys.COOLDOWN_UNTIL] = System.currentTimeMillis() + cooldownSeconds * 1000L
                triggeredCooldown = true
            } else {
                prefs[Keys.FAILED_ATTEMPTS] = nextAttempts
            }
        }
        return triggeredCooldown
    }

    suspend fun verifyAdminPin(candidatePin: String): Boolean {
        val config = getCurrentConfig()
        return PinHasher.verifyPin(candidatePin, config.adminPinSalt, config.adminPinHash)
    }

    suspend fun toggleAdminTodo(todoId: String) {
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }
            val updated = current.map { item ->
                if (item.id == todoId) item.copy(done = !item.done) else item
            }
            prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(updated)
        }
    }

    suspend fun addAdminTodo(title: String, subtitle: String = "") {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }.toMutableList()
            current.add(
                AdminTodoItem(
                    id = "todo_${UUID.randomUUID().toString().take(8)}",
                    title = cleanTitle,
                    subtitle = subtitle.trim(),
                    done = false
                )
            )
            prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(current)
        }
    }

    suspend fun deleteAdminTodo(todoId: String) {
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }
            val remaining = current.filterNot { it.id == todoId }
            prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(remaining)
        }
    }

    suspend fun setAdminTodoDone(todoId: String, done: Boolean = true) {
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }
            var changed = false
            val updated = current.map { item ->
                if (item.id == todoId && item.done != done) {
                    changed = true
                    item.copy(done = done)
                } else {
                    item
                }
            }
            if (changed || prefs[Keys.ADMIN_TODOS_JSON].isNullOrBlank()) {
                prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(updated)
            }
        }
    }

    suspend fun changeAdminPin(newPin: String) {
        val hashed = PinHasher.hashPin(newPin)
        context.ifpGuardDataStore.edit { prefs ->
            prefs[Keys.ADMIN_PIN_SALT] = hashed.saltHex
            prefs[Keys.ADMIN_PIN_HASH] = hashed.hashHex
            val current = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }
            val updated = current.map { item ->
                if (item.id == "todo_change_pin") item.copy(done = true) else item
            }
            prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(updated)
        }
    }

    suspend fun removeDummyTeachers(): List<String> {
        val dummyIds = setOf("t_demo_siti", "t_demo_budi", "t_demo_dewi")
        val removedIds = mutableListOf<String>()
        context.ifpGuardDataStore.edit { prefs ->
            val current = decodeTeachers(prefs[Keys.TEACHERS_JSON])
            val remaining = current.filter { t ->
                val isDummy = t.id in dummyIds
                if (isDummy) removedIds.add(t.id)
                !isDummy
            }
            prefs[Keys.TEACHERS_JSON] = teachersAdapter.toJson(remaining)
            if (removedIds.isNotEmpty()) {
                val pending = decodeStringSet(prefs[Keys.PENDING_TEACHER_IDS_JSON]).toMutableSet()
                pending.removeAll(removedIds.toSet())
                prefs[Keys.PENDING_TEACHER_IDS_JSON] = stringListAdapter.toJson(pending.toList())
            }
            val todos = decodeTodos(prefs[Keys.ADMIN_TODOS_JSON]).ifEmpty { defaultAdminTodos() }
            val updatedTodos = todos.map { item ->
                if (item.id == "todo_clean_dummy") item.copy(done = true) else item
            }
            prefs[Keys.ADMIN_TODOS_JSON] = todosAdapter.toJson(updatedTodos)
        }
        return removedIds
    }

    private fun decodeClasses(json: String?): List<ClassRoomEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { classesAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeTeachers(json: String?): List<TeacherEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { teachersAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeAlerts(json: String?): List<SecurityAlertEvent> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { alertsAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeTodos(json: String?): List<AdminTodoItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { todosAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeStringSet(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return runCatching { stringListAdapter.fromJson(json).orEmpty().toSet() }.getOrDefault(emptySet())
    }

    private fun mergeServerWithPendingLocalTeachers(
        serverTeachers: List<TeacherEntry>,
        localTeachers: List<TeacherEntry>,
        remainingPendingIds: Set<String>,
        serverIds: Set<String>,
        serverUsers: Set<String>
    ): List<TeacherEntry> {
        if (remainingPendingIds.isEmpty()) return serverTeachers
        val preserved = localTeachers.filter { local ->
            local.id in remainingPendingIds &&
                local.id !in serverIds &&
                (local.username.isBlank() || local.username.lowercase() !in serverUsers)
        }
        return if (preserved.isEmpty()) serverTeachers else preserved + serverTeachers
    }

    private fun defaultAdminTodos(): List<AdminTodoItem> = listOf(
        AdminTodoItem(
            id = "todo_change_pin",
            title = "Ganti PIN Admin demo (1234)",
            subtitle = "Menu Server & Sistem -> Pengaturan Lanjutan -> Ganti PIN Admin.",
            done = false
        ),
        AdminTodoItem(
            id = "todo_clean_dummy",
            title = "Hapus 3 akun guru dummy & input guru asli",
            subtitle = "Hapus busiti, pakbudi, budewi lalu tambah manual atau impor Excel (.xlsx).",
            done = false
        ),
        AdminTodoItem(
            id = "todo_deploy_casaos",
            title = "Jalankan CasaOS port 8788 & Cloudflare Tunnel",
            subtitle = "Deploy container ifp-bkc di serverbkc lalu arahkan ifp.adminbkc.web.id.",
            done = false
        ),
        AdminTodoItem(
            id = "todo_telegram_bot",
            title = "Aktifkan Bot Telegram (@BotFather)",
            subtitle = "Isi token bot & ID Admin di docker-compose.yml, lalu uji /id dan /status.",
            done = false
        ),
        AdminTodoItem(
            id = "todo_adb_kiosk",
            title = "Aktifkan ADB Device Owner di tiap IFP kelas",
            subtitle = "Salin perintah ADB Anti-Oprek agar siswa tidak bisa keluar atau uninstall APK.",
            done = false
        ),
        AdminTodoItem(
            id = "todo_share_wa",
            title = "Bagikan APK + panduan login 3 langkah ke grup WA guru",
            subtitle = "Gunakan tombol Salin Pesan WA Guru di bawah agar guru langsung siap pakai.",
            done = false
        )
    )

    private fun sanitizeBotUsername(raw: String): String {
        return raw.trim().removePrefix("@").filter { it.isLetterOrDigit() || it == '_' }.take(40)
    }

    companion object {
        fun deriveDeviceIdFromClassName(className: String): String {
            val slug = className.trim()
                .uppercase()
                .replace(Regex("[^A-Z0-9]+"), "-")
                .trim('-')
            return slug.ifBlank { "X-FARMASI-1" }.take(32)
        }

        fun deriveUsernameFromName(name: String): String {
            val slug = name.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "")
            return slug.ifBlank { "guru" }.take(24)
        }
    }
}
