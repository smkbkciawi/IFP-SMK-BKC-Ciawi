package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val IfpGuardColorScheme = lightColorScheme(
    primary = KencanaGoldPrimary,
    onPrimary = KencanaGoldOnPrimary,
    primaryContainer = KencanaGoldContainer,
    onPrimaryContainer = KencanaGoldOnContainer,
    secondary = CiawiRedSecondary,
    onSecondary = CiawiRedOnSecondary,
    secondaryContainer = KencanaGoldContainer,
    onSecondaryContainer = KencanaGoldOnContainer,
    tertiary = RoyalInfoBlue,
    onTertiary = Color.White,
    tertiaryContainer = RoyalInfoBlueContainer,
    onTertiaryContainer = RoyalInfoBlueOnContainer,
    background = IvoryBg,
    onBackground = InkPrimary,
    surface = CreamSurface,
    onSurface = InkPrimary,
    surfaceVariant = CreamSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvoryBg,
    surfaceContainer = CreamSurfaceElevated,
    surfaceContainerHigh = Color(0xFFF2E8CE),
    surfaceContainerHighest = Color(0xFFECE0BE),
    outline = GoldOutline,
    outlineVariant = GoldOutlineSubtle,
    error = DangerCrimson,
    onError = DangerOnCrimson,
    errorContainer = DangerContainer,
    onErrorContainer = DangerOnContainer
)

private val IfpGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun IfpGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IfpGuardColorScheme,
        typography = Typography,
        shapes = IfpGuardShapes,
        content = content
    )
}
