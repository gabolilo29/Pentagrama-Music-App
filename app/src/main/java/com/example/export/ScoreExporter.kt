package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.InstrumentSpec
import com.example.domain.MusicalScore
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreClef
import com.example.domain.ScoreNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Industry-standard score exporter producing:
 *  - Print-ready A4 vector PDFs via android.graphics.pdf.PdfDocument
 *  - Standards-compliant MusicXML 4.0 (.musicxml) score-partwise files
 */
object ScoreExporter {

    private const val XML_DIVISIONS = 4 // 4 ticks per quarter note (supports down to 16th notes)

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9\\s_-]"), "")
            .trim()
            .replace(Regex("\\s+"), "_")
        return if (cleaned.isNotBlank()) cleaned.take(48) else "partitura"
    }

    /**
     * Generates a MusicXML 4.0 score-partwise document reflecting the selected instrument's
     * transposition, clef, written key signature, tempo, and measures.
     */
    fun generateMusicXml(score: MusicalScore, targetInstrument: InstrumentSpec = score.instrument): String {
        val clef = targetInstrument.defaultClef
        val concertFifths = score.keyFifths.toInt()
        val writtenFifths = targetInstrument.transposedKeyFifths(concertFifths)
        val useFlats = NotePitchHelper.prefersFlats(writtenFifths)
        val beatsPerMeasure = score.timeSigNumerator.toInt().coerceIn(2, 12)
        val beatType = score.timeSigDenominator.toInt().let { if (it in listOf(2, 4, 8, 16)) it else 4 }
        val measureDivisions = ((beatsPerMeasure.toDouble() * 4.0 / beatType.toDouble()) * XML_DIVISIONS).roundToInt()
            .coerceAtLeast(XML_DIVISIONS)
        val safeTitle = escapeXml(score.title.ifBlank { "Partitura" })
        val safeComposer = escapeXml(score.composer.ifBlank { "Pentagrama" })
        val safePartName = escapeXml(targetInstrument.displayName)
        val safePartAbbr = escapeXml(targetInstrument.shortName)

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 4.0 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">""")
        sb.appendLine("""<score-partwise version="4.0">""")
        sb.appendLine("""  <work>""")
        sb.appendLine("""    <work-title>$safeTitle</work-title>""")
        sb.appendLine("""  </work>""")
        sb.appendLine("""  <identification>""")
        sb.appendLine("""    <creator type="composer">$safeComposer</creator>""")
        sb.appendLine("""    <encoding>""")
        sb.appendLine("""      <software>Pentagrama</software>""")
        sb.appendLine("""      <supports element="accidental" type="yes"/>""")
        sb.appendLine("""    </encoding>""")
        sb.appendLine("""  </identification>""")
        sb.appendLine("""  <part-list>""")
        sb.appendLine("""    <score-part id="P1">""")
        sb.appendLine("""      <part-name>$safePartName</part-name>""")
        sb.appendLine("""      <part-abbreviation>$safePartAbbr</part-abbreviation>""")
        sb.appendLine("""    </score-part>""")
        sb.appendLine("""  </part-list>""")
        sb.appendLine("""  <part id="P1">""")

        val measures = splitNotesIntoMeasures(score.parsedNotes, measureDivisions)
        measures.forEachIndexed { idx, events ->
            val measureNumber = idx + 1
            sb.appendLine("""    <measure number="$measureNumber">""")
            if (idx == 0) {
                sb.appendLine("""      <attributes>""")
                sb.appendLine("""        <divisions>$XML_DIVISIONS</divisions>""")
                sb.appendLine("""        <key>""")
                sb.appendLine("""          <fifths>$writtenFifths</fifths>""")
                sb.appendLine("""        </key>""")
                sb.appendLine("""        <time>""")
                sb.appendLine("""          <beats>$beatsPerMeasure</beats>""")
                sb.appendLine("""          <beat-type>$beatType</beat-type>""")
                sb.appendLine("""        </time>""")
                sb.appendLine("""        <clef>""")
                sb.appendLine("""          <sign>${clef.xmlSign}</sign>""")
                sb.appendLine("""          <line>${clef.xmlLine}</line>""")
                sb.appendLine("""        </clef>""")
                if (targetInstrument.musicXmlChromatic != 0 || targetInstrument.musicXmlDiatonic != 0) {
                    sb.appendLine("""        <transpose>""")
                    sb.appendLine("""          <diatonic>${targetInstrument.musicXmlDiatonic}</diatonic>""")
                    sb.appendLine("""          <chromatic>${targetInstrument.musicXmlChromatic}</chromatic>""")
                    sb.appendLine("""        </transpose>""")
                }
                sb.appendLine("""      </attributes>""")
                sb.appendLine("""      <direction placement="above">""")
                sb.appendLine("""        <direction-type>""")
                sb.appendLine("""          <metronome>""")
                sb.appendLine("""            <beat-unit>quarter</beat-unit>""")
                sb.appendLine("""            <per-minute>${score.tempoBpm}</per-minute>""")
                sb.appendLine("""          </metronome>""")
                sb.appendLine("""        </direction-type>""")
                sb.appendLine("""        <sound tempo="${score.tempoBpm}"/>""")
                sb.appendLine("""      </direction>""")
            }

            var accumulated = 0
            for (ev in events) {
                val durTicks = ev.durationTicks.coerceAtLeast(1)
                accumulated += durTicks
                val (typeName, isDotted) = xmlDurationType(durTicks)
                sb.appendLine("""      <note>""")
                if (ev.concertMidi <= 0) {
                    sb.appendLine("""        <rest/>""")
                } else {
                    val writtenMidi = targetInstrument.concertToWrittenMidi(ev.concertMidi).coerceIn(21, 108)
                    val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
                    sb.appendLine("""        <pitch>""")
                    sb.appendLine("""          <step>${spelled.xmlStep}</step>""")
                    if (spelled.alter != 0) {
                        sb.appendLine("""          <alter>${spelled.alter}</alter>""")
                    }
                    sb.appendLine("""          <octave>${spelled.octave}</octave>""")
                    sb.appendLine("""        </pitch>""")
                }
                sb.appendLine("""        <duration>$durTicks</duration>""")
                sb.appendLine("""        <type>$typeName</type>""")
                if (isDotted) {
                    sb.appendLine("""        <dot/>""")
                }
                if (ev.concertMidi > 0) {
                    val writtenMidi = targetInstrument.concertToWrittenMidi(ev.concertMidi).coerceIn(21, 108)
                    val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
                    val keyAlt = NotePitchHelper.keyAlterationForStep(spelled.diatonicStep, writtenFifths)
                    if (spelled.alter != keyAlt) {
                        val accXml = when (spelled.alter) {
                            1 -> "sharp"
                            -1 -> "flat"
                            else -> "natural"
                        }
                        sb.appendLine("""        <accidental>$accXml</accidental>""")
                    }
                }
                sb.appendLine("""      </note>""")
            }

            // Pad trailing rest if measure is short
            val remaining = measureDivisions - accumulated
            if (remaining > 0) {
                val (typeName, isDotted) = xmlDurationType(remaining)
                sb.appendLine("""      <note>""")
                sb.appendLine("""        <rest/>""")
                sb.appendLine("""        <duration>$remaining</duration>""")
                sb.appendLine("""        <type>$typeName</type>""")
                if (isDotted) sb.appendLine("""        <dot/>""")
                sb.appendLine("""      </note>""")
            }

            if (idx == measures.lastIndex) {
                sb.appendLine("""      <barline location="right">""")
                sb.appendLine("""        <bar-style>light-heavy</bar-style>""")
                sb.appendLine("""      </barline>""")
            }
            sb.appendLine("""    </measure>""")
        }

        sb.appendLine("""  </part>""")
        sb.appendLine("""</score-partwise>""")
        return sb.toString()
    }

    private data class MeasureEvent(val concertMidi: Int, val durationTicks: Int)

    private fun splitNotesIntoMeasures(notes: List<ScoreNote>, measureTicks: Int): List<List<MeasureEvent>> {
        if (notes.isEmpty()) {
            return listOf(listOf(MeasureEvent(0, measureTicks)))
        }
        val measures = mutableListOf<MutableList<MeasureEvent>>()
        var current = mutableListOf<MeasureEvent>()
        var used = 0

        for (note in notes) {
            var remaining = max(1, (note.durationBeats * XML_DIVISIONS).roundToInt())
            while (remaining > 0) {
                val space = measureTicks - used
                if (space <= 0) {
                    measures.add(current)
                    current = mutableListOf()
                    used = 0
                    continue
                }
                val take = minOf(remaining, space)
                current.add(MeasureEvent(note.concertMidi, take))
                used += take
                remaining -= take
                if (used >= measureTicks) {
                    measures.add(current)
                    current = mutableListOf()
                    used = 0
                }
            }
        }
        if (current.isNotEmpty() || measures.isEmpty()) {
            measures.add(current)
        }
        return measures
    }

    private fun xmlDurationType(ticks: Int): Pair<String, Boolean> = when {
        ticks >= 16 -> "whole" to false
        ticks >= 12 -> "half" to true
        ticks >= 8 -> "half" to false
        ticks >= 6 -> "quarter" to true
        ticks >= 4 -> "quarter" to false
        ticks >= 3 -> "eighth" to true
        ticks >= 2 -> "eighth" to false
        else -> "16th" to false
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    /**
     * Generates a print-ready A4 PDF document (595 x 842 pt) with clean vector notation engraving.
     */
    suspend fun writePdfToStream(
        score: MusicalScore,
        targetInstrument: InstrumentSpec,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val pageWidth = 595
        val pageHeight = 842
        val marginX = 42f
        val usableWidth = pageWidth - marginX * 2f
        val lineSpacing = 6.5f
        val staffHeight = lineSpacing * 4f
        val measuresPerRow = 4

        val clef = targetInstrument.defaultClef
        val concertFifths = score.keyFifths.toInt()
        val writtenFifths = targetInstrument.transposedKeyFifths(concertFifths)
        val useFlats = NotePitchHelper.prefersFlats(writtenFifths)
        val beatsPerMeasure = score.timeSigNumerator.toInt().coerceIn(2, 12)
        val beatType = score.timeSigDenominator.toInt().let { if (it in listOf(2, 4, 8, 16)) it else 4 }
        val measureTicks = ((beatsPerMeasure.toDouble() * 4.0 / beatType.toDouble()) * XML_DIVISIONS).roundToInt()
            .coerceAtLeast(XML_DIVISIONS)
        val measures = splitNotesIntoMeasures(score.parsedNotes, measureTicks)
        val totalRows = ceil(measures.size.toDouble() / measuresPerRow).toInt().coerceAtLeast(1)

        val pdf = PdfDocument()
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A2634")
            textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A5346")
            textSize = 11f
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9E6B1E")
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2E2A24")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val staffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B2620")
            strokeWidth = 0.85f
            style = Paint.Style.STROKE
        }
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#141210")
            strokeWidth = 1.15f
            style = Paint.Style.FILL_AND_STROKE
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#787062")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        val firstPageRows = 6
        val nextPageRows = 8
        var rowIndex = 0
        var pageNum = 1

        while (rowIndex < totalRows) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var yTop = if (pageNum == 1) {
                canvas.drawText(
                    score.title.ifBlank { "Partitura sin título" },
                    pageWidth / 2f,
                    58f,
                    titlePaint
                )
                canvas.drawText(
                    score.composer.ifBlank { "Arreglo en Pentagrama" },
                    pageWidth / 2f,
                    76f,
                    subtitlePaint
                )
                canvas.drawText(
                    "${targetInstrument.displayName}  ·  ${targetInstrument.tuningLabel}",
                    marginX,
                    102f,
                    badgePaint
                )
                val rightMeta = "♩ = ${score.tempoBpm} BPM  ·  ${NotePitchHelper.keySignatureLabel(writtenFifths)}  ·  La4 = ${score.referenceA4Hz.toInt()} Hz"
                metaPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(rightMeta, pageWidth - marginX, 102f, metaPaint)
                metaPaint.textAlign = Paint.Align.LEFT

                // Subtle brass divider rule
                val rulePaint = Paint().apply {
                    color = Color.parseColor("#C79E54")
                    strokeWidth = 1.2f
                }
                canvas.drawLine(marginX, 112f, pageWidth - marginX, 112f, rulePaint)
                156f
            } else {
                canvas.drawText(
                    "${score.title} — ${targetInstrument.shortName}",
                    marginX,
                    48f,
                    badgePaint
                )
                90f
            }

            val rowsOnThisPage = if (pageNum == 1) firstPageRows else nextPageRows
            val rowSpacing = 98f
            val endRow = minOf(totalRows, rowIndex + rowsOnThisPage)

            while (rowIndex < endRow) {
                val startMeasure = rowIndex * measuresPerRow
                val endMeasure = minOf(measures.size, startMeasure + measuresPerRow)
                val rowMeasures = measures.subList(startMeasure, endMeasure)
                drawPdfStaffRow(
                    canvas = canvas,
                    xStart = marginX,
                    yTop = yTop,
                    width = usableWidth,
                    lineSpacing = lineSpacing,
                    staffHeight = staffHeight,
                    clef = clef,
                    keyFifths = writtenFifths,
                    timeSigNum = beatsPerMeasure,
                    timeSigDen = beatType,
                    showTimeSig = rowIndex == 0,
                    firstMeasureNumber = startMeasure + 1,
                    isFinalRow = endMeasure == measures.size,
                    rowMeasures = rowMeasures,
                    targetInstrument = targetInstrument,
                    useFlats = useFlats,
                    staffPaint = staffPaint,
                    inkPaint = inkPaint,
                    metaPaint = metaPaint
                )
                yTop += rowSpacing
                rowIndex++
            }

            canvas.drawText(
                "Pentagrama  ·  Página $pageNum  ·  ${targetInstrument.displayName} (${targetInstrument.tuningLabel})",
                pageWidth / 2f,
                pageHeight - 28f,
                footerPaint
            )
            pdf.finishPage(page)
            pageNum++
        }

        try {
            pdf.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdf.close()
        }
    }

    private fun drawPdfStaffRow(
        canvas: Canvas,
        xStart: Float,
        yTop: Float,
        width: Float,
        lineSpacing: Float,
        staffHeight: Float,
        clef: ScoreClef,
        keyFifths: Int,
        timeSigNum: Int,
        timeSigDen: Int,
        showTimeSig: Boolean,
        firstMeasureNumber: Int,
        isFinalRow: Boolean,
        rowMeasures: List<List<MeasureEvent>>,
        targetInstrument: InstrumentSpec,
        useFlats: Boolean,
        staffPaint: Paint,
        inkPaint: Paint,
        metaPaint: Paint
    ) {
        val xEnd = xStart + width
        // Measure number above start of system
        val numPaint = Paint(metaPaint).apply {
            textSize = 7.5f
            color = Color.parseColor("#787062")
        }
        canvas.drawText(firstMeasureNumber.toString(), xStart + 2f, yTop - 6f, numPaint)

        // 5 staff lines
        for (i in 0..4) {
            val y = yTop + i * lineSpacing
            canvas.drawLine(xStart, y, xEnd, y, staffPaint)
        }
        // Left barline
        canvas.drawLine(xStart, yTop, xStart, yTop + staffHeight, staffPaint)

        var cursorX = xStart + 10f
        // Draw Clef symbol
        val clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A2634")
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textSize = if (clef == ScoreClef.TREBLE) lineSpacing * 5.2f else lineSpacing * 4.0f
        }
        if (clef == ScoreClef.TREBLE) {
            canvas.drawText("𝄞", cursorX, yTop + lineSpacing * 4.3f, clefPaint)
            cursorX += 22f
        } else {
            canvas.drawText("𝄢", cursorX, yTop + lineSpacing * 3.1f, clefPaint)
            cursorX += 20f
        }

        // Draw key signature accidentals
        val accCount = abs(keyFifths).coerceAtMost(6)
        if (accCount > 0) {
            val accPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1A2634")
                textSize = 11f
                typeface = Typeface.SERIF
            }
            val symbol = if (keyFifths > 0) "♯" else "♭"
            val trebleSharps = intArrayOf(38, 35, 39, 36, 33, 37) // F5 C5 G5 D5 A4 E5
            val trebleFlats = intArrayOf(34, 37, 33, 36, 32, 35)  // B4 E5 A4 D5 G4 C5
            val bassSharps = intArrayOf(24, 21, 25, 22, 19, 23)   // F3 C3 G3 D3 A2 E3
            val bassFlats = intArrayOf(20, 23, 19, 22, 18, 21)    // B2 E3 A2 D3 G2 C3
            val positions = when {
                clef == ScoreClef.TREBLE && keyFifths > 0 -> trebleSharps
                clef == ScoreClef.TREBLE -> trebleFlats
                keyFifths > 0 -> bassSharps
                else -> bassFlats
            }
            val bottomDiatonic = if (clef == ScoreClef.TREBLE) 30 else 18 // E4 or G2
            for (k in 0 until accCount) {
                val stepsAbove = positions[k] - bottomDiatonic
                val y = yTop + staffHeight - stepsAbove * (lineSpacing / 2f) + 3.5f
                canvas.drawText(symbol, cursorX, y, accPaint)
                cursorX += 7f
            }
            cursorX += 3f
        }

        // Time signature on first system
        if (showTimeSig) {
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1A2634")
                textSize = lineSpacing * 2.1f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(timeSigNum.toString(), cursorX + 7f, yTop + lineSpacing * 1.85f, timePaint)
            canvas.drawText(timeSigDen.toString(), cursorX + 7f, yTop + lineSpacing * 3.85f, timePaint)
            cursorX += 20f
        }

        val measureWidth = (xEnd - cursorX) / rowMeasures.size.coerceAtLeast(1)
        val bottomDiatonic = if (clef == ScoreClef.TREBLE) 30 else 18 // E4 or G2
        val midDiatonic = bottomDiatonic + 4 // B4 or D3

        rowMeasures.forEachIndexed { mIdx, events ->
            val mStart = cursorX + mIdx * measureWidth
            val mEnd = mStart + measureWidth
            val totalTicks = events.sumOf { it.durationTicks }.coerceAtLeast(1)
            var tickCursor = 0

            for (ev in events) {
                val noteX = mStart + 14f + (tickCursor.toFloat() / totalTicks.toFloat()) * (measureWidth - 26f)
                tickCursor += ev.durationTicks

                if (ev.concertMidi <= 0) {
                    val restPaint = Paint(inkPaint).apply {
                        textSize = 11f
                        textAlign = Paint.Align.CENTER
                        style = Paint.Style.FILL
                    }
                    val restGlyph = when {
                        ev.durationTicks >= 16 -> "𝄻"
                        ev.durationTicks >= 8 -> "𝄼"
                        ev.durationTicks >= 4 -> "𝄽"
                        else -> "𝄾"
                    }
                    canvas.drawText(restGlyph, noteX, yTop + lineSpacing * 2.6f, restPaint)
                } else {
                    val writtenMidi = targetInstrument.concertToWrittenMidi(ev.concertMidi).coerceIn(21, 108)
                    val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
                    val stepsAbove = spelled.absoluteDiatonic - bottomDiatonic
                    val noteY = yTop + staffHeight - stepsAbove * (lineSpacing / 2f)

                    // Ledger lines
                    val ledgerPaint = Paint(staffPaint).apply { strokeWidth = 0.8f }
                    if (stepsAbove <= -2) {
                        var s = -2
                        while (s >= stepsAbove) {
                            val ly = yTop + staffHeight - s * (lineSpacing / 2f)
                            canvas.drawLine(noteX - 6f, ly, noteX + 6f, ly, ledgerPaint)
                            s -= 2
                        }
                    }
                    if (stepsAbove >= 10) {
                        var s = 10
                        while (s <= stepsAbove) {
                            val ly = yTop + staffHeight - s * (lineSpacing / 2f)
                            canvas.drawLine(noteX - 6f, ly, noteX + 6f, ly, ledgerPaint)
                            s += 2
                        }
                    }

                    // Accidental if different from key signature
                    val keyAlt = NotePitchHelper.keyAlterationForStep(spelled.diatonicStep, keyFifths)
                    if (spelled.alter != keyAlt) {
                        val accPaint = Paint(inkPaint).apply {
                            textSize = 9.5f
                            style = Paint.Style.FILL
                            textAlign = Paint.Align.RIGHT
                        }
                        val accSymbol = when (spelled.alter) {
                            1 -> "♯"
                            -1 -> "♭"
                            else -> "♮"
                        }
                        canvas.drawText(accSymbol, noteX - 5.5f, noteY + 3f, accPaint)
                    }

                    // Notehead (hollow for whole/half, filled for quarter/eighth/16th)
                    val isOpen = ev.durationTicks >= 8
                    val headRect = RectF(noteX - 4.2f, noteY - 2.9f, noteX + 4.2f, noteY + 2.9f)
                    canvas.save()
                    canvas.rotate(-16f, noteX, noteY)
                    val headPaint = Paint(inkPaint).apply {
                        style = if (isOpen) Paint.Style.STROKE else Paint.Style.FILL
                        strokeWidth = 1.25f
                    }
                    canvas.drawOval(headRect, headPaint)
                    canvas.restore()

                    // Dot for dotted durations
                    if (ev.durationTicks in listOf(3, 6, 12)) {
                        val dotPaint = Paint(inkPaint).apply { style = Paint.Style.FILL }
                        canvas.drawCircle(noteX + 6.8f, noteY - 1.2f, 1.3f, dotPaint)
                    }

                    // Stem (omitted for whole note)
                    if (ev.durationTicks < 16) {
                        val stemUp = spelled.absoluteDiatonic < midDiatonic
                        val stemX = if (stemUp) noteX + 3.8f else noteX - 3.8f
                        val stemLen = lineSpacing * 3.1f
                        val stemEndY = if (stemUp) noteY - stemLen else noteY + stemLen
                        canvas.drawLine(stemX, noteY, stemX, stemEndY, inkPaint)

                        // Flags for eighth & 16th
                        if (ev.durationTicks <= 3) {
                            val flagPath = Path().apply {
                                moveTo(stemX, stemEndY)
                                val dir = if (stemUp) 1f else -1f
                                quadTo(stemX + 6.5f, stemEndY + 5f * dir, stemX + 4.5f, stemEndY + 11f * dir)
                            }
                            val flagPaint = Paint(inkPaint).apply {
                                style = Paint.Style.STROKE
                                strokeWidth = 1.35f
                            }
                            canvas.drawPath(flagPath, flagPaint)
                            if (ev.durationTicks == 1) {
                                val flagPath2 = Path().apply {
                                    val dir = if (stemUp) 1f else -1f
                                    moveTo(stemX, stemEndY + 4.5f * dir)
                                    quadTo(stemX + 6.5f, stemEndY + 9.5f * dir, stemX + 4.5f, stemEndY + 15.5f * dir)
                                }
                                canvas.drawPath(flagPath2, flagPaint)
                            }
                        }
                    }
                }
            }

            // Right measure barline (double final barline on very last measure)
            if (isFinalRow && mIdx == rowMeasures.lastIndex) {
                canvas.drawLine(mEnd - 3.5f, yTop, mEnd - 3.5f, yTop + staffHeight, staffPaint)
                val thickPaint = Paint(staffPaint).apply { strokeWidth = 2.6f }
                canvas.drawLine(mEnd, yTop, mEnd, yTop + staffHeight, thickPaint)
            } else {
                canvas.drawLine(mEnd, yTop, mEnd, yTop + staffHeight, staffPaint)
            }
        }
    }

    suspend fun createShareablePdfFile(
        context: Context,
        score: MusicalScore,
        targetInstrument: InstrumentSpec
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(score.title)}_${targetInstrument.key.lowercase()}.pdf")
        file.outputStream().use { out ->
            writePdfToStream(score, targetInstrument, out)
        }
        file
    }

    suspend fun createShareableMusicXmlFile(
        context: Context,
        score: MusicalScore,
        targetInstrument: InstrumentSpec
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "${sanitizeFileName(score.title)}_${targetInstrument.key.lowercase()}.musicxml")
        val xml = generateMusicXml(score, targetInstrument)
        file.writeText(xml, Charsets.UTF_8)
        file
    }

    fun launchShareIntent(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
