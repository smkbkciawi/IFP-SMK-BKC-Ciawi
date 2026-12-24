package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.ConnectionState
import com.example.data.SupportMessageDto
import com.example.ota.OtaUpdateManager
import com.example.security.TotpEngine
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.QrScannerOverlay
import com.example.ui.components.VersionTagBadge
import com.example.ui.components.timeAwareIndonesianGreeting
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TargetClassOption(
    val deviceId: String,
    val label: String,
    val statusBadge: String?
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TeacherControlScreen(
    uiState: IfpGuardUiState,
    onSelectTargetDevice: (String) -> Unit,
    onSelectDuration: (Int) -> Unit,
    onRemoteUnlock: (String, String?, Int) -> Unit,
    onRemoteLock: (String, String?) -> Unit,
    onQrScanned: (String) -> Unit,
    onRefreshServer: () -> Unit,
    onSendSupportMessage: (String, String) -> Unit = { _, _ -> },
    onRefreshSupportMessages: () -> Unit = {},
    onMarkSupportChatRead: () -> Unit = {},
    onOpenAdmin: () -> Unit,
    onLogout: () -> Unit,
    onInstallAppUpdate: () -> Unit = {},
    onReopenUpdatePopup: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var manualDeviceId by remember(uiState.selectedTargetDeviceId) {
        mutableStateOf(uiState.selectedTargetDeviceId)
    }
    var showQrScanner by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAdminChatDialog by remember { mutableStateOf(false) }
    var classMenuExpanded by remember { mutableStateOf(false) }

    val classOptions = remember(uiState.remoteDevices, uiState.config.classRooms) {
        val map = LinkedHashMap<String, TargetClassOption>()
        uiState.remoteDevices.forEach { dev ->
            val label = dev.roomName?.takeIf { it.isNotBlank() } ?: dev.deviceId
            val status = if (dev.locked) {
                "Terkunci"
            } else {
                dev.activeTeacherName?.takeIf { it.isNotBlank() }?.let { "Aktif ($it)" } ?: "Terbuka"
            }
            map[dev.deviceId] = TargetClassOption(dev.deviceId, label, status)
        }
        uiState.config.classRooms.forEach { cls ->
            if (!map.containsKey(cls.id)) {
                map[cls.id] = TargetClassOption(cls.id, cls.name, null)
            }
        }
        map.values.toList()
    }

    val selectedOption = remember(manualDeviceId, classOptions) {
        classOptions.firstOrNull { it.deviceId.equals(manualDeviceId, ignoreCase = true) }
            ?: classOptions.firstOrNull()
    }
    val effectiveTargetDeviceId = selectedOption?.deviceId ?: manualDeviceId
    val selectedOptionLabel = remember(selectedOption, manualDeviceId) {
        selectedOption?.let { opt ->
            if (opt.statusBadge != null) "${opt.label} (${opt.statusBadge})" else opt.label
        } ?: manualDeviceId.ifBlank { "Pilih Kelas..." }
    }

    val greetingWord = remember(uiState.currentTimeMillis / 60_000L) {
        timeAwareIndonesianGreeting(uiState.currentTimeMillis)
    }
    val teacherDisplayName = uiState.config.loggedInTeacherName
        .takeIf { it.isNotBlank() }
        ?: "Bapak / Ibu Guru"
    val teacherUsername = uiState.config.loggedInTeacherUsername

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                showQrScanner = true
            } else {
                onShowMessage("Izin kamera ditolak · Gunakan tombol Buka Layar atau Token Offline")
            }
        }
    )

    if (showQrScanner) {
        QrScannerOverlay(
            onQrScanned = { rawText ->
                showQrScanner = false
                onQrScanned(rawText)
            },
            onClose = { showQrScanner = false }
        )
        return
    }

    GlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Glass Navigation Header: School crest + Admin & Logout frosted pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                            contentDescription = stringResource(R.string.cd_school_logo),
                            modifier = Modifier.size(38.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.school_full_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Mode Guru",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPill(
                            onClick = onOpenAdmin,
                            contentPadding = PaddingValues(11.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("teacher_admin_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = stringResource(R.string.cd_admin_settings),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        GlassPill(
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { showLogoutDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("teacher_logout_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Keluar dari Mode Guru",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Keluar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Compact Internet Status + Identical Version Code Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InternetServerStatusPill(
                        isInternetConnected = uiState.isInternetConnected,
                        connectionState = uiState.connectionState
                    )
                    VersionTagBadge(
                        availableUpdate = uiState.availableAppUpdate,
                        onClickUpdate = onReopenUpdatePopup
                    )
                }

                val pendingUpdate = uiState.availableAppUpdate
                if (pendingUpdate != null) {
                    val latestTag = OtaUpdateManager.formatVersionTag(
                        pendingUpdate.versionName,
                        pendingUpdate.versionCode
                    )
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teacher_app_update_banner"),
                        cornerRadius = 22.dp,
                        highlightAccent = MaterialTheme.colorScheme.primary,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Pembaruan Aplikasi Tersedia",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update Tersedia ($latestTag)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = uiState.otaStatusMessage
                                        ?: "Perbarui langsung tanpa menghapus aplikasi lama.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onInstallAppUpdate,
                                enabled = !uiState.isInstallingOtaUpdate,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("teacher_install_update_button")
                            ) {
                                Text(
                                    text = if (uiState.isInstallingOtaUpdate) {
                                        "${uiState.otaDownloadProgressPercent}%"
                                    } else {
                                        "Update"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        if (uiState.isInstallingOtaUpdate) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (uiState.otaDownloadProgressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Personalized Warm Teacher Greeting Card (Glassmorphism)
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teacher_greeting_card"),
                    cornerRadius = 28.dp,
                    highlightAccent = MaterialTheme.colorScheme.secondary,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPill(
                            tint = MaterialTheme.colorScheme.secondary,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WavingHand,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = greetingWord,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        if (teacherUsername.isNotBlank()) {
                            GlassPill(
                                tint = Color.White,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "@$teacherUsername",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "$greetingWord, $teacherDisplayName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("teacher_greeting_text")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Semangat mengajar hari ini. Pilih kelas tujuan atau scan QR di layar IFP untuk mulai.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Primary Action: Scan Dynamic QR on IFP Screen
                val hasServerUrl = true
                Button(
                    onClick = {
                        if (!hasServerUrl) {
                            onShowMessage("Atur URL CasaOS di Pengaturan Admin untuk Scan QR")
                            return@Button
                        }
                        val hasCam = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) {
                            showQrScanner = true
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("teacher_scan_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = "Scan QR Layar IFP",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                // CARD 1: Live Offline TOTP Token (Frosted Glass)
                val period = uiState.config.totpPeriodSeconds.coerceAtLeast(30)
                val progress = (uiState.totpRemainingSeconds.toFloat() / period.toFloat()).coerceIn(0f, 1f)
                val formattedToken = TotpEngine.formatCodeSpaced(uiState.liveTotpCode)

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    highlightAccent = MaterialTheme.colorScheme.primary,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Token Dinamis Offline",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            GlassPill(
                                tint = MaterialTheme.colorScheme.primary,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Tiap ${period / 60} mnt",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formattedToken,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 40.sp,
                                    letterSpacing = 2.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("teacher_totp_code_text")
                            )

                            GlassPill(
                                onClick = {
                                    copyToClipboard(context, "Token IFP", uiState.liveTotpCode)
                                    onShowMessage("Token ${uiState.liveTotpCode} disalin")
                                },
                                contentPadding = PaddingValues(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("copy_totp_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = stringResource(R.string.cd_copy_token),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Text(
                            text = "Berubah dalam ${formatDurationHms(uiState.totpRemainingSeconds.toLong())} · Tetap aktif tanpa Wi-Fi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // CARD 2: Remote Lock/Unlock via CasaOS LAN Server with Class Dropdown
                val isOnline = uiState.connectionState == ConnectionState.ONLINE

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                                Column {
                                    Text(
                                        text = "Kontrol Kelas",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = when {
                                            !hasServerUrl -> "Server CasaOS diatur oleh Admin IT"
                                            isOnline -> "Terhubung ke server sekolah"
                                            else -> "Server sekolah sedang offline"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (hasServerUrl) {
                                IconButton(
                                    onClick = onRefreshServer,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("refresh_casaos_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.cd_refresh),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (classOptions.isNotEmpty()) {
                            ExposedDropdownMenuBox(
                                expanded = classMenuExpanded,
                                onExpandedChange = { classMenuExpanded = it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = selectedOptionLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Pilih Kelas Tujuan") },
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = classMenuExpanded)
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                        .testTag("teacher_class_dropdown")
                                )
                                ExposedDropdownMenu(
                                    expanded = classMenuExpanded,
                                    onDismissRequest = { classMenuExpanded = false }
                                ) {
                                    classOptions.forEach { option ->
                                        DropdownMenuItem(
                                            text = {
                                                val desc = if (option.statusBadge != null) {
                                                    "${option.label} · ${option.statusBadge}"
                                                } else {
                                                    option.label
                                                }
                                                Text(desc)
                                            },
                                            onClick = {
                                                manualDeviceId = option.deviceId
                                                onSelectTargetDevice(option.deviceId)
                                                classMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = manualDeviceId,
                                onValueChange = {
                                    val next = it.uppercase().take(32)
                                    manualDeviceId = next
                                    onSelectTargetDevice(next)
                                },
                                label = { Text("ID Panel Kelas") },
                                placeholder = { Text("Masukkan ID panel kelas") },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("teacher_target_device_input")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Durasi Otomatis Kunci",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    45 to "45 mnt",
                                    90 to "90 mnt",
                                    120 to "2 jam",
                                    0 to "Manual"
                                ).forEach { (mins, label) ->
                                    FilterChip(
                                        selected = uiState.selectedUnlockDurationMinutes == mins,
                                        onClick = { onSelectDuration(mins) },
                                        label = { Text(label) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.testTag("duration_chip_$mins")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onRemoteUnlock(
                                        effectiveTargetDeviceId.ifBlank { uiState.config.deviceId },
                                        null,
                                        uiState.selectedUnlockDurationMinutes
                                    )
                                },
                                enabled = hasServerUrl && !uiState.isSendingRemoteCommand,
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("remote_unlock_button")
                            ) {
                                if (uiState.isSendingRemoteCommand) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Buka Layar", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Button(
                                onClick = {
                                    onRemoteLock(
                                        effectiveTargetDeviceId.ifBlank { uiState.config.deviceId },
                                        null
                                    )
                                },
                                enabled = hasServerUrl && !uiState.isSendingRemoteCommand,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .testTag("remote_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Kunci Layar", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // CARD 3: Chat Admin IT (Terhubung Langsung ke Bot Telegram)
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    highlightAccent = MaterialTheme.colorScheme.secondary,
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SupportAgent,
                                        contentDescription = "Bantuan Admin IT",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Bantuan & Chat Admin IT",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Terhubung ke Bot Telegram Admin · Laporkan kendala kelas di sini",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (uiState.unreadAdminRepliesCount > 0) {
                                GlassPill(
                                    tint = MaterialTheme.colorScheme.primary,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${uiState.unreadAdminRepliesCount} baru",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        val latestMsg = uiState.supportMessages.lastOrNull()
                        if (latestMsg != null) {
                            val who = if (latestMsg.sender == "admin") "Admin IT" else "Anda"
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "$who: ${latestMsg.text}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                showAdminChatDialog = true
                                onMarkSupportChatRead()
                                onRefreshSupportMessages()
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("teacher_open_admin_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SupportAgent,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Buka Chat Admin (Telegram)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAdminChatDialog) {
        TeacherAdminChatDialog(
            messages = uiState.supportMessages,
            roomLabel = selectedOption?.label ?: effectiveTargetDeviceId,
            telegramBotUsername = uiState.config.telegramBotUsername,
            telegramConnected = uiState.supportTelegramConnected,
            isSending = uiState.isSendingSupportMessage,
            isLoading = uiState.isLoadingSupportMessages,
            errorText = uiState.supportChatError,
            onSendMessage = { msg ->
                onSendSupportMessage(msg, selectedOption?.label ?: effectiveTargetDeviceId)
            },
            onRefresh = onRefreshSupportMessages,
            onDismiss = {
                onMarkSupportChatRead()
                showAdminChatDialog = false
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Keluar dari Mode Guru?") },
            text = {
                Text("Anda akan keluar dari akun $teacherDisplayName dan kembali ke layar utama. Data kelas & pengaturan server tetap tersimpan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherAdminChatDialog(
    messages: List<SupportMessageDto>,
    roomLabel: String,
    telegramBotUsername: String,
    telegramConnected: Boolean,
    isSending: Boolean,
    isLoading: Boolean,
    errorText: String?,
    onSendMessage: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SupportAgent,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Chat Admin IT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (telegramConnected) {
                                    "Terhubung ke Bot Telegram · Kelas $roomLabel"
                                } else {
                                    "Tersambung ke Server · Kelas $roomLabel"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_refresh_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Muat ulang chat"
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("chat_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Tutup chat"
                            )
                        }
                    }
                }

                // Quick-issue 1-tap templates so teachers in class can report fast
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "Layar IFP tidak mau terbuka",
                        "Minta token darurat",
                        "QR / Token bermasalah",
                        "Wi-Fi kelas gangguan"
                    ).forEach { quickText ->
                        AssistChip(
                            onClick = { draft = quickText },
                            label = { Text(quickText, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                // Message thread container
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 310.dp)
                ) {
                    if (messages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Ada kesulitan saat mengajar?\nPilih topik cepat di atas atau ketik pesan — langsung diteruskan ke Bot Telegram Admin IT, dan balasan Admin akan muncul di sini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            messages.forEach { msg ->
                                val isAdmin = msg.sender == "admin"
                                val timeText = remember(msg.createdAtMillis) {
                                    if (msg.createdAtMillis > 0L) timeFmt.format(Date(msg.createdAtMillis)) else ""
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (isAdmin) Arrangement.Start else Arrangement.End
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 16.dp,
                                            topEnd = 16.dp,
                                            bottomStart = if (isAdmin) 4.dp else 16.dp,
                                            bottomEnd = if (isAdmin) 16.dp else 4.dp
                                        ),
                                        color = if (isAdmin) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.widthIn(max = 300.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = if (isAdmin) {
                                                    msg.senderName.ifBlank { "Admin IT (Telegram)" }
                                                } else {
                                                    if (msg.roomName.isNotBlank()) "Anda · ${msg.roomName}" else "Anda"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isAdmin) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                                }
                                            )
                                            Text(
                                                text = msg.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (isAdmin) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                }
                                            )
                                            if (timeText.isNotBlank()) {
                                                Text(
                                                    text = timeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isAdmin) {
                                                        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.65f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                                    },
                                                    modifier = Modifier.align(Alignment.End)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Input row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(400) },
                        placeholder = { Text("Tulis kendala ke Admin IT...") },
                        maxLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    Button(
                        onClick = {
                            val toSend = draft.trim()
                            if (toSend.isNotBlank()) {
                                onSendMessage(toSend)
                                draft = ""
                            }
                        },
                        enabled = !isSending && draft.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_send_button")
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Kirim pesan ke Admin"
                            )
                        }
                    }
                }

                if (telegramBotUsername.isNotBlank()) {
                    TextButton(
                        onClick = {
                            runCatching {
                                val cleanUser = telegramBotUsername.trim().removePrefix("@")
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$cleanUser"))
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Buka langsung di Telegram (@${telegramBotUsername.removePrefix("@")})")
                    }
                }
            }
        }
    }
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
