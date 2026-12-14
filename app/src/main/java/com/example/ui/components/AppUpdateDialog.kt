package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ota.OtaReleaseInfo
import com.example.ota.OtaUpdateManager
import com.example.ui.theme.MonoFontFamily

private val UpdateDialogInfoBlue = Color(0xFF1554A3)
private val UpdateDialogInfoBg = Color(0xFFEAF2FC)

/**
 * Automatic pop-up dialog displayed whenever the APK detects a newer version on the CasaOS server.
 * Shows the identical version tags (current vs latest), file size, download/install progress,
 * and allows updating in-place without uninstalling the previous APK.
 */
@Composable
fun AppUpdateAvailableDialog(
    release: OtaReleaseInfo,
    isDeviceOwner: Boolean,
    isInstalling: Boolean,
    progressPercent: Int,
    statusMessage: String?,
    onUpdateNow: () -> Unit,
    onDismissLater: () -> Unit
) {
    val currentTag = OtaUpdateManager.currentAppVersionTag()
    val latestTag = OtaUpdateManager.formatVersionTag(release.versionName, release.versionCode)
    val sizeMbText = if (release.sizeBytes > 0L) {
        String.format("%.1f MB", release.sizeBytes / 1_048_576.0)
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = { if (!isInstalling) onDismissLater() },
        modifier = Modifier.testTag("ota_update_popup_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = "Pembaruan Aplikasi Tersedia",
                tint = UpdateDialogInfoBlue,
                modifier = Modifier.size(34.dp)
            )
        },
        title = {
            Text(
                text = "Pembaruan APK Tersedia",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Terdeteksi versi aplikasi yang lebih baru di server sekolah. Perbarui langsung tanpa perlu menghapus aplikasi lama.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = UpdateDialogInfoBg,
                    border = BorderStroke(1.dp, UpdateDialogInfoBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Terpasang",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = currentTag,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = UpdateDialogInfoBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Terbaru di Server",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = UpdateDialogInfoBlue
                                )
                                Text(
                                    text = latestTag,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = UpdateDialogInfoBlue
                                )
                            }
                        }

                        if (sizeMbText.isNotBlank()) {
                            Text(
                                text = "Ukuran unduhan: $sizeMbText · Kode versi identik dengan Web Admin",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = if (isDeviceOwner) {
                        "Panel IFP (Device Owner) akan memasang pembaruan secara otomatis dan membuka ulang layar kunci dengan data kelas & guru tetap aman."
                    } else {
                        "Setelah unduhan selesai, tekan 'Update' pada jendela Android. Akun & pengaturan tidak akan terhapus."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isInstalling) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = statusMessage ?: "Mengunduh pembaruan... $progressPercent%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = UpdateDialogInfoBlue
                        )
                        LinearProgressIndicator(
                            progress = { (progressPercent / 100f).coerceIn(0f, 1f) },
                            color = UpdateDialogInfoBlue,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdateNow,
                enabled = !isInstalling,
                colors = ButtonDefaults.buttonColors(
                    containerColor = UpdateDialogInfoBlue,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("ota_popup_update_now_button")
            ) {
                Text(
                    text = if (isInstalling) "Mengunduh ($progressPercent%)..." else "Perbarui Sekarang",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            if (!isInstalling) {
                TextButton(
                    onClick = onDismissLater,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ota_popup_later_button")
                ) {
                    Text("Nanti Saja")
                }
            }
        }
    )
}
