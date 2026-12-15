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
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.VersionTagBadge
import com.example.ui.components.timeAwareIndonesianGreeting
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

    GlassBackdrop {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val isWideLandscape = maxWidth >= 680.dp && maxWidth > maxHeight
            val isCompactLandscape = isWideLandscape && maxHeight < 580.dp
            val isXlIfp75 = isWideLandscape && maxWidth >= 1200.dp && maxHeight >= 680.dp
            val isLargeIfp = isWideLandscape && !isXlIfp75 && maxWidth >= 960.dp && maxHeight >= 580.dp

            // Tailored for 75" 16:9 IFP (166.0 x 93.4 cm) across 4K/1080p densities + smaller screens
            val clockFontSize: TextUnit = when {
                isXlIfp75 -> 112.sp
                isLargeIfp -> 96.sp
                isCompactLandscape -> 66.sp
                isWideLandscape -> 82.sp
                else -> 68.sp
            }
            val keyHeight: Dp = when {
                isXlIfp75 -> 76.dp
                isLargeIfp -> 68.dp
                isCompactLandscape -> 48.dp
                isWideLandscape -> 58.dp
                else -> 56.dp
            }
            val slotWidth: Dp = when {
                isXlIfp75 -> 58.dp
                isLargeIfp -> 52.dp
                isCompactLandscape -> 42.dp
                else -> 45.dp
            }
            val slotHeight: Dp = when {
                isXlIfp75 -> 68.dp
                isLargeIfp -> 62.dp
                isCompactLandscape -> 46.dp
                else -> 54.dp
            }
            val keyGap: Dp = when {
                isXlIfp75 -> 12.dp
                isCompactLandscape -> 8.dp
                else -> 10.dp
            }
            val keypadCardPadding: Dp = when {
                isXlIfp75 -> 30.dp
                isLargeIfp -> 26.dp
                isCompactLandscape -> 16.dp
                else -> 22.dp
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
                        GlassClockBlock(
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
                            GlassKeypadPanel(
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
                    GlassClockBlock(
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
                    GlassKeypadPanel(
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

        // Floating Frosted Top Bar placed AFTER scrollable content so QR & Admin pills always receive taps
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(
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
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !uiState.isInternetConnected -> MaterialTheme.colorScheme.error
                                    isOnline -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.primary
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
                    GlassPill(
                        tint = MaterialTheme.colorScheme.primary,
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
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "QR",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                GlassPill(
                    onClick = onOpenAdmin,
                    contentPadding = PaddingValues(11.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lock_admin_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = stringResource(R.string.cd_admin_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Unobtrusive bottom overlay: Internet/Server status (left) + Identical Version Code (bottom-right corner)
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

    if (showQrDialog && qrBitmap != null) {
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = {
                Text(
                    text = "Scan QR · ${uiState.config.roomName}",
                    style = MaterialTheme.typography.titleLarge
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
                        modifier = Modifier.size(220.dp)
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
                            "Scan lewat kamera HP (Telegram) atau Mode Guru"
                        } else {
                            "Scan lewat aplikasi IFP SMK BKC Ciawi Mode Guru"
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
        val accentColor = if (warning.isSevere) MaterialTheme.colorScheme.error else Color(0xFFF59E0B)
        val cooldownSec = uiState.cooldownRemainingSeconds
        AlertDialog(
            onDismissRequest = onDismissTamperWarning,
            icon = {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f))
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
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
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
                            color = accentColor.copy(alpha = 0.15f),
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("tamper_warning_dismiss_button")
                ) {
                    Text(if (cooldownSec > 0) "Saya Mengerti" else "Tutup Peringatan")
                }
            }
        )
    }
}

@Composable
private fun GlassClockBlock(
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
        isXlIfp75 -> 86.dp
        isWide -> 70.dp
        else -> 58.dp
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
            Image(
                painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                contentDescription = stringResource(R.string.cd_school_logo),
                modifier = Modifier.size(logoSize)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(R.string.school_full_name),
                    style = if (isXlIfp75) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                GlassPill(
                    tint = MaterialTheme.colorScheme.secondary,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = stringResource(R.string.cd_lock_shield),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = roomName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.secondary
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
                lineHeight = clockFontSize * 1.04f
            ),
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = dateText,
            style = if (isXlIfp75) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "$greetingText · Tempel Kartu RFID Guru, Scan QR, atau masukkan token 6 digit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = if (isWide) TextAlign.Start else TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        GlassPill(
            tint = MaterialTheme.colorScheme.tertiary,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.testTag("lock_rfid_ready_pill")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Contactless,
                    contentDescription = "Pembaca Kartu RFID Aktif",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "RFID 125 kHz Siap · Tempel Kartu Guru",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        if (announcement.isNotBlank()) {
            Spacer(modifier = Modifier.height(if (isXlIfp75) 20.dp else 14.dp))
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = if (isXlIfp75) 560.dp else 460.dp)
                    .testTag("lock_school_announcement_card"),
                cornerRadius = 18.dp,
                highlightAccent = MaterialTheme.colorScheme.primary,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Info Sekolah",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "INFO SEKOLAH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = announcement,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassKeypadPanel(
    uiState: IfpGuardUiState,
    onDigitPressed: (String) -> Unit,
    onBackspacePressed: () -> Unit,
    onClearPressed: () -> Unit,
    keyHeight: Dp = 58.dp,
    slotWidth: Dp = 44.dp,
    slotHeight: Dp = 54.dp,
    keyGap: Dp = 10.dp,
    cardPadding: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val isCooldown = uiState.cooldownRemainingSeconds > 0
    val keypadEnabled = !uiState.isVerifyingToken && !isCooldown
    // Hide 6-digit token by default on 75" board so students in back rows cannot peek/memorize it
    var showTokenDigits by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.enteredToken.isEmpty()) {
        if (uiState.enteredToken.isEmpty()) {
            showTokenDigits = false
        }
    }

    GlassCard(
        modifier = modifier,
        cornerRadius = 30.dp,
        highlightAccent = MaterialTheme.colorScheme.primary,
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
                Text(
                    text = if (showTokenDigits) "Token Terlihat" else "Token Tersembunyi (Aman)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = { showTokenDigits = !showTokenDigits },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("lock_toggle_token_visibility")
                ) {
                    Icon(
                        imageVector = if (showTokenDigits) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showTokenDigits) "Sembunyikan angka token" else "Tampilkan angka token",
                        tint = MaterialTheme.colorScheme.primary,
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
                            isError -> MaterialTheme.colorScheme.error
                            isFilled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outline
                        },
                        animationSpec = tween(160),
                        label = "slot_border"
                    )
                    val slotBg = when {
                        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        isFilled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.60f)
                    }
                    Box(
                        modifier = Modifier
                            .size(width = slotWidth, height = slotHeight)
                            .clip(RoundedCornerShape(15.dp))
                            .background(slotBg)
                            .border(1.4.dp, borderColor, RoundedCornerShape(15.dp)),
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
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outline)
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
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    isCooldown -> {
                        Text(
                            text = "Tunggu ${uiState.cooldownRemainingSeconds} detik",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    uiState.tokenError != null -> {
                        Text(
                            text = uiState.tokenError,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> {
                        Text(
                            text = "Tap Kartu RFID atau Ketik 6 Digit Token",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            GlassDigitKey(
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
                    GlassActionKey(
                        enabled = keypadEnabled && uiState.enteredToken.isNotEmpty(),
                        keyHeight = keyHeight,
                        onClick = onClearPressed,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keypad_clear")
                    ) {
                        Text(
                            text = "C",
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = DisplayFontFamily),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    GlassDigitKey(
                        label = "0",
                        enabled = keypadEnabled,
                        keyHeight = keyHeight,
                        onClick = { onDigitPressed("0") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("keypad_digit_0")
                    )
                    GlassActionKey(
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassDigitKey(
    label: String,
    enabled: Boolean,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val outlineColor = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .height(keyHeight)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (enabled) 0.98f else 0.55f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.62f else 0.30f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = outlineColor.copy(alpha = if (enabled) 0.72f else 0.30f),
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
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)
        )
    }
}

@Composable
private fun GlassActionKey(
    enabled: Boolean,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(keyHeight)
            .clip(shape)
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.85f else 0.35f)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.55f else 0.25f),
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
