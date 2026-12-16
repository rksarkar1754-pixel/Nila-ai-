package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.AssistantStatus
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralStop
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NavyPillBg
import com.example.ui.theme.TextPrimary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FuturisticOrbVisualizer(
    assistantName: String,
    status: AssistantStatus,
    audioLevel: Float,
    onOrbClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_radar")

    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )

    val reverseSweep by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reverse_sweep"
    )

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 320f),
        label = "audio_level"
    )

    val accentColor by animateColorAsState(
        targetValue = when (status) {
            AssistantStatus.LISTENING, AssistantStatus.WAKE_STANDBY -> CyanGlow
            AssistantStatus.SPEAKING -> EmeraldActive
            AssistantStatus.PROCESSING -> AmberWarn
            AssistantStatus.ERROR -> CoralStop
            AssistantStatus.IDLE -> ElectricBlue
        },
        animationSpec = tween(320),
        label = "accent_color"
    )

    val stateShortLabel = when (status) {
        AssistantStatus.LISTENING -> "listening"
        AssistantStatus.WAKE_STANDBY -> "standby"
        AssistantStatus.PROCESSING -> "thinking"
        AssistantStatus.SPEAKING -> "speaking"
        AssistantStatus.ERROR -> "error"
        AssistantStatus.IDLE -> "ready"
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = "$assistantName voice orb, status $stateShortLabel" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(onClick = onOrbClick)
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            val reactiveBoost = when (status) {
                AssistantStatus.LISTENING -> smoothLevel * 0.14f
                AssistantStatus.SPEAKING -> 0.08f + (pulseScale - 1f) * 0.9f
                AssistantStatus.PROCESSING -> 0.06f
                else -> 0f
            }

            // Ambient radial backdrop
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f),
                        ElectricBlue.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // Outer concentric radar rings
            val ringRadii = listOf(0.92f, 0.80f, 0.68f)
            ringRadii.forEachIndexed { index, factor ->
                val r = maxR * factor * (1f + reactiveBoost * (index + 1) * 0.12f)
                drawCircle(
                    color = accentColor.copy(alpha = 0.12f + index * 0.05f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // Rotating radar arcs
            val outerArcR = maxR * 0.78f
            rotate(degrees = sweepAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            accentColor.copy(alpha = 0.85f),
                            CyanBright,
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - outerArcR, center.y - outerArcR),
                    size = Size(outerArcR * 2, outerArcR * 2),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val innerArcR = maxR * 0.61f
            rotate(degrees = reverseSweep, pivot = center) {
                drawArc(
                    color = CyanBright.copy(alpha = 0.55f),
                    startAngle = 200f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(center.x - innerArcR, center.y - innerArcR),
                    size = Size(innerArcR * 2, innerArcR * 2),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Orbiting energy node
            val orbitR = maxR * 0.80f
            val angleRad = (sweepAngle * PI / 180.0)
            val nodePos = Offset(
                x = center.x + (cos(angleRad) * orbitR).toFloat(),
                y = center.y + (sin(angleRad) * orbitR).toFloat()
            )
            drawCircle(
                color = CyanBright.copy(alpha = 0.35f),
                radius = 7.dp.toPx(),
                center = nodePos
            )
            drawCircle(
                color = CyanBright,
                radius = 3.5.dp.toPx(),
                center = nodePos
            )

            // Core glowing sphere
            val coreR = maxR * 0.48f * pulseScale * (1f + reactiveBoost * 0.45f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CyanBright.copy(alpha = 0.92f),
                        accentColor.copy(alpha = 0.65f),
                        Color(0xFF0A2A4A).copy(alpha = 0.9f)
                    ),
                    center = Offset(center.x - coreR * 0.25f, center.y - coreR * 0.28f),
                    radius = coreR * 1.35f
                ),
                radius = coreR,
                center = center
            )

            // Subtle crisp core rim
            drawCircle(
                color = CyanBright.copy(alpha = 0.7f),
                radius = coreR,
                center = center,
                style = Stroke(width = 1.8.dp.toPx())
            )

            // Central equalizer / voice bars inside core
            val barCount = 5
            val barWidth = 4.dp.toPx()
            val barGap = 7.dp.toPx()
            val totalW = barCount * barWidth + (barCount - 1) * barGap
            val startX = center.x - totalW / 2f + barWidth / 2f
            for (i in 0 until barCount) {
                val weight = 1f - kotlin.math.abs(i - 2) * 0.26f
                val activeEnergy = when (status) {
                    AssistantStatus.LISTENING -> (0.28f + smoothLevel * 0.9f) * weight
                    AssistantStatus.SPEAKING -> (0.35f + (pulseScale - 0.95f) * 5f) * weight
                    AssistantStatus.PROCESSING -> (0.30f + 0.3f * kotlin.math.sin((sweepAngle / 30f + i).toDouble()).toFloat().let { (it + 1f) / 2f }) * weight
                    else -> 0.22f * weight
                }
                val halfH = (coreR * 0.42f * activeEnergy).coerceAtLeast(5.dp.toPx())
                val x = startX + i * (barWidth + barGap)
                drawLine(
                    color = TextPrimary.copy(alpha = 0.92f),
                    start = Offset(x, center.y - halfH),
                    end = Offset(x, center.y + halfH),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Round
                )
            }
        }

        // Floating HUD pill badge on left edge
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = (-6).dp, y = (-34).dp)
                .clip(RoundedCornerShape(50))
                .background(NavyPillBg.copy(alpha = 0.92f))
                .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "${assistantName.ifBlank { "Nila" }} · $stateShortLabel",
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }
    }
}
