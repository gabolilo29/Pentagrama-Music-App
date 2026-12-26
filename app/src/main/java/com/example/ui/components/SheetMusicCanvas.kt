package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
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
import com.example.domain.InstrumentSpec
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreClef
import com.example.domain.ScoreNote
import com.example.ui.theme.PlayfairDisplayFontFamily
import kotlin.math.abs
import kotlin.math.max

/**
 * Interactive vector sheet-music engraving Canvas rendering:
 *  - Treble & Bass clefs
 *  - Transposed key signature accidentals
 *  - Time signature
 *  - Automatic barlines & measure numbers
 *  - Noteheads, ledger lines, accidentals, dots, stems, flags, and rests
 *  - Live playback highlight & tap-to-select/hear note interaction
 */
@Composable
fun SheetMusicCanvas(
    notes: List<ScoreNote>,
    concertKeyFifths: Int,
    timeSigNumerator: Int,
    timeSigDenominator: Int,
    instrument: InstrumentSpec,
    activeNoteIndex: Int,
    selectedNoteIndex: Int,
    onNoteClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showNoteNames: Boolean = true,
    showConcertView: Boolean = false
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val effectiveInstrument = if (showConcertView) InstrumentSpec.PIANO_C else instrument
    val clef = effectiveInstrument.defaultClef
    val writtenFifths = effectiveInstrument.transposedKeyFifths(concertKeyFifths)
    val useFlats = NotePitchHelper.prefersFlats(writtenFifths)

    val lineSpacingDp = 12.dp
    val lineSpacingPx = with(density) { lineSpacingDp.toPx() }
    val noteSpacingPx = with(density) { 46.dp.toPx() }
    val accCount = abs(writtenFifths).coerceAtMost(6)
    val headerWidthPx = with(density) { (78 + accCount * 13).dp.toPx() }
    val totalWidthPx = headerWidthPx + max(notes.size, 4) * noteSpacingPx + with(density) { 48.dp.toPx() }
    val totalWidthDp = with(density) { totalWidthPx.toDp() }

    val staffColor = MaterialTheme.colorScheme.outline
    val inkColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.primary
    val playingColor = MaterialTheme.colorScheme.tertiary
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val paperBg = MaterialTheme.colorScheme.surface

    LaunchedEffect(activeNoteIndex) {
        if (activeNoteIndex >= 0) {
            val targetX = (headerWidthPx + activeNoteIndex * noteSpacingPx - noteSpacingPx * 2.5f).toInt().coerceAtLeast(0)
            scrollState.animateScrollTo(targetX)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
    ) {
        Canvas(
            modifier = Modifier
                .width(totalWidthDp)
                .height(210.dp)
                .pointerInput(notes, headerWidthPx, noteSpacingPx) {
                    detectTapGestures { offset ->
                        val relX = offset.x - headerWidthPx
                        if (relX >= -noteSpacingPx * 0.4f && notes.isNotEmpty()) {
                            val idx = (relX / noteSpacingPx).toInt().coerceIn(0, notes.lastIndex)
                            onNoteClick(idx)
                        }
                    }
                }
        ) {
            drawRect(color = paperBg)
            val topY = 58f
            val staffHeight = lineSpacingPx * 4f
            val bottomDiatonic = if (clef == ScoreClef.TREBLE) 30 else 18 // E4 or G2
            val midDiatonic = bottomDiatonic + 4

            // 5 horizontal staff lines
            for (i in 0..4) {
                val y = topY + i * lineSpacingPx
                drawLine(
                    color = staffColor,
                    start = Offset(12f, y),
                    end = Offset(size.width - 14f, y),
                    strokeWidth = 1.6f
                )
            }

            // Left vertical barline
            drawLine(
                color = inkColor,
                start = Offset(12f, topY),
                end = Offset(12f, topY + staffHeight),
                strokeWidth = 2.6f
            )

            // Clef glyph
            val clefText = if (clef == ScoreClef.TREBLE) "𝄞" else "𝄢"
            val clefMeasured = textMeasurer.measure(
                text = clefText,
                style = TextStyle(
                    fontFamily = PlayfairDisplayFontFamily,
                    fontSize = if (clef == ScoreClef.TREBLE) 56.sp else 42.sp,
                    color = inkColor
                )
            )
            val clefY = if (clef == ScoreClef.TREBLE) topY - lineSpacingPx * 1.45f else topY - lineSpacingPx * 0.5f
            drawText(clefMeasured, topLeft = Offset(20f, clefY))

            var headerX = 72f
            // Key signature
            if (accCount > 0) {
                val symbol = if (writtenFifths > 0) "♯" else "♭"
                val trebleSharps = intArrayOf(38, 35, 39, 36, 33, 37)
                val trebleFlats = intArrayOf(34, 37, 33, 36, 32, 35)
                val bassSharps = intArrayOf(24, 21, 25, 22, 19, 23)
                val bassFlats = intArrayOf(20, 23, 19, 22, 18, 21)
                val positions = when {
                    clef == ScoreClef.TREBLE && writtenFifths > 0 -> trebleSharps
                    clef == ScoreClef.TREBLE -> trebleFlats
                    writtenFifths > 0 -> bassSharps
                    else -> bassFlats
                }
                for (k in 0 until accCount) {
                    val stepsAbove = positions[k] - bottomDiatonic
                    val ay = topY + staffHeight - stepsAbove * (lineSpacingPx / 2f) - 18f
                    val accLayout = textMeasurer.measure(
                        text = symbol,
                        style = TextStyle(fontSize = 19.sp, color = inkColor, fontWeight = FontWeight.Medium)
                    )
                    drawText(accLayout, topLeft = Offset(headerX, ay))
                    headerX += 20f
                }
                headerX += 6f
            }

            // Time signature
            val numLayout = textMeasurer.measure(
                text = timeSigNumerator.toString(),
                style = TextStyle(
                    fontFamily = PlayfairDisplayFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = inkColor
                )
            )
            val denLayout = textMeasurer.measure(
                text = timeSigDenominator.toString(),
                style = TextStyle(
                    fontFamily = PlayfairDisplayFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = inkColor
                )
            )
            drawText(numLayout, topLeft = Offset(headerX, topY - 4f))
            drawText(denLayout, topLeft = Offset(headerX, topY + lineSpacingPx * 2f - 4f))

            // Draw notes & automatic measure barlines
            val beatsPerMeasure = timeSigNumerator.toDouble().coerceAtLeast(1.0)
            var currentMeasure = 0
            notes.forEachIndexed { idx, note ->
                val x = headerWidthPx + idx * noteSpacingPx + noteSpacingPx * 0.45f
                val measureIdx = (note.startBeat / beatsPerMeasure).toInt()
                if (idx > 0 && measureIdx > currentMeasure) {
                    val barX = x - noteSpacingPx * 0.48f
                    drawLine(
                        color = staffColor.copy(alpha = 0.9f),
                        start = Offset(barX, topY),
                        end = Offset(barX, topY + staffHeight),
                        strokeWidth = 2f
                    )
                    val mNum = textMeasurer.measure(
                        text = (measureIdx + 1).toString(),
                        style = TextStyle(fontSize = 10.sp, color = mutedColor)
                    )
                    drawText(mNum, topLeft = Offset(barX + 4f, topY - 22f))
                    currentMeasure = measureIdx
                }

                // Highlight band for active playback or selected note
                val isPlaying = idx == activeNoteIndex
                val isSelected = idx == selectedNoteIndex
                if (isPlaying || isSelected) {
                    val highlightColor = if (isPlaying) playingColor.copy(alpha = 0.22f) else accentColor.copy(alpha = 0.16f)
                    drawRoundRect(
                        color = highlightColor,
                        topLeft = Offset(x - noteSpacingPx * 0.40f, 16f),
                        size = Size(noteSpacingPx * 0.80f, size.height - 28f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                }

                val noteColor = when {
                    isPlaying -> playingColor
                    isSelected -> accentColor
                    else -> inkColor
                }

                if (note.isRest) {
                    val restGlyph = when {
                        note.durationBeats >= 3.5 -> "𝄻"
                        note.durationBeats >= 1.75 -> "𝄼"
                        note.durationBeats >= 0.85 -> "𝄽"
                        else -> "𝄾"
                    }
                    val restLayout = textMeasurer.measure(
                        text = restGlyph,
                        style = TextStyle(fontSize = 24.sp, color = noteColor)
                    )
                    drawText(
                        restLayout,
                        topLeft = Offset(x - restLayout.size.width / 2f, topY + lineSpacingPx * 1.15f)
                    )
                    if (showNoteNames) {
                        val lbl = textMeasurer.measure(
                            text = "Sil.",
                            style = TextStyle(fontSize = 9.5.sp, color = mutedColor)
                        )
                        drawText(lbl, topLeft = Offset(x - lbl.size.width / 2f, topY + staffHeight + 48f))
                    }
                } else {
                    val displayedMidi = effectiveInstrument.concertToWrittenMidi(note.concertMidi).coerceIn(21, 108)
                    val spelled = NotePitchHelper.spellMidi(displayedMidi, useFlats)
                    val stepsAbove = spelled.absoluteDiatonic - bottomDiatonic
                    val noteY = topY + staffHeight - stepsAbove * (lineSpacingPx / 2f)

                    // Ledger lines below / above staff
                    if (stepsAbove <= -2) {
                        var s = -2
                        while (s >= stepsAbove) {
                            val ly = topY + staffHeight - s * (lineSpacingPx / 2f)
                            drawLine(staffColor, Offset(x - 16f, ly), Offset(x + 16f, ly), strokeWidth = 1.8f)
                            s -= 2
                        }
                    }
                    if (stepsAbove >= 10) {
                        var s = 10
                        while (s <= stepsAbove) {
                            val ly = topY + staffHeight - s * (lineSpacingPx / 2f)
                            drawLine(staffColor, Offset(x - 16f, ly), Offset(x + 16f, ly), strokeWidth = 1.8f)
                            s += 2
                        }
                    }

                    // Accidental outside key signature
                    val keyAlt = NotePitchHelper.keyAlterationForStep(spelled.diatonicStep, writtenFifths)
                    if (spelled.alter != keyAlt) {
                        val accSymbol = when (spelled.alter) {
                            1 -> "♯"
                            -1 -> "♭"
                            else -> "♮"
                        }
                        val accLayout = textMeasurer.measure(
                            text = accSymbol,
                            style = TextStyle(fontSize = 18.sp, color = noteColor, fontWeight = FontWeight.SemiBold)
                        )
                        drawText(accLayout, topLeft = Offset(x - 24f, noteY - 17f))
                    }

                    // Tilted oval notehead
                    val isOpen = note.durationBeats >= 1.75
                    rotate(degrees = -18f, pivot = Offset(x, noteY)) {
                        drawOval(
                            color = noteColor,
                            topLeft = Offset(x - 9.5f, noteY - 6.8f),
                            size = Size(19f, 13.6f),
                            style = if (isOpen) Stroke(width = 3.1f) else androidx.compose.ui.graphics.drawscope.Fill
                        )
                    }

                    // Dot for dotted note
                    val isDotted = note.durationBeats in listOf(0.75, 1.5, 3.0)
                    if (isDotted) {
                        drawCircle(color = noteColor, radius = 3.2f, center = Offset(x + 15f, noteY - 2.5f))
                    }

                    // Stem & flags
                    if (note.durationBeats < 3.5) {
                        val stemUp = spelled.absoluteDiatonic < midDiatonic
                        val stemX = if (stemUp) x + 8.5f else x - 8.5f
                        val stemEndY = if (stemUp) noteY - lineSpacingPx * 3.1f else noteY + lineSpacingPx * 3.1f
                        drawLine(
                            color = noteColor,
                            start = Offset(stemX, noteY),
                            end = Offset(stemX, stemEndY),
                            strokeWidth = 2.6f,
                            cap = StrokeCap.Round
                        )
                        if (note.durationBeats <= 0.75) {
                            val dir = if (stemUp) 1f else -1f
                            val path = Path().apply {
                                moveTo(stemX, stemEndY)
                                quadraticTo(stemX + 16f, stemEndY + 12f * dir, stemX + 10f, stemEndY + 26f * dir)
                            }
                            drawPath(path, color = noteColor, style = Stroke(width = 3.0f, cap = StrokeCap.Round))
                            if (note.durationBeats < 0.4) {
                                val path2 = Path().apply {
                                    moveTo(stemX, stemEndY + 10f * dir)
                                    quadraticTo(stemX + 16f, stemEndY + 22f * dir, stemX + 10f, stemEndY + 36f * dir)
                                }
                                drawPath(path2, color = noteColor, style = Stroke(width = 2.8f, cap = StrokeCap.Round))
                            }
                        }
                    }

                    // Optional Spanish solfège note caption underneath
                    if (showNoteNames) {
                        val name = NotePitchHelper.latinName(displayedMidi, useFlats = useFlats, includeOctave = false)
                        val lbl = textMeasurer.measure(
                            text = name,
                            style = TextStyle(
                                fontSize = 10.sp,
                                fontWeight = if (isPlaying || isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPlaying || isSelected) noteColor else mutedColor
                            )
                        )
                        drawText(lbl, topLeft = Offset(x - lbl.size.width / 2f, topY + staffHeight + 48f))
                    }
                }
            }

            // Double ending barline
            val endX = size.width - 14f
            drawLine(staffColor, Offset(endX - 7f, topY), Offset(endX - 7f, topY + staffHeight), strokeWidth = 1.8f)
            drawLine(inkColor, Offset(endX, topY), Offset(endX, topY + staffHeight), strokeWidth = 5f)
        }
    }
}
