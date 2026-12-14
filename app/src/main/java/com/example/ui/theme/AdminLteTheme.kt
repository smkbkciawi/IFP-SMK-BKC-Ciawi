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
    onPrimaryContainer = Color(0xFF422900),
    secondary = AdminLteDanger,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFDE4E5),
    onSecondaryContainer = Color(0xFF6B0F13),
    tertiary = AdminLteInfo,
    onTertiary = Color.White,
    background = AdminLteCanvasBg,
    onBackground = AdminLteInk,
    surface = AdminLteCardBg,
    onSurface = AdminLteInk,
    surfaceVariant = AdminLteNeutralPillBg,
    onSurfaceVariant = AdminLteMuted,
    outline = AdminLteBorder,
    outlineVariant = Color(0xFFF0E7CE),
    error = AdminLteDanger,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val AdminLteShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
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
