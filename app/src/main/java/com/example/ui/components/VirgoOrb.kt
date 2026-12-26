package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.OrbState
import com.example.ui.theme.AuroraPurple
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.HologramViolet
import com.example.ui.theme.PlasmaBlue
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VirgoOrb(
    state: OrbState,
    rmsLevel: Float = 0f,
    size: Dp = 216.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "virgo_orb")
    val spinFast by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == OrbState.THINKING) 2600 else 9000, easing = LinearEasing)
        ),
        label = "spin_fast"
    )
    val spinCounter by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (state == OrbState.THINKING) 3600 else 13000, easing = LinearEasing)
        ),
        label = "spin_counter"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = when (state) {
                OrbState.LISTENING -> 650
                OrbState.SPEAKING -> 520
                OrbState.THINKING -> 820
                OrbState.ERROR -> 900
                OrbState.IDLE -> 2400
            }, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val smoothedRms by animateFloatAsState(
        targetValue = if (state == OrbState.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(stiffness = 260f),
        label = "rms"
    )

    val primaryColor = when (state) {
        OrbState.ERROR -> ErrorCoral
        OrbState.LISTENING -> PlasmaBlue
        OrbState.SPEAKING -> AuroraPurple
        OrbState.THINKING -> ElectricCyan
        OrbState.IDLE -> MaterialTheme.colorScheme.primary
    }
    val secondaryColor = when (state) {
        OrbState.ERROR -> Color(0xFFF59E0B)
        OrbState.SPEAKING -> ElectricCyan
        OrbState.LISTENING -> HologramViolet
        else -> MaterialTheme.colorScheme.secondary
    }

    val clickableModifier = if (onClick != null) {
        modifier
            .size(size)
            .testTag("virgo_orb_button")
            .semantics {
                contentDescription = "VIRGO AI holographic orb, state ${state.label}. Tap to talk."
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    } else {
        modifier
            .size(size)
            .semantics { contentDescription = "VIRGO AI orb, ${state.label}" }
    }

    Box(modifier = clickableModifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val baseRadius = minOf(w, h) * 0.28f
            val pulseBoost = when (state) {
                OrbState.LISTENING -> 0.08f * breathe + 0.14f * smoothedRms
                OrbState.SPEAKING -> 0.10f * breathe
                OrbState.THINKING -> 0.05f * breathe
                OrbState.ERROR -> 0.06f * breathe
                OrbState.IDLE -> 0.04f * breathe
            }
            val coreRadius = baseRadius * (1f + pulseBoost)

            // 1. Deep outer nebula bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.34f + 0.12f * breathe),
                        secondaryColor.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minOf(w, h) * 0.50f
                ),
                radius = minOf(w, h) * 0.50f,
                center = Offset(cx, cy)
            )

            // 2. Reactive harmonic wave rings (especially active when listening/speaking)
            val ringCount = if (state == OrbState.LISTENING || state == OrbState.SPEAKING) 3 else 2
            for (i in 0 until ringCount) {
                val factor = 1.18f + i * 0.20f + (breathe * 0.09f) + (smoothedRms * 0.12f)
                val ringAlpha = (0.34f - i * 0.09f).coerceAtLeast(0.08f)
                drawCircle(
                    color = (if (i % 2 == 0) primaryColor else secondaryColor).copy(alpha = ringAlpha),
                    radius = baseRadius * factor,
                    center = Offset(cx, cy),
                    style = Stroke(width = (1.6.dp.toPx()))
                )
            }

            // 3. Rotating holographic orbital arcs
            rotate(degrees = spinFast, pivot = Offset(cx, cy)) {
                val arcR = baseRadius * 1.44f
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, primaryColor, secondaryColor, Color.Transparent),
                        center = Offset(cx, cy)
                    ),
                    startAngle = 0f,
                    sweepAngle = 215f,
                    useCenter = false,
                    topLeft = Offset(cx - arcR, cy - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            rotate(degrees = spinCounter, pivot = Offset(cx, cy)) {
                val arcR = baseRadius * 1.24f
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(Color.Transparent, secondaryColor.copy(alpha = 0.9f), primaryColor.copy(alpha = 0.7f), Color.Transparent),
                        center = Offset(cx, cy)
                    ),
                    startAngle = 90f,
                    sweepAngle = 190f,
                    useCenter = false,
                    topLeft = Offset(cx - arcR, cy - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // 4. Orbiting starlight nodes
            val nodeCount = 6
            val orbitRadius = baseRadius * 1.56f
            for (i in 0 until nodeCount) {
                val angleRad = Math.toRadians((spinFast * 0.7f + i * (360f / nodeCount)).toDouble())
                val nx = cx + (cos(angleRad) * orbitRadius).toFloat()
                val ny = cy + (sin(angleRad) * orbitRadius).toFloat()
                drawCircle(
                    color = (if (i % 2 == 0) primaryColor else AuroraPurple).copy(alpha = 0.78f),
                    radius = (if (i % 2 == 0) 3.dp else 2.2.dp).toPx(),
                    center = Offset(nx, ny)
                )
            }

            // 5. Luminous holographic sphere core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.95f),
                        primaryColor.copy(alpha = 0.88f),
                        secondaryColor.copy(alpha = 0.78f),
                        Color(0xFF0A1433)
                    ),
                    center = Offset(cx - coreRadius * 0.24f, cy - coreRadius * 0.26f),
                    radius = coreRadius * 1.32f
                ),
                radius = coreRadius,
                center = Offset(cx, cy)
            )

            // 6. Inner crystalline shimmer highlight
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(cx - coreRadius * 0.30f, cy - coreRadius * 0.32f),
                    radius = coreRadius * 0.60f
                ),
                radius = coreRadius * 0.60f,
                center = Offset(cx - coreRadius * 0.22f, cy - coreRadius * 0.24f)
            )

            // 7. Crisp rim glow
            drawCircle(
                color = Color.White.copy(alpha = 0.42f),
                radius = coreRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
    }
}
