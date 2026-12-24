package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Class
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.casaos.CasaOsTemplates
import com.example.data.AppRole
import com.example.data.ClassRoomEntry
import com.example.data.ConnectionState
import com.example.data.TeacherEntry
import com.example.BuildConfig
import com.example.kiosk.KioskController
import com.example.ota.OtaUpdateManager
import com.example.security.TotpEngine
import com.example.ui.IfpGuardUiState
import com.example.ui.admin.AdminLteCard
import com.example.ui.admin.AdminLteMobileBottomBar
import com.example.ui.admin.AdminLteSection
import com.example.ui.admin.AdminLteSidebar
import com.example.ui.admin.AdminLteSmallBox
import com.example.ui.admin.AdminLteTopBar
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.QrScannerOverlay
import com.example.ui.components.TeacherRosterCard
import com.example.ui.components.VersionTagBadge
import com.example.ui.theme.AdminLteBorder
import com.example.ui.theme.AdminLteCanvasBg
import com.example.ui.theme.AdminLteDanger
import com.example.ui.theme.AdminLteInfo
import com.example.ui.theme.AdminLteInk
import com.example.ui.theme.AdminLteMuted
import com.example.ui.theme.AdminLteNeutralPillBg
import com.example.ui.theme.AdminLteSidebarActive
import com.example.ui.theme.AdminLteSuccess
import com.example.ui.theme.AdminLteSuccessOnPill
import com.example.ui.theme.AdminLteSuccessPillBg
import com.example.ui.theme.AdminLteTheme
import com.example.ui.theme.AdminLteWarning
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun AdminSettingsScreen(
    uiState: IfpGuardUiState,
    onGenerateFreshSecret: () -> String,
    onTestConnection: (String, String) -> Unit,
    onAddClassRoom: (String) -> Unit,
    onDeleteClassRoom: (ClassRoomEntry) -> Unit,
    onSelectActiveClassRoom: (ClassRoomEntry) -> Unit,
    onSyncClassesFromServer: () -> Unit,
    onSyncTwoWay: (forceMerge: Boolean) -> Unit,
    onSilentRefreshFromServer: () -> Unit = {},
    onRedeemQrPairing: (rawQr: String) -> Unit = {},
    onRunSyncDiagnostics: () -> Unit = {},
    onImportClassesUri: (Uri) -> Unit,
    onAddTeacher: (name: String, username: String, telegramUserId: String, guestMinutes: Int) -> Unit,
    onImportTeachersUri: (Uri) -> Unit,
    onDismissImportedSummary: () -> Unit,
    onRotateTeacherToken: (TeacherEntry) -> Unit,
    onDeleteTeacher: (TeacherEntry) -> Unit,
    onSyncTeachersFromServer: () -> Unit,
    onDismissIssuedToken: () -> Unit,
    onSetLockOnScreenOff: (Boolean) -> Unit,
    onLockAllPanels: () -> Unit,
    onCreateEmergencyGuestToken: (durationMinutes: Int) -> Unit,
    onToggleAdminTodo: (String) -> Unit,
    onAddAdminTodo: (String) -> Unit,
    onDeleteAdminTodo: (String) -> Unit,
    onMarkAdminTodoDone: (String) -> Unit,
    onChangeAdminPinQuick: (String) -> Unit,
    onCleanDummyTeachersQuick: () -> Unit,
    onReleaseKioskMaintenance: () -> Unit,
    onReapplyKioskHardening: () -> Unit,
    onSetIfpGuardEnabled: (Boolean) -> Unit = {},
    onOpenNativeDesktop: () -> Unit = {},
    onPauseAppForMaintenance: (durationMinutes: Int) -> Unit = {},
    onResumeAppFromMaintenance: () -> Unit = {},
    onClearDeviceOwnerPermanently: () -> Unit = {},
    onInstallAppUpdate: () -> Unit = {},
    onSave: (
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
    ) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(enabled = true) { onBack() }

    val excelMimeTypes = remember {
        arrayOf(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/csv",
            "text/comma-separated-values",
            "application/octet-stream"
        )
    }

    val importClassesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportClassesUri(uri)
    }

    val importTeachersLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportTeachersUri(uri)
    }

    val context = LocalContext.current
    var showPairingQrScanner by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPairingQrScanner = true
        } else {
            onShowMessage("Izin kamera diperlukan untuk Scan QR Pairing Web Admin")
        }
    }
    val openQrPairingScanner = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showPairingQrScanner = true
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    AdminLteTheme {
        var selectedSection by remember { mutableStateOf(AdminLteSection.DASHBOARD) }
        var isSidebarCollapsed by remember { mutableStateOf(false) }
        val drawerState = rememberDrawerState(DrawerValue.Closed)
        val scope = rememberCoroutineScope()

        // Immediately pull fresh teachers/classes/devices when opening or switching Admin tabs
        LaunchedEffect(selectedSection, uiState.config.casaOsApiToken) {
            if (uiState.config.casaOsApiToken.isNotBlank() &&
                (selectedSection == AdminLteSection.TEACHERS ||
                    selectedSection == AdminLteSection.CLASSES ||
                    selectedSection == AdminLteSection.DASHBOARD)
            ) {
                onSilentRefreshFromServer()
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(AdminLteCanvasBg)
        ) {
            val isWide = maxWidth >= 820.dp

            val contentBody: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AdminLteCanvasBg)
                ) {
                    AdminLteTopBar(
                        sectionTitle = selectedSection.label,
                        showMenuButton = true,
                        onOpenDrawer = {
                            if (isWide) {
                                isSidebarCollapsed = !isSidebarCollapsed
                            } else {
                                scope.launch { drawerState.open() }
                            }
                        },
                        onExitAdmin = onBack
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = if (isWide) 20.dp else 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val needsTokenSetup = uiState.config.casaOsApiToken.isBlank()
                        val syncErr = uiState.syncErrorMessage
                        if (needsTokenSetup || !syncErr.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFEE2E2),
                                border = BorderStroke(1.dp, AdminLteDanger),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudOff,
                                        contentDescription = null,
                                        tint = AdminLteDanger,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (needsTokenSetup) {
                                                "Belum Tersinkron ke Web CasaOS"
                                            } else {
                                                "Sinkronisasi Web Terganggu"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = AdminLteDanger
                                        )
                                        Text(
                                            text = syncErr ?: "Masukkan API Token Sekolah di menu Server & Sistem agar data kelas & guru otomatis sinkron 2 arah.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AdminLteInk
                                        )
                                    }
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Button(
                                            onClick = openQrPairingScanner,
                                            colors = ButtonDefaults.buttonColors(containerColor = AdminLteInfo),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("admin_banner_scan_qr_button")
                                        ) {
                                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text("Scan QR", style = MaterialTheme.typography.labelMedium)
                                        }
                                        if (selectedSection != AdminLteSection.SERVER) {
                                            OutlinedButton(
                                                onClick = { selectedSection = AdminLteSection.SERVER },
                                                border = BorderStroke(1.dp, AdminLteDanger),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("admin_fix_sync_banner_button")
                                            ) {
                                                Text("Diagnosa", style = MaterialTheme.typography.labelMedium, color = AdminLteDanger)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        when (selectedSection) {
                            AdminLteSection.DASHBOARD -> {
                                AdminDashboardTab(
                                    uiState = uiState,
                                    isWide = isWide,
                                    onSelectActiveClassRoom = onSelectActiveClassRoom,
                                    onLockAllPanels = onLockAllPanels,
                                    onCreateEmergencyGuestToken = onCreateEmergencyGuestToken,
                                    onToggleAdminTodo = onToggleAdminTodo,
                                    onAddAdminTodo = onAddAdminTodo,
                                    onDeleteAdminTodo = onDeleteAdminTodo,
                                    onMarkAdminTodoDone = onMarkAdminTodoDone,
                                    onChangeAdminPinQuick = onChangeAdminPinQuick,
                                    onCleanDummyTeachersQuick = onCleanDummyTeachersQuick,
                                    onDismissIssuedToken = onDismissIssuedToken,
                                    onSetIfpGuardEnabled = onSetIfpGuardEnabled,
                                    onOpenNativeDesktop = onOpenNativeDesktop,
                                    onPauseAppForMaintenance = onPauseAppForMaintenance,
                                    onResumeAppFromMaintenance = onResumeAppFromMaintenance,
                                    onShowMessage = onShowMessage,
                                    onSyncTwoWay = onSyncTwoWay,
                                    onNavigate = { selectedSection = it }
                                )
                            }
                            AdminLteSection.CLASSES -> {
                                AdminClassesTab(
                                    uiState = uiState,
                                    isWide = isWide,
                                    onAddClassRoom = onAddClassRoom,
                                    onImportClassesXlsx = { importClassesLauncher.launch(excelMimeTypes) },
                                    onDeleteClassRoom = onDeleteClassRoom,
                                    onSelectActiveClassRoom = onSelectActiveClassRoom,
                                    onSyncClassesFromServer = onSyncClassesFromServer,
                                    onSyncTwoWay = onSyncTwoWay
                                )
                            }
                            AdminLteSection.TEACHERS -> {
                                TeacherRosterCard(
                                    teachers = uiState.config.teachers,
                                    lastIssuedToken = uiState.lastIssuedTeacherToken,
                                    importedTeacherSummary = uiState.importedTeacherSummary,
                                    hasCasaOsUrl = uiState.config.casaOsUrl.isNotBlank(),
                                    serverUrl = uiState.config.casaOsUrl,
                                    onAddTeacher = onAddTeacher,
                                    onImportTeachersXlsx = { importTeachersLauncher.launch(excelMimeTypes) },
                                    onDismissImportedSummary = onDismissImportedSummary,
                                    onRotateToken = onRotateTeacherToken,
                                    onDeleteTeacher = onDeleteTeacher,
                                    onSyncFromServer = onSyncTeachersFromServer,
                                    onDismissIssuedToken = onDismissIssuedToken,
                                    onShowMessage = onShowMessage
                                )
                            }
                            AdminLteSection.SERVER -> {
                                AdminServerTab(
                                    uiState = uiState,
                                    isWide = isWide,
                                    onGenerateFreshSecret = onGenerateFreshSecret,
                                    onTestConnection = onTestConnection,
                                    onSyncTwoWay = onSyncTwoWay,
                                    onScanQrPairing = openQrPairingScanner,
                                    onRunSyncDiagnostics = onRunSyncDiagnostics,
                                    onSetLockOnScreenOff = onSetLockOnScreenOff,
                                    onSetIfpGuardEnabled = onSetIfpGuardEnabled,
                                    onOpenNativeDesktop = onOpenNativeDesktop,
                                    onReleaseKioskMaintenance = onReleaseKioskMaintenance,
                                    onReapplyKioskHardening = onReapplyKioskHardening,
                                    onClearDeviceOwnerPermanently = onClearDeviceOwnerPermanently,
                                    onInstallAppUpdate = onInstallAppUpdate,
                                    onSave = onSave,
                                    onShowMessage = onShowMessage
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (!isWide) {
                        AdminLteMobileBottomBar(
                            selectedSection = selectedSection,
                            onSelectSection = { selectedSection = it }
                        )
                    } else {
                        Spacer(modifier = Modifier.navigationBarsPadding())
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    AdminLteSidebar(
                        selectedSection = selectedSection,
                        activeClassName = uiState.config.roomName,
                        onSelectSection = { selectedSection = it },
                        onExitAdmin = onBack,
                        isCollapsed = isSidebarCollapsed,
                        onToggleCollapse = { isSidebarCollapsed = !isSidebarCollapsed }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        contentBody()
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        AdminLteSidebar(
                            selectedSection = selectedSection,
                            activeClassName = uiState.config.roomName,
                            onSelectSection = { sec ->
                                selectedSection = sec
                                scope.launch { drawerState.close() }
                            },
                            onExitAdmin = onBack
                        )
                    }
                ) {
                    contentBody()
                }
            }

            if (showPairingQrScanner) {
                QrScannerOverlay(
                    title = "Scan QR Pairing Web Admin",
                    hint = "Arahkan kamera ke QR Kode Pairing di Dashboard Web Admin CasaOS",
                    onQrScanned = { raw ->
                        showPairingQrScanner = false
                        onRedeemQrPairing(raw)
                    },
                    onClose = { showPairingQrScanner = false }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminDashboardTab(
    uiState: IfpGuardUiState,
    isWide: Boolean,
    onSelectActiveClassRoom: (ClassRoomEntry) -> Unit,
    onLockAllPanels: () -> Unit,
    onCreateEmergencyGuestToken: (Int) -> Unit,
    onToggleAdminTodo: (String) -> Unit,
    onAddAdminTodo: (String) -> Unit,
    onDeleteAdminTodo: (String) -> Unit,
    onMarkAdminTodoDone: (String) -> Unit,
    onChangeAdminPinQuick: (String) -> Unit,
    onCleanDummyTeachersQuick: () -> Unit,
    onDismissIssuedToken: () -> Unit,
    onSetIfpGuardEnabled: (Boolean) -> Unit,
    onOpenNativeDesktop: () -> Unit,
    onPauseAppForMaintenance: (durationMinutes: Int) -> Unit,
    onResumeAppFromMaintenance: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSyncTwoWay: (forceMerge: Boolean) -> Unit,
    onNavigate: (AdminLteSection) -> Unit
) {
    val context = LocalContext.current
    val cfg = uiState.config
    var activeClassMenuExpanded by remember { mutableStateOf(false) }
    var showLockAllConfirm by remember { mutableStateOf(false) }
    var showChangePinDialog by remember { mutableStateOf(false) }
    var quickNewPin by remember { mutableStateOf("") }
    var quickPinError by remember { mutableStateOf<String?>(null) }
    var emergencyDurationMinutes by remember { mutableIntStateOf(120) }
    var newTodoTitle by remember { mutableStateOf("") }
    val classCount = cfg.classRooms.size
    val unlockedCount = uiState.remoteDevices.count { !it.locked } +
        if (uiState.remoteDevices.isEmpty() && !cfg.isLocked) 1 else 0
    val isOnline = uiState.connectionState == ConnectionState.ONLINE

    // 4 Classic AdminLTE Colored KPI Small-Boxes
    if (isWide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AdminLteSmallBox(
                value = "$classCount",
                label = "Total Kelas",
                accentColor = AdminLteInfo,
                icon = Icons.Rounded.Class,
                modifier = Modifier.weight(1f)
            )
            AdminLteSmallBox(
                value = "$unlockedCount",
                label = "Panel Terbuka",
                accentColor = AdminLteSuccess,
                icon = Icons.Rounded.LockOpen,
                modifier = Modifier.weight(1f)
            )
            AdminLteSmallBox(
                value = "${cfg.teachers.size}",
                label = "Guru Terdaftar",
                accentColor = AdminLteWarning,
                icon = Icons.Rounded.Group,
                contentColor = AdminLteInk,
                modifier = Modifier.weight(1f)
            )
            AdminLteSmallBox(
                value = if (isOnline) "Online" else "Offline",
                label = "Server CasaOS",
                accentColor = if (isOnline) AdminLteSuccess else AdminLteDanger,
                icon = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                modifier = Modifier.weight(1f)
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminLteSmallBox(
                    value = "$classCount",
                    label = "Total Kelas",
                    accentColor = AdminLteInfo,
                    icon = Icons.Rounded.Class,
                    modifier = Modifier.weight(1f)
                )
                AdminLteSmallBox(
                    value = "${cfg.teachers.size}",
                    label = "Guru Terdaftar",
                    accentColor = AdminLteWarning,
                    icon = Icons.Rounded.Group,
                    contentColor = AdminLteInk,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminLteSmallBox(
                    value = "$unlockedCount",
                    label = "Panel Terbuka",
                    accentColor = AdminLteSuccess,
                    icon = Icons.Rounded.LockOpen,
                    modifier = Modifier.weight(1f)
                )
                AdminLteSmallBox(
                    value = if (isOnline) "Online" else "Offline",
                    label = "Server CasaOS",
                    accentColor = if (isOnline) AdminLteSuccess else AdminLteDanger,
                    icon = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Unified Master ON / OFF Switch Card for IFP Guard
    val isPausedNow = cfg.isMaintenancePausedNow(uiState.currentTimeMillis)
    val isGuardOn = !isPausedNow
    AdminLteCard(
        title = "Saklar Utama Kunci IFP",
        accentColor = if (isGuardOn) AdminLteInfo else AdminLteMuted,
        trailing = {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isGuardOn) AdminLteSuccessPillBg else AdminLteNeutralPillBg,
                border = BorderStroke(1.dp, if (isGuardOn) AdminLteInfo else AdminLteBorder)
            ) {
                Text(
                    text = if (isGuardOn) "ON · TERKUNCI" else "OFF · BEBAS ANDROID",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isGuardOn) AdminLteInfo else AdminLteMuted,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isGuardOn) AdminLteSuccessPillBg.copy(alpha = 0.55f) else AdminLteCanvasBg,
            border = BorderStroke(1.dp, if (isGuardOn) AdminLteInfo.copy(alpha = 0.45f) else AdminLteBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = if (isGuardOn) AdminLteInfo else AdminLteMuted,
                    modifier = Modifier.size(28.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isGuardOn) "Sistem Kunci IFP Aktif (ON)" else "Sistem Kunci IFP Nonaktif (OFF)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = AdminLteInk
                    )
                    Text(
                        text = if (isGuardOn) {
                            "Layar papan terkunci saat tidak dipakai guru & proteksi anti-oprek aktif. Geser saklar ke OFF kapan saja jika ingin memakai Android bebas."
                        } else {
                            "Kunci layar & kiosk dilepas. Papan Hisense bebas dipakai seperti Android biasa (tetap OFF meski di-restart sampai saklar digeser ON)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = AdminLteMuted
                    )
                }
                Switch(
                    checked = isGuardOn,
                    onCheckedChange = { nextOn -> onSetIfpGuardEnabled(nextOn) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AdminLteInfo,
                        uncheckedThumbColor = Color.White,
                        uncheckedTrackColor = AdminLteMuted.copy(alpha = 0.45f),
                        uncheckedBorderColor = AdminLteBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("master_ifp_guard_switch")
                )
            }
        }

        if (!isGuardOn) {
            Button(
                onClick = onOpenNativeDesktop,
                colors = ButtonDefaults.buttonColors(containerColor = AdminLteInfo, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("open_hisense_desktop_from_switch_button")
            ) {
                Icon(Icons.Rounded.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Buka Desktop Android Hisense", fontWeight = FontWeight.Bold)
            }
        }
    }

    // Active Device & Quick Role Card
    AdminLteCard(
        title = "Perangkat Ini",
        accentColor = AdminLteSidebarActive,
        trailing = {
            OutlinedButton(
                onClick = { onSyncTwoWay(true) },
                enabled = !uiState.isSyncingWithServer,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("admin_dashboard_sync_now_button")
            ) {
                if (uiState.isSyncingWithServer) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.size(6.dp))
                Text("Sinkron Web", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cfg.roomName,
                    style = MaterialTheme.typography.titleLarge,
                    color = AdminLteInk
                )
                Text(
                    text = "ID: ${cfg.deviceId} · Anti-Oprek: ${if (uiState.isDeviceOwner) "Aktif" else "Belum ADB"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AdminLteMuted
                )
            }
            TextButton(
                onClick = { onNavigate(AdminLteSection.CLASSES) },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Kelola Kelas", fontWeight = FontWeight.SemiBold)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InternetServerStatusPill(
                isInternetConnected = uiState.isInternetConnected,
                connectionState = uiState.connectionState
            )
            VersionTagBadge(
                availableUpdate = uiState.availableAppUpdate,
                onClickUpdate = { onNavigate(AdminLteSection.SERVER) }
            )
        }

        if (cfg.classRooms.isNotEmpty()) {
            ExposedDropdownMenuBox(
                expanded = activeClassMenuExpanded,
                onExpandedChange = { activeClassMenuExpanded = it },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = cfg.roomName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Pilih Kelas Aktif Panel Ini") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = activeClassMenuExpanded)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("admin_dashboard_class_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = activeClassMenuExpanded,
                    onDismissRequest = { activeClassMenuExpanded = false }
                ) {
                    cfg.classRooms.forEach { cls ->
                        DropdownMenuItem(
                            text = { Text(cls.name) },
                            onClick = {
                                activeClassMenuExpanded = false
                                onSelectActiveClassRoom(cls)
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = AdminLteBorder)

        Surface(
            color = AdminLteCanvasBg,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, AdminLteBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Mode Perangkat: Khusus Panel IFP Kelas",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AdminLteInk
                )
                Text(
                    text = "Aplikasi ini fokus menjaga layar IFP kelas. Untuk guru, cukup buka Web Portal Guru (${cfg.casaOsUrl.ifBlank { "https://ifp.adminbkc.web.id" }}/guru) atau Bot Telegram di HP — tanpa perlu install APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminLteMuted
                )
            }
        }
    }

    // Emergency Quick Actions Card (Abrupt Exit / Timed Emergency Token)
    AdminLteCard(
        title = "Aksi Darurat & Token Berjangka",
        accentColor = AdminLteDanger
    ) {
        Text(
            text = "Buat token darurat sementara untuk guru pengganti/tamu (otomatis hangus setelah masa berlaku habis), atau kunci semua panel sekaligus.",
            style = MaterialTheme.typography.bodyMedium,
            color = AdminLteMuted
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Masa Berlaku Token Darurat:",
                style = MaterialTheme.typography.labelMedium,
                color = AdminLteInk
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    30 to "30 mnt",
                    60 to "1 jam",
                    120 to "2 jam",
                    240 to "4 jam",
                    1440 to "1 hari",
                    10080 to "7 hari"
                ).forEach { (mins, label) ->
                    FilterChip(
                        selected = emergencyDurationMinutes == mins,
                        onClick = { emergencyDurationMinutes = mins },
                        label = { Text(label) },
                        modifier = Modifier.testTag("emergency_duration_chip_$mins")
                    )
                }
            }
        }

        uiState.lastIssuedTeacherToken?.let { issued ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AdminLteSuccessPillBg,
                border = BorderStroke(1.dp, AdminLteSuccess)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${issued.teacherName}: ${TotpEngine.formatCodeSpaced(issued.rawSixDigitToken)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        color = AdminLteSuccessOnPill,
                        fontWeight = FontWeight.Bold
                    )
                    val usernameHint = issued.username.takeIf { it.isNotBlank() }?.let { "@$it · " }.orEmpty()
                    Text(
                        text = "$usernameHint${issued.expiresLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AdminLteSuccessOnPill
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                val userText = issued.username.takeIf { it.isNotBlank() }?.let { " | Username: $it" }.orEmpty()
                                copyToClipboard(
                                    context,
                                    "Token Darurat IFP",
                                    "Token Darurat IFP SMK BKC Ciawi\n${issued.teacherName}$userText\nToken 6 digit: ${issued.rawSixDigitToken}\n${issued.expiresLabel}"
                                )
                                onShowMessage("Akun & token darurat disalin")
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Salin", color = AdminLteSuccessOnPill, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = onDismissIssuedToken,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Tutup", color = AdminLteDanger, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onCreateEmergencyGuestToken(emergencyDurationMinutes) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_emergency_guest_token_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Buat Token Darurat")
                }

                OutlinedButton(
                    onClick = { showLockAllConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminLteDanger),
                    border = BorderStroke(1.dp, AdminLteDanger),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_lock_all_panels_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Kunci Semua Panel")
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onCreateEmergencyGuestToken(emergencyDurationMinutes) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_emergency_guest_token_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Buat Token Darurat")
                }

                OutlinedButton(
                    onClick = { showLockAllConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AdminLteDanger),
                    border = BorderStroke(1.dp, AdminLteDanger),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_lock_all_panels_button")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Kunci Semua Panel")
                }
            }
        }
    }

    // Admin Go-Live Checklist (To-Do) Card
    val doneTodoCount = cfg.adminTodos.count { it.done }
    val totalTodoCount = cfg.adminTodos.size.coerceAtLeast(1)
    AdminLteCard(
        title = "To-Do Persiapan Admin ($doneTodoCount/${cfg.adminTodos.size})",
        accentColor = AdminLteWarning
    ) {
        LinearProgressIndicator(
            progress = { doneTodoCount.toFloat() / totalTodoCount.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = AdminLteSuccess,
            trackColor = AdminLteBorder
        )

        cfg.adminTodos.forEachIndexed { idx, todo ->
            if (idx > 0) HorizontalDivider(color = AdminLteBorder)
            val actionLabel: String? = when (todo.id) {
                "todo_change_pin" -> "Ganti PIN"
                "todo_deploy_casaos" -> "Salin Skrip"
                "todo_telegram_bot" -> "Salin Bot"
                "todo_adb_kiosk" -> "Salin ADB"
                "todo_share_wa" -> "Salin WA"
                else -> null
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(
                        checked = todo.done,
                        onCheckedChange = { onToggleAdminTodo(todo.id) },
                        colors = CheckboxDefaults.colors(checkedColor = AdminLteSuccess),
                        modifier = Modifier.testTag("admin_todo_checkbox_${todo.id}")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = todo.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = if (todo.done) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (todo.done) AdminLteMuted else AdminLteInk
                        )
                        if (todo.subtitle.isNotBlank()) {
                            Text(
                                text = todo.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = AdminLteMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = { onDeleteAdminTodo(todo.id) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus tugas",
                            tint = AdminLteMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (actionLabel != null && !todo.done) {
                    OutlinedButton(
                        onClick = {
                            when (todo.id) {
                                "todo_change_pin" -> {
                                    quickNewPin = ""
                                    quickPinError = null
                                    showChangePinDialog = true
                                }
                                "todo_deploy_casaos" -> {
                                    val script = CasaOsTemplates.buildOneClickPuttyInstaller(
                                        totpSecret = cfg.totpSecret,
                                        totpPeriodSeconds = cfg.totpPeriodSeconds,
                                        apiToken = cfg.casaOsApiToken
                                    )
                                    copyToClipboard(context, "Skrip Installer CasaOS + Tunnel", script)
                                    onShowMessage("Skrip 1-klik CasaOS + Cloudflare Tunnel disalin · Tempel di PuTTY")
                                }
                                "todo_telegram_bot" -> {
                                    copyToClipboard(context, "Setup Bot Telegram IFP", CasaOsTemplates.buildTelegramBotSetupSnippet())
                                    onShowMessage("Perintah aktivasi Bot Telegram disalin")
                                }
                                "todo_adb_kiosk" -> {
                                    copyToClipboard(context, "ADB Device Owner IFP", KioskController.adbDeviceOwnerCommand(context))
                                    onShowMessage("Perintah ADB Anti-Oprek disalin")
                                }
                                "todo_share_wa" -> {
                                    val waGuide = """
Assalamu'alaikum Bapak/Ibu Guru SMK Bhakti Kencana Ciawi.
Berikut panduan pemakaian aplikasi IFP SMK BKC Ciawi (3 langkah):
1. Pasang file APK yang dibagikan Admin.
2. Pilih menu "Masuk sebagai Guru", lalu masukkan Username & Password/Token masing-masing dari Admin.
3. Saat masuk kelas, cukup Scan QR di layar IFP atau pilih kelas -> tekan "Buka Layar". Setelah selesai mengajar, tekan "Kunci Layar" agar papan kembali terkunci.
(Cukup login 1x, selanjutnya otomatis tersimpan & token offline tetap jalan meski Wi-Fi gangguan.)
                                    """.trimIndent()
                                    copyToClipboard(context, "Panduan WA Guru IFP", waGuide)
                                    onMarkAdminTodoDone("todo_share_wa")
                                    onShowMessage("Template pesan WA guru disalin & ditandai selesai")
                                }
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .padding(start = 48.dp)
                            .heightIn(min = 42.dp)
                            .testTag("admin_todo_action_${todo.id}")
                    ) {
                        Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (showChangePinDialog) {
            var showQuickPin by remember { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { showChangePinDialog = false },
                title = { Text("Ganti PIN Admin") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Masukkan PIN Admin baru (4–8 angka).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = quickNewPin,
                            onValueChange = { next ->
                                quickNewPin = next.filter { it.isDigit() }.take(8)
                                quickPinError = null
                            },
                            label = { Text("PIN Admin Baru") },
                            singleLine = true,
                            isError = quickPinError != null,
                            supportingText = quickPinError?.let { { Text(it, color = AdminLteDanger) } },
                            visualTransformation = if (showQuickPin) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showQuickPin = !showQuickPin },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (showQuickPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showQuickPin) "Sembunyikan PIN" else "Tampilkan PIN"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_change_pin_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            when {
                                quickNewPin.length < 4 -> quickPinError = "Minimal 4 angka"
                                quickNewPin == "1234" -> quickPinError = "Gunakan PIN yang lebih aman"
                                else -> {
                                    onChangeAdminPinQuick(quickNewPin)
                                    showChangePinDialog = false
                                }
                            }
                        },
                        modifier = Modifier.testTag("quick_change_pin_confirm")
                    ) {
                        Text("Simpan PIN")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showChangePinDialog = false }) {
                        Text("Batal")
                    }
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newTodoTitle,
                onValueChange = { newTodoTitle = it.take(80) },
                label = { Text("Tambah catatan To-Do...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_add_todo_input")
            )
            Button(
                onClick = {
                    if (newTodoTitle.isNotBlank()) {
                        onAddAdminTodo(newTodoTitle)
                        newTodoTitle = ""
                    }
                },
                enabled = newTodoTitle.isNotBlank(),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("admin_add_todo_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah To-Do")
            }
        }

        OutlinedButton(
            onClick = {
                val waGuide = """
Assalamu'alaikum Bapak/Ibu Guru SMK Bhakti Kencana Ciawi.
Berikut panduan pemakaian aplikasi IFP SMK BKC Ciawi (3 langkah):
1. Pasang file APK yang dibagikan Admin.
2. Pilih menu "Masuk sebagai Guru", lalu masukkan Username & Password/Token masing-masing dari Admin.
3. Saat masuk kelas, cukup Scan QR di layar IFP atau pilih kelas -> tekan "Buka Layar". Setelah selesai mengajar, tekan "Kunci Layar" agar papan kembali terkunci.
(Cukup login 1x, selanjutnya otomatis tersimpan & token offline tetap jalan meski Wi-Fi gangguan.)
                """.trimIndent()
                copyToClipboard(context, "Panduan WA Guru IFP", waGuide)
                onShowMessage("Template pesan WA untuk guru disalin")
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_copy_wa_guide_button")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Salin Template Pesan WA Guru")
        }
    }

    if (showLockAllConfirm) {
        AlertDialog(
            onDismissRequest = { showLockAllConfirm = false },
            title = { Text("Kunci Semua Panel IFP?") },
            text = {
                Text("Layar panel ini dan semua panel yang terhubung ke server CasaOS akan segera dikunci.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLockAllConfirm = false
                        onLockAllPanels()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AdminLteDanger,
                        contentColor = Color.White
                    )
                ) {
                    Text("Kunci Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLockAllConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    // Connected Panels Status Table
    AdminLteCard(
        title = "Status Panel Kelas (CasaOS)",
        accentColor = AdminLteInfo
    ) {
        if (uiState.remoteDevices.isEmpty()) {
            Text(
                text = "Belum ada panel lain yang melapor ke CasaOS. Sambungkan server di menu Server & Sistem.",
                style = MaterialTheme.typography.bodyMedium,
                color = AdminLteMuted
            )
        } else {
            uiState.remoteDevices.forEachIndexed { idx, dev ->
                if (idx > 0) HorizontalDivider(color = AdminLteBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dev.roomName?.takeIf { it.isNotBlank() } ?: dev.deviceId,
                            style = MaterialTheme.typography.titleMedium,
                            color = AdminLteInk
                        )
                        Text(
                            text = dev.deviceId,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = AdminLteMuted
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (dev.locked) AdminLteNeutralPillBg else AdminLteSuccessPillBg,
                        border = BorderStroke(1.dp, if (dev.locked) AdminLteBorder else AdminLteSuccess)
                    ) {
                        Text(
                            text = if (dev.locked) "Terkunci" else {
                                dev.activeTeacherName?.takeIf { it.isNotBlank() } ?: "Terbuka"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (dev.locked) AdminLteInk else AdminLteSuccessOnPill,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminClassesTab(
    uiState: IfpGuardUiState,
    isWide: Boolean,
    onAddClassRoom: (String) -> Unit,
    onImportClassesXlsx: () -> Unit,
    onDeleteClassRoom: (ClassRoomEntry) -> Unit,
    onSelectActiveClassRoom: (ClassRoomEntry) -> Unit,
    onSyncClassesFromServer: () -> Unit,
    onSyncTwoWay: (forceMerge: Boolean) -> Unit
) {
    var newClassName by remember { mutableStateOf("") }
    val cfg = uiState.config

    AdminLteCard(
        title = "Tambah / Impor Identitas Kelas",
        accentColor = AdminLteSidebarActive,
        trailing = if (cfg.casaOsUrl.isNotBlank()) {
            {
                IconButton(
                    onClick = onSyncClassesFromServer,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = "Sinkron Kelas dari CasaOS",
                        tint = AdminLteSidebarActive
                    )
                }
            }
        } else null
    ) {
        Text(
            text = "Kelas yang ditambahkan di sini otomatis muncul di dropdown pemilihan kelas saat menyandingkan panel IFP.",
            style = MaterialTheme.typography.bodyMedium,
            color = AdminLteMuted
        )
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newClassName,
                    onValueChange = { newClassName = it.take(36) },
                    label = { Text("Nama Kelas / Ruangan") },
                    placeholder = { Text("Masukkan nama kelas atau ruangan") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_add_class_input")
                )
                Button(
                    onClick = {
                        if (newClassName.isNotBlank()) {
                            onAddClassRoom(newClassName.trim())
                            newClassName = ""
                        }
                    },
                    enabled = newClassName.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("admin_add_class_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Tambah")
                }
            }
        } else {
            OutlinedTextField(
                value = newClassName,
                onValueChange = { newClassName = it.take(36) },
                label = { Text("Nama Kelas / Ruangan") },
                placeholder = { Text("Masukkan nama kelas atau ruangan") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_add_class_input")
            )
            Button(
                onClick = {
                    if (newClassName.isNotBlank()) {
                        onAddClassRoom(newClassName.trim())
                        newClassName = ""
                    }
                },
                enabled = newClassName.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_add_class_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Tambah Kelas")
            }
        }
        OutlinedButton(
            onClick = onImportClassesXlsx,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_import_classes_xlsx_button")
        ) {
            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Impor Daftar Kelas dari Excel (.xlsx)")
        }
        OutlinedButton(
            onClick = { onSyncTwoWay(true) },
            enabled = !uiState.isSyncingWithServer,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_classes_merge_sync_button")
        ) {
            if (uiState.isSyncingWithServer) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.size(8.dp))
            Text("Sinkron 2 Arah (Gabung Data APK ↔ Web CasaOS)")
        }
        Text(
            text = "Format .xlsx: Kolom A = Nama Kelas (baris judul otomatis dilewati).",
            style = MaterialTheme.typography.labelMedium,
            color = AdminLteMuted
        )
    }

    AdminLteCard(
        title = "Daftar Kelas (${cfg.classRooms.size})",
        accentColor = AdminLteInfo
    ) {
        if (cfg.classRooms.isEmpty()) {
            Text(
                text = "Belum ada data kelas. Tambahkan nama kelas di form atas.",
                style = MaterialTheme.typography.bodyMedium,
                color = AdminLteMuted
            )
        } else {
            cfg.classRooms.forEachIndexed { idx, cls ->
                if (idx > 0) HorizontalDivider(color = AdminLteBorder)
                val isActive = cls.id == cfg.deviceId || cls.name.equals(cfg.roomName, ignoreCase = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = cls.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = AdminLteInk
                        )
                        Text(
                            text = cls.id,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = AdminLteMuted
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AdminLteSuccessPillBg,
                                border = BorderStroke(1.dp, AdminLteSuccess)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = AdminLteSuccessOnPill,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Aktif",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AdminLteSuccessOnPill
                                    )
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectActiveClassRoom(cls) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 42.dp)
                            ) {
                                Text("Pakai", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        IconButton(
                            onClick = { onDeleteClassRoom(cls) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus ${cls.name}",
                                tint = AdminLteDanger
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminServerTab(
    uiState: IfpGuardUiState,
    isWide: Boolean,
    onGenerateFreshSecret: () -> String,
    onTestConnection: (String, String) -> Unit,
    onSyncTwoWay: (forceMerge: Boolean) -> Unit,
    onScanQrPairing: () -> Unit,
    onRunSyncDiagnostics: () -> Unit,
    onSetLockOnScreenOff: (Boolean) -> Unit,
    onSetIfpGuardEnabled: (Boolean) -> Unit,
    onOpenNativeDesktop: () -> Unit,
    onReleaseKioskMaintenance: () -> Unit,
    onReapplyKioskHardening: () -> Unit,
    onClearDeviceOwnerPermanently: () -> Unit,
    onInstallAppUpdate: () -> Unit,
    onSave: (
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
    ) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val cfg = uiState.config

    var casaOsUrl by remember(cfg.casaOsUrl) { mutableStateOf(cfg.casaOsUrl) }
    var casaOsApiToken by remember(cfg.casaOsApiToken) { mutableStateOf(cfg.casaOsApiToken) }
    var telegramBotUsername by remember(cfg.telegramBotUsername) { mutableStateOf(cfg.telegramBotUsername) }
    var totpSecret by remember(cfg.totpSecret) { mutableStateOf(cfg.totpSecret) }
    var totpPeriodSeconds by remember(cfg.totpPeriodSeconds) { mutableIntStateOf(cfg.totpPeriodSeconds) }
    var defaultSessionMinutes by remember(cfg.defaultSessionMinutes) { mutableIntStateOf(cfg.defaultSessionMinutes) }
    var newAdminPin by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var secretError by remember { mutableStateOf<String?>(null) }

    var showApiToken by remember { mutableStateOf(false) }
    var showAdvancedNewPin by remember { mutableStateOf(false) }

    val adbCommand = remember(context) { KioskController.adbDeviceOwnerCommand(context) }

    AdminLteCard(
        title = "Koneksi Server CasaOS & Bot Telegram",
        accentColor = AdminLteSidebarActive
    ) {
        Button(
            onClick = onScanQrPairing,
            colors = ButtonDefaults.buttonColors(containerColor = AdminLteInfo, contentColor = Color.White),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_server_scan_qr_pairing_button")
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Scan QR Pairing Web Admin (1 Detik Sinkron)")
        }

        if (uiState.lastSyncedAtMillis > 0L) {
            val timeStr = remember(uiState.lastSyncedAtMillis) {
                java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("id", "ID"))
                    .format(java.util.Date(uiState.lastSyncedAtMillis))
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AdminLteSuccessPillBg,
                border = BorderStroke(1.dp, AdminLteSuccess)
            ) {
                Text(
                    text = "Terakhir sinkron: $timeStr · ${cfg.teachers.size} guru · ${cfg.classRooms.size} kelas",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AdminLteSuccessOnPill,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        OutlinedTextField(
            value = casaOsUrl,
            onValueChange = { casaOsUrl = it },
            label = { Text("URL Server CasaOS") },
            placeholder = { Text("https://ifp.adminbkc.web.id atau http://192.168.30.2:8788") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_casaos_url_input")
        )
        val looksLikePairingCode = casaOsApiToken.isNotEmpty() && casaOsApiToken.length <= 6 && casaOsApiToken.all { it.isDigit() }
        OutlinedTextField(
            value = casaOsApiToken,
            onValueChange = { casaOsApiToken = it },
            label = { Text("Kode Pairing 6 Digit atau API Token CasaOS") },
            placeholder = { Text("Ketik 6 angka (/pair) atau tempel API Token") },
            supportingText = { Text("Jika mengetik Kode Pairing 6 digit dari Web Admin / Bot Telegram, token permanen otomatis tersimpan saat Simpan Pengaturan.") },
            singleLine = true,
            visualTransformation = if (showApiToken || looksLikePairingCode) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(
                    onClick = { showApiToken = !showApiToken },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (showApiToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showApiToken) "Sembunyikan API Token" else "Tampilkan API Token"
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_casaos_token_input")
        )
        OutlinedTextField(
            value = telegramBotUsername,
            onValueChange = { telegramBotUsername = it.removePrefix("@").take(40) },
            label = { Text("Username Bot Telegram (Opsional)") },
            placeholder = { Text("Masukkan username bot tanpa @") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_bot_username_input")
        )

        val saveAction = {
            if (!TotpEngine.isValidSecret(totpSecret)) {
                secretError = "Kunci rahasia minimal 16 karakter Base32"
                showAdvanced = true
            } else {
                onSave(
                    cfg.role,
                    cfg.deviceId,
                    cfg.roomName,
                    casaOsUrl,
                    casaOsApiToken,
                    telegramBotUsername,
                    totpSecret,
                    totpPeriodSeconds,
                    defaultSessionMinutes,
                    newAdminPin.takeIf { it.length >= 4 }
                )
            }
        }
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onTestConnection(casaOsUrl, casaOsApiToken) },
                    enabled = casaOsUrl.isNotBlank() && !uiState.isTestingConnection,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_test_connection_button")
                ) {
                    if (uiState.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.action_test_connection))
                }

                Button(
                    onClick = saveAction,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .weight(1f)
                        .testTag("admin_save_button")
                ) {
                    Text("Simpan Pengaturan")
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = saveAction,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_save_button")
                ) {
                    Text("Simpan Pengaturan")
                }
                OutlinedButton(
                    onClick = { onTestConnection(casaOsUrl, casaOsApiToken) },
                    enabled = casaOsUrl.isNotBlank() && !uiState.isTestingConnection,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_test_connection_button")
                ) {
                    if (uiState.isTestingConnection) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.action_test_connection))
                }
            }
        }

        uiState.connectionTestMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (msg.startsWith("Terhubung")) AdminLteInfo else AdminLteDanger
            )
        }

        if (cfg.casaOsApiToken.isNotBlank()) {
            OutlinedButton(
                onClick = { onSyncTwoWay(true) },
                enabled = !uiState.isSyncingWithServer,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_server_sync_two_way_button")
            ) {
                if (uiState.isSyncingWithServer) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text("Sinkronkan 2 Arah Sekarang (APK ↔ Web CasaOS)")
            }
        }
    }

    // 1-Click Sync Diagnostics Card (Transparent 4-Step Check)
    AdminLteCard(
        title = "Diagnosa Sinkronisasi (APK ↔ Web)",
        accentColor = AdminLteInfo
    ) {
        Text(
            text = "Jika data guru atau kelas di APK terasa beda dengan Web Admin, tekan tombol di bawah untuk mengecek penyebab pastinya.",
            style = MaterialTheme.typography.bodySmall,
            color = AdminLteMuted
        )
        OutlinedButton(
            onClick = onRunSyncDiagnostics,
            enabled = !uiState.isRunningSyncDiagnostics,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_run_sync_diagnostics_button")
        ) {
            if (uiState.isRunningSyncDiagnostics) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Rounded.Troubleshoot, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.size(8.dp))
            Text(if (uiState.isRunningSyncDiagnostics) "Memeriksa Koneksi & Data..." else "Cek Diagnosa Sinkronisasi Sekarang")
        }

        uiState.syncDiagnosticReport?.let { rep ->
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AdminLteCanvasBg,
                border = BorderStroke(1.dp, AdminLteBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticRow("1. Internet", rep.internetOk, rep.internetDetail)
                    DiagnosticRow("2. Server CasaOS", rep.serverReachable, rep.serverDetail)
                    DiagnosticRow("3. Token Admin", rep.authOk, rep.authDetail)
                    val countsMatch = rep.serverTeacherCount != null &&
                        rep.serverTeacherCount == rep.localTeacherCount &&
                        (rep.serverClassCount == null || rep.serverClassCount == rep.localClassCount)
                    val dataDetail = if (rep.serverTeacherCount != null) {
                        "APK: ${rep.localTeacherCount} guru, ${rep.localClassCount} kelas · Web: ${rep.serverTeacherCount} guru, ${rep.serverClassCount ?: "-"} kelas"
                    } else {
                        "APK: ${rep.localTeacherCount} guru, ${rep.localClassCount} kelas · Web: belum terbaca"
                    }
                    DiagnosticRow("4. Data Guru & Kelas", countsMatch, dataDetail)

                    HorizontalDivider(color = AdminLteBorder)
                    Text(
                        text = "Saran: ${rep.summaryAdvice}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (rep.authOk && countsMatch) AdminLteInfo else AdminLteDanger
                    )
                    if (rep.authOk) {
                        Button(
                            onClick = { onSyncTwoWay(true) },
                            enabled = !uiState.isSyncingWithServer,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminLteSuccess, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_diag_force_sync_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Samakan Data Sekarang (APK ↔ Web)")
                        }
                    }
                }
            }
        }
    }

    // Expandable Advanced Security Card
    AdminLteCard(
        title = "Pengaturan Lanjutan (Token Offline & PIN)",
        accentColor = AdminLteWarning,
        onHeaderClick = { showAdvanced = !showAdvanced },
        trailing = {
            IconButton(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("admin_toggle_advanced_button")
            ) {
                Icon(
                    imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = "Buka pengaturan lanjutan",
                    tint = AdminLteInk
                )
            }
        }
    ) {
        if (!showAdvanced) {
            Text(
                text = "Interval token offline: ${totpPeriodSeconds / 60} mnt · Auto-lock: ${if (defaultSessionMinutes > 0) "$defaultSessionMinutes mnt" else "Tanpa Batas (Disarankan)"} (ketuk untuk ubah)",
                style = MaterialTheme.typography.bodyMedium,
                color = AdminLteMuted
            )
        } else {
            OutlinedTextField(
                value = totpSecret,
                onValueChange = {
                    totpSecret = it.uppercase()
                    secretError = null
                },
                label = { Text("Kunci Rahasia TOTP & QR (Base32)") },
                singleLine = true,
                isError = secretError != null,
                supportingText = secretError?.let { { Text(it, color = AdminLteDanger) } },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                trailingIcon = {
                    Row {
                        IconButton(
                            onClick = {
                                copyToClipboard(context, "Kunci Rahasia IFP", totpSecret)
                                onShowMessage("Kunci rahasia disalin")
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin")
                        }
                        IconButton(
                            onClick = { totpSecret = onGenerateFreshSecret() },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "Acak baru")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Interval Pergantian Token Offline:",
                    style = MaterialTheme.typography.labelLarge,
                    color = AdminLteInk
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(60 to "1 mnt", 300 to "5 mnt", 900 to "15 mnt", 3600 to "1 jam").forEach { (sec, label) ->
                        FilterChip(
                            selected = totpPeriodSeconds == sec,
                            onClick = { totpPeriodSeconds = sec },
                            label = { Text(label) }
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Durasi Auto-Lock Layar Default:",
                    style = MaterialTheme.typography.labelLarge,
                    color = AdminLteInk
                )
                Text(
                    text = "Tips nyaman mengajar: pilih Tanpa Batas agar layar tetap terbuka sampai guru mengunci manual atau IFP dimatikan (tidak memutus pelajaran).",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminLteMuted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0 to "Tanpa Batas (Disarankan)", 45 to "45 mnt", 90 to "90 mnt", 120 to "2 jam").forEach { (mins, label) ->
                        FilterChip(
                            selected = defaultSessionMinutes == mins,
                            onClick = { defaultSessionMinutes = mins },
                            label = { Text(label) },
                            modifier = Modifier.testTag("admin_session_duration_chip_$mins")
                        )
                    }
                }
            }
            OutlinedTextField(
                value = newAdminPin,
                onValueChange = { next -> newAdminPin = next.filter { it.isDigit() }.take(8) },
                label = { Text("Ganti PIN Admin (Kosongkan jika tetap)") },
                singleLine = true,
                visualTransformation = if (showAdvancedNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                trailingIcon = {
                    IconButton(
                        onClick = { showAdvancedNewPin = !showAdvancedNewPin },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (showAdvancedNewPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showAdvancedNewPin) "Sembunyikan PIN" else "Tampilkan PIN"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // CasaOS Docker Compose + AdminLTE Web Dashboard Export Card
    AdminLteCard(
        title = "Instalasi CasaOS & Anti-Oprek Android 13",
        accentColor = AdminLteSuccess
    ) {
        Text(
            text = "1. CasaOS Server (container ifp-bkc di port 8788 · aman dari port 80 & 8787 · hemat RAM ~40 MB):",
            style = MaterialTheme.typography.labelLarge,
            color = AdminLteInk
        )
        OutlinedButton(
            onClick = {
                val yaml = CasaOsTemplates.buildDockerCompose(
                    totpSecret = totpSecret,
                    totpPeriodSeconds = totpPeriodSeconds,
                    apiToken = casaOsApiToken
                )
                copyToClipboard(context, "CasaOS docker-compose.yml", yaml)
                onShowMessage("docker-compose.yml ifp-bkc (port 8788) disalin")
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("copy_casaos_compose_button")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Salin docker-compose.yml (Port 8788)")
        }

        OutlinedButton(
            onClick = {
                copyToClipboard(
                    context,
                    "Panduan PuTTY & Cloudflare Tunnel serverbkc",
                    CasaOsTemplates.buildCloudflareTunnelGuide()
                )
                onShowMessage("Panduan PuTTY & Cloudflare Tunnel (ifp.adminbkc.web.id) disalin")
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("copy_cloudflare_guide_button")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Salin Panduan PuTTY & Tunnel (ifp.adminbkc.web.id)")
        }

        HorizontalDivider(color = AdminLteBorder)

        Text(
            text = "2. Proteksi Auto-Boot & Anti-Oprek Android 13 (${if (uiState.isDeviceOwner) "AKTIF" else "Jalankan sekali via ADB"}):",
            style = MaterialTheme.typography.labelLarge,
            color = AdminLteInk
        )
        Text(
            text = "Saat Device Owner aktif, IFP otomatis menyala langsung ke layar kunci (Home Launcher), serta memblokir Uninstall, Safe Mode, dan Factory Reset oleh siswa.",
            style = MaterialTheme.typography.bodyMedium,
            color = AdminLteMuted
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (uiState.isDeviceOwner) AdminLteSuccessPillBg else AdminLteNeutralPillBg,
                border = BorderStroke(1.dp, if (uiState.isDeviceOwner) AdminLteSuccess else AdminLteBorder)
            ) {
                Text(
                    text = if (uiState.isDeviceOwner) "Device Owner: AKTIF" else "Device Owner: Belum ADB",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (uiState.isDeviceOwner) AdminLteSuccessOnPill else AdminLteInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (uiState.isHardeningActive) AdminLteSuccessPillBg else AdminLteNeutralPillBg,
                border = BorderStroke(1.dp, if (uiState.isHardeningActive) AdminLteInfo else AdminLteBorder)
            ) {
                Text(
                    text = if (uiState.isHardeningActive) {
                        "Anti-Uninstall · Safe Mode · Reset: AKTIF"
                    } else {
                        "Anti-Oprek Ekstra: Menunggu ADB"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (uiState.isHardeningActive) AdminLteInfo else AdminLteInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (uiState.isHomeLauncherEnabled || uiState.isDeviceOwner) AdminLteSuccessPillBg else AdminLteNeutralPillBg,
                border = BorderStroke(1.dp, AdminLteBorder)
            ) {
                Text(
                    text = when {
                        uiState.isMaintenanceUnlocked -> "Auto-Boot Home: Maintenance"
                        uiState.isDeviceOwner -> "Auto-Boot Home: Siap Otomatis"
                        uiState.isHomeLauncherEnabled -> "Auto-Boot Home: Aktif"
                        else -> "Auto-Boot Home: Standby"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AdminLteInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = AdminLteCanvasBg,
            border = BorderStroke(1.dp, AdminLteBorder)
        ) {
            Text(
                text = adbCommand,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                color = AdminLteInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    copyToClipboard(context, "Perintah ADB Device Owner", adbCommand)
                    onShowMessage("Perintah ADB disalin")
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("copy_adb_command_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Salin Perintah ADB")
            }

            val isGuardOnServerTab = !cfg.isMaintenancePausedNow(uiState.currentTimeMillis)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AdminLteCanvasBg,
                border = BorderStroke(1.dp, AdminLteBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saklar Kunci IFP (${if (isGuardOnServerTab) "ON" else "OFF"})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AdminLteInk
                        )
                        Text(
                            text = if (isGuardOnServerTab) "Panel terkunci otomatis dan sinkron ke CasaOS." else "Panel dalam mode bebas Android.",
                            style = MaterialTheme.typography.labelMedium,
                            color = AdminLteMuted
                        )
                    }
                    Switch(
                        checked = isGuardOnServerTab,
                        onCheckedChange = { onSetIfpGuardEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AdminLteInfo,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = AdminLteMuted.copy(alpha = 0.45f),
                            uncheckedBorderColor = AdminLteBorder
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("server_tab_guard_switch")
                    )
                }
            }

            if (!isGuardOnServerTab) {
                OutlinedButton(
                    onClick = onOpenNativeDesktop,
                    border = BorderStroke(1.dp, AdminLteInfo),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("server_tab_open_desktop_button")
                ) {
                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null, tint = AdminLteInfo, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Buka Desktop Android Hisense", color = AdminLteInfo, fontWeight = FontWeight.Bold)
                }
            }

            if (uiState.isDeviceOwner) {
                var showClearOwnerDialog by remember { mutableStateOf(false) }
                val isHardeningSwitchOn = uiState.isHardeningActive && !uiState.isMaintenanceUnlocked

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AdminLteCanvasBg,
                    border = BorderStroke(1.dp, AdminLteBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saklar Proteksi Anti-Oprek (${if (isHardeningSwitchOn) "ON" else "OFF"})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = AdminLteInk
                            )
                            Text(
                                text = if (isHardeningSwitchOn) "Blokir factory reset, safe mode, & uninstall aktif." else "Blokir anti-oprek dilepas sementara untuk servis.",
                                style = MaterialTheme.typography.labelMedium,
                                color = AdminLteMuted
                            )
                        }
                        Switch(
                            checked = isHardeningSwitchOn,
                            onCheckedChange = { enable ->
                                if (enable) onReapplyKioskHardening() else onReleaseKioskMaintenance()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AdminLteInfo,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = AdminLteMuted.copy(alpha = 0.45f),
                                uncheckedBorderColor = AdminLteBorder
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("anti_oprek_hardening_switch")
                        )
                    }
                }

                OutlinedButton(
                    onClick = { showClearOwnerDialog = true },
                    border = BorderStroke(1.dp, AdminLteDanger.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("clear_device_owner_button")
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AdminLteDanger, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Cabut Device Owner (Untuk Uninstall / Servis)", color = AdminLteDanger)
                }

                if (showClearOwnerDialog) {
                    AlertDialog(
                        onDismissRequest = { showClearOwnerDialog = false },
                        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AdminLteDanger) },
                        title = { Text("Cabut Device Owner Permanen?") },
                        text = {
                            Text(
                                "Tindakan ini mencabut hak Device Owner agar aplikasi IFP bisa di-uninstall normal atau panel Hisense dikirim servis.\n\nUntuk memasang mode Kiosk lagi nanti, jalankan ulang installer 1-klik dari laptop/flashdisk."
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showClearOwnerDialog = false
                                    onClearDeviceOwnerPermanently()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AdminLteDanger, contentColor = Color.White),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("confirm_clear_device_owner_button")
                            ) {
                                Text("Ya, Cabut Device Owner")
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { showClearOwnerDialog = false },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Batal")
                            }
                        }
                    )
                }
            }
        }
    }

    // OTA Auto-Update Status & Manual Trigger Card
    AdminLteCard(
        title = "Pembaruan Otomatis Aplikasi (OTA)",
        accentColor = AdminLteSuccess
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val upd = uiState.availableAppUpdate
            val currentTag = OtaUpdateManager.currentAppVersionTag()
            val latestTag = upd?.let { OtaUpdateManager.formatVersionTag(it.versionName, it.versionCode) }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (upd != null) AdminLteSuccessPillBg else AdminLteNeutralPillBg,
                border = BorderStroke(1.dp, if (upd != null) AdminLteSuccess else AdminLteBorder)
            ) {
                Text(
                    text = if (latestTag != null) {
                        "Tersedia Pembaruan: $latestTag"
                    } else {
                        "Terpasang: $currentTag · Terbaru"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = if (upd != null) AdminLteSuccessOnPill else AdminLteInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Text(
                text = if (upd != null && latestTag != null) {
                    "Versi terpasang: $currentTag. " +
                        "Server CasaOS memiliki $latestTag (kode identik dengan Web Admin). " +
                        if (uiState.isDeviceOwner) {
                            "Panel IFP akan memperbarui otomatis saat layar terkunci (jam ${upd.windowHoursWib} WIB) atau tekan tombol di bawah."
                        } else {
                            "Tekan tombol di bawah untuk langsung memperbarui tanpa menghapus APK lama."
                        }
                } else {
                    "Versi terpasang: $currentTag (kode identik dengan Web Admin). " +
                        "Unggah APK terbaru 1x di Web Admin CasaOS agar semua Panel IFP (Device Owner) otomatis memperbarui dirinya sendiri di jam sore saat layar terkunci."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AdminLteMuted
            )
            if (uiState.isInstallingOtaUpdate) {
                Text(
                    text = uiState.otaStatusMessage ?: "Mengunduh pembaruan... ${uiState.otaDownloadProgressPercent}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = AdminLteInfo
                )
            }
            Button(
                onClick = onInstallAppUpdate,
                enabled = !uiState.isInstallingOtaUpdate,
                colors = ButtonDefaults.buttonColors(containerColor = AdminLteInfo, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_check_install_ota_button")
            ) {
                Text(
                    text = when {
                        uiState.isInstallingOtaUpdate -> "Memproses Update (${uiState.otaDownloadProgressPercent}%)..."
                        latestTag != null -> "Perbarui ke $latestTag Sekarang"
                        else -> "Cek Pembaruan dari Server CasaOS"
                    }
                )
            }
        }
    }

    // Automatic Abrupt-Exit Protection + Operator Recovery & Troubleshooting Card
    AdminLteCard(
        title = "Proteksi Keluar Dadakan & Panduan Kendala",
        accentColor = AdminLteInfo
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kunci Otomatis Saat Layar Mati",
                    style = MaterialTheme.typography.titleMedium,
                    color = AdminLteInk
                )
                Text(
                    text = "Jika guru mematikan layar IFP saat keluar dadakan, sesi langsung terkunci otomatis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AdminLteMuted
                )
            }
            Switch(
                checked = cfg.lockOnScreenOff,
                onCheckedChange = onSetLockOnScreenOff,
                modifier = Modifier.testTag("admin_lock_screen_off_switch")
            )
        }

        HorizontalDivider(color = AdminLteBorder)

        Text(
            text = "• Guru keluar dadakan: Aktifkan auto-lock (45/90 mnt), kunci lewat notifikasi atas, tombol Kunci Semua di Dashboard, atau /kunci di Telegram.\n" +
                "• Mati lampu / restart paksa: Aplikasi otomatis mengunci saat menyala lagi; aktifkan ADB Device Owner agar siswa tidak bisa keluar.\n" +
                "• Wi-Fi / CasaOS sedang mati: Tetap bisa buka layar pakai Token Guru lokal atau Token Dinamis Offline.\n" +
                "• Guru pengganti mendadak: Gunakan tombol Token Tamu 2j di Dashboard.",
            style = MaterialTheme.typography.bodyMedium,
            color = AdminLteMuted
        )

        OutlinedButton(
            onClick = {
                val backupText = buildString {
                    appendLine("=== CADANGAN OPERATOR IFP SMK BHAKTI KENCANA CIAWI ===")
                    appendLine("URL CasaOS: ${cfg.casaOsUrl.ifBlank { "(Belum diatur)" }}")
                    appendLine("Bot Telegram: ${cfg.telegramBotUsername.ifBlank { "-" }}")
                    appendLine("Kunci Rahasia TOTP: ${cfg.totpSecret}")
                    appendLine("Interval TOTP: ${cfg.totpPeriodSeconds} detik")
                    appendLine("Daftar Kelas (${cfg.classRooms.size}): ${cfg.classRooms.joinToString(", ") { it.name }}")
                    appendLine("(Catatan: Simpan di tempat aman operator IT. PIN Admin tidak disertakan demi keamanan.)")
                }
                copyToClipboard(context, "Cadangan Konfigurasi IFP SMK BKC Ciawi", backupText)
                onShowMessage("Catatan cadangan operator disalin")
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("admin_copy_operator_backup_button")
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.size(8.dp))
            Text("Salin Catatan Cadangan Operator IT")
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    ok: Boolean,
    detail: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = if (ok) "Normal" else "Perlu perhatian",
            tint = if (ok) AdminLteInfo else AdminLteDanger,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = AdminLteInk
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) AdminLteMuted else AdminLteDanger
            )
        }
    }
}

