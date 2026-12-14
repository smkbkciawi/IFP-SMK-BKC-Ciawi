package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AppRole
import com.example.data.ClassRoomEntry
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.QrScannerOverlay
import com.example.ui.components.VersionTagBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    uiState: IfpGuardUiState,
    onOpenAdmin: () -> Unit,
    onFetchPairingClasses: (url: String, apiToken: String) -> Unit = { _, _ -> },
    onRedeemQrPairing: (rawQr: String, className: String) -> Unit = { _, _ -> },
    onCompleteSimpleSetup: (
        role: AppRole,
        className: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        adminPin: String
    ) -> Unit,
    onReopenUpdatePopup: () -> Unit = {}
) {
    val context = LocalContext.current
    var showPairingQrScanner by remember { mutableStateOf(false) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPairingQrScanner = true
        }
    }

    var className by remember(uiState.config.roomName, uiState.config.classRooms.size) {
        mutableStateOf(
            uiState.config.roomName.ifBlank {
                uiState.config.classRooms.firstOrNull()?.name.orEmpty()
            }
        )
    }
    var useCustomClassInput by remember { mutableStateOf(false) }
    var classDropdownExpanded by remember { mutableStateOf(false) }
    var apiTokenInput by remember(uiState.config.casaOsApiToken) {
        mutableStateOf(uiState.config.casaOsApiToken)
    }
    var showApiToken by remember { mutableStateOf(false) }
    var adminPin by remember { mutableStateOf("") }
    var showSetupAdminPin by remember { mutableStateOf(false) }
    var ifpValidationError by remember { mutableStateOf<String?>(null) }

    val availableClasses: List<ClassRoomEntry> = remember(uiState.pairingClasses, uiState.config.classRooms) {
        if (uiState.pairingClasses.isNotEmpty()) uiState.pairingClasses else uiState.config.classRooms
    }
    val hasDemoAccounts = remember(uiState.config.teachers) {
        uiState.config.teachers.any { it.username.equals("busiti", ignoreCase = true) }
    }
    val serverHostUrl = uiState.config.casaOsUrl.ifBlank { "https://ifp.adminbkc.web.id" }

    GlassBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideLandscape = maxWidth >= 780.dp && maxWidth > maxHeight

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isWideLandscape) 56.dp else 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val brandHeader: @Composable (Alignment.Horizontal) -> Unit = { align ->
                    Column(
                        horizontalAlignment = align,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                            contentDescription = stringResource(R.string.cd_school_logo),
                            modifier = Modifier.size(if (isWideLandscape) 88.dp else 76.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tv,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Khusus Panel IFP Kelas",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.app_name),
                            style = if (isWideLandscape) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = if (align == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start
                        )
                        Text(
                            text = stringResource(R.string.school_full_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            textAlign = if (align == Alignment.CenterHorizontally) TextAlign.Center else TextAlign.Start
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "APK ini khusus dipasang di Panel IFP kelas. Untuk guru, cukup buka Web Portal Guru ($serverHostUrl/guru) atau Bot Telegram di HP tanpa install APK.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val pairingFormCard: @Composable (Modifier) -> Unit = { cardModifier ->
                    GlassCard(
                        modifier = cardModifier,
                        cornerRadius = 28.dp,
                        highlightAccent = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Sandingkan Panel IFP",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Atur 1x saja · Scan QR atau ketik Kode Pairing 6 digit dari Web Admin",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val looksLikePairingDigits = apiTokenInput.isNotEmpty() &&
                                    apiTokenInput.length <= 6 &&
                                    apiTokenInput.all { it.isDigit() }
                                OutlinedTextField(
                                    value = apiTokenInput,
                                    onValueChange = {
                                        apiTokenInput = it.take(128)
                                        ifpValidationError = null
                                    },
                                    label = { Text("Kode Pairing 6 Digit (atau API Token)") },
                                    placeholder = { Text("Ketik 6 angka dari Web Admin / Telegram /pair") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Key,
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showApiToken = !showApiToken },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("setup_api_token_visibility_toggle")
                                        ) {
                                            Icon(
                                                imageVector = if (showApiToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showApiToken) "Sembunyikan Kode" else "Tampilkan Kode"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showApiToken || looksLikePairingDigits) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    singleLine = true,
                                    supportingText = {
                                        Text("Otomatis sinkron guru & kelas ke $serverHostUrl.")
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("setup_api_token_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                showPairingQrScanner = true
                                            } else {
                                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                            }
                                        },
                                        enabled = !uiState.isFetchingPairingClasses,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("setup_scan_qr_pairing_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCodeScanner,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Scan QR Web")
                                    }
                                    TextButton(
                                        onClick = {
                                            onFetchPairingClasses(
                                                uiState.config.casaOsUrl,
                                                apiTokenInput.trim()
                                            )
                                        },
                                        enabled = !uiState.isFetchingPairingClasses && apiTokenInput.isNotBlank(),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("setup_sync_classes_button")
                                    ) {
                                        if (uiState.isFetchingPairingClasses) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Sync,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Hubungkan & Muat Kelas")
                                    }
                                }
                            }

                            if (!useCustomClassInput) {
                                ExposedDropdownMenuBox(
                                    expanded = classDropdownExpanded,
                                    onExpandedChange = { classDropdownExpanded = it },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = className.ifBlank { "Pilih Kelas..." },
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Pilih Kelas Panel Ini") },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = classDropdownExpanded)
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                            .fillMaxWidth()
                                            .testTag("setup_class_dropdown")
                                    )
                                    ExposedDropdownMenu(
                                        expanded = classDropdownExpanded,
                                        onDismissRequest = { classDropdownExpanded = false }
                                    ) {
                                        availableClasses.forEach { cls ->
                                            DropdownMenuItem(
                                                text = { Text(cls.name) },
                                                onClick = {
                                                    className = cls.name
                                                    classDropdownExpanded = false
                                                    ifpValidationError = null
                                                }
                                            )
                                        }
                                        if (availableClasses.isNotEmpty()) {
                                            HorizontalDivider()
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Ketik nama kelas baru...") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                classDropdownExpanded = false
                                                useCustomClassInput = true
                                                className = ""
                                            }
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = className,
                                        onValueChange = {
                                            className = it.take(36)
                                            ifpValidationError = null
                                        },
                                        label = { Text("Nama Kelas") },
                                        placeholder = { Text("Contoh: X Farmasi 1 / Lab Komputer") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("setup_room_input")
                                    )
                                    TextButton(
                                        onClick = { useCustomClassInput = false }
                                    ) {
                                        Text("Pilih dari dropdown kelas")
                                    }
                                }
                            }

                            val statusOrErrorText = ifpValidationError ?: uiState.pairingStatusMessage
                            val isStatusSuccess = ifpValidationError == null &&
                                uiState.pairingStatusMessage?.startsWith("Terhubung!") == true
                            OutlinedTextField(
                                value = adminPin,
                                onValueChange = { next ->
                                    adminPin = next.filter { it.isDigit() }.take(8)
                                    ifpValidationError = null
                                },
                                label = { Text("PIN Admin (Min. 4 Angka)") },
                                placeholder = { if (hasDemoAccounts) Text("Demo: 1234") },
                                singleLine = true,
                                visualTransformation = if (showSetupAdminPin) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showSetupAdminPin = !showSetupAdminPin },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("setup_admin_pin_visibility_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showSetupAdminPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showSetupAdminPin) "Sembunyikan PIN" else "Tampilkan PIN"
                                        )
                                    }
                                },
                                isError = statusOrErrorText != null && !isStatusSuccess,
                                supportingText = statusOrErrorText?.let { msg ->
                                    {
                                        Text(
                                            text = msg,
                                            color = if (isStatusSuccess) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            }
                                        )
                                    }
                                } ?: if (hasDemoAccounts) {
                                    { Text("Gunakan PIN Admin (Demo: 1234)") }
                                } else null,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setup_admin_pin_input")
                            )

                            Button(
                                onClick = {
                                    when {
                                        className.isBlank() -> {
                                            ifpValidationError = "Pilih atau masukkan Nama Kelas terlebih dahulu"
                                        }
                                        adminPin.length < 4 -> {
                                            ifpValidationError = "PIN Admin minimal 4 angka"
                                        }
                                        else -> {
                                            onCompleteSimpleSetup(
                                                AppRole.IFP,
                                                className,
                                                uiState.config.casaOsUrl,
                                                apiTokenInput.trim(),
                                                adminPin
                                            )
                                        }
                                    }
                                },
                                enabled = !uiState.isPairingSubmitting,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("setup_finish_button")
                            ) {
                                if (uiState.isPairingSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text(
                                        text = if (apiTokenInput.isNotBlank()) {
                                            "Aktifkan & Sinkronkan Panel IFP"
                                        } else {
                                            "Aktifkan Panel IFP"
                                        },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }
                }

                if (isWideLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 980.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(0.9f)) {
                            brandHeader(Alignment.Start)
                        }
                        pairingFormCard(Modifier.weight(1.1f))
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        brandHeader(Alignment.CenterHorizontally)
                        pairingFormCard(Modifier.fillMaxWidth())
                    }
                }
            }
        }

        GlassPill(
            onClick = onOpenAdmin,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .minimumInteractiveComponentSize()
                .testTag("setup_open_admin_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AdminPanelSettings,
                    contentDescription = stringResource(R.string.cd_admin_settings),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Admin",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 18.dp, vertical = 10.dp),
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

        if (showPairingQrScanner) {
            QrScannerOverlay(
                title = "Scan QR Pairing Web Admin",
                hint = "Arahkan kamera ke QR Kode Pairing di Dashboard Web Admin CasaOS",
                onQrScanned = { raw ->
                    showPairingQrScanner = false
                    onRedeemQrPairing(raw, className)
                },
                onClose = { showPairingQrScanner = false }
            )
        }
    }
}
