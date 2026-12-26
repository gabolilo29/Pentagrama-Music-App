package com.pentasax.desktop.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Spring-damped semicircular tuning gauge (-50 cents .. +50 cents) for real-time desktop tuning.
 */
@Composable
fun DesktopTunerGaugeCanvas(
    cents: Float,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedCents by animateFloatAsState(
        targetValue = if (isActive) cents.coerceIn(-50f, 50f) else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
    )

    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val inkColor = MaterialTheme.colorScheme.onSurface
    val needleColor = when {
        !isActive -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        abs(animatedCents) <= 5f -> TuneGreen
        abs(animatedCents) <= 15f -> TuneAmber
        else -> TuneRed
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        val strokeW = 14.dp.toPx()
        val radius = (size.width / 2f - 36.dp.toPx()).coerceAtMost(size.height - 32.dp.toPx())
        val center = Offset(size.width / 2f, size.height - 20.dp.toPx())
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        // Full 180-degree base arc
        drawArc(
            color = trackColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        // Sweet-spot green zone (-5 to +5 cents -> 18 degrees centered at 270)
        drawArc(
            color = TuneGreen.copy(alpha = if (isActive) 0.9f else 0.45f),
            startAngle = 261f,
            sweepAngle = 18f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt)
        )

        // Tick marks every 10 cents
        for (c in -50..50 step 10) {
            val angleDeg = 270.0 + (c / 50.0) * 85.0
            val rad = Math.toRadians(angleDeg)
            val innerR = radius - (if (c == 0) 24.dp.toPx() else 16.dp.toPx())
            val outerR = radius - 6.dp.toPx()
            drawLine(
                color = if (c == 0) TuneGreen else inkColor.copy(alpha = 0.5f),
                start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                end = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat()),
                strokeWidth = (if (c == 0) 3.dp else 1.5.dp).toPx(),
                cap = StrokeCap.Round
            )
        }

        // Needle
        val needleAngleDeg = 270.0 + (animatedCents / 50.0) * 85.0
        val needleRad = Math.toRadians(needleAngleDeg)
        val needleLen = radius - 14.dp.toPx()
        val tip = Offset(center.x + (needleLen * cos(needleRad)).toFloat(), center.y + (needleLen * sin(needleRad)).toFloat())

        if (isActive && abs(animatedCents) <= 5f) {
            drawCircle(
                color = TuneGreen.copy(alpha = 0.2f),
                radius = 24.dp.toPx(),
                center = center
            )
        }

        drawLine(
            color = needleColor,
            start = center,
            end = tip,
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = needleColor, radius = 9.dp.toPx(), center = center)
        drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = center)
    }
}
