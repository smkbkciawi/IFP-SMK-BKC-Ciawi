package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.IfpGuardUiState
import com.example.ui.components.GlassBackdrop
import com.example.ui.theme.CiawiRedContainer
import com.example.ui.theme.CiawiRedOnContainer
import com.example.ui.theme.CiawiRedSecondary
import com.example.ui.theme.CreamSurface
import com.example.ui.theme.GoldOutline
import com.example.ui.theme.GoldOutlineSubtle
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.IvoryBg
import com.example.ui.theme.KencanaGoldContainer
import com.example.ui.theme.KencanaGoldOnContainer
import com.example.ui.theme.KencanaGoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalInfoBlue
import com.example.ui.theme.RoyalInfoBlueContainer
import com.example.ui.theme.RoyalInfoBlueOnContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun IfpMaintenancePausedScreen(
    uiState: IfpGuardUiState,
    onOpenNativeDesktop: () -> Unit,
    onResumeLockNow: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val cfg = uiState.config
    val untilMillis = cfg.appPausedUntilMillis
    val remainingMillis = if (untilMillis > 0L) (untilMillis - uiState.currentTimeMillis).coerceAtLeast(0L) else -1L

    val scheduleText = if (untilMillis > 0L) {
        val totalMins = ((remainingMillis + 59_999L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMins / 60L
        val mins = totalMins % 60L
        val remainStr = when {
            hours > 0L && mins > 0L -> "${hours}j ${mins}m lagi"
            hours > 0L -> "$hours jam lagi"
            else -> "$mins menit lagi"
        }
        val untilClock = SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(untilMillis))
        "Aktif kembali otomatis pukul $untilClock ($remainStr)"
    } else {
        "Mode Manual · Tetap nonaktif (termasuk setelah restart) sampai Admin mengaktifkan kembali"
    }

    GlassBackdrop {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = CreamSurface,
            border = BorderStroke(1.5.dp, GoldOutline),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = KencanaGoldContainer,
                    border = BorderStroke(1.5.dp, KencanaGoldPrimary),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PauseCircleOutline,
                            contentDescription = "Aplikasi IFP dinonaktifkan sementara",
                            tint = KencanaGoldPrimary,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CiawiRedContainer,
                    border = BorderStroke(1.dp, CiawiRedSecondary)
                ) {
                    Text(
                        text = "MODE MAINTENANCE · KUNCI DINONAKTIFKAN SEMENTARA",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = CiawiRedOnContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = "Aplikasi Kunci IFP Sedang Berhenti Sementara",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Panel ${cfg.roomName} bebas digunakan seperti Android Hisense biasa (tidak mengunci otomatis & aman jika di-restart).",
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RoyalInfoBlueContainer,
                    border = BorderStroke(1.dp, RoyalInfoBlue.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = RoyalInfoBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = scheduleText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RoyalInfoBlueOnContainer
                        )
                    }
                }

                if (uiState.isDeviceOwner) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KencanaGoldContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, GoldOutlineSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = KencanaGoldOnContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Proteksi Anti-Uninstall tetap aktif agar aplikasi tidak terhapus tak sengaja selama berhenti sementara.",
                                style = MaterialTheme.typography.bodySmall,
                                color = KencanaGoldOnContainer
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenNativeDesktop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalInfoBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("maintenance_open_desktop_button")
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Buka Desktop Hisense Sekarang",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onResumeLockNow,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KencanaGoldPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("maintenance_resume_lock_button")
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Aktifkan Kembali Kunci IFP",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenAdmin,
                        border = BorderStroke(1.dp, GoldOutline),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("maintenance_open_admin_button")
                    ) {
                        Icon(
                            Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = InkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Menu Admin (PIN / Token 6 Digit)",
                            color = InkPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = "SMK Bhakti Kencana Ciawi · Admin juga dapat mengaktifkan kunci kembali dari Web CasaOS atau Bot Telegram.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
        }
    }
}
