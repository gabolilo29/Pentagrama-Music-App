package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TuningAmber
import com.example.ui.theme.TuningCrimson
import com.example.ui.theme.TuningEmerald
import com.example.ui.theme.TuningEmeraldDark
import androidx.compose.foundation.isSystemInDarkTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Conservatory-precision semicircular strobe/needle tuning gauge (-50¢ to +50¢)
 * with spring-damped needle animation and glowing emerald in-tune lock indicator.
 */
@Composable
fun TunerGaugeCanvas(
    centsOff: Double,
    isSignalDetected: Boolean,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val emerald = if (isDark) TuningEmeraldDark else TuningEmerald
    val targetCents = if (isSignalDetected) centsOff.toFloat().coerceIn(-50f, 50f) else 0f
    val animatedCents by animateFloatAsState(
        targetValue = targetCents,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tuner_needle"
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            !isSignalDetected -> MaterialTheme.colorScheme.outline
            abs(centsOff) <= 5.0 -> emerald
            abs(centsOff) <= 14.0 -> TuningAmber
            else -> TuningCrimson
        },
        label = "tuner_status_color"
    )

    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val hubColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
    ) {
        val radius = minOf(size.width * 0.44f, size.height * 0.80f)
        val center = Offset(size.width / 2f, size.height * 0.88f)
        val arcTopLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        // Base arc track
        drawArc(
            color = trackColor,
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 18f, cap = StrokeCap.Round)
        )

        // Emerald sweet-spot center zone (-5¢..+5¢)
        drawArc(
            color = emerald.copy(alpha = if (isSignalDetected && abs(centsOff) <= 5.0) 0.85f else 0.35f),
            startAngle = 262.5f,
            sweepAngle = 15f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = 20f, cap = StrokeCap.Butt)
        )

        // Colored deviation sweep from center toward current pitch
        if (isSignalDetected) {
            val sweep = (animatedCents / 50f) * 75f
            drawArc(
                color = statusColor.copy(alpha = 0.55f),
                startAngle = 270f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 14f, cap = StrokeCap.Round)
            )
        }

        // Precision tick marks every 5 cents
        for (c in -50..50 step 5) {
            val angleDeg = 270f + (c / 50f) * 75f
            val angleRad = angleDeg * (PI / 180.0)
            val isMajor = c % 25 == 0 || c == 0
            val outerR = radius - 18f
            val innerR = if (isMajor) radius - 38f else radius - 28f
            val p1 = Offset(
                center.x + (cos(angleRad) * innerR).toFloat(),
                center.y + (sin(angleRad) * innerR).toFloat()
            )
            val p2 = Offset(
                center.x + (cos(angleRad) * outerR).toFloat(),
                center.y + (sin(angleRad) * outerR).toFloat()
            )
            drawLine(
                color = if (c == 0) emerald else tickColor,
                start = p1,
                end = p2,
                strokeWidth = if (c == 0) 5f else if (isMajor) 3.5f else 1.8f,
                cap = StrokeCap.Round
            )

            if (c in listOf(-50, -25, 0, 25, 50)) {
                val text = when {
                    c == 0 -> "0"
                    c > 0 -> "+$c"
                    else -> "$c"
                }
                val measured = textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (c == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (c == 0) emerald else labelColor
                    )
                )
                val labelR = radius + 22f
                val lx = center.x + (cos(angleRad) * labelR).toFloat() - measured.size.width / 2f
                val ly = center.y + (sin(angleRad) * labelR).toFloat() - measured.size.height / 2f
                drawText(measured, topLeft = Offset(lx, ly))
            }
        }

        // Glow ring when locked in tune
        if (isSignalDetected && abs(centsOff) <= 5.0) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(emerald.copy(alpha = 0.28f), Color.Transparent),
                    center = center,
                    radius = radius * 0.42f
                ),
                radius = radius * 0.42f,
                center = center
            )
        }

        // Needle
        val needleAngleDeg = 270f + (animatedCents / 50f) * 75f
        val needleRad = needleAngleDeg * (PI / 180.0)
        val needleLen = radius - 14f
        val tip = Offset(
            center.x + (cos(needleRad) * needleLen).toFloat(),
            center.y + (sin(needleRad) * needleLen).toFloat()
        )
        drawLine(
            color = statusColor,
            start = center,
            end = tip,
            strokeWidth = 6f,
            cap = StrokeCap.Round
        )

        // Needle tip jewel
        drawCircle(color = statusColor, radius = 7f, center = tip)

        // Center pivot hub
        drawCircle(color = statusColor, radius = 14f, center = center)
        drawCircle(color = hubColor, radius = 7f, center = center)
    }
}
