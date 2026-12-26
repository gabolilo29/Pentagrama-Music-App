package com.pentasax.desktop.export

import com.pentasax.desktop.domain.DesktopScore
import com.pentasax.desktop.domain.InstrumentSpec
import com.pentasax.desktop.domain.NotePitchHelper
import com.pentasax.desktop.domain.ScoreClef
import com.pentasax.desktop.domain.ScoreNote
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure-Kotlin MusicXML 4.0 importer/exporter and vector A4 PDF 1.4 generator for Penta Sax Desktop.
 * Requires zero external PDF or XML dependencies.
 */
object DesktopScoreExporter {

    private const val DIVISIONS = 4 // 16th-note resolution per quarter note

    fun safeFileName(title: String, instrument: InstrumentSpec, extension: String): String {
        val base = title
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "partitura" }
        val inst = instrument.key.lowercase(Locale.ROOT)
        return "${base}_${inst}.$extension"
    }

    // -------------------------------------------------------------------------
    // MusicXML 4.0 Export
    // -------------------------------------------------------------------------

    fun generateMusicXml(score: DesktopScore, targetInstrument: InstrumentSpec = score.instrument): String {
        val writtenFifths = targetInstrument.transposedKeyFifths(score.keyFifths)
        val useFlats = NotePitchHelper.prefersFlats(writtenFifths)
        val beatsPerMeasure = score.timeSigNumerator.coerceAtLeast(1).toDouble()
        val sortedNotes = score.notes.sortedBy { it.startBeat }

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine(
            """<!DOCTYPE score-partwise PUBLIC "-//Recordare//DTD MusicXML 4.0 Partwise//EN" "http://www.musicxml.org/dtds/partwise.dtd">"""
        )
        sb.appendLine("""<score-partwise version="4.0">""")
        sb.appendLine("""  <work><work-title>${escapeXml(score.title)}</work-title></work>""")
        sb.appendLine("""  <identification>""")
        sb.appendLine("""    <creator type="composer">${escapeXml(score.composer.ifBlank { "Penta Sax" })}</creator>""")
        sb.appendLine("""    <encoding>""")
        sb.appendLine("""      <software>Penta Sax Desktop</software>""")
        sb.appendLine("""      <supports element="accidental" type="yes"/>""")
        sb.appendLine("""    </encoding>""")
        sb.appendLine("""  </identification>""")
        sb.appendLine("""  <part-list>""")
        sb.appendLine("""    <score-part id="P1">""")
        sb.appendLine("""      <part-name>${escapeXml(targetInstrument.displayName)}</part-name>""")
        sb.appendLine("""      <part-abbreviation>${escapeXml(targetInstrument.shortName)}</part-abbreviation>""")
        sb.appendLine("""      <score-instrument id="P1-I1">""")
        sb.appendLine("""        <instrument-name>${escapeXml(targetInstrument.displayName)}</instrument-name>""")
        sb.appendLine("""      </score-instrument>""")
        sb.appendLine("""    </score-part>""")
        sb.appendLine("""  </part-list>""")
        sb.appendLine("""  <part id="P1">""")

        val measures = max(1, score.measureCount)
        val byMeasure = sortedNotes.groupBy { (it.startBeat / beatsPerMeasure).toInt() + 1 }

        for (m in 1..measures) {
            sb.appendLine("""    <measure number="$m">""")
            if (m == 1) {
                sb.appendLine("""      <attributes>""")
                sb.appendLine("""        <divisions>$DIVISIONS</divisions>""")
                sb.appendLine("""        <key><fifths>$writtenFifths</fifths></key>""")
                sb.appendLine("""        <time><beats>${score.timeSigNumerator}</beats><beat-type>${score.timeSigDenominator}</beat-type></time>""")
                sb.appendLine("""        <clef><sign>${targetInstrument.defaultClef.xmlSign}</sign><line>${targetInstrument.defaultClef.xmlLine}</line></clef>""")
                if (targetInstrument.musicXmlChromatic != 0) {
                    sb.appendLine("""        <transpose>""")
                    sb.appendLine("""          <diatonic>${targetInstrument.musicXmlDiatonic}</diatonic>""")
                    sb.appendLine("""          <chromatic>${targetInstrument.musicXmlChromatic}</chromatic>""")
                    sb.appendLine("""        </transpose>""")
                }
                sb.appendLine("""      </attributes>""")
                sb.appendLine("""      <direction placement="above">""")
                sb.appendLine("""        <sound tempo="${score.tempoBpm}"/>""")
                sb.appendLine("""      </direction>""")
            }

            val measureNotes = byMeasure[m].orEmpty()
            val measureStartBeat = (m - 1) * beatsPerMeasure
            var cursor = measureStartBeat

            if (measureNotes.isEmpty()) {
                val wholeDur = (beatsPerMeasure * DIVISIONS).roundToInt().coerceAtLeast(1)
                sb.appendLine("""      <note><rest measure="yes"/><duration>$wholeDur</duration><type>whole</type></note>""")
            } else {
                for (note in measureNotes) {
                    if (note.startBeat > cursor + 0.01) {
                        appendXmlNote(sb, null, note.startBeat - cursor, useFlats)
                    }
                    appendXmlNote(
                        sb = sb,
                        writtenMidi = if (note.isRest) null else targetInstrument.concertToWrittenMidi(note.concertMidi),
                        durationBeats = note.durationBeats,
                        useFlats = useFlats
                    )
                    cursor = note.startBeat + note.durationBeats
                }
                val measureEnd = m * beatsPerMeasure
                if (cursor < measureEnd - 0.01) {
                    appendXmlNote(sb, null, measureEnd - cursor, useFlats)
                }
            }
            sb.appendLine("""    </measure>""")
        }

        sb.appendLine("""  </part>""")
        sb.appendLine("""</score-partwise>""")
        return sb.toString()
    }

    private fun appendXmlNote(sb: StringBuilder, writtenMidi: Int?, durationBeats: Double, useFlats: Boolean) {
        val durUnits = (durationBeats * DIVISIONS).roundToInt().coerceAtLeast(1)
        val (noteType, dotted) = durationTypeAndDot(durationBeats)
        sb.appendLine("""      <note>""")
        if (writtenMidi == null || writtenMidi <= 0) {
            sb.appendLine("""        <rest/>""")
        } else {
            val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
            sb.appendLine("""        <pitch>""")
            sb.appendLine("""          <step>${spelled.xmlStep}</step>""")
            if (spelled.alter != 0) sb.appendLine("""          <alter>${spelled.alter}</alter>""")
            sb.appendLine("""          <octave>${spelled.octave}</octave>""")
            sb.appendLine("""        </pitch>""")
        }
        sb.appendLine("""        <duration>$durUnits</duration>""")
        sb.appendLine("""        <type>$noteType</type>""")
        if (dotted) sb.appendLine("""        <dot/>""")
        sb.appendLine("""      </note>""")
    }

    private fun durationTypeAndDot(beats: Double): Pair<String, Boolean> = when {
        beats >= 3.5 -> "whole" to false
        beats >= 2.5 -> "half" to true
        beats >= 1.75 -> "half" to false
        beats >= 1.25 -> "quarter" to true
        beats >= 0.85 -> "quarter" to false
        beats >= 0.6 -> "eighth" to true
        beats >= 0.4 -> "eighth" to false
        else -> "16th" to false
    }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    // -------------------------------------------------------------------------
    // MusicXML Import (XXE-hardened DOM parser)
    // -------------------------------------------------------------------------

    fun importMusicXml(
        xmlText: String,
        fallbackInstrument: InstrumentSpec = InstrumentSpec.SAX_ALTO_EB,
        fallbackTitle: String = "Partitura importada",
        explicitId: String? = null
    ): Result<DesktopScore> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", false)
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            isExpandEntityReferences = false
        }

        // Strip external DOCTYPE reference before parsing so offline/strict parsers never fail.
        val sanitized = xmlText.replace(Regex("<!DOCTYPE[^>]*>", RegexOption.IGNORE_CASE), "")
        val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(sanitized)))
        val root = doc.documentElement

        val title = root.firstText("work-title")?.takeIf { it.isNotBlank() }
            ?: root.firstText("movement-title")?.takeIf { it.isNotBlank() }
            ?: fallbackTitle
        val composer = root.firstText("creator")?.takeIf { it.isNotBlank() } ?: "Importado"

        val partNameText = root.firstText("part-name").orEmpty()
        val matchedInstrument = detectInstrumentFromName(partNameText) ?: fallbackInstrument

        var divisions = 4.0
        var writtenFifths = 0
        var beatsNum = 4
        var beatType = 4
        var tempoBpm = 104
        var transposeChromatic = 0
        var hasTransposeTag = false

        val notes = mutableListOf<ScoreNote>()
        var cursorBeat = 0.0

        val partNodes = root.getElementsByTagName("part")
        if (partNodes.length > 0) {
            val part = partNodes.item(0) as Element
            val measures = part.getElementsByTagName("measure")
            for (mi in 0 until measures.length) {
                val measure = measures.item(mi) as Element
                val children = measure.childNodes
                for (ci in 0 until children.length) {
                    val node = children.item(ci) as? Element ?: continue
                    when (node.tagName) {
                        "attributes" -> {
                            node.firstText("divisions")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { divisions = it }
                            node.firstText("fifths")?.toIntOrNull()?.let { writtenFifths = it.coerceIn(-6, 6) }
                            node.firstText("beats")?.toIntOrNull()?.let { beatsNum = it.coerceIn(2, 12) }
                            node.firstText("beat-type")?.toIntOrNull()?.let { beatType = it.coerceIn(2, 16) }
                            val transList = node.getElementsByTagName("transpose")
                            if (transList.length > 0) {
                                val t = transList.item(0) as Element
                                t.firstText("chromatic")?.toIntOrNull()?.let {
                                    transposeChromatic = it
                                    hasTransposeTag = true
                                }
                            }
                        }
                        "direction" -> {
                            val sounds = node.getElementsByTagName("sound")
                            if (sounds.length > 0) {
                                val tempoStr = (sounds.item(0) as Element).getAttribute("tempo")
                                tempoStr.toDoubleOrNull()?.roundToInt()?.let { tempoBpm = it.coerceIn(40, 220) }
                            }
                        }
                        "sound" -> {
                            node.getAttribute("tempo").toDoubleOrNull()?.roundToInt()?.let {
                                tempoBpm = it.coerceIn(40, 220)
                            }
                        }
                        "note" -> {
                            if (node.getElementsByTagName("chord").length > 0) continue
                            val durUnits = node.firstText("duration")?.toDoubleOrNull() ?: divisions
                            val durationBeats = (durUnits / divisions).coerceAtLeast(0.25)
                            val isRest = node.getElementsByTagName("rest").length > 0
                            val concertMidi = if (isRest) {
                                0
                            } else {
                                val pitchEl = node.getElementsByTagName("pitch").item(0) as? Element
                                if (pitchEl == null) {
                                    0
                                } else {
                                    val step = pitchEl.firstText("step") ?: "C"
                                    val alter = pitchEl.firstText("alter")?.toDoubleOrNull()?.roundToInt() ?: 0
                                    val octave = pitchEl.firstText("octave")?.toIntOrNull() ?: 4
                                    val writtenMidi = NotePitchHelper.xmlPitchToMidi(step, alter, octave)
                                    val rawConcert = if (hasTransposeTag) {
                                        writtenMidi + transposeChromatic
                                    } else {
                                        writtenMidi
                                    }
                                    rawConcert.coerceIn(21, 108)
                                }
                            }
                            notes.add(
                                ScoreNote(
                                    concertMidi = concertMidi,
                                    durationBeats = durationBeats,
                                    startBeat = cursorBeat
                                )
                            )
                            cursorBeat += durationBeats
                        }
                    }
                }
            }
        }

        val concertFifths = if (hasTransposeTag && matchedInstrument.musicXmlChromatic == transposeChromatic) {
            var cf = writtenFifths - matchedInstrument.fifthsShift
            while (cf > 6) cf -= 12
            while (cf < -6) cf += 12
            cf
        } else {
            writtenFifths
        }

        DesktopScore(
            id = explicitId ?: java.util.UUID.randomUUID().toString(),
            title = title,
            composer = composer,
            instrumentKey = matchedInstrument.key,
            tempoBpm = tempoBpm,
            timeSigNumerator = beatsNum,
            timeSigDenominator = beatType,
            keyFifths = concertFifths,
            notes = notes
        )
    }

    private fun detectInstrumentFromName(name: String): InstrumentSpec? {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.isBlank()) return null
        return InstrumentSpec.entries.firstOrNull {
            lower == it.displayName.lowercase(Locale.ROOT) ||
                lower.contains(it.shortName.lowercase(Locale.ROOT))
        } ?: when {
            lower.contains("alto") && lower.contains("sax") -> InstrumentSpec.SAX_ALTO_EB
            lower.contains("tenor") && lower.contains("sax") -> InstrumentSpec.SAX_TENOR_BB
            lower.contains("soprano") && lower.contains("sax") -> InstrumentSpec.SAX_SOPRANO_BB
            lower.contains("barit") && lower.contains("sax") -> InstrumentSpec.SAX_BARITONE_EB
            lower.contains("sax") -> InstrumentSpec.SAX_ALTO_EB
            lower.contains("trumpet") || lower.contains("trompeta") ->
                if (lower.contains(" c") || lower.contains(" do")) InstrumentSpec.TRUMPET_C else InstrumentSpec.TRUMPET_BB
            lower.contains("trombone") || lower.contains("trombón") || lower.contains("trombon") ->
                if (lower.contains("bass") || lower.contains("bajo")) InstrumentSpec.TROMBONE_BASS else InstrumentSpec.TROMBONE_TENOR
            lower.contains("horn") || lower.contains("corno") -> InstrumentSpec.HORN_F
            lower.contains("clarinet") -> InstrumentSpec.CLARINET_BB
            lower.contains("flute") || lower.contains("flauta") -> InstrumentSpec.FLUTE_C
            lower.contains("tuba") -> InstrumentSpec.TUBA_C
            lower.contains("piano") -> InstrumentSpec.PIANO_C
            else -> null
        }
    }

    private fun Element.firstText(tag: String): String? {
        val list = getElementsByTagName(tag)
        if (list.length == 0) return null
        return list.item(0)?.textContent?.trim()
    }

    // -------------------------------------------------------------------------
    // Pure-Kotlin Multi-Page Vector A4 PDF 1.4 Export (595 x 842 pt)
    // -------------------------------------------------------------------------

    fun writePdfToFile(
        file: File,
        score: DesktopScore,
        targetInstrument: InstrumentSpec = score.instrument
    ) {
        file.parentFile?.mkdirs()
        file.writeBytes(generatePdfBytes(score, targetInstrument))
    }

    fun generatePdfBytes(
        score: DesktopScore,
        targetInstrument: InstrumentSpec = score.instrument
    ): ByteArray {
        val pageWidth = 595.0
        val pageHeight = 842.0
        val marginX = 48.0
        val usableWidth = pageWidth - marginX * 2.0
        val staffSpacing = 8.0
        val measuresPerSystem = 4
        val systemHeight = 112.0
        val systemsPerPage = 5

        val writtenFifths = targetInstrument.transposedKeyFifths(score.keyFifths)
        val useFlats = NotePitchHelper.prefersFlats(writtenFifths)
        val beatsPerMeasure = score.timeSigNumerator.coerceAtLeast(1).toDouble()
        val totalMeasures = max(1, score.measureCount)
        val totalSystems = ceil(totalMeasures / measuresPerSystem.toDouble()).toInt()
        val totalPages = max(1, ceil(totalSystems / systemsPerPage.toDouble()).toInt())
        val byMeasure = score.notes.sortedBy { it.startBeat }.groupBy { (it.startBeat / beatsPerMeasure).toInt() + 1 }

        val pageStreams = mutableListOf<String>()

        for (pageIdx in 0 until totalPages) {
            val s = StringBuilder()
            // White background
            s.appendLine("1 1 1 rg 0 0 $pageWidth $pageHeight re f")

            var topY = pageHeight - 52.0
            if (pageIdx == 0) {
                s.appendLine("0.09 0.14 0.21 rg")
                s.appendLine("BT /F2 21 Tf $marginX ${fmt(topY)} Td (${pdfText(score.title)}) Tj ET")
                topY -= 20.0
                s.appendLine("0.32 0.36 0.42 rg")
                val subtitle = "${targetInstrument.displayName}  |  Afinación: ${targetInstrument.tuningLabel}  |  Tonalidad: ${NotePitchHelper.keySignatureLabel(writtenFifths)}  |  Tempo: ${score.tempoBpm} BPM"
                s.appendLine("BT /F1 10 Tf $marginX ${fmt(topY)} Td (${pdfText(subtitle)}) Tj ET")
                topY -= 16.0
                val compLine = "Compositor: ${score.composer.ifBlank { "Penta Sax" }}  ·  Compás: ${score.timeSigNumerator}/${score.timeSigDenominator}  ·  La4 = ${score.referenceA4Hz.roundToInt()} Hz"
                s.appendLine("BT /F1 9 Tf $marginX ${fmt(topY)} Td (${pdfText(compLine)}) Tj ET")
                topY -= 14.0
                // Brass divider rule
                s.appendLine("0.72 0.52 0.17 RG 1.2 w $marginX ${fmt(topY)} m ${fmt(pageWidth - marginX)} ${fmt(topY)} l S")
                topY -= 44.0
            } else {
                s.appendLine("0.38 0.40 0.45 rg")
                s.appendLine("BT /F1 10 Tf $marginX ${fmt(topY)} Td (${pdfText("${score.title} — ${targetInstrument.shortName}")}) Tj ET")
                topY -= 38.0
            }

            val startSys = pageIdx * systemsPerPage
            val endSys = min(totalSystems, startSys + systemsPerPage)
            val clefTopMidiStep = if (targetInstrument.defaultClef == ScoreClef.TREBLE) 5 * 7 + 3 else 3 * 7 + 5 // F5 / A3

            for (sysIdx in startSys until endSys) {
                val staffTopY = topY - (sysIdx - startSys) * systemHeight
                val staffBottomY = staffTopY - staffSpacing * 4.0

                // 5 staff lines
                s.appendLine("0.18 0.21 0.26 RG 0.8 w")
                for (line in 0..4) {
                    val ly = staffTopY - line * staffSpacing
                    s.appendLine("${fmt(marginX)} ${fmt(ly)} m ${fmt(marginX + usableWidth)} ${fmt(ly)} l S")
                }
                // Start barline
                s.appendLine("0.09 0.14 0.21 RG 1.1 w ${fmt(marginX)} ${fmt(staffBottomY)} m ${fmt(marginX)} ${fmt(staffTopY)} l S")

                // Clef badge text + time signature on first system
                val clefLabel = if (targetInstrument.defaultClef == ScoreClef.TREBLE) "G" else "F"
                s.appendLine("0.09 0.14 0.21 rg")
                s.appendLine("BT /F2 22 Tf ${fmt(marginX + 6.0)} ${fmt(staffBottomY + 6.0)} Td ($clefLabel) Tj ET")

                var leadX = marginX + 28.0
                if (sysIdx == 0) {
                    // Key signature sharps/flats count indicator
                    if (writtenFifths != 0) {
                        val accSymbol = if (writtenFifths > 0) "${writtenFifths}#" else "${abs(writtenFifths)}b"
                        s.appendLine("BT /F2 9 Tf ${fmt(leadX)} ${fmt(staffTopY + 5.0)} Td ($accSymbol) Tj ET")
                        leadX += 18.0
                    }
                    s.appendLine("BT /F2 13 Tf ${fmt(leadX)} ${fmt(staffTopY - 12.0)} Td (${score.timeSigNumerator}) Tj ET")
                    s.appendLine("BT /F2 13 Tf ${fmt(leadX)} ${fmt(staffBottomY + 5.0)} Td (${score.timeSigDenominator}) Tj ET")
                    leadX += 18.0
                }

                val firstM = sysIdx * measuresPerSystem + 1
                val lastM = min(totalMeasures, firstM + measuresPerSystem - 1)
                val countInSys = (lastM - firstM + 1).coerceAtLeast(1)
                val measureW = (marginX + usableWidth - leadX) / countInSys

                for (mi in 0 until countInSys) {
                    val mNum = firstM + mi
                    val mx = leadX + mi * measureW
                    val mEndX = mx + measureW

                    // Measure number above bar
                    s.appendLine("0.45 0.48 0.52 rg BT /F1 7.5 Tf ${fmt(mx + 2.0)} ${fmt(staffTopY + 8.0)} Td ($mNum) Tj ET")

                    // Barline
                    s.appendLine("0.09 0.14 0.21 RG ${if (mNum == totalMeasures) "1.8" else "0.9"} w ${fmt(mEndX)} ${fmt(staffBottomY)} m ${fmt(mEndX)} ${fmt(staffTopY)} l S")
                    if (mNum == totalMeasures) {
                        s.appendLine("0.8 w ${fmt(mEndX - 3.5)} ${fmt(staffBottomY)} m ${fmt(mEndX - 3.5)} ${fmt(staffTopY)} l S")
                    }

                    val mNotes = byMeasure[mNum].orEmpty()
                    val mStartBeat = (mNum - 1) * beatsPerMeasure
                    if (mNotes.isEmpty()) {
                        // Whole rest bar hanging under 4th line
                        s.appendLine("0.09 0.14 0.21 rg ${fmt(mx + measureW / 2.0 - 5.0)} ${fmt(staffTopY - staffSpacing * 1.4)} 10 4 re f")
                    } else {
                        for (note in mNotes) {
                            val relBeat = (note.startBeat - mStartBeat).coerceIn(0.0, beatsPerMeasure)
                            val nx = mx + 14.0 + (relBeat / beatsPerMeasure) * (measureW - 24.0)
                            if (note.isRest) {
                                s.appendLine("0.22 0.26 0.32 rg ${fmt(nx - 4.0)} ${fmt(staffTopY - staffSpacing * 2.2)} 8 3 re f")
                            } else {
                                val writtenMidi = targetInstrument.concertToWrittenMidi(note.concertMidi)
                                val spelled = NotePitchHelper.spellMidi(writtenMidi, useFlats)
                                val stepsBelowTop = clefTopMidiStep - spelled.absoluteDiatonic
                                val ny = staffTopY - stepsBelowTop * (staffSpacing / 2.0)

                                // Ledger lines
                                s.appendLine("0.18 0.21 0.26 RG 0.7 w")
                                var step = -2
                                while (step >= stepsBelowTop) {
                                    val ly = staffTopY - step * (staffSpacing / 2.0)
                                    s.appendLine("${fmt(nx - 7.5)} ${fmt(ly)} m ${fmt(nx + 7.5)} ${fmt(ly)} l S")
                                    step -= 2
                                }
                                step = 10
                                while (step <= stepsBelowTop) {
                                    val ly = staffTopY - step * (staffSpacing / 2.0)
                                    s.appendLine("${fmt(nx - 7.5)} ${fmt(ly)} m ${fmt(nx + 7.5)} ${fmt(ly)} l S")
                                    step += 2
                                }

                                // Accidental if needed
                                val keyAlter = NotePitchHelper.keyAlterationForStep(spelled.diatonicStep, writtenFifths)
                                if (spelled.alter != keyAlter) {
                                    val sym = when (spelled.alter) {
                                        1 -> "#"
                                        -1 -> "b"
                                        else -> "n"
                                    }
                                    s.appendLine("0.09 0.14 0.21 rg BT /F2 9 Tf ${fmt(nx - 11.5)} ${fmt(ny - 3.0)} Td ($sym) Tj ET")
                                }

                                // Notehead ellipse (filled for < 2 beats, hollow for half/whole)
                                val filled = note.durationBeats < 1.75
                                drawEllipse(s, nx, ny, 4.4, 3.1, angleDeg = 20.0, filled = filled)

                                // Dot
                                if (note.durationBeats in 1.25..1.74 || note.durationBeats in 2.5..3.4 || note.durationBeats in 0.6..0.84) {
                                    drawEllipse(s, nx + 7.5, ny + 0.5, 1.3, 1.3, angleDeg = 0.0, filled = true)
                                }

                                // Stem (skip whole note)
                                if (note.durationBeats < 3.5) {
                                    val stemUp = stepsBelowTop >= 4
                                    val sx = if (stemUp) nx + 4.0 else nx - 4.0
                                    val sy2 = if (stemUp) ny + 26.0 else ny - 26.0
                                    s.appendLine("0.09 0.14 0.21 RG 0.9 w ${fmt(sx)} ${fmt(ny)} m ${fmt(sx)} ${fmt(sy2)} l S")
                                    // Flag for eighth / 16th
                                    if (note.durationBeats < 0.85) {
                                        val fy = if (stemUp) sy2 - 7.0 else sy2 + 7.0
                                        s.appendLine("${fmt(sx)} ${fmt(sy2)} m ${fmt(sx + 6.0)} ${fmt(fy)} l S")
                                        if (note.durationBeats < 0.4) {
                                            val fy2 = if (stemUp) sy2 - 12.0 else sy2 + 12.0
                                            val syMid = if (stemUp) sy2 - 5.0 else sy2 + 5.0
                                            s.appendLine("${fmt(sx)} ${fmt(syMid)} m ${fmt(sx + 6.0)} ${fmt(fy2)} l S")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Footer
            s.appendLine("0.45 0.48 0.52 rg")
            s.appendLine("BT /F1 8.5 Tf $marginX 30 Td (${pdfText("Penta Sax Desktop  ·  Página ${pageIdx + 1} de $totalPages")}) Tj ET")
            pageStreams.add(s.toString())
        }

        return assemblePdfDocument(pageStreams, pageWidth, pageHeight)
    }

    private fun drawEllipse(sb: StringBuilder, cx: Double, cy: Double, rx: Double, ry: Double, angleDeg: Double, filled: Boolean) {
        val rad = Math.toRadians(angleDeg)
        val c = cos(rad)
        val si = sin(rad)
        val steps = 14
        val pts = (0..steps).map { i ->
            val t = 2.0 * Math.PI * i / steps
            val lx = rx * cos(t)
            val ly = ry * sin(t)
            (cx + lx * c - ly * si) to (cy + lx * si + ly * c)
        }
        sb.append(if (filled) "0.09 0.14 0.21 rg " else "0.09 0.14 0.21 RG 1.1 w ")
        pts.forEachIndexed { idx, (px, py) ->
            sb.append("${fmt(px)} ${fmt(py)} ${if (idx == 0) "m" else "l"} ")
        }
        sb.appendLine(if (filled) "f" else "S")
    }

    private fun assemblePdfDocument(pageStreams: List<String>, width: Double, height: Double): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeAscii(str: String) = out.write(str.toByteArray(StandardCharsets.ISO_8859_1))

        val objects = mutableListOf<String>()
        // 1: Catalog, 2: Pages, 3: Font F1 (Helvetica), 4: Font F2 (Helvetica-Bold)
        val pageObjIds = mutableListOf<Int>()
        val contentObjIds = mutableListOf<Int>()
        var nextId = 5
        pageStreams.forEach { _ ->
            pageObjIds.add(nextId++)
            contentObjIds.add(nextId++)
        }

        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pageObjIds.size} >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")

        pageStreams.forEachIndexed { idx, stream ->
            val contentId = contentObjIds[idx]
            val streamBytes = stream.toByteArray(StandardCharsets.ISO_8859_1)
            objects.add(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${fmt(width)} ${fmt(height)}] " +
                    "/Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents $contentId 0 R >>"
            )
            objects.add(
                "<< /Length ${streamBytes.size} >>\nstream\n$stream\nendstream"
            )
        }

        writeAscii("%PDF-1.4\n")
        val offsets = mutableListOf(0)
        objects.forEachIndexed { idx, body ->
            offsets.add(out.size())
            writeAscii("${idx + 1} 0 obj\n$body\nendobj\n")
        }

        val xrefStart = out.size()
        writeAscii("xref\n0 ${objects.size + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1..objects.size) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefStart\n%%EOF\n")
        return out.toByteArray()
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun pdfText(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '(' -> sb.append("\\(")
                ch == ')' -> sb.append("\\)")
                ch == '·' -> sb.append("-")
                ch == '—' -> sb.append("-")
                ch.code in 32..126 || ch.code in 160..255 -> sb.append(ch)
                else -> sb.append(' ')
            }
        }
        return sb.toString()
    }
}
