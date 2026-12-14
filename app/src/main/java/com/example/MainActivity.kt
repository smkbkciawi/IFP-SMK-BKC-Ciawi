package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppRole
import com.example.kiosk.KioskController
import com.example.ui.IfpGuardViewModel
import com.example.ui.components.AdminPinDialog
import com.example.ui.components.AppUpdateAvailableDialog
import com.example.ui.screens.AdminSettingsScreen
import com.example.ui.screens.IfpLockScreen
import com.example.ui.screens.IfpUnlockedScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.screens.TeacherControlScreen
import com.example.ui.theme.IfpGuardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: IfpGuardViewModel by viewModels()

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
        viewModel.refreshDeviceOwnerStatus()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == ACTION_LOCK_NOW) {
            viewModel.lockIfpScreen(notifyServer = true, reason = "Layar dikunci otomatis")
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
    val shouldKeepScreenOn = uiState.isLoaded && uiState.config.role == AppRole.IFP
    LaunchedEffect(shouldKeepScreenOn) {
        onSyncKeepScreenOn(shouldKeepScreenOn)
    }

    // Enforce Android 13 Lock Task Mode only when in IFP mode, locked, and not inside Admin settings
    val shouldEnforceKioskLock = uiState.isLoaded &&
        uiState.config.isSetupComplete &&
        uiState.config.role == AppRole.IFP &&
        uiState.config.isLocked &&
        !uiState.showAdminSettings &&
        !uiState.isMaintenanceUnlocked

    LaunchedEffect(shouldEnforceKioskLock) {
        onSyncLockTask(shouldEnforceKioskLock)
    }

    // Request POST_NOTIFICATIONS on Android 13+ when IFP enters unlocked mode so quick-lock notification is visible
    LaunchedEffect(uiState.config.isSetupComplete, uiState.config.role, uiState.config.isLocked) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            uiState.config.isSetupComplete &&
            uiState.config.role == AppRole.IFP &&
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
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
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
                        onTeacherLogin = viewModel::loginAsTeacher,
                        onClearTeacherLoginError = viewModel::clearTeacherLoginError,
                        onFetchPairingClasses = viewModel::fetchClassesForPairing,
                        onCompleteSimpleSetup = viewModel::completeSimpleSetup,
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup
                    )
                }
                uiState.config.role == AppRole.TEACHER -> {
                    TeacherControlScreen(
                        uiState = uiState,
                        onSelectTargetDevice = viewModel::selectTargetDevice,
                        onSelectDuration = viewModel::selectUnlockDuration,
                        onRemoteUnlock = viewModel::sendRemoteUnlock,
                        onRemoteLock = viewModel::sendRemoteLock,
                        onQrScanned = viewModel::handleScannedQrPayload,
                        onRefreshServer = viewModel::refreshTeacherServerState,
                        onSendSupportMessage = viewModel::sendSupportMessageToAdmin,
                        onRefreshSupportMessages = viewModel::refreshSupportMessages,
                        onMarkSupportChatRead = viewModel::markSupportChatRead,
                        onOpenAdmin = viewModel::openAdminPinDialog,
                        onLogout = viewModel::logoutTeacherMode,
                        onInstallAppUpdate = viewModel::installAvailableAppUpdate,
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup,
                        onShowMessage = viewModel::showMessage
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
                        onReopenUpdatePopup = viewModel::reopenAppUpdatePopup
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
            if (popupRelease != null &&
                popupRelease.versionCode != uiState.dismissedOtaVersionCode &&
                !uiState.showAdminPinDialog
            ) {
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
        }
    }
}
