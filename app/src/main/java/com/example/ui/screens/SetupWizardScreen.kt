package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppRole
import com.example.data.ClassRoomEntry
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.VersionTagBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupWizardScreen(
    uiState: IfpGuardUiState,
    onOpenAdmin: () -> Unit,
    onTeacherLogin: (username: String, password: String, rememberMe: Boolean) -> Unit,
    onClearTeacherLoginError: () -> Unit,
    onFetchPairingClasses: (url: String, apiToken: String) -> Unit = { _, _ -> },
    onCompleteSimpleSetup: (
        role: AppRole,
        className: String,
        casaOsUrl: String,
        casaOsApiToken: String,
        adminPin: String
    ) -> Unit,
    onReopenUpdatePopup: () -> Unit = {}
) {
    var chosenRole by remember { mutableStateOf<AppRole?>(null) }

    // Panel IFP pairing state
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
    var ifpValidationError by remember { mutableStateOf<String?>(null) }

    // Teacher login state (Username + Password/Token + Remember Me)
    var teacherUsername by remember(uiState.config.rememberedTeacherUsername) {
        mutableStateOf(uiState.config.rememberedTeacherUsername)
    }
    var teacherPassword by remember { mutableStateOf("") }
    var rememberMe by remember(uiState.config.rememberTeacherLogin) {
        mutableStateOf(uiState.config.rememberTeacherLogin)
    }
    var showPassword by remember { mutableStateOf(false) }

    BackHandler(enabled = chosenRole != null) {
        chosenRole = null
        ifpValidationError = null
        onClearTeacherLoginError()
    }

    val availableClasses: List<ClassRoomEntry> = remember(uiState.pairingClasses, uiState.config.classRooms) {
        if (uiState.pairingClasses.isNotEmpty()) uiState.pairingClasses else uiState.config.classRooms
    }
    val hasDemoAccounts = remember(uiState.config.teachers) {
        uiState.config.teachers.any { it.username.equals("busiti", ignoreCase = true) }
    }

    GlassBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideLandscape = maxWidth >= 720.dp && maxWidth > maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = if (isWideLandscape) 56.dp else 68.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (chosenRole) {
                    null -> {
                        // STEP 1: Fluid Glassmorphism Role Entry Screen (Responsive for IFP & Phone)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = if (isWideLandscape) 780.dp else 440.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                                contentDescription = stringResource(R.string.cd_school_logo),
                                modifier = Modifier.size(if (isWideLandscape) 88.dp else 96.dp)
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.school_full_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Pilih mode perangkat untuk melanjutkan",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            if (isWideLandscape) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    GlassRoleCard(
                                        title = "Panel IFP",
                                        subtitle = "Layar kelas untuk mengunci & membuka akses papan interaktif",
                                        icon = Icons.Rounded.Tv,
                                        onClick = { chosenRole = AppRole.IFP },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("setup_role_ifp")
                                    )
                                    GlassRoleCard(
                                        title = "Guru",
                                        subtitle = "Masuk dengan akun guru untuk scan QR, token & kontrol kelas",
                                        icon = Icons.Rounded.PhoneAndroid,
                                        onClick = {
                                            onClearTeacherLoginError()
                                            chosenRole = AppRole.TEACHER
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("setup_role_teacher")
                                    )
                                }
                            } else {
                                GlassRoleCard(
                                    title = "Panel IFP",
                                    subtitle = "Layar kelas untuk mengunci & membuka akses papan interaktif",
                                    icon = Icons.Rounded.Tv,
                                    onClick = { chosenRole = AppRole.IFP },
                                    modifier = Modifier.testTag("setup_role_ifp")
                                )

                                GlassRoleCard(
                                    title = "Guru",
                                    subtitle = "Masuk dengan akun guru untuk scan QR, token & kontrol kelas",
                                    icon = Icons.Rounded.PhoneAndroid,
                                    onClick = {
                                        onClearTeacherLoginError()
                                        chosenRole = AppRole.TEACHER
                                    },
                                    modifier = Modifier.testTag("setup_role_teacher")
                                )
                            }
                        }
                    }

                AppRole.TEACHER -> {
                    // STEP 2A: Modern Glassmorphism Teacher Login (Username + Password/Token Guru)
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 450.dp),
                        cornerRadius = 28.dp,
                        highlightAccent = MaterialTheme.colorScheme.primary
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        chosenRole = null
                                        onClearTeacherLoginError()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("setup_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Kembali"
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Masuk Akun Guru",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Gunakan username & password/token guru Anda",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = teacherUsername,
                                onValueChange = {
                                    teacherUsername = it.take(40)
                                    onClearTeacherLoginError()
                                },
                                label = { Text("Username / Nama Guru") },
                                placeholder = { Text("Contoh: busiti") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("teacher_login_username_input")
                            )

                            OutlinedTextField(
                                value = teacherPassword,
                                onValueChange = {
                                    teacherPassword = it.take(24)
                                    onClearTeacherLoginError()
                                },
                                label = { Text("Password / Token Guru") },
                                placeholder = { Text("6 digit token dari Admin") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Key, contentDescription = null)
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Sembunyikan" else "Tampilkan"
                                        )
                                    }
                                },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                isError = uiState.teacherLoginError != null,
                                supportingText = uiState.teacherLoginError?.let { err ->
                                    { Text(err, color = MaterialTheme.colorScheme.error) }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("teacher_login_password_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { rememberMe = !rememberMe }
                                    .testTag("teacher_remember_me_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = rememberMe,
                                    onCheckedChange = { rememberMe = it },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag("teacher_remember_me_checkbox")
                                )
                                Column {
                                    Text(
                                        text = "Ingat saya",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Tetap masuk otomatis saat aplikasi dibuka lagi",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    onTeacherLogin(teacherUsername, teacherPassword, rememberMe)
                                },
                                enabled = !uiState.isLoggingInTeacher,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("teacher_login_submit_button")
                            ) {
                                if (uiState.isLoggingInTeacher) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text(
                                        text = "Masuk sebagai Guru",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }

                            if (hasDemoAccounts) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Akun Uji Coba",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Text(
                                            text = "busiti / 123456 · pakbudi / 654321",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            teacherUsername = "busiti"
                                            teacherPassword = "123456"
                                            onClearTeacherLoginError()
                                        },
                                        modifier = Modifier.testTag("teacher_fill_demo_button")
                                    ) {
                                        Text("Isi Demo")
                                    }
                                }
                            }
                        }
                    }
                }

                AppRole.IFP -> {
                    // STEP 2B: Modern Glassmorphism IFP Pairing Card (Class Dropdown + Admin PIN)
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                        cornerRadius = 28.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        chosenRole = null
                                        ifpValidationError = null
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("setup_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Kembali"
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Sandingkan Panel IFP",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Cukup 1x atur · pilih kelas untuk layar ini",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val looksLikePairingDigits = apiTokenInput.isNotEmpty() && apiTokenInput.length <= 6 && apiTokenInput.all { it.isDigit() }
                                OutlinedTextField(
                                    value = apiTokenInput,
                                    onValueChange = {
                                        apiTokenInput = it.take(128)
                                        ifpValidationError = null
                                    },
                                    label = { Text("Kode Pairing 6 Digit (atau API Token)") },
                                    placeholder = { Text("Ketik 6 angka dari Web Admin / Bot Telegram /pair") },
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
                                    visualTransformation = if (showApiToken || looksLikePairingDigits) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    supportingText = {
                                        Text("Cukup ketik 6 angka dari Dashboard Web Admin atau /pair di Telegram (berlaku 10 mnt), atau tempel API Token. Otomatis sinkron ke ${uiState.config.casaOsUrl.ifBlank { "https://ifp.adminbkc.web.id" }}.")
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("setup_api_token_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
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
                                        Text("Muat Daftar Kelas dari Server")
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
                                        label = { Text("Pilih Kelas") },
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
                            var showSetupAdminPin by remember { mutableStateOf(false) }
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
                }
            }
        }

        // Top-right frosted Admin button placed AFTER scrollable Column so it stays on top & always receives taps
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

        // Unobtrusive bottom overlay: Internet status (left) + Identical Version Code (bottom-right)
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
    }
}

@Composable
private fun GlassRoleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
