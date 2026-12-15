package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.UnlockSource
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPill
import com.example.ui.components.InternetServerStatusPill
import com.example.ui.components.VersionTagBadge
import com.example.ui.components.timeAwareIndonesianGreeting
import com.example.ui.theme.MonoFontFamily

@Composable
fun IfpUnlockedScreen(
    uiState: IfpGuardUiState,
    onLockNow: () -> Unit,
    onMinimizeToUseIfp: () -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onOpenAdmin: () -> Unit,
    onReopenUpdatePopup: () -> Unit = {}
) {
    val greetingWord = remember(uiState.currentTimeMillis / 60_000L) {
        timeAwareIndonesianGreeting(uiState.currentTimeMillis)
    }
    val teacherName = uiState.config.activeTeacherName
        .takeIf { it.isNotBlank() }
        ?: "Bapak / Ibu Guru"

    val sourceLabel = when (uiState.config.unlockSource) {
        UnlockSource.ONLINE_CASAOS -> "CasaOS Online"
        UnlockSource.OFFLINE_TOTP -> "Token Offline"
        UnlockSource.TEACHER_TOKEN_OFFLINE -> "Token Guru (Offline)"
        UnlockSource.QR_SCAN -> "Scan QR"
        UnlockSource.RFID_CARD -> "Kartu RFID 125 kHz"
        UnlockSource.ADMIN -> "Admin"
    }
    val remainingText = if (uiState.sessionRemainingSeconds >= 0L) {
        formatDurationHms(uiState.sessionRemainingSeconds)
    } else {
        "Tanpa Batas"
    }

    GlassBackdrop {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideLandscape = maxWidth >= 760.dp && maxWidth > maxHeight
            val isXlIfp75 = isWideLandscape && maxWidth >= 1200.dp && maxHeight >= 680.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isXlIfp75) 56.dp else 24.dp, vertical = if (isWideLandscape) 56.dp else 68.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = when {
                            isXlIfp75 -> 1080.dp
                            isWideLandscape -> 940.dp
                            else -> 520.dp
                        }),
                    cornerRadius = 32.dp,
                    highlightAccent = MaterialTheme.colorScheme.primary,
                    contentPadding = PaddingValues(if (isXlIfp75) 38.dp else if (isWideLandscape) 32.dp else 28.dp)
                ) {
                    val infoBlock: @Composable (Alignment.Horizontal) -> Unit = { align ->
                        Column(
                            horizontalAlignment = align
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            )
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            GlassPill(
                                tint = MaterialTheme.colorScheme.primary,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.status_unlocked),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 1.2.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WavingHand,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "$greetingWord, $teacherName",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = if (align == Alignment.Start) TextAlign.Start else TextAlign.Center,
                                    modifier = Modifier.testTag("unlocked_teacher_greeting")
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = uiState.config.roomName,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = if (align == Alignment.Start) TextAlign.Start else TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "${uiState.config.deviceId} · $sourceLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = if (align == Alignment.Start) TextAlign.Start else TextAlign.Center
                            )

                            if (isWideLandscape) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = "Tip: Saat mengajar, tarik panel notifikasi atas dan ketuk \"Kunci Layar\" kapan saja setelah selesai.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val controlsBlock: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val countdownShape = RoundedCornerShape(22.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(countdownShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), countdownShape)
                                    .padding(vertical = 16.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (uiState.sessionRemainingSeconds >= 0L) {
                                            "Otomatis terkunci dalam"
                                        } else {
                                            "Mode Kunci Manual"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = remainingText,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (uiState.sessionRemainingSeconds >= 0L) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FilterChip(
                                            selected = false,
                                            onClick = { onExtendMinutes(15) },
                                            label = { Text("+15 menit") },
                                            shape = RoundedCornerShape(14.dp),
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("extend_15m_chip")
                                        )
                                        FilterChip(
                                            selected = false,
                                            onClick = { onExtendMinutes(30) },
                                            label = { Text("+30 menit") },
                                            shape = RoundedCornerShape(14.dp),
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("extend_30m_chip")
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            Button(
                                onClick = onLockNow,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .testTag("lock_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.size(10.dp))
                                Text(
                                    text = stringResource(R.string.action_lock_now),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedButton(
                                onClick = onMinimizeToUseIfp,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("use_ifp_screen_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.size(10.dp))
                                Text(
                                    text = stringResource(R.string.action_use_screen),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }

                            if (!isWideLandscape) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Tip: Saat mengajar, tarik panel notifikasi atas dan ketuk \"Kunci Layar\" kapan saja setelah selesai.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (isWideLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(32.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                infoBlock(Alignment.Start)
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                controlsBlock()
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            infoBlock(Alignment.CenterHorizontally)
                            Spacer(modifier = Modifier.height(22.dp))
                            controlsBlock()
                        }
                    }
                }
            }
        }

        // Top Floating Glass Bar placed AFTER scrollable Column so Admin pill always receives taps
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
                }
            }

            GlassPill(
                onClick = onOpenAdmin,
                contentPadding = PaddingValues(11.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("unlocked_admin_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AdminPanelSettings,
                    contentDescription = stringResource(R.string.cd_admin_settings),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Bottom overlay: Internet status (left) + Identical Version Code (bottom-right)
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

internal fun formatDurationHms(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        "%02d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
