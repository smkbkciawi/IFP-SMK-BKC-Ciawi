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
import com.example.ui.theme.DarkCrimsonAccent
import com.example.ui.theme.DarkElectricBlueSoft
import com.example.ui.theme.DarkGoldSoft
import com.example.ui.theme.DarkInkSecondary
import com.example.ui.theme.DarkSlateBorder
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.MonoFontFamily

// SMK BKC Bootstrap-5 palette (strictly zero green colors)
private val StatusInfoBlue = Color(0xFF2563EB)
private val StatusInfoBlueBg = Color(0xFFDBEAFE)
private val StatusGold = Color(0xFFB47408)
private val StatusGoldBg = Color(0xFFFEF3C7)
private val StatusRed = Color(0xFFDC2626)
private val StatusRedBg = Color(0xFFFEE2E2)

/**
 * Compact live Internet + CasaOS Server connection indicator pill.
 * Zero-green color coding:
 * - Royal Blue: Internet active & server online
 * - SMK Gold: Internet active, but CasaOS server currently unreachable
 * - Crimson Red: Device has no active internet connection
 */
@Composable
fun InternetServerStatusPill(
    isInternetConnected: Boolean,
    connectionState: ConnectionState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    darkMode: Boolean = false
) {
    val (accentColor, containerBg, icon, label) = when {
        !isInternetConnected -> Quadruple(
            if (darkMode) Color(0xFFFCA5A5) else StatusRed,
            if (darkMode) DarkCrimsonAccent.copy(alpha = 0.22f) else StatusRedBg.copy(alpha = 0.94f),
            Icons.Rounded.WifiOff,
            if (compact) "Offline" else "Internet Putus"
        )
        connectionState == ConnectionState.ONLINE -> Quadruple(
            if (darkMode) DarkElectricBlueSoft else StatusInfoBlue,
            if (darkMode) Color(0xFF1E3A8A).copy(alpha = 0.42f) else StatusInfoBlueBg.copy(alpha = 0.94f),
            Icons.Rounded.Wifi,
            if (compact) "Online" else "Internet Aktif · Online"
        )
        connectionState == ConnectionState.OFFLINE -> Quadruple(
            if (darkMode) DarkGoldSoft else StatusGold,
            if (darkMode) Color(0xFF78350F).copy(alpha = 0.40f) else StatusGoldBg.copy(alpha = 0.94f),
            Icons.Rounded.Wifi,
            if (compact) "Server Offline" else "Internet Aktif · Server Offline"
        )
        else -> Quadruple(
            if (darkMode) DarkElectricBlueSoft else StatusInfoBlue,
            if (darkMode) Color(0xFF1E3A8A).copy(alpha = 0.42f) else StatusInfoBlueBg.copy(alpha = 0.94f),
            Icons.Rounded.Wifi,
            "Internet Aktif"
        )
    }

    val shape = RoundedCornerShape(999.dp)
    Surface(
        shape = shape,
        color = containerBg,
        border = BorderStroke(1.dp, accentColor.copy(alpha = if (darkMode) 0.48f else 0.36f)),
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
 * ("v1.xx · BKC-1xx") matched with Web Admin CasaOS.
 */
@Composable
fun VersionTagBadge(
    availableUpdate: OtaReleaseInfo? = null,
    onClickUpdate: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    darkMode: Boolean = false
) {
    val currentTag = OtaUpdateManager.currentAppVersionTag()
    val hasUpdate = availableUpdate != null
    val shape = RoundedCornerShape(999.dp)

    val bg = when {
        hasUpdate && darkMode -> Color(0xFF1E3A8A).copy(alpha = 0.55f)
        hasUpdate -> StatusInfoBlueBg.copy(alpha = 0.94f)
        darkMode -> DarkSlateElevated.copy(alpha = 0.85f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    }
    val borderColor = when {
        hasUpdate && darkMode -> DarkElectricBlueSoft.copy(alpha = 0.65f)
        hasUpdate -> StatusInfoBlue.copy(alpha = 0.55f)
        darkMode -> DarkSlateBorder
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val textColor = when {
        hasUpdate && darkMode -> Color(0xFFBFDBFE)
        hasUpdate -> StatusInfoBlue
        darkMode -> DarkInkSecondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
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
                tint = textColor,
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
