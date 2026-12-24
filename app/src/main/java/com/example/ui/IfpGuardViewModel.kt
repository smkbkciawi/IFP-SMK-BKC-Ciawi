package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ApiResult
import com.example.data.AppConfig
import com.example.data.AppRole
import com.example.data.CasaOsApiClient
import com.example.data.ClassRoomEntry
import com.example.data.ConfigRepository
import com.example.data.ConnectionState
import com.example.data.DEFAULT_LAN_FALLBACK_URL
import com.example.data.DEFAULT_SCHOOL_SERVER_URL
import com.example.data.DeviceStatusDto
import com.example.data.FullSyncRequest
import com.example.data.ManagedAppReportRequest
import com.example.data.PairingRedeemResponse
import com.example.data.SupportMessageDto
import com.example.data.SyncDiagnosticReport
import com.example.data.TeacherEntry
import com.example.data.TeacherFolderDto
import com.example.data.TeacherMaterialItemDto
import com.example.data.TeacherMaterialManager
import com.example.data.UnlockSource
import com.example.data.XlsxSpreadsheetParser
import com.example.kiosk.KioskController
import com.example.ota.ManagedAppDeployer
import com.example.ota.OtaReleaseInfo
import com.example.ota.OtaUpdateManager
import com.example.security.QrChallengeEngine
import com.example.security.TeacherTokenHasher
import com.example.security.TotpEngine
import com.example.service.SessionGuardService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class IssuedTeacherToken(
    val teacherName: String,
    val username: String,
    val rawSixDigitToken: String,
    val expiresLabel: String
)

data class TamperWarningState(
    val title: String,
    val message: String,
    val isSevere: Boolean = false,
    val remainingAttempts: Int = 0,
    val triggeredAtMillis: Long = System.currentTimeMillis()
)

data class IfpGuardUiState(
    val isLoaded: Boolean = false,
    val config: AppConfig = AppConfig(),
    val isDeviceOwner: Boolean = false,
    val isHomeLauncherEnabled: Boolean = false,
    val isHardeningActive: Boolean = false,
    val isMaintenanceUnlocked: Boolean = false,
    val currentTimeMillis: Long = System.currentTimeMillis(),
    val isInternetConnected: Boolean = true,
    val connectionState: ConnectionState = ConnectionState.NOT_CONFIGURED,
    val enteredToken: String = "",
    val isVerifyingToken: Boolean = false,
    val tokenError: String? = null,
    val tamperWarning: TamperWarningState? = null,
    val statusBanner: String? = null,
    val showAdminPinDialog: Boolean = false,
    val adminPinError: String? = null,
    val showAdminSettings: Boolean = false,
    val generatedPreviewSecret: String = "",
    // Dynamic QR state for IFP Lock Screen
    val qrPayload: String = "",
    val qrRemainingSeconds: Int = 90,
    // Teacher mode state
    val liveTotpCode: String = "000000",
    val totpRemainingSeconds: Int = 900,
    val remoteDevices: List<DeviceStatusDto> = emptyList(),
    val selectedTargetDeviceId: String = "",
    val selectedUnlockDurationMinutes: Int = 90,
    val isSendingRemoteCommand: Boolean = false,
    val isLoggingInTeacher: Boolean = false,
    val teacherLoginError: String? = null,
    // Teacher -> Admin Telegram Support Chat state
    val supportMessages: List<SupportMessageDto> = emptyList(),
    val supportTelegramConnected: Boolean = false,
    val isSendingSupportMessage: Boolean = false,
    val isLoadingSupportMessages: Boolean = false,
    val supportChatError: String? = null,
    val unreadAdminRepliesCount: Int = 0,
    // Admin test, pairing & teacher issuance state
    val pairingClasses: List<ClassRoomEntry> = emptyList(),
    val isFetchingPairingClasses: Boolean = false,
    val pairingStatusMessage: String? = null,
    val isPairingSubmitting: Boolean = false,
    val connectionTestMessage: String? = null,
    val isTestingConnection: Boolean = false,
    val isSyncingWithServer: Boolean = false,
    val isStartupSyncing: Boolean = false,
    val isZeroTouchProvisioning: Boolean = false,
    val syncErrorMessage: String? = null,
    val lastSyncedAtMillis: Long = 0L,
    val isRunningSyncDiagnostics: Boolean = false,
    val syncDiagnosticReport: SyncDiagnosticReport? = null,
    val lastIssuedTeacherToken: IssuedTeacherToken? = null,
    val importedTeacherSummary: String? = null,
    // OTA Self-Update state (silent Device Owner for IFP, 1-tap Update prompt for Teacher APK)
    val availableAppUpdate: OtaReleaseInfo? = null,
    val dismissedOtaVersionCode: Int = 0,
    val isInstallingOtaUpdate: Boolean = false,
    val otaDownloadProgressPercent: Int = 0,
    val otaStatusMessage: String? = null,
    val pendingMinimizeToDesktop: Boolean = false,
    // Personal Teacher Materials Hub (Smart Cache + Native Open + Save to IFP Downloads)
    val teacherFolders: List<TeacherFolderDto> = emptyList(),
    val teacherMaterials: List<TeacherMaterialItemDto> = emptyList(),
    val isLoadingTeacherMaterials: Boolean = false,
    val teacherMaterialError: String? = null,
    val isOpeningMaterial: Boolean = false,
    val openingMaterialTitle: String = "",
    val openingMaterialBadge: String = "MATERI",
    val cachedMaterialIds: Set<String> = emptySet(),
    val recentMaterialIds: List<String> = emptyList(),
    val teacherStorageUsedBytes: Long = 0L,
    val teacherStorageQuotaBytes: Long = 524_288_000L
) {
    val cooldownRemainingSeconds: Int
        get() {
            val diff = config.cooldownUntilMillis - currentTimeMillis
            return if (diff > 0L) ((diff + 999L) / 1000L).toInt() else 0
        }

    val sessionRemainingSeconds: Long
        get() {
            if (config.isLocked || config.unlockExpiresAtMillis <= 0L) return -1L
            return ((config.unlockExpiresAtMillis - currentTimeMillis) / 1000L).coerceAtLeast(0L)
        }
}

class IfpGuardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ConfigRepository(application.applicationContext)
    private val apiClient = CasaOsApiClient()
    private val connectivityManager: ConnectivityManager? =
        application.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var maintenanceModeUnlocked: Boolean = false
    private var hasDoneInitialStartupSync: Boolean = false
    private var lastLoadedMaterialsTeacherId: String = ""
    private val lastImmediateSyncMillis = AtomicLong(0L)

    private val _uiState = MutableStateFlow(
        IfpGuardUiState(
            isDeviceOwner = KioskController.isDeviceOwner(application.applicationContext),
            isHomeLauncherEnabled = KioskController.isHomeLauncherEnabled(application.applicationContext),
            isHardeningActive = KioskController.isHardeningActive(application.applicationContext),
            isInternetConnected = checkInternetConnectedNow()
        )
    )
    val uiState: StateFlow<IfpGuardUiState> = _uiState.asStateFlow()

    init {
        registerInternetMonitor()
        viewModelScope.launch {
            val initialSecret = repository.ensureTotpSecretInitialized()
            _uiState.update { it.copy(generatedPreviewSecret = initialSecret) }

            val appContext = getApplication<Application>()
            val currentBootCount = runCatching {
                Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
            }.getOrDefault(-1)
            val bootCfg = repository.getCurrentConfig()
            if (currentBootCount > 0) {
                if (bootCfg.isSetupComplete &&
                    bootCfg.role == AppRole.IFP &&
                    bootCfg.lastKnownBootCount > 0 &&
                    currentBootCount != bootCfg.lastKnownBootCount
                ) {
                    if (bootCfg.isMaintenancePausedNow()) {
                        KioskController.setHomeLauncherActive(appContext, enabled = false)
                    } else {
                        if (bootCfg.isAppPaused) {
                            repository.clearAppPaused()
                        }
                        repository.lockScreen(pendingServerSync = true)
                        KioskController.syncKioskState(
                            context = appContext,
                            isIfpRole = true,
                            isLocked = true
                        )
                    }
                }
                if (currentBootCount != bootCfg.lastKnownBootCount) {
                    repository.saveBootCount(currentBootCount)
                }
            }

            repository.configFlow.collect { config ->
                val now = System.currentTimeMillis()
                val totpCode = computeLiveTotp(config, now)
                val remaining = TotpEngine.remainingSeconds(now, config.totpPeriodSeconds)
                val qrPayload = computeQrPayload(config, now)
                val qrRem = QrChallengeEngine.remainingSeconds(now)

                _uiState.update { prev ->
                    prev.copy(
                        isLoaded = true,
                        config = config,
                        liveTotpCode = totpCode,
                        totpRemainingSeconds = remaining,
                        qrPayload = qrPayload,
                        qrRemainingSeconds = qrRem,
                        selectedTargetDeviceId = if (prev.isLoaded) prev.selectedTargetDeviceId else config.deviceId,
                        selectedUnlockDurationMinutes = if (prev.isLoaded) prev.selectedUnlockDurationMinutes else config.defaultSessionMinutes,
                        connectionState = if (config.casaOsUrl.isBlank()) ConnectionState.NOT_CONFIGURED else prev.connectionState
                    )
                }
                syncForegroundService(config)

                if (!config.isLocked && config.activeTeacherId.isNotBlank()) {
                    if (lastLoadedMaterialsTeacherId != config.activeTeacherId) {
                        lastLoadedMaterialsTeacherId = config.activeTeacherId
                        refreshActiveTeacherMaterials(silent = false)
                    }
                } else if (lastLoadedMaterialsTeacherId.isNotBlank() || _uiState.value.teacherMaterials.isNotEmpty()) {
                    lastLoadedMaterialsTeacherId = ""
                    _uiState.update {
                        it.copy(
                            teacherFolders = emptyList(),
                            teacherMaterials = emptyList(),
                            teacherMaterialError = null,
                            cachedMaterialIds = emptySet(),
                            recentMaterialIds = emptyList(),
                            teacherStorageUsedBytes = 0L
                        )
                    }
                }

                if (!hasDoneInitialStartupSync &&
                    config.isSetupComplete &&
                    config.casaOsUrl.isNotBlank() &&
                    config.casaOsApiToken.isNotBlank()
                ) {
                    hasDoneInitialStartupSync = true
                    triggerImmediateFullSync(
                        reason = "startup",
                        showOverlay = checkInternetConnectedNow() && config.role == AppRole.IFP
                    )
                }
            }
        }

        // 1-second clock, TOTP, QR rotation, cooldown, and auto-lock countdown loop
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val cfg = _uiState.value.config
                val liveCode = computeLiveTotp(cfg, now)
                val totpRem = TotpEngine.remainingSeconds(now, cfg.totpPeriodSeconds)
                val qrPayload = computeQrPayload(cfg, now)
                val qrRem = QrChallengeEngine.remainingSeconds(now)

                _uiState.update {
                    it.copy(
                        currentTimeMillis = now,
                        liveTotpCode = liveCode,
                        totpRemainingSeconds = totpRem,
                        qrPayload = qrPayload,
                        qrRemainingSeconds = qrRem
                    )
                }

                if (cfg.isSetupComplete && cfg.role == AppRole.IFP &&
                    cfg.isAppPaused && cfg.appPausedUntilMillis > 0L && now >= cfg.appPausedUntilMillis
                ) {
                    resumeAppFromMaintenance(reason = "Timer matikan sementara selesai · Kunci IFP aktif kembali")
                } else if (cfg.isSetupComplete && cfg.role == AppRole.IFP && !cfg.isLocked &&
                    !cfg.isMaintenancePausedNow(now) &&
                    cfg.unlockExpiresAtMillis > 0L && now >= cfg.unlockExpiresAtMillis
                ) {
                    lockIfpScreen(notifyServer = true, reason = "Waktu sesi selesai · Layar terkunci otomatis")
                }

                delay(1000L)
            }
        }

        // Periodic CasaOS Hybrid Sync Loop (status, pending alerts flush, and full roster/devices/TOTP sync)
        viewModelScope.launch {
            var pollCycle = 0
            while (isActive) {
                val internetNow = checkInternetConnectedNow()
                if (_uiState.value.isInternetConnected != internetNow) {
                    _uiState.update { it.copy(isInternetConnected = internetNow) }
                }
                val state = _uiState.value
                val cfg = state.config
                if (state.isLoaded && cfg.casaOsUrl.isNotBlank() && (cfg.isSetupComplete || state.showAdminSettings)) {
                    val recentlyImmediateSynced = (System.currentTimeMillis() - lastImmediateSyncMillis.get()) < 3_500L
                    if (!recentlyImmediateSynced) {
                        pollCasaOsServer(cfg, syncRoster = (pollCycle % 3 == 0))
                        flushPendingAlertsIfAny(cfg)
                    }
                    pollCycle++
                } else if (state.isLoaded && cfg.casaOsUrl.isNotBlank() && internetNow && pollCycle % 4 == 0) {
                    checkServerHealthForAppUpdate(cfg)
                    pollCycle++
                }
                delay(4000L)
            }
        }
    }

    private fun checkInternetConnectedNow(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            } else {
                true
            }
        }.getOrDefault(false)
    }

    private fun registerInternetMonitor() {
        val cm = connectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                updateInternetState()
            }

            override fun onLost(network: Network) {
                updateInternetState()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                updateInternetState()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun updateInternetState() {
        val onlineNow = checkInternetConnectedNow()
        var becameOnline = false
        _uiState.update { prev ->
            if (prev.isInternetConnected == onlineNow) {
                prev
            } else {
                if (!prev.isInternetConnected && onlineNow) {
                    becameOnline = true
                }
                prev.copy(
                    isInternetConnected = onlineNow,
                    connectionState = if (!onlineNow && prev.config.casaOsUrl.isNotBlank()) {
                        ConnectionState.OFFLINE
                    } else {
                        prev.connectionState
                    }
                )
            }
        }
        if (becameOnline) {
            val st = _uiState.value
            val nonIntrusiveOverlay = st.config.role == AppRole.IFP &&
                st.config.isLocked &&
                st.enteredToken.isBlank() &&
                !st.showAdminPinDialog &&
                !st.showAdminSettings
            triggerImmediateFullSync(reason = "reconnect", showOverlay = nonIntrusiveOverlay)
        }
    }

    fun onAppResumed() {
        refreshDeviceOwnerStatus()
        val st = _uiState.value
        val cfg = st.config
        val elapsedSinceSync = System.currentTimeMillis() - st.lastSyncedAtMillis
        if (st.isLoaded &&
            cfg.isSetupComplete &&
            cfg.casaOsUrl.isNotBlank() &&
            cfg.casaOsApiToken.isNotBlank() &&
            checkInternetConnectedNow() &&
            elapsedSinceSync >= 15_000L
        ) {
            triggerImmediateFullSync(reason = "resume", showOverlay = false)
        }
    }

    private fun triggerImmediateFullSync(reason: String, showOverlay: Boolean) {
        val now = System.currentTimeMillis()
        val prevSync = lastImmediateSyncMillis.get()
        if (reason != "startup" && (now - prevSync) < 3_000L) return
        lastImmediateSyncMillis.set(now)

        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            if (!cfg.isSetupComplete || cfg.casaOsUrl.isBlank() || cfg.casaOsApiToken.isBlank()) {
                return@launch
            }
            val shouldShowOverlay = showOverlay && checkInternetConnectedNow()
            val overlayStartedAt = System.currentTimeMillis()
            if (shouldShowOverlay) {
                _uiState.update { it.copy(isStartupSyncing = true) }
                // Safety cap: never block offline/slow-Wi-Fi teacher login longer than 4.5s
                viewModelScope.launch {
                    delay(4_500L)
                    _uiState.update { it.copy(isStartupSyncing = false) }
                }
            }
            try {
                pollCasaOsServer(cfg, syncRoster = true)
                flushPendingAlertsIfAny(cfg)
            } finally {
                if (shouldShowOverlay) {
                    val elapsed = System.currentTimeMillis() - overlayStartedAt
                    if (elapsed < 450L) {
                        delay(450L - elapsed)
                    }
                    _uiState.update { it.copy(isStartupSyncing = false) }
                }
            }
        }
    }

    override fun onCleared() {
        val cb = networkCallback
        if (cb != null) {
            runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
            networkCallback = null
        }
        super.onCleared()
    }

    private fun computeLiveTotp(cfg: AppConfig, nowMillis: Long): String {
        return if (TotpEngine.isValidSecret(cfg.totpSecret)) {
            TotpEngine.generateCode(cfg.totpSecret, nowMillis, cfg.totpPeriodSeconds)
        } else {
            "000000"
        }
    }

    private fun computeQrPayload(cfg: AppConfig, nowMillis: Long): String {
        if (!TotpEngine.isValidSecret(cfg.totpSecret)) return ""
        return QrChallengeEngine.buildPayload(
            deviceId = cfg.deviceId,
            totpSecret = cfg.totpSecret,
            telegramBotUsername = cfg.telegramBotUsername,
            timeMillis = nowMillis
        )
    }

    fun refreshDeviceOwnerStatus() {
        val appContext = getApplication<Application>()
        val cfg = _uiState.value.config
        val isOwner = KioskController.isDeviceOwner(appContext)
        if (isOwner && cfg.isSetupComplete && cfg.role == AppRole.IFP && !maintenanceModeUnlocked) {
            KioskController.applyHardenedDeviceOwnerPolicies(appContext)
        }
        val homeEnabled = KioskController.isHomeLauncherEnabled(appContext)
        val hardeningActive = KioskController.isHardeningActive(appContext)
        _uiState.update {
            it.copy(
                isDeviceOwner = isOwner,
                isHomeLauncherEnabled = homeEnabled,
                isHardeningActive = hardeningActive,
                isMaintenanceUnlocked = maintenanceModeUnlocked
            )
        }
        if (isOwner) {
            viewModelScope.launch { repository.setAdminTodoDone("todo_adb_kiosk", true) }
        }
    }

    fun releaseKioskForMaintenance() {
        val appContext = getApplication<Application>()
        maintenanceModeUnlocked = true
        val ok = KioskController.releaseHardenedPoliciesForMaintenance(appContext)
        refreshDeviceOwnerStatus()
        showMessage(
            if (ok) {
                "Mode Maintenance aktif: Blokir uninstall, Safe Mode, Factory Reset & Home Launcher dilepas sementara."
            } else {
                "Home Launcher dilepas sementara untuk maintenance."
            }
        )
    }

    fun reapplyKioskHardening() {
        val appContext = getApplication<Application>()
        maintenanceModeUnlocked = false
        val cfg = _uiState.value.config
        val isIfp = cfg.isSetupComplete && cfg.role == AppRole.IFP
        KioskController.syncKioskState(
            context = appContext,
            isIfpRole = isIfp,
            isLocked = isIfp && cfg.isLocked && !_uiState.value.showAdminSettings
        )
        refreshDeviceOwnerStatus()
        showMessage("Proteksi penuh Android 13 (Auto-Boot Home, Anti-Uninstall & Anti-Safe-Mode) aktif kembali.")
    }

    fun setIfpGuardEnabled(
        enabled: Boolean,
        notifyServer: Boolean = true,
        sourceLabel: String = "Saklar Admin IFP",
        minimizeWhenOff: Boolean = false
    ) {
        viewModelScope.launch {
            val appContext = getApplication<Application>()
            val cfg = repository.getCurrentConfig()
            val roomLabel = cfg.roomName.ifBlank { cfg.deviceId.ifBlank { "Panel IFP" } }
            if (!enabled) {
                maintenanceModeUnlocked = true
                repository.setAppPaused(durationMinutes = 0)
                KioskController.releaseHardenedPoliciesForMaintenance(appContext)
                SessionGuardService.stop(appContext)
                if (notifyServer && cfg.casaOsApiToken.isNotBlank() && cfg.deviceId.isNotBlank()) {
                    callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.setDeviceGuardEnabled(
                            baseUrl = url,
                            apiToken = cfg.casaOsApiToken,
                            deviceId = cfg.deviceId,
                            roomName = cfg.roomName,
                            enabled = false,
                            reason = "ifp_switch_off"
                        )
                    }
                }
                reportOrQueueAlert(
                    type = "MAINTENANCE_PAUSED",
                    actorName = sourceLabel,
                    detail = "⏻ Saklar Kunci IFP di $roomLabel dimatikan (OFF · Bebas Android)."
                )
                refreshDeviceOwnerStatus()
                _uiState.update {
                    it.copy(
                        pendingMinimizeToDesktop = minimizeWhenOff,
                        statusBanner = "Saklar Kunci IFP: OFF · Panel bebas dipakai seperti Android biasa"
                    )
                }
            } else {
                maintenanceModeUnlocked = false
                repository.clearAppPaused()
                repository.lockScreen(pendingServerSync = notifyServer)
                KioskController.syncKioskState(
                    context = appContext,
                    isIfpRole = cfg.isSetupComplete && cfg.role == AppRole.IFP,
                    isLocked = true,
                    isAppPaused = false
                )
                if (notifyServer && cfg.casaOsApiToken.isNotBlank() && cfg.deviceId.isNotBlank()) {
                    val res = callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.setDeviceGuardEnabled(
                            baseUrl = url,
                            apiToken = cfg.casaOsApiToken,
                            deviceId = cfg.deviceId,
                            roomName = cfg.roomName,
                            enabled = true,
                            reason = "ifp_switch_on"
                        )
                    }
                    if (res is ApiResult.Success) {
                        repository.clearPendingServerLockSync()
                    }
                }
                reportOrQueueAlert(
                    type = "MAINTENANCE_RESUMED",
                    actorName = sourceLabel,
                    detail = "🔒 Saklar Kunci IFP di $roomLabel dinyalakan (ON · Proteksi aktif)."
                )
                refreshDeviceOwnerStatus()
                _uiState.update {
                    it.copy(
                        enteredToken = "",
                        tokenError = null,
                        statusBanner = "Saklar Kunci IFP: ON · Kunci layar & proteksi aktif kembali"
                    )
                }
            }
        }
    }

    fun pauseAppForMaintenance(durationMinutes: Int) {
        if (durationMinutes <= 0) {
            setIfpGuardEnabled(enabled = false, notifyServer = true, minimizeWhenOff = true)
            return
        }
        viewModelScope.launch {
            val appContext = getApplication<Application>()
            val cfg = repository.getCurrentConfig()
            repository.setAppPaused(durationMinutes)
            KioskController.setHomeLauncherActive(appContext, enabled = false)
            SessionGuardService.stop(appContext)
            val durationLabel = when {
                durationMinutes % 60 == 0 -> "${durationMinutes / 60} Jam"
                else -> "$durationMinutes Menit"
            }
            reportOrQueueAlert(
                type = "MAINTENANCE_PAUSED",
                actorName = "Admin IT",
                detail = "⏸ Aplikasi kunci IFP di ${cfg.roomName} dimatikan sementara ($durationLabel)."
            )
            refreshDeviceOwnerStatus()
            _uiState.update {
                it.copy(
                    showAdminSettings = false,
                    pendingMinimizeToDesktop = true,
                    statusBanner = "Saklar Kunci IFP: OFF sementara ($durationLabel) · Membuka Desktop Hisense"
                )
            }
        }
    }

    fun resumeAppFromMaintenance(
        reason: String = "Saklar Kunci IFP: ON · Kunci aktif kembali",
        notifyServer: Boolean = true
    ) {
        setIfpGuardEnabled(enabled = true, notifyServer = notifyServer, sourceLabel = "Admin IT")
        _uiState.update { it.copy(showAdminSettings = false, statusBanner = reason) }
    }

    fun clearDeviceOwnerPermanently() {
        viewModelScope.launch {
            val appContext = getApplication<Application>()
            val cfg = repository.getCurrentConfig()
            maintenanceModeUnlocked = true
            repository.setAppPaused(durationMinutes = 0)
            SessionGuardService.stop(appContext)
            val result = KioskController.clearDeviceOwnerForUninstallDetailed(appContext)
            refreshDeviceOwnerStatus()
            if (result.deviceOwnerCleared) {
                reportOrQueueAlert(
                    type = "MAINTENANCE_PAUSED",
                    actorName = "Admin IT",
                    detail = "🔓 Device Owner dicabut di ${cfg.roomName} (siap uninstall / servis pabrik)."
                )
                if (result.activeAdminCleared) {
                    showMessage("Device Owner & Admin Perangkat berhasil dicabut · Membuka dialog Uninstall...")
                    KioskController.launchUninstallSelf(appContext)
                } else {
                    showMessage("Device Owner dicabut · Matikan Admin Perangkat di Pengaturan Android jika tombol Uninstall masih abu-abu.")
                }
            } else {
                val extra = result.errorDetail?.let { " ($it)" }.orEmpty()
                showMessage("Android menolak pencabutan Device Owner otomatis$extra · Blokir Factory Reset sudah dibuka jika perlu reset pabrik.")
            }
        }
    }

    fun consumePendingMinimizeToDesktop() {
        _uiState.update { it.copy(pendingMinimizeToDesktop = false) }
    }

    fun handleZeroTouchProvisioning(
        serverUrl: String?,
        apiToken: String?,
        roomName: String?,
        deviceId: String?,
        adminPin: String?
    ) {
        val cleanUrl = serverUrl?.trim()?.trimEnd('/').orEmpty()
        val cleanToken = apiToken?.trim().orEmpty()
        val cleanRoom = roomName?.trim().orEmpty()
        if (cleanUrl.isBlank() || !apiClient.isValidServerUrl(cleanUrl) || cleanToken.isBlank()) {
            showMessage("Zero-Touch ditolak: URL server atau API Token tidak valid")
            return
        }
        viewModelScope.launch {
            val existing = repository.getCurrentConfig()
            val allowed = !existing.isSetupComplete ||
                existing.casaOsApiToken.isBlank() ||
                existing.casaOsApiToken == cleanToken
            if (!allowed) {
                reportOrQueueAlert(
                    type = "ADMIN_PIN_FAILED",
                    actorName = "Sistem",
                    detail = "🚨 Percobaan Zero-Touch Provisioning dengan API Token tidak cocok ditolak di ${existing.roomName}."
                )
                return@launch
            }
            val resolvedRoom = cleanRoom.ifBlank { existing.roomName.ifBlank { "Ruang IFP" } }
            _uiState.update { it.copy(isZeroTouchProvisioning = true) }
            try {
                maintenanceModeUnlocked = false
                repository.applyZeroTouchProvisioning(
                    serverUrl = cleanUrl,
                    apiToken = cleanToken,
                    roomName = resolvedRoom,
                    deviceId = deviceId,
                    adminPin = adminPin
                )
                val updated = repository.getCurrentConfig()
                val pairRes = callAdminApiWithLanFallback(updated) { url ->
                    apiClient.pairDevice(url, updated.casaOsApiToken, updated.roomName)
                }
                if (pairRes is ApiResult.Success) {
                    repository.applyServerSyncSnapshot(
                        totpSecret = pairRes.data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
                        totpPeriodSeconds = pairRes.data.totpPeriodSeconds.takeIf { it in 60..3600 },
                        botUsername = pairRes.data.botUsername,
                        classes = pairRes.data.classes.takeIf { it.isNotEmpty() },
                        teachers = pairRes.data.teachers.takeIf { it.isNotEmpty() }
                    )
                }
                syncAllWithServerInternal(repository.getCurrentConfig(), forceMergeLocalToServer = false, silent = false)
                refreshDeviceOwnerStatus()
                _uiState.update {
                    it.copy(
                        isZeroTouchProvisioning = false,
                        showAdminSettings = false,
                        showAdminPinDialog = false,
                        statusBanner = "Zero-Touch berhasil · Panel $resolvedRoom tersinkron & terkunci otomatis!"
                    )
                }
            } finally {
                _uiState.update { it.copy(isZeroTouchProvisioning = false) }
            }
        }
    }

    private fun syncForegroundService(config: AppConfig) {
        val appContext = getApplication<Application>()
        val isIfp = config.isSetupComplete && config.role == AppRole.IFP
        val isPausedNow = config.isMaintenancePausedNow()
        if (!maintenanceModeUnlocked) {
            KioskController.syncKioskState(
                context = appContext,
                isIfpRole = isIfp,
                isLocked = isIfp && config.isLocked && !_uiState.value.showAdminSettings,
                isAppPaused = isPausedNow
            )
        } else if (isPausedNow) {
            KioskController.setHomeLauncherActive(appContext, enabled = false)
        }
        _uiState.update {
            it.copy(
                isDeviceOwner = KioskController.isDeviceOwner(appContext),
                isHomeLauncherEnabled = KioskController.isHomeLauncherEnabled(appContext),
                isHardeningActive = KioskController.isHardeningActive(appContext),
                isMaintenanceUnlocked = maintenanceModeUnlocked
            )
        }
        if (isIfp && !config.isLocked && !isPausedNow) {
            SessionGuardService.start(appContext)
        } else {
            SessionGuardService.stop(appContext)
        }
    }

    private fun <T> shouldFallbackToNextServer(res: ApiResult<T>): Boolean {
        return res is ApiResult.NetworkError || (res is ApiResult.HttpError && res.code >= 500)
    }

    private suspend fun <T> callAdminApiWithLanFallback(
        cfg: AppConfig,
        block: suspend (baseUrl: String) -> ApiResult<T>
    ): ApiResult<T> {
        val urls = teacherServerCandidates(cfg)
        var lastResult: ApiResult<T> = ApiResult.NetworkError("Server tidak terjangkau")
        for (url in urls) {
            val res = block(url)
            if (!shouldFallbackToNextServer(res)) return res
            lastResult = res
        }
        return lastResult
    }

    private val dummyTeacherIds = setOf("t_demo_siti", "t_demo_budi", "t_demo_dewi")
    private val teacherMutationEpoch = AtomicLong(0L)

    fun syncAllWithServer(forceMergeLocalToServer: Boolean = false, silent: Boolean = false) {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            syncAllWithServerInternal(cfg, forceMergeLocalToServer = forceMergeLocalToServer, silent = silent)
        }
    }

    private suspend fun syncAllWithServerInternal(
        cfg: AppConfig,
        forceMergeLocalToServer: Boolean,
        silent: Boolean
    ): Boolean {
        val freshCfg = repository.getCurrentConfig()
        val cleanToken = freshCfg.casaOsApiToken.trim().ifBlank { cfg.casaOsApiToken.trim() }
        if (cleanToken.isBlank()) {
            _uiState.update {
                it.copy(
                    isSyncingWithServer = false,
                    connectionState = ConnectionState.NOT_CONFIGURED,
                    syncErrorMessage = "API Token Sekolah belum diisi · Buka Server & Sistem agar APK dan Web sinkron 2 arah.",
                    statusBanner = if (silent) it.statusBanner else "Isi API Token Sekolah dulu di tab Server & Sistem agar sinkron ke Web"
                )
            }
            return false
        }
        if (!silent) {
            _uiState.update { it.copy(isSyncingWithServer = true) }
        }
        val startEpoch = teacherMutationEpoch.get()
        val nonDummyTeachers = freshCfg.teachers.filterNot { it.id in dummyTeacherIds }
        val pendingTeachers = nonDummyTeachers.filter { it.id in freshCfg.pendingTeacherIds }
        val req = FullSyncRequest(
            deviceId = freshCfg.deviceId,
            roomName = freshCfg.roomName,
            forceMerge = forceMergeLocalToServer,
            pushLocalClasses = freshCfg.classRooms,
            pushLocalTeachers = nonDummyTeachers,
            pendingTeachers = pendingTeachers
        )
        when (val res = callAdminApiWithLanFallback(freshCfg) { url -> apiClient.fullSync(url, cleanToken, req) }) {
            is ApiResult.Success -> {
                val data = res.data
                var finalTeachers = data.teachers
                val confirmedIds = pendingTeachers
                    .filter { p -> finalTeachers.any { it.id == p.id || (p.username.isNotBlank() && it.username.equals(p.username, ignoreCase = true)) } }
                    .map { it.id }
                    .toMutableSet()

                // Compatibility fallback: if server is an older version that ignored `pendingTeachers`,
                // push each unconfirmed local teacher individually via POST /api/teachers so none are lost.
                val stillMissing = pendingTeachers.filterNot { it.id in confirmedIds }
                if (stillMissing.isNotEmpty() && teacherMutationEpoch.get() == startEpoch) {
                    stillMissing.forEach { pendingEntry ->
                        val pushRes = callAdminApiWithLanFallback(freshCfg) { url ->
                            apiClient.upsertTeacher(url, cleanToken, pendingEntry)
                        }
                        if (pushRes is ApiResult.Success) {
                            finalTeachers = pushRes.data.teachers
                            confirmedIds.add(pendingEntry.id)
                        }
                    }
                }

                val mutatedDuringSync = teacherMutationEpoch.get() != startEpoch
                repository.applyServerSyncSnapshot(
                    totpSecret = data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
                    totpPeriodSeconds = data.totpPeriodSeconds.takeIf { it in 60..3600 },
                    botUsername = data.botUsername,
                    announcement = data.announcement,
                    classes = data.classes,
                    teachers = if (mutatedDuringSync) null else finalTeachers,
                    confirmedPendingTeacherIds = if (mutatedDuringSync) emptySet() else confirmedIds
                )
                repository.setAdminTodoDone("todo_deploy_casaos", true)
                if (data.botUsername.isNotBlank()) {
                    repository.setAdminTodoDone("todo_telegram_bot", true)
                }
                _uiState.update {
                    it.copy(
                        isSyncingWithServer = false,
                        connectionState = ConnectionState.ONLINE,
                        syncErrorMessage = null,
                        lastSyncedAtMillis = System.currentTimeMillis(),
                        remoteDevices = data.devices,
                        statusBanner = if (silent) it.statusBanner else {
                            if (forceMergeLocalToServer) {
                                "Sinkron 2 arah berhasil! ${data.classes.size} kelas & ${finalTeachers.size} guru kini sama di APK & Web"
                            } else {
                                "Tersinkron ke Web CasaOS (${data.classes.size} kelas · ${finalTeachers.size} guru)"
                            }
                        }
                    )
                }
                return true
            }
            is ApiResult.HttpError -> {
                if (res.code == 404 || res.code == 405 || res.code >= 500) {
                    return legacyFullSyncFallback(cfg, cleanToken, nonDummyTeachers, forceMergeLocalToServer, silent)
                }
                val errText = if (res.code == 401 || res.code == 403) {
                    "API Token Sekolah ditolak server (HTTP ${res.code}) · Scan QR Web atau ketik Kode Pairing 6 digit"
                } else {
                    "Gagal sinkron dengan Web CasaOS (HTTP ${res.code})"
                }
                _uiState.update {
                    it.copy(
                        isSyncingWithServer = false,
                        connectionState = ConnectionState.OFFLINE,
                        syncErrorMessage = errText,
                        statusBanner = if (silent) it.statusBanner else errText
                    )
                }
                return false
            }
            is ApiResult.NetworkError -> {
                val errText = res.message.ifBlank { "Server CasaOS tidak terjangkau · Cek Wi-Fi sekolah / internet" }
                _uiState.update {
                    it.copy(
                        isSyncingWithServer = false,
                        connectionState = ConnectionState.OFFLINE,
                        syncErrorMessage = errText,
                        statusBanner = if (silent) it.statusBanner else errText
                    )
                }
                return false
            }
        }
    }

    /**
     * Backward-compatible fallback if CasaOS server.js hasn't been updated to /api/sync yet.
     */
    private suspend fun legacyFullSyncFallback(
        cfg: AppConfig,
        cleanToken: String,
        nonDummyTeachers: List<TeacherEntry>,
        forceMergeLocalToServer: Boolean,
        silent: Boolean
    ): Boolean {
        val pairRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.pairDevice(url, cleanToken, cfg.roomName) }
        if (pairRes is ApiResult.HttpError) {
            val errText = "API Token Sekolah ditolak server (HTTP ${pairRes.code}) · Periksa token di tab Server & Sistem"
            _uiState.update {
                it.copy(
                    isSyncingWithServer = false,
                    connectionState = ConnectionState.OFFLINE,
                    syncErrorMessage = errText,
                    statusBanner = if (silent) it.statusBanner else errText
                )
            }
            return false
        }
        if (pairRes !is ApiResult.Success) {
            _uiState.update {
                it.copy(
                    isSyncingWithServer = false,
                    connectionState = ConnectionState.OFFLINE,
                    syncErrorMessage = "Server CasaOS tidak terjangkau · Cek Wi-Fi / internet",
                    statusBanner = if (silent) it.statusBanner else "Server CasaOS tidak terjangkau"
                )
            }
            return false
        }

        if (forceMergeLocalToServer || pairRes.data.classes.isEmpty()) {
            cfg.classRooms.forEach { cls ->
                callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertClass(url, cleanToken, cls) }
            }
        }
        val startEpoch = teacherMutationEpoch.get()
        val teachersToPush = if (forceMergeLocalToServer || pairRes.data.teachers.isEmpty()) {
            nonDummyTeachers
        } else {
            nonDummyTeachers.filter { it.id in cfg.pendingTeacherIds }
        }
        val confirmedPendingIds = mutableSetOf<String>()
        teachersToPush.forEach { teacher ->
            val pushed = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertTeacher(url, cleanToken, teacher) }
            if (pushed is ApiResult.Success) {
                confirmedPendingIds.add(teacher.id)
            }
        }

        val classesRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.fetchClasses(url, cleanToken) }
        val teachersRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.fetchTeachers(url, cleanToken) }
        val devicesRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.fetchDevices(url, cleanToken) }
        val healthRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.pingHealth(url, cleanToken) }

        val finalClasses = (classesRes as? ApiResult.Success)?.data?.classes ?: pairRes.data.classes
        val finalTeachers = (teachersRes as? ApiResult.Success)?.data?.teachers ?: pairRes.data.teachers
        val finalDevices = (devicesRes as? ApiResult.Success)?.data?.devices ?: _uiState.value.remoteDevices
        val finalAnn = (healthRes as? ApiResult.Success)?.data?.announcement
        val mutatedDuringSync = teacherMutationEpoch.get() != startEpoch

        repository.applyServerSyncSnapshot(
            totpSecret = pairRes.data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
            totpPeriodSeconds = pairRes.data.totpPeriodSeconds.takeIf { it in 60..3600 },
            botUsername = pairRes.data.botUsername,
            announcement = finalAnn,
            classes = finalClasses,
            teachers = if (mutatedDuringSync) null else finalTeachers,
            confirmedPendingTeacherIds = if (mutatedDuringSync) emptySet() else confirmedPendingIds
        )
        repository.setAdminTodoDone("todo_deploy_casaos", true)
        _uiState.update {
            it.copy(
                isSyncingWithServer = false,
                connectionState = ConnectionState.ONLINE,
                syncErrorMessage = null,
                lastSyncedAtMillis = System.currentTimeMillis(),
                remoteDevices = finalDevices,
                statusBanner = if (silent) it.statusBanner else "Tersinkron ke Web CasaOS (${finalClasses.size} kelas · ${finalTeachers.size} guru)"
            )
        }
        return true
    }

    private var lastObservedRemoteLockAt: Long = 0L
    private var lastObservedRemoteUnlockAt: Long = 0L
    private var lastObservedRemoteGuardAt: Long = 0L

    private suspend fun pollCasaOsServer(config: AppConfig, syncRoster: Boolean) {
        if (config.role == AppRole.IFP || _uiState.value.showAdminSettings) {
            if (config.casaOsApiToken.isBlank()) {
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.NOT_CONFIGURED,
                        syncErrorMessage = "API Token Sekolah belum diisi · Buka Server & Sistem agar sinkron ke Web CasaOS."
                    )
                }
                return
            }
            if (config.role == AppRole.IFP &&
                config.isSetupComplete &&
                config.isLocked &&
                config.pendingServerLockSync
            ) {
                val lockSyncRes = callAdminApiWithLanFallback(config) { url ->
                    apiClient.remoteLock(
                        baseUrl = url,
                        apiToken = config.casaOsApiToken,
                        deviceId = config.deviceId,
                        roomName = config.roomName,
                        reason = "device_reboot_lock_sync"
                    )
                }
                if (lockSyncRes is ApiResult.Success) {
                    repository.clearPendingServerLockSync()
                } else {
                    if (lockSyncRes is ApiResult.NetworkError) {
                        _uiState.update {
                            it.copy(
                                connectionState = ConnectionState.OFFLINE,
                                syncErrorMessage = "Menunggu Wi-Fi untuk menyinkronkan kunci perangkat ke CasaOS..."
                            )
                        }
                    }
                    // Never read stale remote unlock status until server receives our reboot/local lock
                    return
                }
            }
            val appContext = getApplication<Application>()
            val isOwnerNow = KioskController.isDeviceOwner(appContext)
            when (
                val res = callAdminApiWithLanFallback(config) { url ->
                    apiClient.fetchDeviceStatus(
                        baseUrl = url,
                        apiToken = config.casaOsApiToken,
                        deviceId = config.deviceId,
                        roomName = config.roomName,
                        appVersionCode = BuildConfig.VERSION_CODE,
                        appVersionName = BuildConfig.VERSION_NAME,
                        isDeviceOwner = isOwnerNow
                    )
                }
            ) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(connectionState = ConnectionState.ONLINE, syncErrorMessage = null) }
                    val remote = res.data
                    val remoteAnn = remote.announcement?.trim()
                    if (!remoteAnn.isNullOrBlank() && remoteAnn != config.schoolAnnouncement) {
                        repository.setSchoolAnnouncement(remoteAnn)
                    }
                    evaluateOtaUpdateFromDeviceStatus(config, remote, isOwnerNow)
                    evaluateManagedSchoolAppsFromStatus(config, remote, isOwnerNow)
                    if (config.role == AppRole.IFP && config.isSetupComplete) {
                        val isPausedNow = config.isMaintenancePausedNow()
                        if (remote.guardUpdatedAtMillis > maxOf(lastObservedRemoteGuardAt, config.appPausedAtMillis)) {
                            lastObservedRemoteGuardAt = remote.guardUpdatedAtMillis
                            if (!remote.guardEnabled && !isPausedNow) {
                                setIfpGuardEnabled(
                                    enabled = false,
                                    notifyServer = false,
                                    sourceLabel = "Saklar Web Admin",
                                    minimizeWhenOff = true
                                )
                            } else if (remote.guardEnabled && isPausedNow) {
                                setIfpGuardEnabled(
                                    enabled = true,
                                    notifyServer = false,
                                    sourceLabel = "Saklar Web Admin"
                                )
                                _uiState.update { it.copy(showAdminSettings = false) }
                            }
                        } else {
                            val isExplicitRemoteLock = remote.source == "remote_lock" ||
                                remote.source == "web_teacher_lock" ||
                                remote.source == "teacher_finish" ||
                                remote.source == "telegram_lock" ||
                                remote.source == "emergency_lock_all" ||
                                remote.source == "telegram_lock_all" ||
                                remote.source == "web_lock_all" ||
                                remote.source == "web_admin"

                            if (isPausedNow) {
                                if (remote.locked && isExplicitRemoteLock &&
                                    remote.updatedAtMillis > maxOf(lastObservedRemoteLockAt, config.appPausedAtMillis)
                                ) {
                                    lastObservedRemoteLockAt = remote.updatedAtMillis
                                    resumeAppFromMaintenance(
                                        reason = "Saklar Kunci IFP: ON (diaktifkan via CasaOS)",
                                        notifyServer = false
                                    )
                                }
                            } else {
                            if (config.isLocked && remote.locked && remote.updatedAtMillis > lastObservedRemoteLockAt) {
                                lastObservedRemoteLockAt = remote.updatedAtMillis
                            }
                            if (config.isLocked && !remote.locked && remote.updatedAtMillis > lastObservedRemoteUnlockAt) {
                                val validExpiry = remote.expiresAtMillis
                                if (validExpiry == 0L || validExpiry > System.currentTimeMillis()) {
                                    lastObservedRemoteUnlockAt = remote.updatedAtMillis
                                    val unlockSource = when (remote.source) {
                                        "qr_scan", "telegram_qr" -> UnlockSource.QR_SCAN
                                        "rfid_card" -> UnlockSource.RFID_CARD
                                        else -> UnlockSource.ONLINE_CASAOS
                                    }
                                    val teacherLabel = remote.activeTeacherName.orEmpty()
                                    val resolvedTeacherId = remote.activeTeacherId?.trim()?.takeIf { it.isNotBlank() }
                                        ?: config.teachers.firstOrNull {
                                            teacherLabel.isNotBlank() && it.name.equals(teacherLabel, ignoreCase = true)
                                        }?.id.orEmpty()
                                    repository.unlockScreen(
                                        durationMinutes = config.defaultSessionMinutes,
                                        source = unlockSource,
                                        teacherName = teacherLabel,
                                        teacherId = resolvedTeacherId,
                                        customExpiresAtMillis = if (validExpiry > 0L) validExpiry else null
                                    )
                                    _uiState.update {
                                        it.copy(
                                            enteredToken = "",
                                            tokenError = null,
                                            statusBanner = if (teacherLabel.isNotBlank()) {
                                                "Dibuka oleh $teacherLabel"
                                            } else {
                                                "Dibuka jarak jauh via CasaOS"
                                            }
                                        )
                                    }
                                }
                            } else if (!config.isLocked && remote.locked && remote.updatedAtMillis > lastObservedRemoteLockAt) {
                                lastObservedRemoteLockAt = remote.updatedAtMillis
                                if (config.unlockSource == UnlockSource.ONLINE_CASAOS ||
                                    config.unlockSource == UnlockSource.QR_SCAN ||
                                    isExplicitRemoteLock
                                ) {
                                    cleanSecretMaterialsOnSessionEnd(config.activeTeacherId)
                                    repository.lockScreen()
                                    _uiState.update {
                                        it.copy(statusBanner = "Dikunci jarak jauh via CasaOS")
                                    }
                                    }
                                }
                            }
                        }
                    }

                    // Keep local classes, teachers, devices, TOTP secret & announcement synced with CasaOS.
                    // Always reload fresh config from DataStore (never pass stale snapshot from before fetchDeviceStatus)
                    // and flush immediately if any locally created teachers are awaiting upload.
                    val latestCfg = repository.getCurrentConfig()
                    if (syncRoster || latestCfg.pendingTeacherIds.isNotEmpty() || latestCfg.teachers.isEmpty()) {
                        syncAllWithServerInternal(latestCfg, forceMergeLocalToServer = false, silent = true)
                    }
                }
                is ApiResult.HttpError -> {
                    val errText = if (res.code == 401 || res.code == 403) {
                        "API Token Sekolah ditolak server (HTTP ${res.code}) · Periksa token di Server & Sistem"
                    } else {
                        "Server CasaOS merespons error HTTP ${res.code}"
                    }
                    _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE, syncErrorMessage = errText) }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.OFFLINE,
                            syncErrorMessage = "Server CasaOS tidak terjangkau · Cek Wi-Fi / internet"
                        )
                    }
                }
            }
        } else {
            refreshTeacherServerState()
        }
    }

    private suspend fun flushPendingAlertsIfAny(config: AppConfig) {
        if (config.casaOsApiToken.isBlank() || config.pendingAlerts.isEmpty()) return
        val pending = config.pendingAlerts
        val result = callAdminApiWithLanFallback(config) { url ->
            apiClient.sendAlerts(url, config.casaOsApiToken, pending)
        }
        if (result is ApiResult.Success) {
            repository.clearSyncedAlerts(pending.map { it.id }.toSet())
        }
    }

    private suspend fun reportOrQueueAlert(type: String, actorName: String, detail: String) {
        val event = repository.enqueueAlert(type = type, actorName = actorName, detail = detail)
        val cfg = repository.getCurrentConfig()
        if (cfg.casaOsApiToken.isNotBlank()) {
            val result = callAdminApiWithLanFallback(cfg) { url ->
                apiClient.sendAlerts(url, cfg.casaOsApiToken, listOf(event))
            }
            if (result is ApiResult.Success) {
                repository.clearSyncedAlerts(setOf(event.id))
            }
        }
    }

    private fun isSixDigitPairingCode(raw: String): Boolean {
        val clean = raw.trim()
        return clean.length == 6 && clean.all { it.isDigit() }
    }

    private suspend fun applySuccessfulPairingRedeem(
        cleanUrl: String,
        data: PairingRedeemResponse
    ) {
        repository.saveServerConnectionAndSnapshot(
            casaOsUrl = cleanUrl,
            casaOsApiToken = data.apiToken,
            totpSecret = data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
            totpPeriodSeconds = data.totpPeriodSeconds.takeIf { it in 60..3600 },
            botUsername = data.botUsername.takeIf { it.isNotBlank() },
            announcement = data.announcement.takeIf { it.isNotBlank() },
            classes = data.classes,
            teachers = data.teachers
        )
        repository.setAdminTodoDone("todo_deploy_casaos", true)
        if (data.botUsername.isNotBlank()) {
            repository.setAdminTodoDone("todo_telegram_bot", true)
        }
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.ONLINE,
                syncErrorMessage = null,
                lastSyncedAtMillis = System.currentTimeMillis(),
                pairingClasses = data.classes
            )
        }
    }

    /**
     * Parses QR pairing payload emitted by Web Admin CasaOS (`IFPPAIR|<url>|<6digit>`)
     * or a plain 6-digit pairing code, redeems the permanent API token, and immediately
     * syncs all teachers, classes, TOTP secret, and devices into DataStore.
     */
    fun redeemQrPairingPayload(rawQr: String, fallbackClassName: String = "") {
        val trimmed = rawQr.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val existingCfg = repository.getCurrentConfig()
            var targetUrl = existingCfg.casaOsUrl.ifBlank { DEFAULT_SCHOOL_SERVER_URL }
            var pairingCode = ""
            when {
                trimmed.startsWith("IFPPAIR|", ignoreCase = true) || trimmed.startsWith("IFP-PAIR|", ignoreCase = true) -> {
                    val parts = trimmed.split("|")
                    val candidateUrl = parts.getOrNull(1)?.trim().orEmpty()
                    if (candidateUrl.isNotBlank() && apiClient.isValidServerUrl(candidateUrl)) {
                        targetUrl = candidateUrl.trimEnd('/')
                    }
                    pairingCode = parts.getOrNull(2)?.filter { it.isDigit() }?.take(6).orEmpty()
                }
                isSixDigitPairingCode(trimmed) -> {
                    pairingCode = trimmed
                }
                else -> {
                    val match = Regex("pair=([0-9]{6})").find(trimmed)
                    if (match != null) {
                        pairingCode = match.groupValues[1]
                    }
                }
            }
            if (pairingCode.length != 6) {
                val msg = "QR tidak dikenali sebagai QR Pairing Web Admin · Buat kode di Dashboard Web Admin lalu scan ulang."
                _uiState.update {
                    it.copy(
                        pairingStatusMessage = msg,
                        connectionTestMessage = msg,
                        statusBanner = msg
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    isFetchingPairingClasses = true,
                    isTestingConnection = true,
                    pairingStatusMessage = "Menghubungkan ke $targetUrl...",
                    connectionTestMessage = "Menghubungkan ke $targetUrl..."
                )
            }
            when (
                val redeem = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = targetUrl)) { url ->
                    apiClient.redeemPairingCode(url, pairingCode, fallbackClassName.ifBlank { existingCfg.roomName })
                }
            ) {
                is ApiResult.Success -> {
                    applySuccessfulPairingRedeem(targetUrl, redeem.data)
                    val freshCfg = repository.getCurrentConfig()
                    syncAllWithServerInternal(freshCfg, forceMergeLocalToServer = false, silent = true)
                    val okMsg = "Terhubung via QR! ${redeem.data.teachers.size} guru & ${redeem.data.classes.size} kelas langsung sinkron dari Web CasaOS."
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            isTestingConnection = false,
                            pairingStatusMessage = okMsg,
                            connectionTestMessage = okMsg,
                            statusBanner = okMsg
                        )
                    }
                }
                is ApiResult.HttpError -> {
                    val errMsg = "QR / Kode Pairing 6 digit sudah kedaluwarsa (HTTP ${redeem.code}) · Tekan Buat Kode Baru di Web Admin lalu scan ulang."
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            isTestingConnection = false,
                            pairingStatusMessage = errMsg,
                            connectionTestMessage = errMsg,
                            statusBanner = errMsg
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    val errMsg = "Gagal menghubungi server $targetUrl: ${redeem.message}"
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            isTestingConnection = false,
                            pairingStatusMessage = errMsg,
                            connectionTestMessage = errMsg,
                            statusBanner = errMsg
                        )
                    }
                }
            }
        }
    }

    fun fetchClassesForPairing(url: String, apiToken: String) {
        viewModelScope.launch {
            val cleanUrl = url.trim().trimEnd('/').ifBlank { DEFAULT_SCHOOL_SERVER_URL }
            if (!apiClient.isValidServerUrl(cleanUrl)) {
                _uiState.update { it.copy(pairingStatusMessage = "URL harus diawali http:// atau https://") }
                return@launch
            }
            _uiState.update { it.copy(isFetchingPairingClasses = true, pairingStatusMessage = null) }
            val existingCfg = repository.getCurrentConfig()
            val trimmedInput = apiToken.trim()
            if (isSixDigitPairingCode(trimmedInput)) {
                when (
                    val redeem = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = cleanUrl)) { targetUrl ->
                        apiClient.redeemPairingCode(targetUrl, trimmedInput, "")
                    }
                ) {
                    is ApiResult.Success -> {
                        // Immediately persist permanent API Token, TOTP, classes & ALL teachers from server!
                        applySuccessfulPairingRedeem(cleanUrl, redeem.data)
                        val list = redeem.data.classes
                        val tCount = redeem.data.teachers.size
                        val msg = if (list.isNotEmpty()) {
                            "Terhubung! ${list.size} kelas & $tCount guru otomatis tersinkron dari CasaOS"
                        } else {
                            "Terhubung! $tCount guru tersinkron dari CasaOS · Ketik nama kelas baru"
                        }
                        _uiState.update {
                            it.copy(
                                isFetchingPairingClasses = false,
                                pairingClasses = list,
                                pairingStatusMessage = msg
                            )
                        }
                    }
                    is ApiResult.HttpError -> {
                        _uiState.update {
                            it.copy(
                                isFetchingPairingClasses = false,
                                pairingStatusMessage = "Kode Pairing 6 digit salah atau sudah kedaluwarsa · Buat kode baru di Web Admin atau ketik /pair di Bot Telegram"
                            )
                        }
                    }
                    is ApiResult.NetworkError -> {
                        _uiState.update {
                            it.copy(
                                isFetchingPairingClasses = false,
                                pairingStatusMessage = "Server CasaOS belum terjangkau (${redeem.message}) · Tetap bisa lanjut mode lokal"
                            )
                        }
                    }
                }
                return@launch
            }
            when (
                val res = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = cleanUrl)) { targetUrl ->
                    apiClient.fetchClasses(targetUrl, trimmedInput)
                }
            ) {
                is ApiResult.Success -> {
                    if (trimmedInput.isNotBlank()) {
                        repository.saveServerConnectionAndSnapshot(
                            casaOsUrl = cleanUrl,
                            casaOsApiToken = trimmedInput,
                            classes = res.data.classes
                        )
                        syncAllWithServerInternal(repository.getCurrentConfig(), forceMergeLocalToServer = false, silent = true)
                    }
                    val list = res.data.classes
                    val tCount = repository.getCurrentConfig().teachers.size
                    val msg = if (list.isNotEmpty()) {
                        "Terhubung! ${list.size} kelas & $tCount guru berhasil dimuat dari CasaOS"
                    } else {
                        "Terhubung ke CasaOS ($tCount guru) · Ketik nama kelas baru"
                    }
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            pairingClasses = list,
                            pairingStatusMessage = msg
                        )
                    }
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            pairingStatusMessage = "Kode Pairing / API Token ditolak (HTTP ${res.code}) · Buat kode 6 digit di Web Admin atau /pair di Telegram"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isFetchingPairingClasses = false,
                            pairingStatusMessage = "Server CasaOS belum terjangkau (${res.message}) · Tetap bisa lanjut mode lokal"
                        )
                    }
                }
            }
        }
    }

    fun completeSimpleSetup(
        role: AppRole,
        className: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        adminPin: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPairingSubmitting = true, pairingStatusMessage = null) }
            val existingCfg = repository.getCurrentConfig()

            // Security check: if an Admin PIN is already configured, verify it instead of silently overwriting it!
            if (existingCfg.adminPinHash.isNotBlank() && !repository.verifyAdminPin(adminPin)) {
                _uiState.update {
                    it.copy(
                        isPairingSubmitting = false,
                        pairingStatusMessage = "PIN Admin salah. Periksa kembali PIN Admin Anda."
                    )
                }
                return@launch
            }

            val cleanClass = className.trim().ifBlank { existingCfg.roomName.ifBlank { "Ruang IFP" } }
            val cleanUrl = casaOsUrl.trim().trimEnd('/').ifBlank { existingCfg.casaOsUrl.ifBlank { DEFAULT_SCHOOL_SERVER_URL } }
            var cleanToken = casaOsApiToken.trim().ifBlank { existingCfg.casaOsApiToken }

            var resolvedSecret = existingCfg.totpSecret
                .takeIf { TotpEngine.isValidSecret(it) }
                ?: _uiState.value.generatedPreviewSecret.ifBlank { TotpEngine.generateSecret() }
            var resolvedPeriod = existingCfg.totpPeriodSeconds.coerceIn(60, 3600)
            var resolvedBot = existingCfg.telegramBotUsername
            var syncedClasses = _uiState.value.pairingClasses
            var syncedTeachers = emptyList<TeacherEntry>()
            var resolvedRoom = cleanClass
            var pairedOnline = false

            if (cleanUrl.isNotBlank() && apiClient.isValidServerUrl(cleanUrl)) {
                if (isSixDigitPairingCode(cleanToken)) {
                    val redeemRes = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = cleanUrl)) { url ->
                        apiClient.redeemPairingCode(url, cleanToken, cleanClass)
                    }
                    when {
                        redeemRes is ApiResult.Success && redeemRes.data.ok -> {
                            val p = redeemRes.data
                            if (p.apiToken.isNotBlank()) cleanToken = p.apiToken
                            if (TotpEngine.isValidSecret(p.totpSecret)) resolvedSecret = p.totpSecret
                            if (p.totpPeriodSeconds >= 60) resolvedPeriod = p.totpPeriodSeconds
                            if (p.botUsername.isNotBlank()) resolvedBot = p.botUsername
                            if (p.roomName.isNotBlank()) resolvedRoom = p.roomName
                            if (p.classes.isNotEmpty()) syncedClasses = p.classes
                            if (p.teachers.isNotEmpty()) syncedTeachers = p.teachers
                            pairedOnline = true
                        }
                        redeemRes is ApiResult.HttpError -> {
                            if (existingCfg.casaOsApiToken.isNotBlank() && !isSixDigitPairingCode(existingCfg.casaOsApiToken)) {
                                val savedPairRes = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = cleanUrl)) { url ->
                                    apiClient.pairDevice(url, existingCfg.casaOsApiToken, cleanClass)
                                }
                                if (savedPairRes is ApiResult.Success && savedPairRes.data.paired) {
                                    val p = savedPairRes.data
                                    cleanToken = existingCfg.casaOsApiToken
                                    if (TotpEngine.isValidSecret(p.totpSecret)) resolvedSecret = p.totpSecret
                                    if (p.totpPeriodSeconds >= 60) resolvedPeriod = p.totpPeriodSeconds
                                    if (p.botUsername.isNotBlank()) resolvedBot = p.botUsername
                                    if (p.roomName.isNotBlank()) resolvedRoom = p.roomName
                                    if (p.classes.isNotEmpty()) syncedClasses = p.classes
                                    if (p.teachers.isNotEmpty()) syncedTeachers = p.teachers
                                    pairedOnline = true
                                } else {
                                    _uiState.update {
                                        it.copy(
                                            isPairingSubmitting = false,
                                            pairingStatusMessage = "Kode Pairing 6 digit tidak valid atau sudah kedaluwarsa · Buat kode baru di Web Admin atau /pair di Telegram"
                                        )
                                    }
                                    return@launch
                                }
                            } else {
                                _uiState.update {
                                    it.copy(
                                        isPairingSubmitting = false,
                                        pairingStatusMessage = "Kode Pairing 6 digit tidak valid atau sudah kedaluwarsa · Buat kode baru di Web Admin atau /pair di Telegram"
                                    )
                                }
                                return@launch
                            }
                        }
                    }
                } else {
                    val pairRes = callAdminApiWithLanFallback(existingCfg.copy(casaOsUrl = cleanUrl)) { url ->
                        apiClient.pairDevice(url, cleanToken, cleanClass)
                    }
                    when {
                        pairRes is ApiResult.Success && pairRes.data.paired -> {
                            val p = pairRes.data
                            if (TotpEngine.isValidSecret(p.totpSecret)) resolvedSecret = p.totpSecret
                            if (p.totpPeriodSeconds >= 60) resolvedPeriod = p.totpPeriodSeconds
                            if (p.botUsername.isNotBlank()) resolvedBot = p.botUsername
                            if (p.roomName.isNotBlank()) resolvedRoom = p.roomName
                            if (p.classes.isNotEmpty()) syncedClasses = p.classes
                            if (p.teachers.isNotEmpty()) syncedTeachers = p.teachers
                            pairedOnline = true
                        }
                        pairRes is ApiResult.HttpError && cleanToken.isNotBlank() -> {
                            _uiState.update {
                                it.copy(
                                    isPairingSubmitting = false,
                                    pairingStatusMessage = "API Token Sekolah ditolak server (HTTP ${pairRes.code}) · Gunakan Kode Pairing 6 digit dari Web Admin / Telegram /pair"
                                )
                            }
                            return@launch
                        }
                    }
                }
            }

            repository.completeInitialSetup(
                role = role,
                roomName = resolvedRoom,
                casaOsUrl = cleanUrl,
                casaOsApiToken = cleanToken,
                telegramBotUsername = resolvedBot,
                totpSecret = resolvedSecret,
                totpPeriodSeconds = resolvedPeriod,
                defaultSessionMinutes = existingCfg.defaultSessionMinutes.coerceAtLeast(0),
                adminPin = adminPin,
                syncedClasses = syncedClasses,
                syncedTeachers = syncedTeachers
            )
            _uiState.update {
                it.copy(
                    isPairingSubmitting = false,
                    pairingStatusMessage = null,
                    selectedTargetDeviceId = ConfigRepository.deriveDeviceIdFromClassName(resolvedRoom),
                    selectedUnlockDurationMinutes = existingCfg.defaultSessionMinutes.coerceAtLeast(0),
                    statusBanner = when {
                        role == AppRole.IFP && pairedOnline -> "Panel $resolvedRoom tersinkron dengan server CasaOS"
                        role == AppRole.IFP -> "Panel $resolvedRoom siap digunakan (mode lokal)"
                        else -> "Mode Guru aktif"
                    }
                )
            }
        }
    }

    fun addClassRoom(name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch {
            val id = ConfigRepository.deriveDeviceIdFromClassName(cleanName)
            val entry = ClassRoomEntry(id = id, name = cleanName)
            repository.upsertClassRoom(entry)
            val cfg = repository.getCurrentConfig()
            val note = if (cfg.casaOsApiToken.isBlank()) {
                _uiState.update {
                    it.copy(syncErrorMessage = "API Token Sekolah belum diisi · Kelas baru belum terkirim ke Web CasaOS.")
                }
                "tersimpan lokal · isi API Token di Server & Sistem agar sinkron ke Web"
            } else {
                when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertClass(url, cfg.casaOsApiToken, entry) }) {
                    is ApiResult.Success -> {
                        repository.replaceClassRoomsCache(res.data.classes)
                        _uiState.update { it.copy(connectionState = ConnectionState.ONLINE, syncErrorMessage = null) }
                        "tersinkron ke Web CasaOS"
                    }
                    is ApiResult.HttpError -> {
                        val msg = "API Token ditolak server (HTTP ${res.code})"
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE, syncErrorMessage = msg) }
                        "tersimpan lokal · $msg"
                    }
                    is ApiResult.NetworkError -> {
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                        "tersimpan lokal · server CasaOS offline"
                    }
                }
            }
            _uiState.update { it.copy(statusBanner = "Kelas $cleanName ditambahkan ($note)") }
        }
    }

    fun deleteClassRoom(entry: ClassRoomEntry) {
        viewModelScope.launch {
            repository.removeClassRoom(entry.id)
            val cfg = repository.getCurrentConfig()
            val note = if (cfg.casaOsApiToken.isNotBlank()) {
                when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.deleteClass(url, cfg.casaOsApiToken, entry.id) }) {
                    is ApiResult.Success -> {
                        repository.replaceClassRoomsCache(res.data.classes)
                        " · tersinkron ke Web"
                    }
                    is ApiResult.HttpError -> " · gagal hapus di Web (HTTP ${res.code})"
                    is ApiResult.NetworkError -> " · hapus lokal (server offline)"
                }
            } else {
                " · hapus lokal (API Token belum diisi)"
            }
            _uiState.update { it.copy(statusBanner = "Kelas ${entry.name} dihapus$note") }
        }
    }

    fun selectActiveClassRoom(entry: ClassRoomEntry) {
        viewModelScope.launch {
            repository.selectActiveClassRoom(entry)
            val cfg = repository.getCurrentConfig()
            if (cfg.casaOsApiToken.isNotBlank()) {
                val pairRes = callAdminApiWithLanFallback(cfg) { url ->
                    apiClient.pairDevice(url, cfg.casaOsApiToken, entry.name)
                }
                if (pairRes is ApiResult.Success) {
                    repository.applyServerSyncSnapshot(
                        totpSecret = pairRes.data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
                        totpPeriodSeconds = pairRes.data.totpPeriodSeconds.takeIf { it in 60..3600 },
                        botUsername = pairRes.data.botUsername
                    )
                }
            }
            _uiState.update {
                it.copy(
                    selectedTargetDeviceId = entry.id,
                    statusBanner = "Panel disandingkan ke ${entry.name}"
                )
            }
        }
    }

    fun syncClassesFromServer() {
        syncAllWithServer(forceMergeLocalToServer = false, silent = false)
    }

    fun importClassesFromUri(uri: Uri) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        XlsxSpreadsheetParser.parseClassNames(stream)
                    }.orEmpty()
                }
            }
            val names = parsed.getOrElse { err ->
                _uiState.update { it.copy(statusBanner = "Gagal membaca Excel kelas: ${err.message ?: "format tidak dikenali"}") }
                return@launch
            }
            if (names.isEmpty()) {
                _uiState.update { it.copy(statusBanner = "File Excel tidak berisi data kelas") }
                return@launch
            }
            val entries = names.map { name ->
                ClassRoomEntry(id = ConfigRepository.deriveDeviceIdFromClassName(name), name = name)
            }
            val count = repository.upsertClassRoomsBulk(entries)
            val cfg = repository.getCurrentConfig()
            var synced = 0
            var authErrorCode: Int? = null
            if (cfg.casaOsApiToken.isNotBlank()) {
                entries.forEach { entry ->
                    when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertClass(url, cfg.casaOsApiToken, entry) }) {
                        is ApiResult.Success -> synced++
                        is ApiResult.HttpError -> authErrorCode = res.code
                        is ApiResult.NetworkError -> Unit
                    }
                }
            }
            val note = when {
                cfg.casaOsApiToken.isBlank() -> " · tersimpan lokal (isi API Token di Server & Sistem agar sinkron ke Web)"
                authErrorCode != null -> " · gagal kirim ke Web (HTTP $authErrorCode, cek API Token)"
                else -> " · $synced tersinkron ke Web CasaOS"
            }
            _uiState.update { it.copy(statusBanner = "Berhasil impor $count kelas dari Excel$note") }
        }
    }

    fun importTeachersFromUri(uri: Uri) {
        viewModelScope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                        XlsxSpreadsheetParser.parseTeachers(stream)
                    }.orEmpty()
                }
            }
            val rows = parsed.getOrElse { err ->
                _uiState.update { it.copy(statusBanner = "Gagal membaca Excel guru: ${err.message ?: "format tidak dikenali"}") }
                return@launch
            }
            if (rows.isEmpty()) {
                _uiState.update { it.copy(statusBanner = "File Excel tidak berisi data guru") }
                return@launch
            }
            val summaryLines = mutableListOf<String>()
            val entries = rows.map { row ->
                val token = row.rawSixDigitToken ?: TeacherTokenHasher.generateSixDigitToken()
                val hashed = TeacherTokenHasher.hashToken(token)
                val username = row.username.ifBlank { ConfigRepository.deriveUsernameFromName(row.name) }
                summaryLines.add("${row.name} (@$username): $token")
                TeacherEntry(
                    id = "t_${UUID.randomUUID().toString().take(8)}",
                    name = row.name,
                    username = username,
                    telegramUserId = row.telegramUserId,
                    tokenSalt = hashed.saltHex,
                    tokenHash = hashed.hashHex,
                    active = true,
                    expiresAtMillis = 0L
                )
            }
            teacherMutationEpoch.incrementAndGet()
            val count = repository.upsertTeachersBulk(entries, markPending = true)
            val cfg = repository.getCurrentConfig()
            var synced = 0
            val confirmedIds = mutableSetOf<String>()
            var authErrorCode: Int? = null
            if (cfg.casaOsApiToken.isNotBlank()) {
                entries.forEach { entry ->
                    when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertTeacher(url, cfg.casaOsApiToken, entry) }) {
                        is ApiResult.Success -> {
                            synced++
                            confirmedIds.add(entry.id)
                        }
                        is ApiResult.HttpError -> authErrorCode = res.code
                        is ApiResult.NetworkError -> Unit
                    }
                }
                if (confirmedIds.isNotEmpty()) {
                    repository.clearPendingTeacherIds(confirmedIds)
                }
            }
            val note = when {
                cfg.casaOsApiToken.isBlank() -> " (tersimpan di APK · isi API Token agar otomatis terkirim ke Web)"
                authErrorCode != null -> " (tersimpan di APK · gagal kirim ke Web HTTP $authErrorCode, cek API Token)"
                synced < entries.size -> " · $synced/${entries.size} terkirim ke Web (sisanya otomatis disinkron saat online)"
                else -> " · $synced tersinkron permanen ke Web CasaOS"
            }
            _uiState.update {
                it.copy(
                    importedTeacherSummary = summaryLines.joinToString("\n"),
                    statusBanner = "Berhasil impor $count guru dari Excel$note"
                )
            }
        }
    }

    fun dismissImportedTeacherSummary() {
        _uiState.update { it.copy(importedTeacherSummary = null) }
    }

    fun clearTeacherLoginError() {
        _uiState.update { it.copy(teacherLoginError = null) }
    }

    private fun effectiveTeacherToken(cfg: AppConfig): String =
        cfg.teacherSessionToken.ifBlank { cfg.casaOsApiToken }

    private fun teacherServerCandidates(cfg: AppConfig): List<String> {
        val primary = cfg.casaOsUrl.trim().trimEnd('/').ifBlank { DEFAULT_SCHOOL_SERVER_URL }
        return when {
            primary.equals(DEFAULT_SCHOOL_SERVER_URL, ignoreCase = true) ->
                listOf(primary, DEFAULT_LAN_FALLBACK_URL)
            primary.equals(DEFAULT_LAN_FALLBACK_URL, ignoreCase = true) ->
                listOf(primary, DEFAULT_SCHOOL_SERVER_URL)
            else ->
                listOf(primary, DEFAULT_LAN_FALLBACK_URL, DEFAULT_SCHOOL_SERVER_URL).distinct()
        }
    }

    private suspend fun <T> callTeacherApiWithLanFallback(
        cfg: AppConfig,
        block: suspend (baseUrl: String, bearerToken: String) -> ApiResult<T>
    ): ApiResult<T> {
        val token = effectiveTeacherToken(cfg)
        val urls = teacherServerCandidates(cfg)
        var lastResult: ApiResult<T> = ApiResult.NetworkError("Server belum diatur")
        for (url in urls) {
            val res = block(url, token)
            if (!shouldFallbackToNextServer(res)) return res
            lastResult = res
        }
        return lastResult
    }

    fun loginAsTeacher(usernameOrName: String, passwordOrToken: String, rememberMe: Boolean = true) {
        val cleanUser = usernameOrName.trim().removePrefix("@")
        val cleanPass = passwordOrToken.trim()
        if (cleanUser.isBlank() || cleanPass.isBlank()) {
            _uiState.update { it.copy(teacherLoginError = "Masukkan username dan password/token guru") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoggingInTeacher = true, teacherLoginError = null) }
            val cfg = repository.getCurrentConfig()

            // 1. Try School Server Online Auth (ifp.adminbkc.web.id -> auto LAN 192.168.30.2:8788 fallback)
            val res = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.teacherLogin(url, token, cleanUser, cleanPass)
            }
            if (res is ApiResult.Success && res.data.authenticated) {
                val data = res.data
                repository.saveTeacherLoginSession(
                    teacherName = data.teacherName.ifBlank { cleanUser },
                    username = data.username.ifBlank { ConfigRepository.deriveUsernameFromName(cleanUser) },
                    rememberMe = rememberMe,
                    sessionToken = data.sessionToken,
                    syncedBotUsername = data.botUsername,
                    syncedTotpSecret = data.totpSecret,
                    syncedTotpPeriodSeconds = data.totpPeriodSeconds,
                    syncedClasses = data.classes,
                    syncedTeachers = data.teachers
                )
                _uiState.update {
                    it.copy(
                        isLoggingInTeacher = false,
                        teacherLoginError = null,
                        connectionState = ConnectionState.ONLINE,
                        statusBanner = "Selamat datang, ${data.teacherName.ifBlank { cleanUser }}"
                    )
                }
                refreshTeacherServerState()
                return@launch
            }
            if (res is ApiResult.HttpError && res.code == 429) {
                _uiState.update {
                    it.copy(
                        isLoggingInTeacher = false,
                        teacherLoginError = "Terlalu banyak percobaan login. Tunggu 1 menit lalu coba lagi."
                    )
                }
                return@launch
            }

            // 2. Offline / Local Teacher Roster Authentication (works even without Wi-Fi or server)
            val localMatch = repository.verifyOfflineTeacherLogin(cleanUser, cleanPass)
            if (localMatch != null) {
                repository.saveTeacherLoginSession(
                    teacherName = localMatch.name,
                    username = localMatch.username.ifBlank { ConfigRepository.deriveUsernameFromName(localMatch.name) },
                    rememberMe = rememberMe
                )
                _uiState.update {
                    it.copy(
                        isLoggingInTeacher = false,
                        teacherLoginError = null,
                        statusBanner = "Selamat datang, ${localMatch.name}"
                    )
                }
                return@launch
            }

            val hint = if (cfg.teachers.isEmpty() && cfg.casaOsUrl.isBlank()) {
                "Belum ada data guru terdaftar. Tambahkan guru atau impor Excel (.xlsx) di Menu Admin."
            } else {
                "Username atau password/token guru tidak cocok."
            }
            _uiState.update {
                it.copy(
                    isLoggingInTeacher = false,
                    teacherLoginError = hint
                )
            }
        }
    }

    fun logoutTeacherMode() {
        viewModelScope.launch {
            repository.logoutToRoleSelector()
            _uiState.update {
                it.copy(
                    showAdminSettings = false,
                    showAdminPinDialog = false,
                    statusBanner = "Berhasil keluar dari Mode Guru"
                )
            }
        }
    }

    fun setLockOnScreenOff(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLockOnScreenOff(enabled)
            _uiState.update {
                it.copy(
                    statusBanner = if (enabled) {
                        "Auto-kunci saat layar mati diaktifkan"
                    } else {
                        "Auto-kunci saat layar mati dimatikan"
                    }
                )
            }
        }
    }

    fun lockAllPanelsEmergency() {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            repository.lockScreen()
            var note = "Panel lokal dikunci"
            if (cfg.casaOsApiToken.isNotBlank()) {
                when (
                    val res = callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.lockAllDevices(url, cfg.casaOsApiToken)
                    }
                ) {
                    is ApiResult.Success -> {
                        note = "Semua panel (${res.data.lockedCount}) berhasil dikunci via CasaOS"
                        refreshTeacherServerState()
                    }
                    else -> {
                        note = "Panel lokal dikunci (CasaOS offline)"
                    }
                }
            }
            _uiState.update { it.copy(statusBanner = note) }
        }
    }

    fun createEmergencyGuestToken(durationMinutes: Int = 120) {
        val safeMins = durationMinutes.coerceIn(15, 10080)
        val suffix = (100..999).random()
        val label = when {
            safeMins < 60 -> "Darurat ${safeMins}m"
            safeMins == 60 -> "Darurat 1 Jam"
            safeMins < 1440 -> "Darurat ${safeMins / 60} Jam"
            else -> "Darurat ${safeMins / 1440} Hari"
        }
        addTeacherWithToken(
            name = label,
            username = "darurat$suffix",
            telegramUserId = "",
            guestMinutes = safeMins
        )
    }

    fun toggleAdminTodo(todoId: String) {
        viewModelScope.launch {
            repository.toggleAdminTodo(todoId)
        }
    }

    fun addAdminTodo(title: String) {
        val clean = title.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            repository.addAdminTodo(title = clean)
            _uiState.update { it.copy(statusBanner = "To-Do ditambahkan") }
        }
    }

    fun deleteAdminTodo(todoId: String) {
        viewModelScope.launch {
            repository.deleteAdminTodo(todoId)
        }
    }

    fun markAdminTodoDone(todoId: String) {
        viewModelScope.launch {
            repository.setAdminTodoDone(todoId, true)
        }
    }

    fun changeAdminPinQuick(newPin: String) {
        val clean = newPin.filter { it.isDigit() }
        if (clean.length < 4) {
            _uiState.update { it.copy(statusBanner = "PIN Admin minimal 4 angka") }
            return
        }
        if (clean == "1234") {
            _uiState.update { it.copy(statusBanner = "Gunakan PIN selain 1234 agar lebih aman") }
            return
        }
        viewModelScope.launch {
            repository.changeAdminPin(clean)
            _uiState.update { it.copy(statusBanner = "PIN Admin berhasil diganti & To-Do selesai") }
        }
    }

    fun cleanDummyTeachersQuick() {
        viewModelScope.launch {
            teacherMutationEpoch.incrementAndGet()
            val removedIds = repository.removeDummyTeachers()
            val cfg = repository.getCurrentConfig()
            if (removedIds.isNotEmpty() && cfg.casaOsApiToken.isNotBlank()) {
                removedIds.forEach { id ->
                    callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.deleteTeacher(url, cfg.casaOsApiToken, id)
                    }
                }
            }
            val msg = if (removedIds.isNotEmpty()) {
                "${removedIds.size} akun guru dummy dihapus · Silakan tambah/impor guru asli"
            } else {
                "Akun guru dummy sudah bersih"
            }
            _uiState.update { it.copy(statusBanner = msg) }
        }
    }

    fun onDigitPressed(digit: String) {
        val current = _uiState.value
        if (current.isVerifyingToken || current.cooldownRemainingSeconds > 0) return
        if (current.enteredToken.length >= 6) return

        val updated = current.enteredToken + digit
        _uiState.update { it.copy(enteredToken = updated, tokenError = null) }
        if (updated.length == 6) {
            verifyAndUnlockToken(updated)
        }
    }

    fun onBackspacePressed() {
        val current = _uiState.value
        if (current.isVerifyingToken || current.enteredToken.isEmpty()) return
        _uiState.update {
            it.copy(enteredToken = it.enteredToken.dropLast(1), tokenError = null)
        }
    }

    fun onClearPressed() {
        if (_uiState.value.isVerifyingToken) return
        _uiState.update { it.copy(enteredToken = "", tokenError = null) }
    }

    fun isRfidLockScreenActive(): Boolean {
        val s = _uiState.value
        return s.isLoaded &&
            s.config.isSetupComplete &&
            s.config.isLocked &&
            !s.config.isMaintenancePausedNow(s.currentTimeMillis) &&
            !s.showAdminSettings &&
            !s.showAdminPinDialog
    }

    fun onRfidCardTapped(rawUid: String) {
        val current = _uiState.value
        if (!isRfidLockScreenActive() || current.isVerifyingToken || current.cooldownRemainingSeconds > 0) return
        val normalizedUid = TeacherTokenHasher.normalizeRfidUid(rawUid)
        if (normalizedUid.isEmpty()) return

        viewModelScope.launch {
            val cfg = _uiState.value.config
            _uiState.update { it.copy(isVerifyingToken = true, tokenError = null, enteredToken = "") }

            // 1. Try CasaOS Online RFID verification first (instant Telegram log & live dashboard sync)
            if (cfg.casaOsUrl.isNotBlank()) {
                when (
                    val res = callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.verifyRfid(
                            baseUrl = url,
                            apiToken = cfg.casaOsApiToken,
                            deviceId = cfg.deviceId,
                            roomName = cfg.roomName,
                            rfidUid = normalizedUid,
                            durationMinutes = cfg.defaultSessionMinutes
                        )
                    }
                ) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(connectionState = ConnectionState.ONLINE) }
                        if (res.data.unlocked) {
                            val teacherName = res.data.teacherName.orEmpty()
                            val teacherId = res.data.teacherId?.trim()?.takeIf { it.isNotBlank() }
                                ?: cfg.teachers.firstOrNull {
                                    teacherName.isNotBlank() && it.name.equals(teacherName, ignoreCase = true)
                                }?.id.orEmpty()
                            repository.unlockScreen(
                                durationMinutes = cfg.defaultSessionMinutes,
                                source = UnlockSource.RFID_CARD,
                                teacherName = teacherName,
                                teacherId = teacherId,
                                customExpiresAtMillis = if (res.data.expiresAtMillis > 0L) res.data.expiresAtMillis else null
                            )
                            _uiState.update {
                                it.copy(
                                    enteredToken = "",
                                    isVerifyingToken = false,
                                    tokenError = null,
                                    statusBanner = if (teacherName.isNotBlank()) {
                                        "Kartu RFID diterima · Selamat mengajar, $teacherName"
                                    } else {
                                        "Layar terbuka via Kartu RFID"
                                    }
                                )
                            }
                            return@launch
                        }
                    }
                    is ApiResult.HttpError, is ApiResult.NetworkError -> {
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                    }
                }
            }

            // 2. Offline Teacher RFID Cache verification (works 100% offline even without school Wi-Fi!)
            val matchedTeacher = repository.verifyOfflineTeacherRfid(normalizedUid)
            if (matchedTeacher != null) {
                repository.unlockScreen(
                    durationMinutes = cfg.defaultSessionMinutes,
                    source = UnlockSource.RFID_CARD,
                    teacherName = matchedTeacher.name,
                    teacherId = matchedTeacher.id
                )
                reportOrQueueAlert(
                    type = "SCREEN_UNLOCKED",
                    actorName = matchedTeacher.name,
                    detail = "Dibuka menggunakan Kartu RFID (${matchedTeacher.name}) saat mode lokal/offline."
                )
                _uiState.update {
                    it.copy(
                        enteredToken = "",
                        isVerifyingToken = false,
                        tokenError = null,
                        statusBanner = "Kartu RFID diterima · Selamat mengajar, ${matchedTeacher.name}"
                    )
                }
                return@launch
            }

            // 3. Unregistered RFID card -> notify clearly without crashing
            val triggeredCooldown = repository.recordFailedAttempt()
            val afterCfg = repository.getCurrentConfig()
            val attemptsCount = afterCfg.failedAttempts
            if (triggeredCooldown) {
                reportOrQueueAlert(
                    type = "WRONG_TOKEN_LIMIT",
                    actorName = "Kartu RFID Tidak Terdaftar",
                    detail = "🚨 5x tap kartu RFID tidak terdaftar di ${cfg.roomName}. Layar dibekukan 30 detik."
                )
            }
            _uiState.update {
                it.copy(
                    enteredToken = "",
                    isVerifyingToken = false,
                    tokenError = if (triggeredCooldown) {
                        "Terlalu banyak tap tidak dikenal. Tunggu 30 detik."
                    } else {
                        "Kartu RFID belum terdaftar di Web Admin ($attemptsCount/5)"
                    }
                )
            }
        }
    }

    private fun verifyAndUnlockToken(candidateCode: String) {
        viewModelScope.launch {
            val cfg = _uiState.value.config
            _uiState.update { it.copy(isVerifyingToken = true, tokenError = null) }

            // 1. Try CasaOS Online verification first if configured (with auto LAN fallback)
            if (cfg.casaOsUrl.isNotBlank()) {
                when (
                    val res = callAdminApiWithLanFallback(cfg) { url ->
                        apiClient.verifyToken(
                            baseUrl = url,
                            apiToken = cfg.casaOsApiToken,
                            deviceId = cfg.deviceId,
                            roomName = cfg.roomName,
                            token = candidateCode,
                            durationMinutes = cfg.defaultSessionMinutes
                        )
                    }
                ) {
                    is ApiResult.Success -> {
                        _uiState.update { it.copy(connectionState = ConnectionState.ONLINE) }
                        if (res.data.unlocked) {
                            val teacherName = res.data.teacherName.orEmpty()
                            val teacherId = res.data.teacherId?.trim()?.takeIf { it.isNotBlank() }
                                ?: cfg.teachers.firstOrNull {
                                    teacherName.isNotBlank() && it.name.equals(teacherName, ignoreCase = true)
                                }?.id.orEmpty()
                            repository.unlockScreen(
                                durationMinutes = cfg.defaultSessionMinutes,
                                source = UnlockSource.ONLINE_CASAOS,
                                teacherName = teacherName,
                                teacherId = teacherId,
                                customExpiresAtMillis = if (res.data.expiresAtMillis > 0L) res.data.expiresAtMillis else null
                            )
                            _uiState.update {
                                it.copy(
                                    enteredToken = "",
                                    isVerifyingToken = false,
                                    tokenError = null,
                                    statusBanner = if (teacherName.isNotBlank()) {
                                        "Selamat mengajar, $teacherName"
                                    } else {
                                        "Terbuka via CasaOS Online"
                                    }
                                )
                            }
                            return@launch
                        }
                    }
                    is ApiResult.HttpError, is ApiResult.NetworkError -> {
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                    }
                }
            }

            // 2. Offline Teacher Roster Cache verification (personal teacher tokens issued by admin)
            val matchedTeacher = repository.verifyOfflineTeacherToken(candidateCode)
            if (matchedTeacher != null) {
                repository.unlockScreen(
                    durationMinutes = cfg.defaultSessionMinutes,
                    source = UnlockSource.TEACHER_TOKEN_OFFLINE,
                    teacherName = matchedTeacher.name,
                    teacherId = matchedTeacher.id
                )
                reportOrQueueAlert(
                    type = "SCREEN_UNLOCKED",
                    actorName = matchedTeacher.name,
                    detail = "Dibuka menggunakan token guru (${matchedTeacher.name}) saat mode lokal/offline."
                )
                _uiState.update {
                    it.copy(
                        enteredToken = "",
                        isVerifyingToken = false,
                        tokenError = null,
                        statusBanner = "Selamat mengajar, ${matchedTeacher.name}"
                    )
                }
                return@launch
            }

            // 3. Offline TOTP fallback verification
            val validTotp = TotpEngine.verifyCode(
                base32Secret = cfg.totpSecret,
                candidateCode = candidateCode,
                periodSeconds = cfg.totpPeriodSeconds,
                driftWindowSteps = 1
            )
            if (validTotp) {
                repository.unlockScreen(
                    durationMinutes = cfg.defaultSessionMinutes,
                    source = UnlockSource.OFFLINE_TOTP,
                    teacherName = "Token Dinamis"
                )
                reportOrQueueAlert(
                    type = "SCREEN_UNLOCKED",
                    actorName = "Token Offline TOTP",
                    detail = "Dibuka menggunakan Token Dinamis Offline."
                )
                _uiState.update {
                    it.copy(
                        enteredToken = "",
                        isVerifyingToken = false,
                        tokenError = null,
                        statusBanner = "Terbuka via Token Offline"
                    )
                }
                return@launch
            }

            // 4. Invalid token -> record attempt, trigger student tamper warning popup, cooldown & Telegram alert!
            val triggeredCooldown = repository.recordFailedAttempt()
            val afterCfg = repository.getCurrentConfig()
            val attemptsCount = afterCfg.failedAttempts
            val remainingLeft = (5 - attemptsCount).coerceAtLeast(0)

            if (triggeredCooldown) {
                reportOrQueueAlert(
                    type = "WRONG_TOKEN_LIMIT",
                    actorName = "Diduga Siswa / Tidak Dikenal",
                    detail = "🚨 5x percobaan token salah di ${cfg.roomName}. Pop-up peringatan keras ditampilkan & layar dibekukan 30 detik."
                )
            } else if (attemptsCount == 3) {
                reportOrQueueAlert(
                    type = "STUDENT_TAMPER_WARNING",
                    actorName = "Diduga Siswa / Tidak Dikenal",
                    detail = "⚠️ 3x percobaan token salah berturut-turut di ${cfg.roomName}. Peringatan telah ditampilkan di layar IFP."
                )
            }

            val warningPopup = when {
                triggeredCooldown || afterCfg.cooldownUntilMillis > System.currentTimeMillis() -> TamperWarningState(
                    title = "PERINGATAN KERAS! Akses Diblokir",
                    message = "Terdeteksi 5x percobaan token salah! Layar IFP hanya boleh dibuka oleh Bapak/Ibu Guru. Kejadian ini telah dilaporkan otomatis ke Telegram Admin IT SMK Bhakti Kencana Ciawi.",
                    isSevere = true,
                    remainingAttempts = 0
                )
                attemptsCount >= 2 -> TamperWarningState(
                    title = "PERINGATAN! Jangan Iseng di Layar IFP",
                    message = "Token yang dimasukkan salah ($attemptsCount kali). Layar IFP kelas hanya khusus untuk Bapak/Ibu Guru. Percobaan berulang akan mengunci layar dan mengirim laporan otomatis ke Admin IT & Guru Piket.",
                    isSevere = attemptsCount >= 4,
                    remainingAttempts = remainingLeft
                )
                else -> null
            }

            val errorMsg = if (triggeredCooldown || afterCfg.cooldownUntilMillis > System.currentTimeMillis()) {
                "Terlalu banyak percobaan salah. Tunggu 30 detik."
            } else {
                val left = (5 - afterCfg.failedAttempts).coerceAtLeast(1)
                "Token salah ($left percobaan tersisa)"
            }
            _uiState.update {
                it.copy(
                    enteredToken = "",
                    isVerifyingToken = false,
                    tokenError = errorMsg,
                    tamperWarning = warningPopup ?: it.tamperWarning
                )
            }
        }
    }

    fun dismissTamperWarning() {
        _uiState.update { it.copy(tamperWarning = null) }
    }

    fun lockIfpScreen(notifyServer: Boolean = true, reason: String = "Layar dikunci") {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val previousTeacher = cfg.activeTeacherName
            val previousTeacherId = cfg.activeTeacherId
            val cleanedSecrets = cleanSecretMaterialsOnSessionEnd(previousTeacherId)
            repository.lockScreen(pendingServerSync = notifyServer)
            val finalBanner = if (cleanedSecrets > 0) {
                "$reason · $cleanedSecrets file rahasia otomatis dibersihkan"
            } else {
                reason
            }
            _uiState.update {
                it.copy(
                    enteredToken = "",
                    tokenError = null,
                    statusBanner = finalBanner
                )
            }
            if (notifyServer && cfg.casaOsApiToken.isNotBlank()) {
                val res = callAdminApiWithLanFallback(cfg) { url ->
                    apiClient.remoteLock(
                        baseUrl = url,
                        apiToken = cfg.casaOsApiToken,
                        deviceId = cfg.deviceId,
                        roomName = cfg.roomName,
                        reason = "ifp_manual_lock"
                    )
                }
                if (res is ApiResult.Success) {
                    repository.clearPendingServerLockSync()
                } else {
                    repository.enqueueAlert(
                        type = "SCREEN_LOCKED",
                        actorName = previousTeacher.ifBlank { "Sistem" },
                        detail = reason
                    )
                }
            }
        }
    }

    private suspend fun cleanSecretMaterialsOnSessionEnd(teacherId: String): Int {
        if (teacherId.isBlank()) return 0
        val appContext = getApplication<Application>()
        val items = _uiState.value.teacherMaterials
        val removed = TeacherMaterialManager.cleanSecretMaterials(appContext, teacherId, items)
        lastLoadedMaterialsTeacherId = ""
        _uiState.update {
            it.copy(
                teacherFolders = emptyList(),
                teacherMaterials = emptyList(),
                teacherMaterialError = null,
                cachedMaterialIds = emptySet(),
                recentMaterialIds = emptyList(),
                teacherStorageUsedBytes = 0L
            )
        }
        return removed
    }

    fun refreshActiveTeacherMaterials(silent: Boolean = false) {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val teacherId = cfg.activeTeacherId.trim()
            if (teacherId.isBlank()) {
                _uiState.update {
                    it.copy(
                        isLoadingTeacherMaterials = false,
                        teacherFolders = emptyList(),
                        teacherMaterials = emptyList(),
                        teacherMaterialError = null
                    )
                }
                return@launch
            }
            if (!silent) {
                _uiState.update { it.copy(isLoadingTeacherMaterials = true, teacherMaterialError = null) }
            }
            val appContext = getApplication<Application>()
            when (
                val res = callAdminApiWithLanFallback(cfg) { url ->
                    apiClient.fetchIfpTeacherMaterials(url, cfg.casaOsApiToken, teacherId)
                }
            ) {
                is ApiResult.Success -> {
                    val data = res.data
                    TeacherMaterialManager.pruneDeletedMaterials(appContext, teacherId, data.items)
                    val cachedIds = TeacherMaterialManager.getCachedMaterialIds(appContext, teacherId, data.items)
                    val recentIds = TeacherMaterialManager.getRecentMaterialIds(appContext, teacherId)
                    val folders = data.folders.ifEmpty { listOf(TeacherFolderDto(id = "f_umum", name = "Umum")) }
                    _uiState.update {
                        it.copy(
                            isLoadingTeacherMaterials = false,
                            teacherMaterialError = null,
                            teacherFolders = folders,
                            teacherMaterials = data.items,
                            cachedMaterialIds = cachedIds,
                            recentMaterialIds = recentIds,
                            teacherStorageUsedBytes = data.usedBytes,
                            teacherStorageQuotaBytes = data.quotaBytes.coerceAtLeast(1L)
                        )
                    }
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isLoadingTeacherMaterials = false,
                            teacherMaterialError = "Gagal memuat materi dari server (HTTP ${res.code})"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isLoadingTeacherMaterials = false,
                            teacherMaterialError = "Server CasaOS offline · Materi offline tetap tersedia jika sebelumnya sudah dibuka."
                        )
                    }
                }
            }
        }
    }

    fun openTeacherMaterial(item: TeacherMaterialItemDto) {
        if (_uiState.value.isOpeningMaterial) return
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val teacherId = cfg.activeTeacherId.trim()
            if (teacherId.isBlank()) return@launch
            val appContext = getApplication<Application>()
            val alreadyCached = TeacherMaterialManager.isCachedOffline(appContext, teacherId, item)
            _uiState.update {
                it.copy(
                    isOpeningMaterial = true,
                    openingMaterialTitle = item.title.ifBlank { item.fileName },
                    openingMaterialBadge = when {
                        item.kind == "link" -> "TAUTAN"
                        alreadyCached -> "OFFLINE"
                        else -> "MENGUNDUH"
                    }
                )
            }
            val result = TeacherMaterialManager.downloadAndOpenMaterial(
                context = appContext,
                teacherId = teacherId,
                item = item,
                serverBaseUrls = teacherServerCandidates(cfg),
                apiToken = cfg.casaOsApiToken
            )
            val cachedIds = TeacherMaterialManager.getCachedMaterialIds(appContext, teacherId, _uiState.value.teacherMaterials)
            val recentIds = TeacherMaterialManager.getRecentMaterialIds(appContext, teacherId)
            _uiState.update {
                it.copy(
                    isOpeningMaterial = false,
                    openingMaterialTitle = "",
                    cachedMaterialIds = cachedIds,
                    recentMaterialIds = recentIds,
                    statusBanner = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> err.message ?: "Gagal membuka materi" }
                    )
                )
            }
        }
    }

    fun saveTeacherMaterialToIfpFiles(item: TeacherMaterialItemDto) {
        if (_uiState.value.isOpeningMaterial) return
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val teacherId = cfg.activeTeacherId.trim()
            if (teacherId.isBlank()) return@launch
            val appContext = getApplication<Application>()
            val folderName = _uiState.value.teacherFolders
                .firstOrNull { it.id == item.folderId }
                ?.name
                ?: "Umum"
            _uiState.update {
                it.copy(
                    isOpeningMaterial = true,
                    openingMaterialTitle = item.title.ifBlank { item.fileName },
                    openingMaterialBadge = "SIMPAN BERKAS"
                )
            }
            val result = TeacherMaterialManager.saveMaterialToIfpDownloads(
                context = appContext,
                teacherId = teacherId,
                folderName = folderName,
                item = item,
                serverBaseUrls = teacherServerCandidates(cfg),
                apiToken = cfg.casaOsApiToken
            )
            val cachedIds = TeacherMaterialManager.getCachedMaterialIds(appContext, teacherId, _uiState.value.teacherMaterials)
            _uiState.update {
                it.copy(
                    isOpeningMaterial = false,
                    openingMaterialTitle = "",
                    cachedMaterialIds = cachedIds,
                    statusBanner = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> err.message ?: "Gagal menyimpan ke Berkas IFP" }
                    )
                )
            }
        }
    }

    fun extendCurrentSession(extraMinutes: Int) {
        viewModelScope.launch {
            repository.extendSession(extraMinutes)
            _uiState.update { it.copy(statusBanner = "Sesi diperpanjang +$extraMinutes menit") }
        }
    }

    // Teacher Mode Controls + QR Scanner Unlock
    fun selectTargetDevice(deviceId: String) {
        _uiState.update { it.copy(selectedTargetDeviceId = deviceId) }
    }

    fun selectUnlockDuration(minutes: Int) {
        _uiState.update { it.copy(selectedUnlockDurationMinutes = minutes) }
    }

    fun handleScannedQrPayload(rawText: String) {
        viewModelScope.launch {
            val parsed = QrChallengeEngine.parsePayload(rawText)
            if (parsed == null) {
                _uiState.update { it.copy(statusBanner = "QR bukan kode IFP Guard yang valid") }
                return@launch
            }
            val cfg = repository.getCurrentConfig()
            _uiState.update { it.copy(isSendingRemoteCommand = true, selectedTargetDeviceId = parsed.deviceId) }
            val result = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.qrUnlock(
                    baseUrl = url,
                    apiToken = token,
                    deviceId = parsed.deviceId,
                    timeSlot = parsed.timeSlot,
                    signatureHex = parsed.signatureHex,
                    durationMinutes = _uiState.value.selectedUnlockDurationMinutes,
                    teacherName = cfg.loggedInTeacherName.ifBlank { "Guru (Scan QR)" }
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.ONLINE,
                            statusBanner = "QR Valid! Panel ${parsed.deviceId} sedang dibuka"
                        )
                    }
                    refreshTeacherServerState()
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            statusBanner = "QR ditolak (${result.code}) · Pastikan QR belum kedaluwarsa"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.OFFLINE,
                            statusBanner = "Server sekolah tidak terjangkau · Pakai Token Offline"
                        )
                    }
                }
            }
        }
    }

    private var lastSeenAdminReplyMillis: Long = 0L

    fun refreshTeacherServerState() {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val syncRes = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.fetchTeacherSync(url, token)
            }
            when (syncRes) {
                is ApiResult.Success -> {
                    val data = syncRes.data
                    val teacherListUpdate = data.teacher?.let { activeTeacher ->
                        val existing = cfg.teachers.toMutableList()
                        val idx = existing.indexOfFirst {
                            it.id == activeTeacher.id ||
                                (activeTeacher.username.isNotBlank() && it.username.equals(activeTeacher.username, ignoreCase = true))
                        }
                        if (idx >= 0) existing[idx] = activeTeacher else existing.add(0, activeTeacher)
                        existing
                    }
                    repository.applyServerSyncSnapshot(
                        totpSecret = data.totpSecret.takeIf { TotpEngine.isValidSecret(it) },
                        totpPeriodSeconds = data.totpPeriodSeconds.takeIf { it in 60..3600 },
                        botUsername = data.botUsername.takeIf { it.isNotBlank() },
                        announcement = data.announcement.takeIf { it.isNotBlank() },
                        classes = data.classes.takeIf { it.isNotEmpty() },
                        teachers = teacherListUpdate
                    )
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.ONLINE,
                            lastSyncedAtMillis = System.currentTimeMillis(),
                            remoteDevices = data.devices
                        )
                    }
                    refreshSupportMessagesInternal(cfg)
                    checkServerHealthForAppUpdate(cfg)
                }
                is ApiResult.HttpError -> {
                    if (syncRes.code == 404) {
                        // Backward-compatible fallback for older CasaOS servers without /api/teacher/sync
                        when (val res = callTeacherApiWithLanFallback(cfg) { url, token ->
                            apiClient.fetchDevices(url, token)
                        }) {
                            is ApiResult.Success -> {
                                val clsRes = callTeacherApiWithLanFallback(cfg) { url, token ->
                                    apiClient.fetchClasses(url, token)
                                }
                                if (clsRes is ApiResult.Success && clsRes.data.classes.isNotEmpty()) {
                                    repository.replaceClassRoomsCache(clsRes.data.classes)
                                }
                                _uiState.update {
                                    it.copy(
                                        connectionState = ConnectionState.ONLINE,
                                        lastSyncedAtMillis = System.currentTimeMillis(),
                                        remoteDevices = res.data.devices
                                    )
                                }
                                refreshSupportMessagesInternal(cfg)
                                checkServerHealthForAppUpdate(cfg)
                            }
                            else -> _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                        }
                    } else {
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
                }
            }
        }
    }

    private var lastHandledOtaTriggerId: Int = 0
    private var lastAutoOtaAttemptMillis: Long = 0L

    private fun evaluateOtaUpdateFromDeviceStatus(
        config: AppConfig,
        remote: DeviceStatusDto,
        isDeviceOwner: Boolean
    ) {
        val hasNewerApk = remote.latestApkVersionCode > BuildConfig.VERSION_CODE &&
            remote.latestApkSizeBytes > 100_000L
        if (!hasNewerApk) {
            if (_uiState.value.availableAppUpdate != null) {
                _uiState.update { it.copy(availableAppUpdate = null) }
            }
            return
        }
        val release = OtaReleaseInfo(
            versionCode = remote.latestApkVersionCode,
            versionName = remote.latestApkVersionName?.takeIf { it.isNotBlank() } ?: "1.${remote.latestApkVersionCode}",
            sha256 = remote.latestApkSha256.orEmpty(),
            sizeBytes = remote.latestApkSizeBytes,
            updatedAtMillis = remote.latestApkUpdatedAtMillis,
            autoUpdateEnabled = remote.otaAutoUpdateEnabled,
            windowHoursWib = remote.otaWindowHoursWib?.takeIf { it.isNotBlank() } ?: "15-22",
            triggerId = remote.otaTriggerId
        )
        _uiState.update { it.copy(availableAppUpdate = release) }

        val canRunSilentAutoOta = config.role == AppRole.IFP &&
            config.isSetupComplete &&
            config.isLocked &&
            !config.isMaintenancePausedNow() &&
            !_uiState.value.showAdminSettings &&
            !_uiState.value.isInstallingOtaUpdate &&
            isDeviceOwner
        if (!canRunSilentAutoOta) return

        val now = System.currentTimeMillis()
        val manualTriggerFired = release.triggerId > lastHandledOtaTriggerId
        val scheduledWindowReady = release.autoUpdateEnabled &&
            OtaUpdateManager.isWithinWibWindow(release.windowHoursWib, now) &&
            (now - lastAutoOtaAttemptMillis >= 15 * 60_000L)

        if (manualTriggerFired || scheduledWindowReady) {
            lastHandledOtaTriggerId = maxOf(lastHandledOtaTriggerId, release.triggerId)
            lastAutoOtaAttemptMillis = now
            performOtaInstall(config, release, silentIfDeviceOwner = true)
        }
    }

    private val managedAppDeployInFlight = AtomicBoolean(false)
    private val managedAppRetryAfter = ConcurrentHashMap<String, Long>()

    private fun evaluateManagedSchoolAppsFromStatus(
        config: AppConfig,
        remote: DeviceStatusDto,
        isDeviceOwner: Boolean
    ) {
        if (!isDeviceOwner ||
            config.role != AppRole.IFP ||
            !config.isSetupComplete ||
            _uiState.value.isInstallingOtaUpdate ||
            remote.managedApps.isEmpty()
        ) {
            return
        }
        val appContext = getApplication<Application>()
        val now = System.currentTimeMillis()
        val pendingApps = remote.managedApps.filter { app ->
            if (app.id.isBlank()) return@filter false
            if (ManagedAppDeployer.isAlreadyApplied(appContext, app)) return@filter false
            val backoffKey = "${app.id}:${app.sha256}"
            val retryAt = managedAppRetryAfter[backoffKey] ?: 0L
            now >= retryAt
        }
        if (pendingApps.isEmpty()) return
        if (!managedAppDeployInFlight.compareAndSet(false, true)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val baseUrls = teacherServerCandidates(config)
                for (app in pendingApps) {
                    val outcome = ManagedAppDeployer.deployOneApp(
                        context = appContext,
                        app = app,
                        serverBaseUrls = baseUrls,
                        apiToken = config.casaOsApiToken
                    )
                    val backoffKey = "${app.id}:${app.sha256}"
                    if (outcome.status == "FAILED") {
                        managedAppRetryAfter[backoffKey] = System.currentTimeMillis() + 10 * 60_000L
                    } else {
                        managedAppRetryAfter.remove(backoffKey)
                    }
                    callAdminApiWithLanFallback(config) { url ->
                        apiClient.reportManagedAppStatus(
                            baseUrl = url,
                            apiToken = config.casaOsApiToken,
                            deviceId = config.deviceId,
                            request = ManagedAppReportRequest(
                                appId = outcome.appId,
                                status = outcome.status,
                                packageName = outcome.packageName,
                                versionCode = outcome.versionCode,
                                versionName = outcome.versionName,
                                sha256 = outcome.sha256,
                                message = outcome.message,
                                roomName = config.roomName
                            )
                        )
                    }
                    if (outcome.status == "INSTALLED") {
                        _uiState.update {
                            it.copy(statusBanner = "Aplikasi sekolah terpasang otomatis: ${app.name}")
                        }
                    }
                }
            } finally {
                managedAppDeployInFlight.set(false)
            }
        }
    }

    private suspend fun checkServerHealthForAppUpdate(cfg: AppConfig): OtaReleaseInfo? {
        val healthRes = callAdminApiWithLanFallback(cfg) { url -> apiClient.pingHealth(url, "") }
        if (healthRes is ApiResult.Success) {
            val h = healthRes.data
            if (h.apkAvailable && h.apkVersionCode > BuildConfig.VERSION_CODE && h.apkSizeBytes > 100_000L) {
                val release = OtaReleaseInfo(
                    versionCode = h.apkVersionCode,
                    versionName = h.apkVersionName?.takeIf { it.isNotBlank() } ?: "1.${h.apkVersionCode}",
                    sha256 = h.apkSha256.orEmpty(),
                    sizeBytes = h.apkSizeBytes,
                    updatedAtMillis = h.apkUpdatedAtMillis,
                    autoUpdateEnabled = h.otaAutoUpdateEnabled,
                    windowHoursWib = h.otaWindowHoursWib?.takeIf { it.isNotBlank() } ?: "15-22",
                    triggerId = h.otaTriggerId
                )
                _uiState.update { it.copy(availableAppUpdate = release) }
                return release
            } else {
                _uiState.update { it.copy(availableAppUpdate = null) }
            }
        }
        return null
    }

    fun dismissAppUpdatePopup() {
        val verCode = _uiState.value.availableAppUpdate?.versionCode ?: return
        _uiState.update { it.copy(dismissedOtaVersionCode = verCode) }
    }

    fun reopenAppUpdatePopup() {
        _uiState.update { it.copy(dismissedOtaVersionCode = 0) }
    }

    fun installAvailableAppUpdate() {
        if (_uiState.value.isInstallingOtaUpdate) return
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            val release = _uiState.value.availableAppUpdate ?: checkServerHealthForAppUpdate(cfg)
            if (release == null) {
                showMessage("Aplikasi sudah versi terbaru (${OtaUpdateManager.currentAppVersionTag()}).")
                return@launch
            }
            performOtaInstall(cfg, release, silentIfDeviceOwner = true)
        }
    }

    private fun performOtaInstall(
        cfg: AppConfig,
        release: OtaReleaseInfo,
        silentIfDeviceOwner: Boolean
    ) {
        if (_uiState.value.isInstallingOtaUpdate) return
        viewModelScope.launch {
            val appContext = getApplication<Application>()
            _uiState.update {
                it.copy(
                    isInstallingOtaUpdate = true,
                    otaDownloadProgressPercent = 0,
                    otaStatusMessage = "Mengunduh pembaruan v${release.versionName}..."
                )
            }

            // Prefer fast LAN URL first on school Wi-Fi, then fallback to Cloudflare Tunnel domain
            val baseUrls = buildList {
                val primary = cfg.casaOsUrl.trim().trimEnd('/').ifBlank { DEFAULT_SCHOOL_SERVER_URL }
                if (primary.equals(DEFAULT_SCHOOL_SERVER_URL, ignoreCase = true)) {
                    add(DEFAULT_LAN_FALLBACK_URL)
                    add(primary)
                } else {
                    add(primary)
                    add(DEFAULT_SCHOOL_SERVER_URL)
                }
            }.distinct()

            val downloadRes = OtaUpdateManager.downloadAndVerifyApk(
                context = appContext,
                serverBaseUrls = baseUrls,
                updatedAtMillis = release.updatedAtMillis,
                expectedSha256 = release.sha256,
                onProgress = { pct ->
                    _uiState.update {
                        it.copy(
                            otaDownloadProgressPercent = pct,
                            otaStatusMessage = "Mengunduh v${release.versionName}... $pct%"
                        )
                    }
                }
            )

            downloadRes.onSuccess { apkFile ->
                val isOwner = KioskController.isDeviceOwner(appContext)
                if (silentIfDeviceOwner && isOwner) {
                    _uiState.update {
                        it.copy(otaStatusMessage = "Memasang pembaruan v${release.versionName} secara otomatis...")
                    }
                    val silentRes = OtaUpdateManager.installSilentlyAsDeviceOwner(appContext, apkFile)
                    silentRes.onFailure { err ->
                        val reason = "Gagal pasang otomatis v${release.versionName}: ${err.message ?: "error tidak dikenal"}"
                        _uiState.update {
                            it.copy(
                                isInstallingOtaUpdate = false,
                                otaStatusMessage = null,
                                statusBanner = "Update otomatis tertunda: ${err.message ?: "coba lagi nanti"}"
                            )
                        }
                        if (cfg.role == AppRole.IFP && cfg.deviceId.isNotBlank() && cfg.casaOsApiToken.isNotBlank()) {
                            for (url in baseUrls) {
                                val res = apiClient.reportOtaResult(
                                    baseUrl = url,
                                    apiToken = cfg.casaOsApiToken,
                                    deviceId = cfg.deviceId,
                                    roomName = cfg.roomName,
                                    status = "FAILED",
                                    message = reason,
                                    appVersionCode = BuildConfig.VERSION_CODE
                                )
                                if (res is ApiResult.Success) break
                            }
                        }
                    }
                } else {
                    val launchRes = OtaUpdateManager.launchInteractiveApkInstall(appContext, apkFile)
                    launchRes.onSuccess { openedInstaller ->
                        _uiState.update {
                            it.copy(
                                isInstallingOtaUpdate = false,
                                otaDownloadProgressPercent = 100,
                                otaStatusMessage = null,
                                statusBanner = if (openedInstaller) {
                                    "Tekan 'Update' pada jendela Android (tanpa perlu hapus aplikasi lama)."
                                } else {
                                    "Aktifkan izin 'Izinkan dari sumber ini', lalu tekan Update Sekarang lagi."
                                }
                            )
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isInstallingOtaUpdate = false,
                                otaStatusMessage = null,
                                statusBanner = "Gagal membuka installer: ${err.message ?: "cek penyimpanan"}"
                            )
                        }
                    }
                }
            }.onFailure { err ->
                val reason = "Gagal mengunduh update v${release.versionName}: ${err.message ?: "cek Wi-Fi"}"
                _uiState.update {
                    it.copy(
                        isInstallingOtaUpdate = false,
                        otaStatusMessage = null,
                        statusBanner = reason
                    )
                }
                if (cfg.role == AppRole.IFP && cfg.deviceId.isNotBlank() && cfg.casaOsApiToken.isNotBlank()) {
                    for (url in baseUrls) {
                        val res = apiClient.reportOtaResult(
                            baseUrl = url,
                            apiToken = cfg.casaOsApiToken,
                            deviceId = cfg.deviceId,
                            roomName = cfg.roomName,
                            status = "FAILED",
                            message = reason,
                            appVersionCode = BuildConfig.VERSION_CODE
                        )
                        if (res is ApiResult.Success) break
                    }
                }
            }
        }
    }

    fun refreshSupportMessages() {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            _uiState.update { it.copy(isLoadingSupportMessages = true, supportChatError = null) }
            refreshSupportMessagesInternal(cfg)
            _uiState.update { it.copy(isLoadingSupportMessages = false) }
        }
    }

    private suspend fun refreshSupportMessagesInternal(cfg: AppConfig) {
        when (val res = callTeacherApiWithLanFallback(cfg) { url, token ->
            apiClient.fetchSupportMessages(url, token)
        }) {
            is ApiResult.Success -> {
                val msgs = res.data.messages
                val unread = msgs.count { it.sender == "admin" && it.createdAtMillis > lastSeenAdminReplyMillis }
                _uiState.update {
                    it.copy(
                        supportMessages = msgs,
                        supportTelegramConnected = res.data.telegramConnected,
                        unreadAdminRepliesCount = unread,
                        supportChatError = null
                    )
                }
            }
            is ApiResult.HttpError -> {
                _uiState.update {
                    it.copy(supportChatError = "Sesi login perlu diperbarui (HTTP ${res.code}) · Keluar lalu login ulang")
                }
            }
            is ApiResult.NetworkError -> {
                _uiState.update {
                    it.copy(supportChatError = "Server sekolah sedang offline · Cek koneksi Wi-Fi / internet")
                }
            }
        }
    }

    fun markSupportChatRead() {
        val latestAdmin = _uiState.value.supportMessages
            .filter { it.sender == "admin" }
            .maxOfOrNull { it.createdAtMillis }
            ?: System.currentTimeMillis()
        if (latestAdmin > lastSeenAdminReplyMillis) {
            lastSeenAdminReplyMillis = latestAdmin
        }
        _uiState.update { it.copy(unreadAdminRepliesCount = 0) }
    }

    fun sendSupportMessageToAdmin(messageText: String, roomName: String) {
        val cleanText = messageText.trim()
        if (cleanText.isBlank()) return
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            _uiState.update { it.copy(isSendingSupportMessage = true, supportChatError = null) }
            val result = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.sendSupportMessage(
                    baseUrl = url,
                    apiToken = token,
                    text = cleanText,
                    roomName = roomName,
                    teacherName = cfg.loggedInTeacherName.ifBlank { "Guru" },
                    teacherUsername = cfg.loggedInTeacherUsername
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    val updatedList = result.data.messages.ifEmpty {
                        val added = result.data.message
                        if (added != null) _uiState.value.supportMessages + added else _uiState.value.supportMessages
                    }
                    val note = if (result.data.telegramDelivered) {
                        "Pesan terkirim ke Bot Telegram Admin IT"
                    } else {
                        "Pesan tercatat di server (Bot Telegram Admin belum diaktifkan)"
                    }
                    _uiState.update {
                        it.copy(
                            isSendingSupportMessage = false,
                            connectionState = ConnectionState.ONLINE,
                            supportMessages = updatedList,
                            supportTelegramConnected = result.data.telegramDelivered,
                            supportChatError = null,
                            statusBanner = note
                        )
                    }
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isSendingSupportMessage = false,
                            supportChatError = "Gagal mengirim (HTTP ${result.code}) · Pastikan sudah login online"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSendingSupportMessage = false,
                            connectionState = ConnectionState.OFFLINE,
                            supportChatError = "Tidak bisa menghubungi server sekolah · Pastikan internet/Wi-Fi aktif"
                        )
                    }
                }
            }
        }
    }

    fun sendRemoteUnlock(deviceId: String, roomName: String?, durationMinutes: Int) {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            _uiState.update { it.copy(isSendingRemoteCommand = true) }
            val result = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.remoteUnlock(
                    baseUrl = url,
                    apiToken = token,
                    deviceId = deviceId,
                    roomName = roomName,
                    durationMinutes = durationMinutes,
                    teacherName = cfg.loggedInTeacherName.ifBlank { "Guru (Remote)" }
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.ONLINE,
                            statusBanner = "Perintah BUKA terkirim ke $deviceId"
                        )
                    }
                    refreshTeacherServerState()
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            statusBanner = "Gagal (${result.code}): silakan keluar lalu login guru ulang"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.OFFLINE,
                            statusBanner = "Server offline · Gunakan Token Offline"
                        )
                    }
                }
            }
        }
    }

    fun sendRemoteLock(deviceId: String, roomName: String?) {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            _uiState.update { it.copy(isSendingRemoteCommand = true) }
            val result = callTeacherApiWithLanFallback(cfg) { url, token ->
                apiClient.remoteLock(
                    baseUrl = url,
                    apiToken = token,
                    deviceId = deviceId,
                    roomName = roomName,
                    reason = "remote_lock"
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.ONLINE,
                            statusBanner = "Sesi selesai · Layar $deviceId kembali ke menu token"
                        )
                    }
                    refreshTeacherServerState()
                }
                is ApiResult.HttpError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            statusBanner = "Gagal (${result.code}): silakan keluar lalu login guru ulang"
                        )
                    }
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSendingRemoteCommand = false,
                            connectionState = ConnectionState.OFFLINE,
                            statusBanner = "Server sekolah tidak dapat dijangkau"
                        )
                    }
                }
            }
        }
    }

    // Admin Teacher Management (Add, Rotate Token, Delete)
    fun addTeacherWithToken(
        name: String,
        username: String = "",
        telegramUserId: String,
        guestMinutes: Int
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val cleanUsername = username.trim().lowercase()
            .filter { it.isLetterOrDigit() || it == '_' || it == '.' }
            .ifBlank { ConfigRepository.deriveUsernameFromName(cleanName) }
        viewModelScope.launch {
            val rawToken = TeacherTokenHasher.generateSixDigitToken()
            val hashed = TeacherTokenHasher.hashToken(rawToken)
            val expiresAt = if (guestMinutes > 0) System.currentTimeMillis() + guestMinutes * 60_000L else 0L
            val entry = TeacherEntry(
                id = "t_${UUID.randomUUID().toString().take(8)}",
                name = cleanName,
                username = cleanUsername,
                telegramUserId = telegramUserId.filter { it.isDigit() },
                tokenSalt = hashed.saltHex,
                tokenHash = hashed.hashHex,
                active = true,
                expiresAtMillis = expiresAt
            )
            teacherMutationEpoch.incrementAndGet()
            repository.upsertTeacher(entry, markPending = true)
            val cfg = repository.getCurrentConfig()
            var syncedToWeb = false
            val syncNote = if (cfg.casaOsApiToken.isBlank()) {
                _uiState.update { it.copy(syncErrorMessage = "API Token Sekolah belum diisi · Guru baru tersimpan di APK dan akan otomatis terkirim ke Web setelah dihubungkan.") }
                "Tersimpan di APK (BELUM masuk ke Web · API Token belum diisi)"
            } else {
                when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertTeacher(url, cfg.casaOsApiToken, entry) }) {
                    is ApiResult.Success -> {
                        syncedToWeb = true
                        repository.replaceTeachersCache(res.data.teachers, confirmedPendingIds = setOf(entry.id))
                        _uiState.update { it.copy(connectionState = ConnectionState.ONLINE, syncErrorMessage = null) }
                        "Tersinkron permanen ke Web CasaOS"
                    }
                    is ApiResult.HttpError -> {
                        val msg = "API Token ditolak (HTTP ${res.code})"
                        _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE, syncErrorMessage = msg) }
                        "Tersimpan di APK (BELUM masuk ke Web · $msg)"
                    }
                    is ApiResult.NetworkError -> "Tersimpan di APK (menunggu koneksi · otomatis kirim ke Web saat online)"
                }
            }
            val expLabel = if (guestMinutes > 0) {
                val durationLabel = formatEmergencyDuration(guestMinutes)
                val untilStr = formatExpiryClock(expiresAt)
                "Berlaku $durationLabel (s.d. $untilStr) · $syncNote"
            } else {
                "Guru Tetap · $syncNote"
            }
            _uiState.update {
                it.copy(
                    lastIssuedTeacherToken = IssuedTeacherToken(
                        teacherName = cleanName,
                        username = cleanUsername,
                        rawSixDigitToken = rawToken,
                        expiresLabel = expLabel
                    ),
                    statusBanner = if (syncedToWeb) {
                        "Akun & token dibuat & tersimpan ke Web untuk $cleanName (@$cleanUsername)"
                    } else {
                        "Akun $cleanName (@$cleanUsername) tersimpan di APK · $syncNote"
                    }
                )
            }
        }
    }

    private fun formatEmergencyDuration(minutes: Int): String = when {
        minutes < 60 -> "$minutes menit"
        minutes % 1440 == 0 -> "${minutes / 1440} hari"
        minutes % 60 == 0 -> "${minutes / 60} jam"
        else -> "$minutes menit"
    }

    private fun formatExpiryClock(expiresAtMillis: Long): String {
        val pattern = if (expiresAtMillis - System.currentTimeMillis() >= 18 * 3_600_000L) {
            "dd MMM HH:mm"
        } else {
            "HH:mm"
        }
        return java.text.SimpleDateFormat(pattern, java.util.Locale("id", "ID"))
            .format(java.util.Date(expiresAtMillis))
    }

    fun rotateTeacherToken(teacher: TeacherEntry) {
        viewModelScope.launch {
            val rawToken = TeacherTokenHasher.generateSixDigitToken()
            val hashed = TeacherTokenHasher.hashToken(rawToken)
            val resolvedUsername = teacher.username.ifBlank { ConfigRepository.deriveUsernameFromName(teacher.name) }
            val updated = teacher.copy(
                username = resolvedUsername,
                tokenSalt = hashed.saltHex,
                tokenHash = hashed.hashHex,
                active = true
            )
            teacherMutationEpoch.incrementAndGet()
            repository.upsertTeacher(updated, markPending = true)
            val cfg = repository.getCurrentConfig()
            val syncNote = if (cfg.casaOsApiToken.isBlank()) {
                "Tersimpan di APK (API Token belum diisi)"
            } else {
                when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.upsertTeacher(url, cfg.casaOsApiToken, updated) }) {
                    is ApiResult.Success -> {
                        repository.replaceTeachersCache(res.data.teachers, confirmedPendingIds = setOf(updated.id))
                        "Tersinkron ke Web CasaOS"
                    }
                    is ApiResult.HttpError -> "Tersimpan di APK (HTTP ${res.code}, cek API Token)"
                    is ApiResult.NetworkError -> "Tersimpan di APK (otomatis kirim ke Web saat online)"
                }
            }
            _uiState.update {
                it.copy(
                    lastIssuedTeacherToken = IssuedTeacherToken(
                        teacherName = teacher.name,
                        username = resolvedUsername,
                        rawSixDigitToken = rawToken,
                        expiresLabel = "Password/token direset · $syncNote"
                    ),
                    statusBanner = "Token ${teacher.name} berhasil diganti · $syncNote"
                )
            }
        }
    }

    fun deleteTeacher(teacher: TeacherEntry) {
        viewModelScope.launch {
            teacherMutationEpoch.incrementAndGet()
            repository.removeTeacher(teacher.id)
            val cfg = repository.getCurrentConfig()
            val note = if (cfg.casaOsApiToken.isNotBlank()) {
                when (val res = callAdminApiWithLanFallback(cfg) { url -> apiClient.deleteTeacher(url, cfg.casaOsApiToken, teacher.id) }) {
                    is ApiResult.Success -> {
                        repository.replaceTeachersCache(res.data.teachers)
                        " · tersinkron ke Web"
                    }
                    is ApiResult.HttpError -> " · gagal hapus di Web (HTTP ${res.code})"
                    is ApiResult.NetworkError -> " · hapus lokal (server offline)"
                }
            } else {
                " · hapus lokal (API Token belum diisi)"
            }
            _uiState.update { it.copy(statusBanner = "${teacher.name} dihapus$note") }
        }
    }

    fun syncTeachersFromServer() {
        syncAllWithServer(forceMergeLocalToServer = false, silent = false)
    }

    fun dismissIssuedTokenBanner() {
        _uiState.update { it.copy(lastIssuedTeacherToken = null) }
    }

    // Admin PIN Gate & Settings
    fun openAdminPinDialog() {
        _uiState.update { it.copy(showAdminPinDialog = true, adminPinError = null) }
    }

    fun dismissAdminPinDialog() {
        _uiState.update { it.copy(showAdminPinDialog = false, adminPinError = null) }
    }

    fun submitAdminPin(pin: String) {
        viewModelScope.launch {
            val cfg = repository.getCurrentConfig()
            if (cfg.adminPinHash.isBlank()) {
                if (pin.length < 4) {
                    _uiState.update { it.copy(adminPinError = "Buat PIN Admin minimal 4 angka") }
                    return@launch
                }
                repository.setInitialAdminPin(pin)
                _uiState.update {
                    it.copy(
                        showAdminPinDialog = false,
                        adminPinError = null,
                        showAdminSettings = true,
                        connectionTestMessage = null,
                        statusBanner = "PIN Admin baru disimpan"
                    )
                }
                return@launch
            }

            val pinOk = repository.verifyAdminPin(pin)
            val totpOk = !pinOk &&
                pin.length == 6 &&
                TotpEngine.isValidSecret(cfg.totpSecret) &&
                TotpEngine.verifyCode(
                    base32Secret = cfg.totpSecret,
                    candidateCode = pin,
                    periodSeconds = cfg.totpPeriodSeconds
                )
            if (pinOk || totpOk) {
                _uiState.update {
                    it.copy(
                        showAdminPinDialog = false,
                        adminPinError = null,
                        showAdminSettings = true,
                        connectionTestMessage = null,
                        statusBanner = if (totpOk) "Menu Admin dibuka via Token Dinamis 6 digit" else it.statusBanner
                    )
                }
                syncAllWithServerInternal(repository.getCurrentConfig(), forceMergeLocalToServer = false, silent = true)
            } else {
                reportOrQueueAlert(
                    type = "ADMIN_PIN_FAILED",
                    actorName = "Diduga Siswa / Tidak Dikenal",
                    detail = "🚨 Percobaan masuk Menu Admin dengan PIN/Token salah di ${cfg.roomName}."
                )
                val showIfpWarning = cfg.role == AppRole.IFP && cfg.isLocked && cfg.isSetupComplete && !cfg.isMaintenancePausedNow()
                _uiState.update {
                    it.copy(
                        adminPinError = "PIN Admin / Token 6 digit salah (kejadian dicatat & dilaporkan)",
                        showAdminPinDialog = if (showIfpWarning) false else it.showAdminPinDialog,
                        tamperWarning = if (showIfpWarning) {
                            TamperWarningState(
                                title = "PERINGATAN! Akses Admin Dilarang",
                                message = "Menu Pengaturan khusus untuk Admin IT SMK Bhakti Kencana Ciawi. Percobaan PIN salah di ruang ${cfg.roomName} telah dicatat dan dikirim ke Telegram Admin!",
                                isSevere = true,
                                remainingAttempts = 0
                            )
                        } else {
                            it.tamperWarning
                        }
                    )
                }
            }
        }
    }

    fun closeAdminSettings() {
        _uiState.update {
            it.copy(
                showAdminSettings = false,
                connectionTestMessage = null,
                lastIssuedTeacherToken = null
            )
        }
    }

    fun saveAdminSettings(
        role: AppRole,
        deviceId: String,
        roomName: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        telegramBotUsername: String,
        totpSecret: String,
        totpPeriodSeconds: Int,
        defaultSessionMinutes: Int,
        newAdminPin: String?
    ) {
        viewModelScope.launch {
            val cleanUrl = casaOsUrl.trim().trimEnd('/')
            var resolvedApiToken = casaOsApiToken.trim()
            var resolvedBot = telegramBotUsername
            var resolvedSecret = totpSecret
            var resolvedPeriod = totpPeriodSeconds
            if (isSixDigitPairingCode(resolvedApiToken) && cleanUrl.isNotBlank() && apiClient.isValidServerUrl(cleanUrl)) {
                val probeCfg = repository.getCurrentConfig().copy(casaOsUrl = cleanUrl)
                val redeem = callAdminApiWithLanFallback(probeCfg) { target ->
                    apiClient.redeemPairingCode(target, resolvedApiToken, roomName)
                }
                if (redeem is ApiResult.Success && redeem.data.ok) {
                    if (redeem.data.apiToken.isNotBlank()) resolvedApiToken = redeem.data.apiToken
                    if (TotpEngine.isValidSecret(redeem.data.totpSecret)) resolvedSecret = redeem.data.totpSecret
                    if (redeem.data.totpPeriodSeconds >= 60) resolvedPeriod = redeem.data.totpPeriodSeconds
                    if (redeem.data.botUsername.isNotBlank()) resolvedBot = redeem.data.botUsername
                } else {
                    _uiState.update {
                        it.copy(
                            connectionTestMessage = "Kode Pairing 6 digit tidak valid atau sudah kedaluwarsa · Buat kode baru di Web Admin atau /pair di Telegram"
                        )
                    }
                    return@launch
                }
            }
            repository.updateSettings(
                role = role,
                deviceId = deviceId,
                roomName = roomName,
                casaOsUrl = casaOsUrl,
                casaOsApiToken = resolvedApiToken,
                telegramBotUsername = resolvedBot,
                totpSecret = resolvedSecret,
                totpPeriodSeconds = resolvedPeriod,
                defaultSessionMinutes = defaultSessionMinutes,
                newAdminPin = newAdminPin
            )
            if (!newAdminPin.isNullOrBlank() && newAdminPin != "1234") {
                repository.setAdminTodoDone("todo_change_pin", true)
            }
            if (resolvedBot.isNotBlank()) {
                repository.setAdminTodoDone("todo_telegram_bot", true)
            }
            val updatedCfg = repository.getCurrentConfig()
            val synced = if (updatedCfg.casaOsApiToken.isNotBlank() && updatedCfg.casaOsUrl.isNotBlank()) {
                syncAllWithServerInternal(updatedCfg, forceMergeLocalToServer = false, silent = false)
            } else {
                false
            }
            _uiState.update {
                it.copy(
                    showAdminSettings = false,
                    selectedTargetDeviceId = deviceId.trim().uppercase().ifBlank { "IFP-UNIT" },
                    statusBanner = if (synced) {
                        it.statusBanner ?: "Pengaturan disimpan & tersinkron ke Web CasaOS"
                    } else if (updatedCfg.casaOsApiToken.isBlank()) {
                        "Pengaturan tersimpan lokal (API Token belum diisi)"
                    } else {
                        it.statusBanner ?: "Pengaturan tersimpan (belum terhubung ke server)"
                    }
                )
            }
        }
    }

    fun testCasaOsConnection(url: String, apiToken: String) {
        viewModelScope.launch {
            val cleanUrl = url.trim().trimEnd('/')
            if (!apiClient.isValidServerUrl(cleanUrl)) {
                _uiState.update {
                    it.copy(connectionTestMessage = "URL harus diawali http:// atau https://")
                }
                return@launch
            }
            _uiState.update { it.copy(isTestingConnection = true, connectionTestMessage = null) }
            val probeCfg = repository.getCurrentConfig().copy(casaOsUrl = cleanUrl)
            val trimmedInput = apiToken.trim()
            if (isSixDigitPairingCode(trimmedInput)) {
                val redeem = callAdminApiWithLanFallback(probeCfg) { target ->
                    apiClient.redeemPairingCode(target, trimmedInput, probeCfg.roomName)
                }
                val msg = when (redeem) {
                    is ApiResult.Success -> {
                        applySuccessfulPairingRedeem(cleanUrl, redeem.data)
                        syncAllWithServerInternal(repository.getCurrentConfig(), forceMergeLocalToServer = false, silent = true)
                        val botNote = redeem.data.botUsername.takeIf { it.isNotBlank() }?.let { " · Bot @$it" }.orEmpty()
                        "Terhubung & Tersimpan! ${redeem.data.teachers.size} guru & ${redeem.data.classes.size} kelas langsung sinkron$botNote."
                    }
                    is ApiResult.HttpError -> "Kode Pairing 6 digit salah atau sudah kedaluwarsa · Buat kode baru di Web Admin atau /pair di Telegram"
                    is ApiResult.NetworkError -> "Tidak bisa terhubung (${redeem.message})"
                }
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestMessage = msg
                    )
                }
                return@launch
            }
            val health = callAdminApiWithLanFallback(probeCfg) { target -> apiClient.pingHealth(target, trimmedInput) }
            val msg = when (health) {
                is ApiResult.Success -> {
                    val botNote = health.data.botUsername?.takeIf { it.isNotBlank() }?.let { " · Bot @$it" }.orEmpty()
                    val authCheck = callAdminApiWithLanFallback(probeCfg) { target -> apiClient.fetchTeachers(target, trimmedInput) }
                    when (authCheck) {
                        is ApiResult.Success -> {
                            if (trimmedInput.isNotBlank()) {
                                repository.saveServerConnectionAndSnapshot(
                                    casaOsUrl = cleanUrl,
                                    casaOsApiToken = trimmedInput,
                                    botUsername = health.data.botUsername,
                                    announcement = health.data.announcement,
                                    teachers = authCheck.data.teachers
                                )
                                syncAllWithServerInternal(repository.getCurrentConfig(), forceMergeLocalToServer = false, silent = true)
                            }
                            repository.setAdminTodoDone("todo_deploy_casaos", true)
                            if (!health.data.botUsername.isNullOrBlank()) {
                                repository.setAdminTodoDone("todo_telegram_bot", true)
                            }
                            "Terhubung & Tersimpan! ${authCheck.data.teachers.size} guru ditarik dari ${health.data.server ?: "CasaOS"}$botNote."
                        }
                        is ApiResult.HttpError -> "Server aktif, tetapi API Token Admin salah (HTTP ${authCheck.code}) · Gunakan Scan QR atau Kode Pairing 6 digit dari Web Admin"
                        is ApiResult.NetworkError -> "Terhubung ke ${health.data.server ?: "CasaOS"}$botNote (${authCheck.message})"
                    }
                }
                is ApiResult.HttpError -> "Ditolak server (HTTP ${health.code}) · Cek API Token"
                is ApiResult.NetworkError -> "Tidak bisa terhubung (${health.message})"
            }
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    connectionTestMessage = msg
                )
            }
        }
    }

    fun runSyncDiagnostics() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningSyncDiagnostics = true) }
            val cfg = repository.getCurrentConfig()
            val internetOk = checkInternetConnectedNow()
            val internetDetail = if (internetOk) {
                "Tersambung ke jaringan internet / Wi-Fi"
            } else {
                "Tidak ada koneksi internet aktif di perangkat ini"
            }

            val candidates = teacherServerCandidates(cfg)
            var resolvedUrl = ""
            var healthResp: com.example.data.HealthResponse? = null
            var latencyMs = 0L
            var lastServerErr = ""
            for (url in candidates) {
                val t0 = System.currentTimeMillis()
                when (val h = apiClient.pingHealth(url, "")) {
                    is ApiResult.Success -> {
                        latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                        resolvedUrl = url
                        healthResp = h.data
                        break
                    }
                    is ApiResult.HttpError -> lastServerErr = "$url -> HTTP ${h.code}"
                    is ApiResult.NetworkError -> lastServerErr = "$url -> ${h.message}"
                }
            }

            val serverReachable = healthResp != null
            val serverVerLabel = healthResp?.serverVersion?.takeIf { it.isNotBlank() }?.let { " · v$it" } ?: " · versi lama (disarankan update install-ifp.sh)"
            val serverDetail = if (serverReachable) {
                "Aktif di $resolvedUrl (${latencyMs} ms$serverVerLabel)"
            } else {
                "Tidak terjangkau ($lastServerErr)"
            }

            val token = cfg.casaOsApiToken.trim()
            var authOk = false
            var authDetail = ""
            var serverTeacherCount: Int? = null
            var serverClassCount: Int? = null

            when {
                !serverReachable -> {
                    authDetail = "Menunggu server CasaOS terjangkau terlebih dahulu"
                }
                token.isBlank() -> {
                    authDetail = "API Token Sekolah di APK masih KOSONG · Scan QR Web Admin atau ketik Kode Pairing 6 digit"
                }
                else -> {
                    when (val tRes = apiClient.fetchTeachers(resolvedUrl, token)) {
                        is ApiResult.Success -> {
                            authOk = true
                            serverTeacherCount = tRes.data.teachers.size
                            val cRes = apiClient.fetchClasses(resolvedUrl, token)
                            if (cRes is ApiResult.Success) {
                                serverClassCount = cRes.data.classes.size
                            }
                            authDetail = "Token Admin COCOK & diterima server"
                        }
                        is ApiResult.HttpError -> {
                            authDetail = if (tRes.code == 401 || tRes.code == 403) {
                                "API Token di APK TIDAK COCOK dengan CasaOS (HTTP ${tRes.code}) · Scan QR Pairing dari Web Admin untuk menyamakan otomatis"
                            } else {
                                "Server merespons error HTTP ${tRes.code} (${tRes.message})"
                            }
                        }
                        is ApiResult.NetworkError -> {
                            authDetail = "Gagal membaca daftar guru: ${tRes.message}"
                        }
                    }
                }
            }

            val localTeacherCount = cfg.teachers.size
            val localClassCount = cfg.classRooms.size
            val advice = when {
                !internetOk && !serverReachable -> "Periksa Wi-Fi / kabel LAN perangkat IFP atau HP ini."
                !serverReachable -> "Pastikan container ifp-bkc di CasaOS menyala dan Cloudflare Tunnel ifp.adminbkc.web.id aktif."
                token.isBlank() -> "APK belum dipasangkan ke Web Admin. Klik tombol Scan QR Pairing atau masukkan Kode 6 Digit dari Dashboard Web Admin."
                !authOk -> "Token di APK berbeda dengan server CasaOS. Klik Scan QR Pairing di atas agar token otomatis tersamakan."
                serverTeacherCount != null && serverTeacherCount != localTeacherCount -> "Server punya $serverTeacherCount guru, sedangkan APK punya $localTeacherCount guru. Tekan tombol Samakan Data Sekarang di bawah!"
                else -> "APK dan Web CasaOS tersambung & sinkron dengan sehat ($localTeacherCount guru · $localClassCount kelas)."
            }

            _uiState.update {
                it.copy(
                    isRunningSyncDiagnostics = false,
                    syncDiagnosticReport = SyncDiagnosticReport(
                        checkedAtMillis = System.currentTimeMillis(),
                        internetOk = internetOk,
                        internetDetail = internetDetail,
                        serverReachable = serverReachable,
                        resolvedServerUrl = resolvedUrl,
                        serverDetail = serverDetail,
                        authOk = authOk,
                        authDetail = authDetail,
                        localTeacherCount = localTeacherCount,
                        serverTeacherCount = serverTeacherCount,
                        localClassCount = localClassCount,
                        serverClassCount = serverClassCount,
                        summaryAdvice = advice
                    )
                )
            }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun generateFreshSecret(): String = TotpEngine.generateSecret()
}
