package com.example.ui.screens

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ConnectionState
import com.example.security.QrChallengeEngine
import com.example.ui.IfpGuardUiState
import com.example.ui.components.DarkGlassCard
import com.example.ui.components.DarkGlassPill
import com.example.ui.components.DarkSmartboardBackdrop
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.VersionTagBadge
import com.example.ui.components.timeAwareIndonesianGreeting
import com.example.ui.theme.DarkCrimsonAccent
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkElectricBlueSoft
import com.example.ui.theme.DarkGoldAccent
import com.example.ui.theme.DarkGoldSoft
import com.example.ui.theme.DarkInkPrimary
import com.example.ui.theme.DarkInkSecondary
import com.example.ui.theme.DarkSlateBorder
import com.example.ui.theme.DarkSlateBorderSoft
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DarkSlateKey
import com.example.ui.theme.DarkSlateSurface
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IfpLockScreen(
    uiState: IfpGuardUiState,
    onDigitPressed: (String) -> Unit,
    onBackspacePressed: () -> Unit,
    onClearPressed: () -> Unit,
    onOpenAdmin: () -> Unit,
    onDismissTamperWarning: () -> Unit = {},
    onReopenUpdatePopup: () -> Unit = {}
) {
    BackHandler(enabled = true) { }

    // Play a short warning beep when student tamper warning popup appears on IFP
    LaunchedEffect(uiState.tamperWarning?.triggeredAtMillis) {
        val warning = uiState.tamperWarning ?: return@LaunchedEffect
        val durationMs = if (warning.isSevere) 450 else 250
        val tone = runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85).apply {
                startTone(
                    if (warning.isSevere) ToneGenerator.TONE_SUP_ERROR else ToneGenerator.TONE_PROP_NACK,
                    durationMs
                )
            }
        }.getOrNull()
        if (tone != null) {
            try {
                kotlinx.coroutines.delay(durationMs + 120L)
            } finally {
                runCatching { tone.release() }
            }
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE, d MMM yyyy", Locale("id", "ID")) }
    val dateObj = remember(uiState.currentTimeMillis / 10_000L) { Date(uiState.currentTimeMillis) }
    val timeText = remember(dateObj) { timeFormat.format(dateObj) }
    val dateText = remember(dateObj) { dateFormat.format(dateObj) }
    val greetingText = remember(uiState.currentTimeMillis / 60_000L) {
        timeAwareIndonesianGreeting(uiState.currentTimeMillis)
    }

    var showQrDialog by remember { mutableStateOf(false) }

    val qrBitmap = remember(uiState.qrPayload, showQrDialog) {
        if (showQrDialog && uiState.qrPayload.isNotBlank()) {
            QrChallengeEngine.renderQrBitmap(uiState.qrPayload, 460)?.asImageBitmap()
        } else {
            null
        }
    }

    val isOnline = uiState.connectionState == ConnectionState.ONLINE

    DarkSmartboardBackdrop {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val isWideLandscape = maxWidth >= 680.dp && maxWidth > maxHeight
            val isCompactLandscape = isWideLandscape && maxHeight < 580.dp
            val isXlIfp75 = isWideLandscape && maxWidth >= 1200.dp && maxHeight >= 680.dp
            val isLargeIfp = isWideLandscape && !isXlIfp75 && maxWidth >= 960.dp && maxHeight >= 580.dp

            val clockFontSize: TextUnit = when {
                isXlIfp75 -> 112.sp
                isLargeIfp -> 96.sp
                isCompactLandscape -> 66.sp
                isWideLandscape -> 82.sp
                else -> 68.sp
            }
            val keyHeight: Dp = when {
                isXlIfp75 -> 74.dp
                isLargeIfp -> 66.dp
                isCompactLandscape -> 48.dp
                isWideLandscape -> 56.dp
                else -> 54.dp
            }
            val slotWidth: Dp = when {
                isXlIfp75 -> 58.dp
                isLargeIfp -> 52.dp
                isCompactLandscape -> 42.dp
                else -> 45.dp
            }
            val slotHeight: Dp = when {
                isXlIfp75 -> 66.dp
                isLargeIfp -> 60.dp
                isCompactLandscape -> 46.dp
                else -> 52.dp
            }
            val keyGap: Dp = when {
                isXlIfp75 -> 12.dp
                isCompactLandscape -> 8.dp
                else -> 10.dp
            }
            val keypadCardPadding: Dp = when {
                isXlIfp75 -> 28.dp
                isLargeIfp -> 24.dp
                isCompactLandscape -> 16.dp
                else -> 20.dp
            }
            val keypadMaxWidth: Dp = when {
                isXlIfp75 -> 540.dp
                isLargeIfp -> 490.dp
                else -> 430.dp
            }
            val contentMaxWidth: Dp = if (isXlIfp75) 1440.dp else 1180.dp
            val verticalPad: Dp = if (isCompactLandscape) 54.dp else 68.dp
            val horizontalPad: Dp = when {
                isXlIfp75 -> 64.dp
                isLargeIfp -> 44.dp
                else -> 24.dp
            }

            if (isWideLandscape) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPad, vertical = verticalPad),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = contentMaxWidth),
                        horizontalArrangement = Arrangement.spacedBy(if (isXlIfp75) 72.dp else if (isLargeIfp) 56.dp else 32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DarkClockBlock(
                            greetingText = greetingText,
                            timeText = timeText,
                            dateText = dateText,
                            roomName = uiState.config.roomName,
                            announcement = uiState.config.schoolAnnouncement,
                            isWide = true,
                            isXlIfp75 = isXlIfp75,
                            clockFontSize = clockFontSize,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            contentAlignment = Alignment.Center
                        ) {
                            DarkKeypadPanel(
                                uiState = uiState,
                                onDigitPressed = onDigitPressed,
                                onBackspacePressed = onBackspacePressed,
                                onClearPressed = onClearPressed,
                                keyHeight = keyHeight,
                                slotWidth = slotWidth,
                                slotHeight = slotHeight,
                                keyGap = keyGap,
                                cardPadding = keypadCardPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = keypadMaxWidth)
                            )
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPad, vertical = verticalPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    DarkClockBlock(
                        greetingText = greetingText,
                        timeText = timeText,
                        dateText = dateText,
                        roomName = uiState.config.roomName,
                        announcement = uiState.config.schoolAnnouncement,
                        isWide = false,
                        isXlIfp75 = false,
                        clockFontSize = clockFontSize,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    DarkKeypadPanel(
                        uiState = uiState,
                        onDigitPressed = onDigitPressed,
                        onBackspacePressed = onBackspacePressed,
                        onClearPressed = onClearPressed,
                        keyHeight = keyHeight,
                        slotWidth = slotWidth,
                        slotHeight = slotHeight,
                        keyGap = keyGap,
                        cardPadding = keypadCardPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 400.dp)
                    )
                }
            }
        }

        // Floating Dark Top Bar placed AFTER scrollable content so QR & Admin pills always receive taps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DarkGlassPill(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                        contentDescription = stringResource(R.string.cd_school_logo),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.school_full_name),
                        style = MaterialTheme.typography.labelLarge,
                        color = DarkInkPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !uiState.isInternetConnected -> DarkCrimsonAccent
                                    isOnline -> DarkElectricBlueSoft
                                    else -> DarkGoldAccent
                                }
                            )
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.qrPayload.isNotBlank()) {
                    DarkGlassPill(
                        tint = DarkElectricBlue,
                        onClick = { showQrDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lock_open_qr_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = "Tampilkan QR",
                                tint = DarkElectricBlueSoft,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Scan QR",
                                style = MaterialTheme.typography.labelLarge,
                                color = DarkInkPrimary
                            )
                        }
                    }
                }

                DarkGlassPill(
                    onClick = onOpenAdmin,
                    contentPadding = PaddingValues(11.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lock_admin_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = stringResource(R.string.cd_admin_settings),
                        tint = DarkInkSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Unobtrusive bottom overlay: Internet/Server status (left) + Identical Version Code (bottom-right)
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
                connectionState = uiState.connectionState,
                darkMode = true
            )
            VersionTagBadge(
                availableUpdate = uiState.availableAppUpdate,
                onClickUpdate = onReopenUpdatePopup,
                darkMode = true
            )
        }
    }

    if (showQrDialog && qrBitmap != null) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = "Scan QR · ${uiState.config.roomName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(224.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "QR Dinamis Pembuka Layar IFP",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    }
                    Text(
                        text = "Berubah dalam ${formatDurationHms(uiState.qrRemainingSeconds.toLong())}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (uiState.config.telegramBotUsername.isNotBlank()) {
                            "Scan lewat kamera HP (Telegram) atau Portal Guru (/guru)"
                        } else {
                            "Scan lewat Portal Guru (/guru) atau aplikasi Mode Guru"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    // High-visibility Student Tamper / Mischief Warning Pop-up on IFP Screen
    uiState.tamperWarning?.let { warning ->
        val accentColor = if (warning.isSevere) DarkCrimsonAccent else DarkGoldAccent
        val cooldownSec = uiState.cooldownRemainingSeconds
        AlertDialog(
            onDismissRequest = onDismissTamperWarning,
            containerColor = Color.White,
            icon = {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.5.dp, accentColor.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (warning.isSevere) Icons.Rounded.GppBad else Icons.Rounded.WarningAmber,
                        contentDescription = "Peringatan Keamanan IFP",
                        tint = accentColor,
                        modifier = Modifier.size(36.dp)
                    )
                }
            },
            title = {
                Text(
                    text = warning.title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tamper_warning_title")
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = warning.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    if (cooldownSec > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Layar dibekukan: tunggu $cooldownSec detik",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                    } else if (warning.remainingAttempts > 0) {
                        Surface(
                            color = accentColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Sisa percobaan: ${warning.remainingAttempts}x sebelum terkunci otomatis & dilaporkan ke Admin",
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Text(
                        text = "Layar IFP SMK Bhakti Kencana Ciawi · Ruang ${uiState.config.roomName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismissTamperWarning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("tamper_warning_dismiss_button")
                ) {
                    Text(if (cooldownSec > 0) "Saya Mengerti" else "Tutup Peringatan")
                }
            }
        )
    }
}

@Composable
private fun DarkClockBlock(
    greetingText: String,
    timeText: String,
    dateText: String,
    roomName: String,
    announcement: String,
    isWide: Boolean,
    isXlIfp75: Boolean,
    clockFontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val logoSize = when {
        isXlIfp75 -> 84.dp
        isWide -> 68.dp
        else -> 56.dp
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = if (isWide) Alignment.Start else Alignment.CenterHorizontally
    ) {
        // Prominent School Crest + Room Identity Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.96f),
                modifier = Modifier.size(logoSize)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                    contentDescription = stringResource(R.string.cd_school_logo),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(R.string.school_full_name),
                    style = if (isXlIfp75) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkInkPrimary
                )
                DarkGlassPill(
                    tint = DarkGoldAccent,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.cd_lock_shield),
                            tint = DarkGoldSoft,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = roomName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = DarkGoldSoft
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isXlIfp75) 20.dp else 14.dp))

        Text(
            text = timeText,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = clockFontSize,
                lineHeight = clockFontSize * 1.04f,
                fontWeight = FontWeight.Bold
            ),
            color = DarkInkPrimary
        )

        Text(
            text = dateText,
            style = if (isXlIfp75) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = DarkInkSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "$greetingText · Tempel Kartu RFID Guru, Scan QR, atau masukkan token 6 digit.",
            style = MaterialTheme.typography.bodyMedium,
            color = DarkInkSecondary,
            textAlign = if (isWide) TextAlign.Start else TextAlign.Center
        )

        Spacer(modifier = Modifier.height(12.dp))

        DarkGlassPill(
            tint = DarkElectricBlue,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
            modifier = Modifier.testTag("lock_rfid_ready_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Contactless,
                    contentDescription = "Pembaca Kartu RFID Aktif",
                    tint = DarkElectricBlueSoft,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "RFID 125 kHz Siap · Tempel Kartu Guru",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFFBFDBFE)
                )
            }
        }

        if (announcement.isNotBlank()) {
            Spacer(modifier = Modifier.height(if (isXlIfp75) 20.dp else 14.dp))
            DarkGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isXlIfp75) 560.dp else 460.dp)
                    .testTag("lock_school_announcement_card"),
                cornerRadius = 18.dp,
                highlightAccent = DarkGoldAccent,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(DarkGoldAccent.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Info Sekolah",
                            tint = DarkGoldSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "INFO SEKOLAH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = DarkGoldSoft
                        )
                        Text(
                            text = announcement,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkInkPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DarkKeypadPanel(
    uiState: IfpGuardUiState,
    onDigitPressed: (String) -> Unit,
    onBackspacePressed: () -> Unit,
    onClearPressed: () -> Unit,
    keyHeight: Dp = 56.dp,
    slotWidth: Dp = 44.dp,
    slotHeight: Dp = 52.dp,
    keyGap: Dp = 10.dp,
    cardPadding: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val isCooldown = uiState.cooldownRemainingSeconds > 0
    val keypadEnabled = !uiState.isVerifyingToken && !isCooldown
    var showTokenDigits by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.enteredToken.isEmpty()) {
        if (uiState.enteredToken.isEmpty()) {
            showTokenDigits = false
        }
    }

    DarkGlassCard(
        modifier = modifier,
        cornerRadius = 26.dp,
        highlightAccent = DarkElectricBlue,
        contentPadding = PaddingValues(cardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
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
                        tint = DarkElectricBlueSoft,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (showTokenDigits) "Token Terlihat" else "Token 6 Digit (Aman)",
                        style = MaterialTheme.typography.labelLarge,
                        color = DarkInkSecondary
                    )
                }
                IconButton(
                    onClick = { showTokenDigits = !showTokenDigits },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lock_toggle_token_visibility")
                ) {
                    Icon(
                        imageVector = if (showTokenDigits) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showTokenDigits) "Sembunyikan angka token" else "Tampilkan angka token",
                        tint = DarkElectricBlueSoft,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lock_token_slots"),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 0 until 6) {
                    val char = uiState.enteredToken.getOrNull(index)?.toString()
                    val isFilled = char != null
                    val isError = uiState.tokenError != null
                    val borderColor by animateColorAsState(
                        targetValue = when {
                            isError -> DarkCrimsonAccent
                            isFilled -> DarkElectricBlueSoft
                            else -> DarkSlateBorder
                        },
                        animationSpec = tween(160),
                        label = "slot_border"
                    )
                    val slotBg = when {
                        isError -> DarkCrimsonAccent.copy(alpha = 0.22f)
                        isFilled -> DarkElectricBlue.copy(alpha = 0.24f)
                        else -> DarkSlateSurface
                    }
                    Box(
                        modifier = Modifier
                            .size(width = slotWidth, height = slotHeight)
                            .clip(RoundedCornerShape(14.dp))
                            .background(slotBg)
                            .border(1.4.dp, borderColor, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isFilled) {
                            if (showTokenDigits) {
                                Text(
                                    text = char.orEmpty(),
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DarkInkPrimary
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(DarkElectricBlueSoft)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(DarkSlateBorder)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(keyGap))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uiState.isVerifyingToken -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = DarkElectricBlueSoft
                        )
                    }
                    isCooldown -> {
                        Text(
                            text = "Tunggu ${uiState.cooldownRemainingSeconds} detik",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFCA5A5)
                        )
                    }
                    uiState.tokenError != null -> {
                        Text(
                            text = uiState.tokenError,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFFCA5A5),
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> {
                        Text(
                            text = "Tap Kartu RFID atau Ketik 6 Digit Token",
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkInkSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(keyGap + 2.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9")
            )
            Column(verticalArrangement = Arrangement.spacedBy(keyGap)) {
                rows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keyGap)
                    ) {
                        rowDigits.forEach { digit ->
                            DarkDigitKey(
                                label = digit,
                                enabled = keypadEnabled,
                                keyHeight = keyHeight,
                                onClick = { onDigitPressed(digit) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("keypad_digit_$digit")
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(keyGap)
                ) {
                    DarkActionKey(
                        enabled = keypadEnabled && uiState.enteredToken.isNotEmpty(),
                        keyHeight = keyHeight,
                        onClick = onClearPressed,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keypad_clear")
                    ) {
                        Text(
                            text = "C",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = DisplayFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = DarkGoldSoft
                        )
                    }
                    DarkDigitKey(
                        label = "0",
                        enabled = keypadEnabled,
                        keyHeight = keyHeight,
                        onClick = { onDigitPressed("0") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keypad_digit_0")
                    )
                    DarkActionKey(
                        enabled = keypadEnabled && uiState.enteredToken.isNotEmpty(),
                        keyHeight = keyHeight,
                        onClick = onBackspacePressed,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keypad_backspace")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = stringResource(R.string.cd_backspace),
                            tint = DarkInkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DarkDigitKey(
    label: String,
    enabled: Boolean,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(keyHeight)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkSlateKey.copy(alpha = if (enabled) 0.96f else 0.45f),
                        DarkSlateElevated.copy(alpha = if (enabled) 0.96f else 0.40f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = DarkSlateBorder.copy(alpha = if (enabled) 0.95f else 0.35f),
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = DisplayFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = DarkInkPrimary.copy(alpha = if (enabled) 1f else 0.38f)
        )
    }
}

@Composable
private fun DarkActionKey(
    enabled: Boolean,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(keyHeight)
            .clip(shape)
            .background(
                DarkSlateSurface.copy(alpha = if (enabled) 0.95f else 0.45f)
            )
            .border(
                width = 1.dp,
                color = DarkSlateBorderSoft.copy(alpha = if (enabled) 0.95f else 0.35f),
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
