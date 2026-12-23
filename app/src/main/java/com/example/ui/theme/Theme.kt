package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val IfpGuardColorScheme = lightColorScheme(
    primary = RoyalPrimaryBlue,
    onPrimary = RoyalPrimaryOnBlue,
    primaryContainer = RoyalPrimaryContainer,
    onPrimaryContainer = RoyalPrimaryOnContainer,
    secondary = KencanaGoldPrimary,
    onSecondary = KencanaGoldOnPrimary,
    secondaryContainer = KencanaGoldContainer,
    onSecondaryContainer = KencanaGoldOnContainer,
    tertiary = CiawiRedSecondary,
    onTertiary = CiawiRedOnSecondary,
    tertiaryContainer = CiawiRedContainer,
    onTertiaryContainer = CiawiRedOnContainer,
    background = IvoryBg,
    onBackground = InkPrimary,
    surface = CreamSurface,
    onSurface = InkPrimary,
    surfaceVariant = CreamSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = IvoryBg,
    surfaceContainer = CreamSurfaceElevated,
    surfaceContainerHigh = Color(0xFFE6EEF8),
    surfaceContainerHighest = Color(0xFFDCE7F5),
    outline = GoldOutline,
    outlineVariant = GoldOutlineSubtle,
    error = DangerCrimson,
    onError = DangerOnCrimson,
    errorContainer = DangerContainer,
    onErrorContainer = DangerOnContainer
)

private val IfpGuardShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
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
