package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AdminLteColorScheme = lightColorScheme(
    primary = AdminLteSidebarActive,
    onPrimary = Color.White,
    primaryContainer = AdminLteSuccessPillBg,
    onPrimaryContainer = AdminLteSuccessOnPill,
    secondary = AdminLteDanger,
    onSecondary = Color.White,
    secondaryContainer = AdminLteSuccessPillBg,
    onSecondaryContainer = AdminLteSuccessOnPill,
    tertiary = AdminLteInfo,
    onTertiary = Color.White,
    tertiaryContainer = RoyalInfoBlueContainer,
    onTertiaryContainer = RoyalInfoBlueOnContainer,
    background = AdminLteCanvasBg,
    onBackground = AdminLteInk,
    surface = AdminLteCardBg,
    onSurface = AdminLteInk,
    surfaceVariant = AdminLteNeutralPillBg,
    onSurfaceVariant = AdminLteMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AdminLteCanvasBg,
    surfaceContainer = AdminLteNeutralPillBg,
    surfaceContainerHigh = Color(0xFFEFF3F8),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = AdminLteInputOutline,
    outlineVariant = AdminLteBorder,
    error = AdminLteDanger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B)
)

private val AdminLteShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun AdminLteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AdminLteColorScheme,
        typography = Typography,
        shapes = AdminLteShapes,
        content = content
    )
}
