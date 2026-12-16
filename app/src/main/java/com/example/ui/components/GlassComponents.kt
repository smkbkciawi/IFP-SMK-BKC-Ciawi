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
import java.util.Calendar
import kotlin.math.hypot

/**
 * Crisp, architectural Smart Classroom backdrop for 75" Hisense IFP (SMK Bhakti Kencana Ciawi).
 * Replaces vague radial blobs with:
 * - Warm sunlit ivory-to-parchment editorial canvas (zero glare, WCAG AAA readability)
 * - Official SMK BKC dual-tone top institutional stripe (Kencana Gold + Ciawi Crimson)
 * - Subtle interactive smartboard dot-matrix drafting grid fading gently toward center
 * - Crisp diagonal geometric accent facets & precision drafting corner brackets (zero circles, zero green)
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ivoryTop = MaterialTheme.colorScheme.background
    val warmCreamMid = MaterialTheme.colorScheme.surfaceVariant
    val goldAccent = MaterialTheme.colorScheme.primary
    val crimsonAccent = MaterialTheme.colorScheme.secondary
    val royalBlueAccent = Color(0xFF1554A3)
    val warmGoldRibbon = Color(0xFFD49B27)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        ivoryTop,
                        warmCreamMid.copy(alpha = 0.72f),
                        Color(0xFFFFFDF7)
                    )
                )
            )
            .drawBehind {
                val w = size.width
                val h = size.height

                // 1. Subtle angled architectural facet ribbons (clean geometric polygons, zero blobs)
                val topRightFacet = Path().apply {
                    moveTo(w * 0.68f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.44f)
                    lineTo(w * 0.84f, h * 0.24f)
                    close()
                }
                drawPath(
                    path = topRightFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            warmGoldRibbon.copy(alpha = 0.08f),
                            goldAccent.copy(alpha = 0.025f)
                        ),
                        start = Offset(w * 0.68f, 0f),
                        end = Offset(w, h * 0.44f)
                    )
                )

                val topRightThinStrip = Path().apply {
                    moveTo(w * 0.79f, 0f)
                    lineTo(w * 0.85f, 0f)
                    lineTo(w, h * 0.20f)
                    lineTo(w, h * 0.27f)
                    close()
                }
                drawPath(
                    path = topRightThinStrip,
                    color = crimsonAccent.copy(alpha = 0.045f)
                )

                val bottomLeftFacet = Path().apply {
                    moveTo(0f, h * 0.62f)
                    lineTo(w * 0.22f, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = bottomLeftFacet,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            royalBlueAccent.copy(alpha = 0.055f),
                            goldAccent.copy(alpha = 0.02f)
                        ),
                        start = Offset(0f, h * 0.62f),
                        end = Offset(w * 0.22f, h)
                    )
                )

                // Crisp architectural hairlines framing the angled facets
                drawLine(
                    color = goldAccent.copy(alpha = 0.16f),
                    start = Offset(w * 0.68f, 0f),
                    end = Offset(w, h * 0.44f),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = crimsonAccent.copy(alpha = 0.11f),
                    start = Offset(w * 0.79f, 0f),
                    end = Offset(w, h * 0.27f),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = royalBlueAccent.copy(alpha = 0.13f),
                    start = Offset(0f, h * 0.62f),
                    end = Offset(w * 0.22f, h),
                    strokeWidth = 1.dp.toPx()
                )

                // 2. Smartboard precision dot-matrix grid (crisp micro-squares, fading near center)
                val gridStep = 28.dp.toPx()
                val dotSize = 1.8.dp.toPx()
                val centerX = w * 0.5f
                val centerY = h * 0.5f
                val maxDist = hypot(centerX, centerY).coerceAtLeast(1f)
                var y = gridStep * 0.8f
                while (y < h - gridStep * 0.4f) {
                    var x = gridStep * 0.8f
                    while (x < w - gridStep * 0.4f) {
                        val distRatio = (hypot(x - centerX, y - centerY) / maxDist).coerceIn(0f, 1f)
                        // Stronger near edges, ultra-clean near central content
                        val dotAlpha = 0.03f + (distRatio * distRatio) * 0.10f
                        drawRect(
                            color = goldAccent.copy(alpha = dotAlpha),
                            topLeft = Offset(x - dotSize / 2f, y - dotSize / 2f),
                            size = Size(dotSize, dotSize)
                        )
                        x += gridStep
                    }
                    y += gridStep
                }

                // 3. Official SMK Bhakti Kencana Ciawi top institutional accent ribbon (Gold + Crimson)
                val stripeHeight = 4.5.dp.toPx()
                val splitX = w * 0.72f
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(goldAccent, warmGoldRibbon),
                        startX = 0f,
                        endX = splitX
                    ),
                    topLeft = Offset.Zero,
                    size = Size(splitX, stripeHeight)
                )
                drawRect(
                    color = crimsonAccent,
                    topLeft = Offset(splitX, 0f),
                    size = Size(w - splitX, stripeHeight)
                )
                drawLine(
                    color = goldAccent.copy(alpha = 0.22f),
                    start = Offset(0f, stripeHeight + 1.dp.toPx()),
                    end = Offset(w, stripeHeight + 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )

                // 4. Subtle smart-display corner drafting brackets
                val inset = 18.dp.toPx()
                val arm = 16.dp.toPx()
                val bracketColor = goldAccent.copy(alpha = 0.20f)
                val stroke = 1.25.dp.toPx()
                // Top-left
                drawLine(bracketColor, Offset(inset, inset + stripeHeight), Offset(inset + arm, inset + stripeHeight), stroke)
                drawLine(bracketColor, Offset(inset, inset + stripeHeight), Offset(inset, inset + stripeHeight + arm), stroke)
                // Bottom-right
                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset - arm, h - inset), stroke)
                drawLine(bracketColor, Offset(w - inset, h - inset), Offset(w - inset, h - inset - arm), stroke)
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        content = content
    )
}

/**
 * Clean, bright frosted porcelain glass card with crisp architectural border and soft warm depth.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    highlightAccent: Color? = null,
    contentPadding: PaddingValues = PaddingValues(22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val outlineColor = MaterialTheme.colorScheme.outline
    val fillBrush = if (highlightAccent != null) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                highlightAccent.copy(alpha = 0.055f).compositeOverWhite()
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                Color(0xFFFFFDF7).copy(alpha = 0.95f)
            )
        )
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            (highlightAccent ?: outlineColor).copy(alpha = if (highlightAccent != null) 0.50f else 0.62f),
            outlineColor.copy(alpha = 0.30f),
            (highlightAccent ?: outlineColor).copy(alpha = 0.42f)
        )
    )

    val cardBase = modifier
        .shadow(
            elevation = 10.dp,
            shape = shape,
            ambientColor = Color(0xFF9A6000).copy(alpha = 0.12f),
            spotColor = Color(0xFF4A371A).copy(alpha = 0.10f)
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
        alpha = 0.96f
    )
}

/**
 * Clean porcelain pill/capsule for status tags, QR button, and quick actions on light surfaces.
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
    val outlineColor = MaterialTheme.colorScheme.outline
    val fillBrush = if (isNeutral) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                Color(0xFFFFFBF2).copy(alpha = 0.94f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                tint.copy(alpha = 0.14f),
                tint.copy(alpha = 0.08f)
            )
        )
    }
    val borderColor = if (isNeutral) outlineColor.copy(alpha = 0.65f) else tint.copy(alpha = 0.38f)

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
