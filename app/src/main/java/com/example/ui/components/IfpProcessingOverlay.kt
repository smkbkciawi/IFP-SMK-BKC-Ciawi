package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.CiawiRedSecondary
import com.example.ui.theme.GoldOutline
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.KencanaGoldContainer
import com.example.ui.theme.KencanaGoldOnContainer
import com.example.ui.theme.KencanaGoldPrimary
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalInfoBlue
import kotlin.math.PI
import kotlin.math.sin

data class IfpProcessingOverlayState(
    val title: String,
    val subtitle: String,
    val badge: String = "MEMPROSES"
)

/**
 * Animated floating pop-up waiting indicator for IFP blocking operations
 * (token/RFID verification, boot auto-sync, pairing, diagnostics, and zero-touch setup).
 * Prevents accidental double taps while giving crisp, calm visual feedback on 75" screens.
 */
@Composable
fun IfpProcessingOverlay(
    state: IfpProcessingOverlayState?,
    modifier: Modifier = Modifier
) {
    var lastVisibleState by remember { mutableStateOf(state) }
    if (state != null) {
        lastVisibleState = state
    }

    AnimatedVisibility(
        visible = state != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = fadeOut(animationSpec = tween(durationMillis = 160)),
        modifier = modifier.fillMaxSize()
    ) {
        val display = state ?: lastVisibleState ?: return@AnimatedVisibility

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x6E17120C))
                .pointerInput(Unit) {
                    detectTapGestures { /* absorb taps while processing */ }
                }
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("ifp_processing_overlay"),
            contentAlignment = Alignment.Center
        ) {
            AnimatedVisibility(
                visible = state != null,
                enter = scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(180)),
                exit = scaleOut(targetScale = 0.94f, animationSpec = tween(150)) + fadeOut(tween(140))
            ) {
                ProcessingPopupCard(display = display)
            }
        }
    }
}

@Composable
private fun ProcessingPopupCard(
    display: IfpProcessingOverlayState
) {
    val transition = rememberInfiniteTransition(label = "ifp_processing_anim")

    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_arc_angle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_arc_angle"
    )
    val emblemPulse by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblem_pulse"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val cardShape = RoundedCornerShape(28.dp)

    Surface(
        shape = cardShape,
        color = Color(0xFFFFFDF7),
        border = BorderStroke(1.5.dp, GoldOutline),
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .widthIn(min = 310.dp, max = 440.dp)
            .shadow(
                elevation = 22.dp,
                shape = cardShape,
                ambientColor = Color(0xFF17120C).copy(alpha = 0.30f),
                spotColor = Color(0xFF9A6000).copy(alpha = 0.25f)
            )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top SMK BKC Gold + Crimson signature bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.72f)
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(KencanaGoldPrimary, Color(0xFFD49B27))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .weight(0.28f)
                        .fillMaxSize()
                        .background(CiawiRedSecondary)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dual-orbit animated spinner surrounding SMK BKC emblem
                Box(
                    modifier = Modifier.size(96.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val outerStroke = 4.5.dp.toPx()
                        val innerStroke = 3.5.dp.toPx()
                        val trackColor = GoldOutline.copy(alpha = 0.28f)

                        // Subtle outer guide track
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
                            size = Size(size.width - outerStroke, size.height - outerStroke),
                            style = Stroke(width = outerStroke)
                        )

                        // Outer rotating Kencana Gold arc
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    KencanaGoldPrimary.copy(alpha = 0.15f),
                                    Color(0xFFD49B27),
                                    KencanaGoldPrimary
                                )
                            ),
                            startAngle = outerAngle,
                            sweepAngle = 145f,
                            useCenter = false,
                            topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
                            size = Size(size.width - outerStroke, size.height - outerStroke),
                            style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                        )

                        // Inner counter-rotating Royal Blue + Crimson accent arc
                        val inset = 11.dp.toPx()
                        drawArc(
                            color = RoyalInfoBlue,
                            startAngle = innerAngle,
                            sweepAngle = 105f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = CiawiRedSecondary,
                            startAngle = innerAngle + 180f,
                            sweepAngle = 42f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - inset * 2f, size.height - inset * 2f),
                            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                        )
                    }

                    // Gently pulsing school emblem medallion
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(1.dp, GoldOutline.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .size(56.dp)
                            .scale(emblemPulse)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.logo_smk_bkc_ciawi),
                                contentDescription = "Logo SMK Bhakti Kencana Ciawi",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                    }
                }

                // Status badge pill
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = KencanaGoldContainer,
                    border = BorderStroke(1.dp, KencanaGoldPrimary.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = display.badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = KencanaGoldOnContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = display.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = InkPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = display.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Smooth animated 3-bar wave indicator
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(16.dp)
                ) {
                    val barColors = listOf(KencanaGoldPrimary, RoyalInfoBlue, CiawiRedSecondary)
                    barColors.forEachIndexed { idx, color ->
                        val pulse = (sin(wavePhase - idx * 0.95f) + 1f) * 0.5f
                        val barWidth = (18f + pulse * 16f).dp
                        val barAlpha = 0.40f + pulse * 0.60f
                        Box(
                            modifier = Modifier
                                .size(width = barWidth, height = 6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(color.copy(alpha = barAlpha))
                        )
                    }
                }
            }
        }
    }
}
