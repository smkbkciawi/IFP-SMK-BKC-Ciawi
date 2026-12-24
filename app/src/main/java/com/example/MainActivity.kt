package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kiosk.KioskController
import com.example.security.RfidKeyboardBuffer
import com.example.ui.IfpGuardViewModel
import com.example.ui.components.AdminPinDialog
import com.example.ui.components.AppUpdateAvailableDialog
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.IfpProcessingOverlay
import com.example.ui.components.IfpProcessingOverlayState
import com.example.ui.screens.AdminSettingsScreen
import com.example.ui.screens.IfpLockScreen
import com.example.ui.screens.IfpMaintenancePausedScreen
import com.example.ui.screens.IfpUnlockedScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.theme.IfpGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: IfpGuardViewModel by viewModels()
    private val rfidBuffer = RfidKeyboardBuffer { scannedUid ->
        viewModel.onRfidCardTapped(scannedUid)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        handleIncomingIntent(intent)

        setContent {
            IfpGuardTheme {
                IfpGuardAppRoot(
                    viewModel = viewModel,
                    onSyncLockTask = { shouldLockTask ->
                        if (shouldLockTask) {
                            KioskController.engageLockTask(this)
                            setImmersiveBars(hidden = true)
                        } else {
                            KioskController.releaseLockTask(this, yieldHomeLauncher = true)
                            setImmersiveBars(hidden = false)
                        }
                        viewModel.refreshDeviceOwnerStatus()
                    },
                    onSyncKeepScreenOn = { keepOn ->
                        if (keepOn) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    },
                    onMinimizeToUseIfp = {
                        KioskController.openNativeIfpDesktop(this)
                        viewModel.refreshDeviceOwnerStatus()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        rfidBuffer.clear()
        viewModel.onAppResumed()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (viewModel.isRfidLockScreenActive() && rfidBuffer.onKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_LOCK_NOW -> {
                viewModel.lockIfpScreen(notifyServer = true, reason = "Layar dikunci otomatis")
            }
            ACTION_ZERO_TOUCH_PROVISION -> {
                viewModel.handleZeroTouchProvisioning(
                    serverUrl = intent.getStringExtra(EXTRA_SERVER_URL),
                    apiToken = intent.getStringExtra(EXTRA_API_TOKEN),
                    roomName = intent.getStringExtra(EXTRA_ROOM_NAME),
                    deviceId = intent.getStringExtra(EXTRA_DEVICE_ID),
                    adminPin = intent.getStringExtra(EXTRA_ADMIN_PIN)
                )
            }
        }
    }

    private fun setImmersiveBars(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        const val ACTION_LOCK_NOW = "com.example.action.LOCK_NOW"
        const val ACTION_ZERO_TOUCH_PROVISION = "com.example.action.ZERO_TOUCH_PROVISION"
        const val EXTRA_SERVER_URL = "server_url"
        const val EXTRA_API_TOKEN = "api_token"
        const val EXTRA_ROOM_NAME = "room_name"
        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_ADMIN_PIN = "admin_pin"
    }
}

@Composable
private fun IfpGuardAppRoot(
    viewModel: IfpGuardViewModel,
    onSyncLockTask: (Boolean) -> Unit,
    onSyncKeepScreenOn: (Boolean) -> Unit,
    onMinimizeToUseIfp: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    // Opsi B: Keep IFP screen continuously awake while app is open (follows physical power button / IFP schedule)
    val shouldKeepScreenOn = uiState.isLoaded
    LaunchedEffect(shouldKeepScreenOn) {
        onSyncKeepScreenOn(shouldKeepScreenOn)
    }

    val isMaintenancePaused = uiState.config.isMaintenancePausedNow(uiState.currentTimeMillis)

    // Enforce Android 13 Lock Task Mode only when IFP is locked, not paused, and not inside Admin settings
    val shouldEnforceKioskLock = uiState.isLoaded &&
        uiState.config.isSetupComplete &&
        uiState.config.isLocked &&
        !isMaintenancePaused &&
        !uiState.showAdminSettings &&
        !uiState.isMaintenanceUnlocked

    LaunchedEffect(shouldEnforceKioskLock) {
        onSyncLockTask(shouldEnforceKioskLock)
    }

    LaunchedEffect(uiState.pendingMinimizeToDesktop) {
        if (uiState.pendingMinimizeToDesktop) {
            viewModel.consumePendingMinimizeToDesktop()
            onMinimizeToUseIfp()
        }
    }

    // Request POST_NOTIFICATIONS on Android 13+ when IFP enters unlocked mode so quick-lock notification is visible
    LaunchedEffect(uiState.config.isSetupComplete, uiState.config.isLocked) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            uiState.config.isSetupComplete &&
            !uiState.config.isLocked
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val banner = uiState.statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(banner)
        viewModel.clearStatusBanner()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !uiState.isLoaded -> {
                    GlassBackdrop { }
                }
                uiState.showAdminSettings -> {
                    AdminSettingsScreen(
                        uiState = uiState,
                        onGenerateFreshSecret = viewModel::generateFreshSecret,
                        onTestConnection = viewModel::testCasaOsConnection,
                        onAddClassRoom = viewModel::addClassRoom,
                        onDeleteClassRoom = viewModel::deleteClassRoom,
                        onSelectActiveClassRoom = viewModel::selectActiveClassRoom,
                        onSyncClassesFromServer = viewModel::syncClassesFromServer,
                        onSyncTwoWay = { forceMerge ->
                            viewModel.syncAllWithServer(forceMergeLocalToServer = forceMerge, silent = false)
                        },
                        onSilentRefreshFromServer = {
                            viewModel.syncAllWithServer(forceMergeLocalToServer = false, silent = true)
                        },
                        onRedeemQrPairing = { rawQr ->
                            viewModel.redeemQrPairingPayload(rawQr)
                        },
                        onRunSyncDiagnostics = viewModel::runSyncDiagnostics,
                        onImportClassesUri = viewModel::importClassesFromUri,
                        onAddTeacher = viewModel::addTeacherWithToken,
                        onImportTeachersUri = viewModel::importTeachersFromUri,
                        onDismissImportedSummary = viewModel::dismissImportedTeacherSummary,
                        onRotateTeacherToken = viewModel::rotateTeacherToken,
                        onDeleteTeacher = viewModel::deleteTeacher,
                        onSyncTeachersFromServer = viewModel::syncTeachersFromServer,
                        onDismissIssuedToken = viewModel::dismissIssuedTokenBanner,
                        onSetLockOnScreenOff = viewModel::setLockOnScreenOff,
                        onLockAllPanels = viewModel::lockAllPanelsEmergency,
                        onCreateEmergencyGuestToken = viewModel::createEmergencyGuestToken,
                        onToggleAdminTodo = viewModel::toggleAdminTodo,
                        onAddAdminTodo = viewModel::addAdminTodo,
                        onDeleteAdminTodo = viewModel::deleteAdminTodo,
                        onMarkAdminTodoDone = viewModel::markAdminTodoDone,
                        onChangeAdminPinQuick = viewModel::changeAdminPinQuick,
                        onCleanDummyTeachersQuick = viewModel::cleanDummyTeachersQuick,
                        onReleaseKioskMaintenance = viewModel::releaseKioskForMaintenance,
                        onReapplyKioskHardening = viewModel::reapplyKioskHardening,
                        onPauseAppForMaintenance = viewModel::pauseAppForMaintenance,
                        onResumeAppFromMaintenance = { viewModel.resumeAppFromMaintenance() },
                        onSetIfpGuardEnabled = { enabled -> viewModel.setIfpGuardEnabled(enabled) },
                        onOpenNativeDesktop = onMinimizeToUseIfp,
                        onClearDeviceOwnerPermanently = viewModel::clearDeviceOwnerPermanently,
                        onInstallAppUpdate = viewModel::installAvailableAppUpdate,
                        onSave = viewModel::saveAdminSettings,
                        onBack = viewModel::closeAdminSettings,
                        onShowMessage = viewModel::showMessage
                    )
                }
                !uiState.config.isSetupComplete -> {
                    SetupWizardScreen(
                        uiState = uiState,
                        onOpenAdmin = viewModel::openAdminPinDialog,
                        onFetchPairingClasses = viewModel::fetchClassesForPairing,
                        onRedeemQrPairing = viewModel::redeemQrPairingPayload,
                        onCompleteSimpleSetup = viewModel::completeSimpleSetup,
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup
                    )
                }
                isMaintenancePaused -> {
                    IfpMaintenancePausedScreen(
                        uiState = uiState,
                        onOpenNativeDesktop = onMinimizeToUseIfp,
                        onResumeLockNow = { viewModel.resumeAppFromMaintenance() },
                        onOpenAdmin = viewModel::openAdminPinDialog
                    )
                }
                uiState.config.isLocked -> {
                    IfpLockScreen(
                        uiState = uiState,
                        onDigitPressed = viewModel::onDigitPressed,
                        onBackspacePressed = viewModel::onBackspacePressed,
                        onClearPressed = viewModel::onClearPressed,
                        onOpenAdmin = viewModel::openAdminPinDialog,
                        onDismissTamperWarning = viewModel::dismissTamperWarning,
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup
                    )
                }
                else -> {
                    IfpUnlockedScreen(
                        uiState = uiState,
                        onLockNow = { viewModel.lockIfpScreen(notifyServer = true) },
                        onMinimizeToUseIfp = onMinimizeToUseIfp,
                        onExtendMinutes = viewModel::extendCurrentSession,
                        onOpenAdmin = viewModel::openAdminPinDialog,
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup,
                        onRefreshTeacherMaterials = { viewModel.refreshActiveTeacherMaterials(silent = false) },
                        onOpenTeacherMaterial = viewModel::openTeacherMaterial,
                        onSaveTeacherMaterialToIfp = viewModel::saveTeacherMaterialToIfpFiles
                    )
                }
            }

            if (uiState.showAdminPinDialog) {
                AdminPinDialog(
                    isFirstTimeSetup = uiState.config.adminPinHash.isBlank(),
                    errorText = uiState.adminPinError,
                    onDismiss = viewModel::dismissAdminPinDialog,
                    onSubmitPin = viewModel::submitAdminPin
                )
            }

            val popupRelease = uiState.availableAppUpdate
            val isShowingOtaDialog = popupRelease != null &&
                popupRelease.versionCode != uiState.dismissedOtaVersionCode &&
                !uiState.showAdminPinDialog
            if (isShowingOtaDialog && popupRelease != null) {
                AppUpdateAvailableDialog(
                    release = popupRelease,
                    isDeviceOwner = uiState.isDeviceOwner,
                    isInstalling = uiState.isInstallingOtaUpdate,
                    progressPercent = uiState.otaDownloadProgressPercent,
                    statusMessage = uiState.otaStatusMessage,
                    onUpdateNow = viewModel::installAvailableAppUpdate,
                    onDismissLater = viewModel::dismissAppUpdatePopup
                )
            }

            val processingState: IfpProcessingOverlayState? = when {
                isShowingOtaDialog && uiState.isInstallingOtaUpdate -> null
                !uiState.isLoaded -> IfpProcessingOverlayState(
                    title = "Menyiapkan Panel IFP",
                    subtitle = "SMK Bhakti Kencana Ciawi · Memuat sistem keamanan kelas...",
                    badge = "MEMUAT"
                )
                uiState.isZeroTouchProvisioning -> IfpProcessingOverlayState(
                    title = "Konfigurasi Otomatis Zero-Touch",
                    subtitle = "Menyambungkan panel ke Server Sekolah & menyinkronkan data...",
                    badge = "ZERO-TOUCH"
                )
                uiState.isOpeningMaterial -> IfpProcessingOverlayState(
                    title = if (uiState.openingMaterialBadge == "SIMPAN BERKAS") {
                        "Menyimpan ke Berkas IFP"
                    } else {
                        "Menyiapkan Materi Mengajar"
                    },
                    subtitle = uiState.openingMaterialTitle.ifBlank { "Mengunduh materi dari Server Sekolah CasaOS..." },
                    badge = uiState.openingMaterialBadge
                )
                uiState.isVerifyingToken -> IfpProcessingOverlayState(
                    title = "Memverifikasi Akses Guru",
                    subtitle = "Memeriksa Token 6 digit / Kartu RFID dengan data sekolah...",
                    badge = "VERIFIKASI"
                )
                uiState.isPairingSubmitting -> IfpProcessingOverlayState(
                    title = "Menyandingkan Panel Kelas",
                    subtitle = "Mengunduh kunci TOTP, daftar kelas & daftar guru dari CasaOS...",
                    badge = "PAIRING"
                )
                uiState.isFetchingPairingClasses -> IfpProcessingOverlayState(
                    title = "Mengambil Daftar Kelas",
                    subtitle = "Menghubungi Server Sekolah CasaOS...",
                    badge = "SERVER"
                )
                uiState.isRunningSyncDiagnostics -> IfpProcessingOverlayState(
                    title = "Menjalankan Diagnosa Sinkronisasi",
                    subtitle = "Memeriksa jalur LAN, domain sekolah & status API token...",
                    badge = "DIAGNOSA"
                )
                uiState.isTestingConnection -> IfpProcessingOverlayState(
                    title = "Menguji Koneksi Server",
                    subtitle = "Mengecek koneksi internet & server lokal CasaOS...",
                    badge = "KONEKSI"
                )
                uiState.isSyncingWithServer -> IfpProcessingOverlayState(
                    title = "Menyinkronkan Data Sekolah",
                    subtitle = "Memperbarui daftar guru, kelas, token & pengumuman terbaru...",
                    badge = "SINKRONISASI"
                )
                uiState.isStartupSyncing -> IfpProcessingOverlayState(
                    title = "Menarik Data Terbaru dari Admin",
                    subtitle = "Memastikan data guru, RFID & token selalu mutakhir saat online...",
                    badge = "AUTO-SYNC"
                )
                else -> null
            }

            IfpProcessingOverlay(state = processingState)
        }
    }
}
