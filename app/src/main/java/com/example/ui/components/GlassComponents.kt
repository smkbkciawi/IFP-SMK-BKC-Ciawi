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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * Bright, eye-friendly sunlit backdrop inspired by SMK Bhakti Kencana Ciawi's logo:
 * Warm ivory canvas with soft Kencana Gold & delicate CIAWI Crimson ambient glow (zero green).
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val ivoryTop = MaterialTheme.colorScheme.background
    val warmCreamMid = MaterialTheme.colorScheme.surfaceVariant
    val goldGlow = Color(0xFFFACC15).copy(alpha = 0.24f)
    val warmHoneyGlow = Color(0xFFF59E0B).copy(alpha = 0.14f)
    val crimsonWhisper = MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(ivoryTop, warmCreamMid, Color.White),
                    start = Offset.Zero,
                    end = Offset(1200f, 1800f)
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(goldGlow, Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.14f),
                        radius = size.maxDimension * 0.54f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(crimsonWhisper, Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.18f),
                        radius = size.maxDimension * 0.42f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(warmHoneyGlow, Color.Transparent),
                        center = Offset(size.width * 0.72f, size.height * 0.90f),
                        radius = size.maxDimension * 0.50f
                    )
                )
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
        content = content
    )
}

/**
 * Clean, bright frosted porcelain glass card with soft warm elevation and gold-tinted rim.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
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
                Color.White.copy(alpha = 0.96f),
                highlightAccent.copy(alpha = 0.06f).compositeOverWhite()
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                Color(0xFFFFFCF3).copy(alpha = 0.90f)
            )
        )
    }
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            (highlightAccent ?: outlineColor).copy(alpha = if (highlightAccent != null) 0.45f else 0.55f),
            outlineColor.copy(alpha = 0.28f),
            (highlightAccent ?: outlineColor).copy(alpha = 0.35f)
        )
    )

    val cardBase = modifier
        .shadow(
            elevation = 8.dp,
            shape = shape,
            ambientColor = Color(0xFFB37400).copy(alpha = 0.12f),
            spotColor = Color(0xFF5D4620).copy(alpha = 0.10f)
        )
        .clip(shape)
        .background(fillBrush)
        .border(1.dp, borderBrush, shape)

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
        alpha = 0.94f
    )
}

/**
 * Clean frosted pill/capsule for status tags, QR button, and quick actions on light surfaces.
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
                Color.White.copy(alpha = 0.96f),
                Color(0xFFFFFAF0).copy(alpha = 0.90f)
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
    val borderColor = if (isNeutral) outlineColor.copy(alpha = 0.65f) else tint.copy(alpha = 0.36f)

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
