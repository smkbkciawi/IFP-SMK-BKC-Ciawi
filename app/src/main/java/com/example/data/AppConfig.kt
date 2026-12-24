package com.example.data

import com.squareup.moshi.JsonClass

const val DEFAULT_SCHOOL_SERVER_URL = "https://ifp.adminbkc.web.id"
const val DEFAULT_LAN_FALLBACK_URL = "http://192.168.30.2:8788"
const val DEFAULT_SCHOOL_ANNOUNCEMENT = "Selamat datang di SMK Bhakti Kencana Ciawi · Jaga kebersihan & ketertiban kelas."

enum class AppRole {
    IFP,
    TEACHER
}

enum class UnlockSource {
    ONLINE_CASAOS,
    OFFLINE_TOTP,
    TEACHER_TOKEN_OFFLINE,
    QR_SCAN,
    RFID_CARD,
    ADMIN
}

enum class ConnectionState {
    NOT_CONFIGURED,
    CHECKING,
    ONLINE,
    OFFLINE
}

@JsonClass(generateAdapter = true)
data class ClassRoomEntry(
    val id: String = "",
    val name: String = ""
)

@JsonClass(generateAdapter = true)
data class TeacherEntry(
    val id: String = "",
    val name: String = "",
    val username: String = "",
    val telegramUserId: String = "",
    val tokenSalt: String = "",
    val tokenHash: String = "",
    val rfidUidHash: String = "",
    val active: Boolean = true,
    val expiresAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SecurityAlertEvent(
    val id: String = "",
    val deviceId: String = "",
    val roomName: String = "",
    val type: String = "",
    val actorName: String = "",
    val detail: String = "",
    val occurredAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class AdminTodoItem(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val done: Boolean = false
)

data class AppConfig(
    val isSetupComplete: Boolean = false,
    val role: AppRole = AppRole.IFP,
    val deviceId: String = "",
    val roomName: String = "",
    val casaOsUrl: String = DEFAULT_SCHOOL_SERVER_URL,
    val casaOsApiToken: String = "",
    val teacherSessionToken: String = "",
    val telegramBotUsername: String = "",
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val defaultSessionMinutes: Int = 0,
    val lockOnScreenOff: Boolean = true,
    val adminPinSalt: String = "",
    val adminPinHash: String = "",
    val isLocked: Boolean = true,
    val unlockExpiresAtMillis: Long = 0L,
    val unlockSource: UnlockSource = UnlockSource.OFFLINE_TOTP,
    val activeTeacherId: String = "",
    val activeTeacherName: String = "",
    val loggedInTeacherName: String = "",
    val loggedInTeacherUsername: String = "",
    val rememberTeacherLogin: Boolean = true,
    val rememberedTeacherUsername: String = "",
    val failedAttempts: Int = 0,
    val cooldownUntilMillis: Long = 0L,
    val classRooms: List<ClassRoomEntry> = emptyList(),
    val teachers: List<TeacherEntry> = emptyList(),
    val pendingTeacherIds: Set<String> = emptySet(),
    val pendingAlerts: List<SecurityAlertEvent> = emptyList(),
    val adminTodos: List<AdminTodoItem> = emptyList(),
    val schoolAnnouncement: String = DEFAULT_SCHOOL_ANNOUNCEMENT,
    val pendingServerLockSync: Boolean = false,
    val lastKnownBootCount: Int = -1,
    val isAppPaused: Boolean = false,
    val appPausedUntilMillis: Long = 0L,
    val appPausedAtMillis: Long = 0L
) {
    fun isMaintenancePausedNow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        return isAppPaused && (appPausedUntilMillis <= 0L || nowMillis < appPausedUntilMillis)
    }
}

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val ok: Boolean = false,
    val server: String? = null,
    val serverVersion: String? = null,
    val serverTimeMillis: Long? = null,
    val botUsername: String? = null,
    val announcement: String? = null,
    val apkAvailable: Boolean = false,
    val apkFilename: String? = null,
    val apkSizeBytes: Long = 0L,
    val apkUpdatedAtMillis: Long = 0L,
    val apkVersionCode: Int = 0,
    val apkVersionName: String? = null,
    val apkSha256: String? = null,
    val otaAutoUpdateEnabled: Boolean = true,
    val otaWindowHoursWib: String? = null,
    val otaTriggerId: Int = 0
)

@JsonClass(generateAdapter = true)
data class ClassesListResponse(
    val classes: List<ClassRoomEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class PairRequest(
    val className: String
)

@JsonClass(generateAdapter = true)
data class PairResponse(
    val paired: Boolean = false,
    val deviceId: String = "",
    val roomName: String = "",
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val botUsername: String = "",
    val classes: List<ClassRoomEntry> = emptyList(),
    val teachers: List<TeacherEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class FullSyncRequest(
    val deviceId: String = "",
    val roomName: String = "",
    val forceMerge: Boolean = false,
    val pushLocalClasses: List<ClassRoomEntry> = emptyList(),
    val pushLocalTeachers: List<TeacherEntry> = emptyList(),
    val pendingTeachers: List<TeacherEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class FullSyncResponse(
    val synced: Boolean = false,
    val deviceId: String = "",
    val roomName: String = "",
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val botUsername: String = "",
    val announcement: String = "",
    val classes: List<ClassRoomEntry> = emptyList(),
    val teachers: List<TeacherEntry> = emptyList(),
    val devices: List<DeviceStatusDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ManagedSchoolAppDto(
    val id: String = "",
    val name: String = "",
    val packageName: String = "",
    val versionCode: Int = 0,
    val versionName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val downloadPath: String = "",
    val uploadedAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class ManagedAppReportRequest(
    val appId: String,
    val status: String,
    val packageName: String = "",
    val versionCode: Long = 0L,
    val versionName: String = "",
    val sha256: String = "",
    val message: String = "",
    val roomName: String? = null
)

@JsonClass(generateAdapter = true)
data class SimpleOkResponse(
    val ok: Boolean = false
)

@JsonClass(generateAdapter = true)
data class DeviceStatusDto(
    val deviceId: String = "",
    val roomName: String? = null,
    val locked: Boolean = true,
    val expiresAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val source: String? = null,
    val activeTeacherId: String? = null,
    val activeTeacherName: String? = null,
    val announcement: String? = null,
    val appVersionCode: Int = 0,
    val appVersionName: String? = null,
    val isDeviceOwner: Boolean = false,
    val latestApkVersionCode: Int = 0,
    val latestApkVersionName: String? = null,
    val latestApkSha256: String? = null,
    val latestApkSizeBytes: Long = 0L,
    val latestApkUpdatedAtMillis: Long = 0L,
    val otaAutoUpdateEnabled: Boolean = true,
    val otaWindowHoursWib: String? = null,
    val otaTriggerId: Int = 0,
    val guardEnabled: Boolean = true,
    val guardUpdatedAtMillis: Long = 0L,
    val managedApps: List<ManagedSchoolAppDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DevicesListResponse(
    val devices: List<DeviceStatusDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TeachersListResponse(
    val teachers: List<TeacherEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VerifyTokenRequest(
    val token: String,
    val durationMinutes: Int,
    val roomName: String? = null
)

@JsonClass(generateAdapter = true)
data class VerifyRfidRequest(
    val rfidUid: String,
    val durationMinutes: Int,
    val roomName: String? = null
)

@JsonClass(generateAdapter = true)
data class VerifyTokenResponse(
    val unlocked: Boolean = false,
    val reason: String? = null,
    val teacherId: String? = null,
    val teacherName: String? = null,
    val expiresAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class TeacherFolderDto(
    val id: String = "f_umum",
    val name: String = "Umum",
    val createdAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class TeacherMaterialItemDto(
    val id: String = "",
    val folderId: String = "f_umum",
    val kind: String = "file",
    val title: String = "",
    val fileName: String = "",
    val mimeType: String = "application/octet-stream",
    val ext: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val url: String = "",
    val secretAutoClean: Boolean = false,
    val createdAtMillis: Long = 0L,
    val downloadPath: String = ""
)

@JsonClass(generateAdapter = true)
data class TeacherMaterialsResponse(
    val ok: Boolean = false,
    val teacherId: String = "",
    val teacherName: String = "",
    val folders: List<TeacherFolderDto> = emptyList(),
    val items: List<TeacherMaterialItemDto> = emptyList(),
    val usedBytes: Long = 0L,
    val quotaBytes: Long = 524_288_000L,
    val maxFileBytes: Long = 52_428_800L
)

@JsonClass(generateAdapter = true)
data class QrUnlockRequest(
    val timeSlot: Long,
    val signatureHex: String,
    val durationMinutes: Int,
    val teacherName: String? = null
)

@JsonClass(generateAdapter = true)
data class RemoteUnlockRequest(
    val durationMinutes: Int,
    val roomName: String? = null,
    val teacherName: String? = null
)

@JsonClass(generateAdapter = true)
data class RemoteLockRequest(
    val reason: String = "teacher_lock",
    val roomName: String? = null
)

@JsonClass(generateAdapter = true)
data class AlertsBatchRequest(
    val alerts: List<SecurityAlertEvent>
)

@JsonClass(generateAdapter = true)
data class AlertsBatchResponse(
    val accepted: Int = 0
)

@JsonClass(generateAdapter = true)
data class LockAllResponse(
    val lockedCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class TeacherLoginRequest(
    val username: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class TeacherLoginResponse(
    val authenticated: Boolean = false,
    val teacherName: String = "",
    val username: String = "",
    val sessionToken: String = "",
    val botUsername: String = "",
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val classes: List<ClassRoomEntry> = emptyList(),
    val teachers: List<TeacherEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SupportMessageDto(
    val id: String = "",
    val teacherName: String = "",
    val teacherUsername: String = "",
    val roomName: String = "",
    val sender: String = "teacher", // "teacher" or "admin"
    val senderName: String = "",
    val text: String = "",
    val createdAtMillis: Long = 0L
)

@JsonClass(generateAdapter = true)
data class SupportMessagesResponse(
    val messages: List<SupportMessageDto> = emptyList(),
    val telegramConnected: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SendSupportMessageRequest(
    val text: String,
    val roomName: String = "",
    val teacherName: String = "",
    val teacherUsername: String = ""
)

@JsonClass(generateAdapter = true)
data class SendSupportMessageResponse(
    val ok: Boolean = false,
    val telegramDelivered: Boolean = false,
    val message: SupportMessageDto? = null,
    val messages: List<SupportMessageDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class PairingRedeemRequest(
    val code: String,
    val className: String = ""
)

@JsonClass(generateAdapter = true)
data class PairingRedeemResponse(
    val ok: Boolean = false,
    val paired: Boolean = false,
    val error: String? = null,
    val apiToken: String = "",
    val deviceId: String = "",
    val roomName: String = "",
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val botUsername: String = "",
    val announcement: String = "",
    val classes: List<ClassRoomEntry> = emptyList(),
    val teachers: List<TeacherEntry> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TeacherSyncResponse(
    val synced: Boolean = false,
    val totpSecret: String = "",
    val totpPeriodSeconds: Int = 900,
    val botUsername: String = "",
    val announcement: String = "",
    val classes: List<ClassRoomEntry> = emptyList(),
    val devices: List<DeviceStatusDto> = emptyList(),
    val teacher: TeacherEntry? = null
)

data class SyncDiagnosticReport(
    val checkedAtMillis: Long = System.currentTimeMillis(),
    val internetOk: Boolean = false,
    val internetDetail: String = "",
    val serverReachable: Boolean = false,
    val resolvedServerUrl: String = "",
    val serverDetail: String = "",
    val authOk: Boolean = false,
    val authDetail: String = "",
    val localTeacherCount: Int = 0,
    val serverTeacherCount: Int? = null,
    val localClassCount: Int = 0,
    val serverClassCount: Int? = null,
    val summaryAdvice: String = ""
)

@JsonClass(generateAdapter = true)
data class OtaReportRequest(
    val deviceId: String,
    val roomName: String = "",
    val status: String,
    val message: String = "",
    val appVersionCode: Int = 0
)

@JsonClass(generateAdapter = true)
data class OtaReportResponse(
    val ok: Boolean = false,
    val recorded: Boolean = false,
    val cleared: Boolean = false,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class GuardToggleRequest(
    val enabled: Boolean,
    val roomName: String = "",
    val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class GuardToggleResponse(
    val ok: Boolean = false,
    val deviceId: String = "",
    val guardEnabled: Boolean = true,
    val guardUpdatedAtMillis: Long = 0L
)


