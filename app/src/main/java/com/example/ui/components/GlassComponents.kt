package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CiawiRedSecondary
import com.example.ui.theme.DarkCrimsonAccent
import com.example.ui.theme.DarkElectricBlue
import com.example.ui.theme.DarkGoldAccent
import com.example.ui.theme.DarkSlateBg
import com.example.ui.theme.DarkSlateBgMid
import com.example.ui.theme.DarkSlateBorder
import com.example.ui.theme.DarkSlateElevated
import com.example.ui.theme.DarkSlateSurface
import com.example.ui.theme.KencanaGoldPrimary
import com.example.ui.theme.RoyalPrimaryBlue
import java.util.Calendar
import kotlin.math.hypot

/**
 * Clean Bootstrap-5 Cloud Light backdrop for unlocked classroom teaching hub,
 * Portal Guru, and Admin screens. Crisp cloud-to-white canvas with Royal Blue & Gold top bar.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bgTop = MaterialTheme.colorScheme.background
    val bgMid = MaterialTheme.colorScheme.surfaceVariant
    val blueAccent = RoyalPrimaryBlue
    val goldAccent = KencanaGoldPrimary
    val crimsonAccent = CiawiRedSecondary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bgTop,
                        bgMid.copy(alpha = 0.55f),
                        Color(0xFFF8FAFD)
                    )
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height

                // Subtle architectural geometric accent facets (clean, crisp, zero blobs)
                val topRightFacet = Path().apply {
                    moveTo(w * 0.72f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.34f)
                    lineTo(w * 0.86f, h * 0.18f)
                    close()
                }
                drawPath(
                    path = topRightFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            blueAccent.copy(alpha = 0.055f),
                            blueAccent.copy(alpha = 0.015f)
                        ),
                        start = Offset(w * 0.72f, 0f),
                        end = Offset(w, h * 0.34f)
                    )
                )

                val bottomLeftFacet = Path().apply {
                    moveTo(0f, h * 0.72f)
                    lineTo(w * 0.18f, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = bottomLeftFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            goldAccent.copy(alpha = 0.05f),
                            blueAccent.copy(alpha = 0.015f)
                        ),
                        start = Offset(0f, h * 0.72f),
                        end = Offset(w * 0.18f, h)
                    )
                )

                // Top institutional accent bar (Royal Blue + SMK BKC Gold + Ciawi Crimson)
                val stripeHeight = 4.dp.toPx()
                val splitBlue = w * 0.68f
                val splitGold = w * 0.88f
                drawRect(
                    color = blueAccent,
                    topLeft = Offset.Zero,
                    size = Size(splitBlue, stripeHeight)
                )
                drawRect(
                    color = goldAccent,
                    topLeft = Offset(splitBlue, 0f),
                    size = Size(splitGold - splitBlue, stripeHeight)
                )
                drawRect(
                    color = crimsonAccent,
                    topLeft = Offset(splitGold, 0f),
                    size = Size(w - splitGold, stripeHeight)
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        content = content
    )
}

/**
 * Dark Midnight Slate Elegan backdrop specifically engineered for 75" IFP Lock Screen:
 * Zero classroom glare, sharp electric-blue & gold institutional accent bar,
 * subtle smartboard drafting micro-grid fading gently toward center.
 */
@Composable
fun DarkSmartboardBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        DarkSlateBg,
                        DarkSlateBgMid,
                        Color(0xFF0D1628)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(1400f, 1000f)
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height

                // Clean architectural facets (zero circles, zero blobs)
                val topRightFacet = Path().apply {
                    moveTo(w * 0.64f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.48f)
                    lineTo(w * 0.82f, h * 0.25f)
                    close()
                }
                drawPath(
                    path = topRightFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            DarkElectricBlue.copy(alpha = 0.12f),
                            DarkElectricBlue.copy(alpha = 0.02f)
                        ),
                        start = Offset(w * 0.64f, 0f),
                        end = Offset(w, h * 0.48f)
                    )
                )

                val topRightGoldRibbon = Path().apply {
                    moveTo(w * 0.77f, 0f)
                    lineTo(w * 0.82f, 0f)
                    lineTo(w, h * 0.22f)
                    lineTo(w, h * 0.28f)
                    close()
                }
                drawPath(
                    path = topRightGoldRibbon,
                    color = DarkGoldAccent.copy(alpha = 0.07f)
                )

                val bottomLeftFacet = Path().apply {
                    moveTo(0f, h * 0.62f)
                    lineTo(w * 0.24f, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = bottomLeftFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            DarkGoldAccent.copy(alpha = 0.08f),
                            DarkElectricBlue.copy(alpha = 0.02f)
                        ),
                        start = Offset(0f, h * 0.62f),
                        end = Offset(w * 0.24f, h)
                    )
                )

                // Crisp architectural hairlines
                drawLine(
                    color = DarkElectricBlue.copy(alpha = 0.22f),
                    start = Offset(w * 0.64f, 0f),
                    end = Offset(w, h * 0.48f),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = DarkGoldAccent.copy(alpha = 0.16f),
                    start = Offset(0f, h * 0.62f),
                    end = Offset(w * 0.24f, h),
                    strokeWidth = 1.dp.toPx()
                )

                // Smartboard precision dot-matrix grid (crisp micro-squares)
                val gridStep = 32.dp.toPx()
                val dotSize = 1.6.dp.toPx()
                val centerX = w * 0.5f
                val centerY = h * 0.5f
                val maxDist = hypot(centerX, centerY).coerceAtLeast(1f)
                var y = gridStep * 0.8f
                while (y < h - gridStep * 0.4f) {
                    var x = gridStep * 0.8f
                    while (x < w - gridStep * 0.4f) {
                        val distRatio = (hypot(x - centerX, y - centerY) / maxDist).coerceIn(0f, 1f)
                        val dotAlpha = 0.03f + (distRatio * distRatio) * 0.12f
                        drawRect(
                            color = DarkElectricBlue.copy(alpha = dotAlpha),
                            topLeft = Offset(x - dotSize / 2f, y - dotSize / 2f),
                            size = Size(dotSize, dotSize)
                        )
                        x += gridStep
                    }
                    y += gridStep
                }

                // Top institutional accent bar (Electric Blue + Gold + Crimson)
                val stripeHeight = 4.dp.toPx()
                val splitBlue = w * 0.68f
                val splitGold = w * 0.88f
                drawRect(
                    color = DarkElectricBlue,
                    topLeft = Offset.Zero,
                    size = Size(splitBlue, stripeHeight)
                )
                drawRect(
                    color = DarkGoldAccent,
                    topLeft = Offset(splitBlue, 0f),
                    size = Size(splitGold - splitBlue, stripeHeight)
                )
                drawRect(
                    color = DarkCrimsonAccent,
                    topLeft = Offset(splitGold, 0f),
                    size = Size(w - splitGold, stripeHeight)
                )

                // Subtle drafting corner brackets
                val inset = 18.dp.toPx()
                val arm = 16.dp.toPx()
                val bracketColor = DarkElectricBlue.copy(alpha = 0.30f)
                val stroke = 1.25.dp.toPx()
                drawLine(bracketColor, Offset(inset, inset + stripeHeight), Offset(inset + arm, inset + stripeHeight), stroke)
                drawLine(bracketColor, Offset(inset, inset + stripeHeight), Offset(inset, inset + stripeHeight + arm), stroke)
                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), stroke)
                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), stroke)
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        content = content
    )
}

/**
 * Clean Bootstrap-5 Cloud Light card with crisp slate border and soft neutral shadow.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    highlightAccent: Color? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val fillBrush = if (highlightAccent != null) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White,
                highlightAccent.copy(alpha = 0.04f).compositeOverWhite()
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White,
                Color(0xFFFAFBFD)
            )
        )
    }
    val borderColor = if (highlightAccent != null) {
        highlightAccent.copy(alpha = 0.35f)
    } else {
        outlineColor
    }

    val cardBase = modifier
        .shadow(
            elevation = 6.dp,
            shape = shape,
            ambientColor = Color(0xFF0F172A).copy(alpha = 0.08f),
            spotColor = Color(0xFF0F172A).copy(alpha = 0.07f)
        )
        .clip(shape)
        .background(fillBrush)
        .border(1.dp, borderColor, shape)

    val interactiveModifier = if (onClick != null) {
        cardBase.clickable(onClick = onClick)
    } else {
        cardBase
    }

    Column(
        modifier = interactiveModifier.padding(contentPadding),
        content = content
    )
}

/**
 * Dark Midnight Slate frosted card for the 75" IFP Lock Screen.
 */
@Composable
fun DarkGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightAccent: Color? = null,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            DarkSlateElevated.copy(alpha = 0.94f),
            DarkSlateSurface.copy(alpha = 0.96f)
        )
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            (highlightAccent ?: DarkSlateBorder).copy(alpha = if (highlightAccent != null) 0.55f else 0.90f),
            DarkSlateBorder.copy(alpha = 0.65f),
            (highlightAccent ?: DarkSlateBorder).copy(alpha = 0.45f)
        )
    )

    val cardBase = modifier
        .shadow(
            elevation = 16.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.45f),
            spotColor = Color.Black.copy(alpha = 0.40f)
        )
        .clip(shape)
        .background(fillBrush)
        .border(1.2.dp, borderBrush, shape)

    val interactiveModifier = if (onClick != null) {
        cardBase.clickable(onClick = onClick)
    } else {
        cardBase
    }

    Column(
        modifier = interactiveModifier.padding(contentPadding),
        content = content
    )
}

private fun Color.compositeOverWhite(): Color {
    val a = alpha
    return Color(
        red = red * a + (1f - a),
        green = green * a + (1f - a),
        blue = blue * a + (1f - a),
        alpha = 0.98f
    )
}

/**
 * Clean Bootstrap-5 pill/badge for light surfaces.
 */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(999.dp)
    val isNeutral = tint == Color.White
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val fillBrush = if (isNeutral) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White,
                Color(0xFFF8FAFC)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                tint.copy(alpha = 0.13f),
                tint.copy(alpha = 0.08f)
            )
        )
    }
    val borderColor = if (isNeutral) outlineColor else tint.copy(alpha = 0.34f)

    val base = modifier
        .clip(shape)
        .background(fillBrush)
        .border(1.dp, borderColor, shape)
    val finalMod = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(
        modifier = finalMod.padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Dark Midnight Slate frosted pill for the 75" IFP Lock Screen.
 */
@Composable
fun DarkGlassPill(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(999.dp)
    val bgColor = if (tint != null) {
        tint.copy(alpha = 0.18f)
    } else {
        DarkSlateElevated.copy(alpha = 0.90f)
    }
    val borderColor = if (tint != null) {
        tint.copy(alpha = 0.45f)
    } else {
        DarkSlateBorder
    }

    val base = modifier
        .clip(shape)
        .background(bgColor)
        .border(1.dp, borderColor, shape)
    val finalMod = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(
        modifier = finalMod.padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Returns a warm, time-aware Indonesian greeting based on local device clock.
 */
fun timeAwareIndonesianGreeting(timeMillis: Long = System.currentTimeMillis()): String {
    val hour = Calendar.getInstance().apply { timeInMillis = timeMillis }.get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }
}
