package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ConnectionState
import com.example.ota.OtaReleaseInfo
import com.example.ota.OtaUpdateManager
import com.example.ui.theme.MonoFontFamily

// SMK BKC palette (strictly zero green colors)
private val StatusInfoBlue = Color(0xFF1554A3)
private val StatusInfoBlueBg = Color(0xFFEAF2FC)
private val StatusGold = Color(0xFF9A6000)
private val StatusGoldBg = Color(0xFFFFF5D8)
private val StatusRed = Color(0xFFB91C22)
private val StatusRedBg = Color(0xFFFEE2E2)

/**
 * Compact live Internet + CasaOS Server connection indicator pill.
 * Zero-green color coding:
 * - Info Blue: Internet active & server online (or internet active before server setup)
 * - SMK Gold: Internet active, but CasaOS server currently unreachable
 * - Crimson Red: Device has no active internet connection
 */
@Composable
fun InternetServerStatusPill(
    isInternetConnected: Boolean,
    connectionState: ConnectionState,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val (accentColor, containerBg, icon, label) = when {
        !isInternetConnected -> Quadruple(
            StatusRed,
            StatusRedBg.copy(alpha = 0.92f),
            Icons.Rounded.WifiOff,
            if (compact) "Offline" else "Internet Putus"
        )
        connectionState == ConnectionState.ONLINE -> Quadruple(
            StatusInfoBlue,
            StatusInfoBlueBg.copy(alpha = 0.90f),
            Icons.Rounded.Wifi,
            if (compact) "Online" else "Internet Aktif · Online"
        )
        connectionState == ConnectionState.OFFLINE -> Quadruple(
            StatusGold,
            StatusGoldBg.copy(alpha = 0.92f),
            Icons.Rounded.Wifi,
            if (compact) "Server Offline" else "Internet Aktif · Server Offline"
        )
        else -> Quadruple(
            StatusInfoBlue,
            StatusInfoBlueBg.copy(alpha = 0.90f),
            Icons.Rounded.Wifi,
            "Internet Aktif"
        )
    }

    val shape = RoundedCornerShape(999.dp)
    Surface(
        shape = shape,
        color = containerBg,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
        modifier = modifier.testTag("internet_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = accentColor
            )
        }
    }
}

/**
 * Neat, unobtrusive bottom-corner version tag showing the exact identical build code
 * ("v1.xx · BKC-1xx") matched with Web Admin CasaOS. If an update is available, tapping it
 * immediately opens the Update Pop-up.
 */
@Composable
fun VersionTagBadge(
    availableUpdate: OtaReleaseInfo? = null,
    onClickUpdate: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val currentTag = OtaUpdateManager.currentAppVersionTag()
    val hasUpdate = availableUpdate != null
    val shape = RoundedCornerShape(999.dp)

    val bg = if (hasUpdate) {
        StatusInfoBlueBg.copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
    }
    val borderColor = if (hasUpdate) {
        StatusInfoBlue.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val textColor = if (hasUpdate) {
        StatusInfoBlue
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val clickableModifier = if (hasUpdate && onClickUpdate != null) {
        Modifier
            .clip(shape)
            .clickable(onClick = onClickUpdate)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(clickableModifier)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("app_version_tag_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (hasUpdate) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = "Pembaruan tersedia",
                tint = StatusInfoBlue,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = if (hasUpdate) {
                "$currentTag · Update Baru"
            } else {
                currentTag
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = if (hasUpdate) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.3.sp
            ),
            color = textColor
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
