package com.pentasax.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pentasax.desktop.domain.DesktopScore
import com.pentasax.desktop.domain.InstrumentSpec
import com.pentasax.desktop.domain.NotePitchHelper
import com.pentasax.desktop.domain.ScoreClef
import kotlin.math.abs
import kotlin.math.max

/**
 * Interactive desktop vector sheet music renderer with playback cursor highlight and click-to-select.
 */
@Composable
fun DesktopSheetMusicCanvas(
    score: DesktopScore,
    targetInstrument: InstrumentSpec,
    activeNoteIndex: Int?,
    selectedNoteIndex: Int?,
    onNoteClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    val inkColor = MaterialTheme.colorScheme.onSurface
    val staffColor = inkColor.copy(alpha = 0.55f)
    val accentColor = BrassGold
    val selectedBg = BrassGold.copy(alpha = 0.20f)
    val playingColor = TuneGreen
    val paperBg = MaterialTheme.colorScheme.surface

    val beatsPerMeasure = score.timeSigNumerator.coerceAtLeast(1)
    val measureCount = max(2, score.measureCount)
    val pxPerBeat = with(density) { 64.dp.toPx() }
    val leadPx = with(density) { 108.dp.toPx() }
    val endPadPx = with(density) { 48.dp.toPx() }
    val totalWidthPx = leadPx + measureCount * beatsPerMeasure * pxPerBeat + endPadPx
    val totalWidthDp = with(density) { totalWidthPx.toDp() }

    val writtenFifths = targetInstrument.transposedKeyFifths(score.keyFifths)
    val useFlats = NotePitchHelper.prefersFlats(writtenFifths)
    val clefTopStep = if (targetInstrument.defaultClef == ScoreClef.TREBLE) 5 * 7 + 3 else 3 * 7 + 5

    val hitAreas = remember(score.notes, totalWidthPx, pxPerBeat, leadPx) {
        score.notes.mapIndexed { idx, note ->
            val x = leadPx + (note.startBeat * pxPerBeat).toFloat()
            Triple(idx, x - 20f, x + (note.durationBeats * pxPerBeat).toFloat().coerceAtLeast(32f))
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(paperBg)
            .horizontalScroll(scrollState)
    ) {
        Canvas(
            modifier = Modifier
                .width(totalWidthDp)
                .height(220.dp)
                .pointerInput(hitAreas) {
                    detectTapGestures { offset ->
                        val found = hitAreas.firstOrNull { (_, minX, maxX) -> offset.x in minX..maxX }
                        if (found != null) onNoteClick(found.first)
                    }
                }
        ) {
            val staffSpacing = 15.dp.toPx()
            val staffTopY = (size.height - staffSpacing * 4f) / 2f
            val staffBottomY = staffTopY + staffSpacing * 4f

            // Staff lines
            for (i in 0..4) {
                val y = staffTopY + i * staffSpacing
                drawLine(
                    color = staffColor,
                    start = Offset(20.dp.toPx(), y),
                    end = Offset(size.width - 20.dp.toPx(), y),
                    strokeWidth = 1.4.dp.toPx()
                )
            }

            // Starting barline
            drawLine(
                color = inkColor,
                start = Offset(20.dp.toPx(), staffTopY),
                end = Offset(20.dp.toPx(), staffBottomY),
                strokeWidth = 2.dp.toPx()
            )

            // Clef badge
            val clefSymbol = if (targetInstrument.defaultClef == ScoreClef.TREBLE) "𝄞" else "𝄢"
            val clefLayout = textMeasurer.measure(
                text = clefSymbol,
                style = TextStyle(fontSize = 44.sp, color = inkColor, fontWeight = FontWeight.Medium)
            )
            drawText(
                textLayoutResult = clefLayout,
                topLeft = Offset(
                    26.dp.toPx(),
                    if (targetInstrument.defaultClef == ScoreClef.TREBLE) staffTopY - 12.dp.toPx() else staffTopY - 4.dp.toPx()
                )
            )

            // Key signature badge
            if (writtenFifths != 0) {
                val accLabel = if (writtenFifths > 0) "${writtenFifths}♯" else "${abs(writtenFifths)}♭"
                val keyLayout = textMeasurer.measure(
                    text = accLabel,
                    style = TextStyle(fontSize = 13.sp, color = accentColor, fontWeight = FontWeight.Bold)
                )
                drawText(keyLayout, topLeft = Offset(62.dp.toPx(), staffTopY - 20.dp.toPx()))
            }

            // Time signature
            val numLayout = textMeasurer.measure(
                "${score.timeSigNumerator}",
                TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = inkColor)
            )
            val denLayout = textMeasurer.measure(
                "${score.timeSigDenominator}",
                TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = inkColor)
            )
            drawText(numLayout, topLeft = Offset(72.dp.toPx(), staffTopY + 1.dp.toPx()))
            drawText(denLayout, topLeft = Offset(72.dp.toPx(), staffTopY + staffSpacing * 2f + 1.dp.toPx()))

            // Measure lines and numbers
            for (m in 0..measureCount) {
                val mx = leadPx + m * beatsPerMeasure * pxPerBeat
                val isFinal = m == measureCount
                drawLine(
                    color = inkColor.copy(alpha = if (isFinal) 1f else 0.7f),
                    start = Offset(mx, staffTopY),
                    end = Offset(mx, staffBottomY),
                    strokeWidth = (if (isFinal) 3.dp else 1.4.dp).toPx()
                )
                if (isFinal) {
                    drawLine(
                        color = inkColor,
                        start = Offset(mx - 6.dp.toPx(), staffTopY),
                        end = Offset(mx - 6.dp.toPx(), staffBottomY),
                        strokeWidth = 1.4.dp.toPx()
                    )
                }
                if (m < measureCount) {
                    val mNum = textMeasurer.measure(
                        "${m + 1}",
                        TextStyle(fontSize = 10.sp, color = inkColor.copy(alpha = 0.55f))
                    )
                    drawText(mNum, topLeft = Offset(mx + 4.dp.toPx(), staffTopY - 18.dp.toPx()))
                }
            }

            // Notes
            score.notes.forEachIndexed { idx, note ->
                val nx = leadPx + (note.startBeat * pxPerBeat).toFloat() + 18.dp.toPx()
                val isPlaying = idx == activeNoteIndex
                val isSelected = idx == selectedNoteIndex
                val noteColor = when {
                    isPlaying -> playingColor
                    isSelected -> accentColor
                    else -> inkColor
                }

                if (isPlaying || isSelected) {
                    drawRoundRect(
                        color = if (isPlaying) playingColor.copy(alpha = 0.16f) else selectedBg,
                        topLeft = Offset(nx - 16.dp.toPx(), staffTopY - 30.dp.toPx()),
                        size = Size(32.dp.toPx(), staffSpacing * 4f + 60.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                }

                if (note.isRest) {
                    drawRect(
                        color = noteColor.copy(alpha = 0.8f),
                        topLeft = Offset(nx - 6.dp.toPx(), staffTopY + staffSpacing * 1.6f),
                        size = Size(12.dp.toPx(), 6.dp.toPx())
                    )
                } else {
                    val writtenMidi = targetInstrument.concertToWrittenMidi(note.concertMidi)
                    val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
                    val stepsBelowTop = clefTopStep - spelled.absoluteDiatonic
                    val ny = staffTopY + stepsBelowTop * (staffSpacing / 2f)

                    // Ledger lines
                    var step = -2
                    while (step >= stepsBelowTop) {
                        val ly = staffTopY + step * (staffSpacing / 2f)
                        drawLine(staffColor, Offset(nx - 12.dp.toPx(), ly), Offset(nx + 12.dp.toPx(), ly), 1.4.dp.toPx())
                        step -= 2
                    }
                    step = 10
                    while (step <= stepsBelowTop) {
                        val ly = staffTopY + step * (staffSpacing / 2f)
                        drawLine(staffColor, Offset(nx - 12.dp.toPx(), ly), Offset(nx + 12.dp.toPx(), ly), 1.4.dp.toPx())
                        step += 2
                    }

                    // Accidental
                    val keyAlter = NotePitchHelper.keyAlterationForStep(spelled.diatonicStep, writtenFifths)
                    if (spelled.alter != keyAlter) {
                        val accStr = when (spelled.alter) {
                            1 -> "♯"
                            -1 -> "♭"
                            else -> "♮"
                        }
                        val accLayout = textMeasurer.measure(
                            accStr,
                            TextStyle(fontSize = 16.sp, color = noteColor, fontWeight = FontWeight.Bold)
                        )
                        drawText(accLayout, topLeft = Offset(nx - 21.dp.toPx(), ny - 12.dp.toPx()))
                    }

                    // Notehead
                    val headW = 14.dp.toPx()
                    val headH = 10.dp.toPx()
                    val isFilled = note.durationBeats < 1.75
                    rotate(degrees = -20f, pivot = Offset(nx, ny)) {
                        drawOval(
                            color = if (isFilled) noteColor else paperBg,
                            topLeft = Offset(nx - headW / 2f, ny - headH / 2f),
                            size = Size(headW, headH)
                        )
                        if (!isFilled) {
                            drawOval(
                                color = noteColor,
                                topLeft = Offset(nx - headW / 2f, ny - headH / 2f),
                                size = Size(headW, headH),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }

                    // Dot
                    if (note.durationBeats in 1.25..1.74 || note.durationBeats in 2.5..3.4 || note.durationBeats in 0.6..0.84) {
                        drawCircle(color = noteColor, radius = 2.4.dp.toPx(), center = Offset(nx + 11.dp.toPx(), ny))
                    }

                    // Stem + flags
                    if (note.durationBeats < 3.5) {
                        val stemUp = stepsBelowTop >= 4
                        val stemX = if (stemUp) nx + headW / 2f - 1.dp.toPx() else nx - headW / 2f + 1.dp.toPx()
                        val stemEndY = if (stemUp) ny - 40.dp.toPx() else ny + 40.dp.toPx()
                        drawLine(
                            color = noteColor,
                            start = Offset(stemX, ny),
                            end = Offset(stemX, stemEndY),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        if (note.durationBeats < 0.85) {
                            val dir = if (stemUp) 1f else -1f
                            val flagPath = Path().apply {
                                moveTo(stemX, stemEndY)
                                quadraticTo(stemX + 12.dp.toPx(), stemEndY + 6.dp.toPx() * dir, stemX + 8.dp.toPx(), stemEndY + 18.dp.toPx() * dir)
                            }
                            drawPath(flagPath, color = noteColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                            if (note.durationBeats < 0.4) {
                                val flagPath2 = Path().apply {
                                    moveTo(stemX, stemEndY + 8.dp.toPx() * dir)
                                    quadraticTo(stemX + 12.dp.toPx(), stemEndY + 14.dp.toPx() * dir, stemX + 8.dp.toPx(), stemEndY + 24.dp.toPx() * dir)
                                }
                                drawPath(flagPath2, color = noteColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                    }

                    // Subtle written pitch label beneath staff for fast desktop reading
                    val pitchLabel = textMeasurer.measure(
                        NotePitchHelper.latinName(writtenMidi, useFlats, includeOctave = false),
                        TextStyle(fontSize = 10.sp, color = noteColor.copy(alpha = 0.72f), fontWeight = FontWeight.Medium)
                    )
                    drawText(
                        pitchLabel,
                        topLeft = Offset(nx - pitchLabel.size.width / 2f, staffBottomY + 24.dp.toPx())
                    )
                }
            }
        }
    }
}
