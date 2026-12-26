package com.example

import com.example.audio.PitchDetector
import com.example.domain.InstrumentSpec
import com.example.domain.MusicalScore
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreNote
import com.example.export.ScoreExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MusicCoreUnitTest {

    @Test
    fun transpositionMatchesStandardBrassAndSaxRules() {
        // Concert Bb3 (58) -> Trumpet Bb written C4 (60)
        assertEquals(60, InstrumentSpec.TRUMPET_BB.concertToWrittenMidi(58))
        // Concert Bb3 (58) -> Alto Sax Eb written G4 (67)
        assertEquals(67, InstrumentSpec.SAX_ALTO_EB.concertToWrittenMidi(58))
        // Concert Bb3 (58) -> Tenor Sax Bb written C5 (72)
        assertEquals(72, InstrumentSpec.SAX_TENOR_BB.concertToWrittenMidi(58))
        // Concert Bb3 (58) -> Trombone Tenor written Bb3 (58)
        assertEquals(58, InstrumentSpec.TROMBONE_TENOR.concertToWrittenMidi(58))
        // Concert Bb major (-2) -> Trumpet Bb key C major (0)
        assertEquals(0, InstrumentSpec.TRUMPET_BB.transposedKeyFifths(-2))
        // Concert Eb major (-3) -> Alto Sax Eb key C major (0)
        assertEquals(0, InstrumentSpec.SAX_ALTO_EB.transposedKeyFifths(-3))
    }

    @Test
    fun pitchDetectorDetects440HzAnd233HzBb3Accurately() {
        val sr = 44100
        val detector = PitchDetector(sr)
        val n = 4096

        val bufA4 = ShortArray(n) { i ->
            (sin(2.0 * PI * 440.0 * i / sr) * 16000).toInt().toShort()
        }
        val resA4 = detector.detect(bufA4, n)
        assertNotNull(resA4)
        assertEquals(440.0, resA4!!.frequencyHz, 1.5)

        val bufBb3 = ShortArray(n) { i ->
            (sin(2.0 * PI * 233.08 * i / sr) * 16000).toInt().toShort()
        }
        val resBb3 = detector.detect(bufBb3, n)
        assertNotNull(resBb3)
        assertEquals(233.08, resBb3!!.frequencyHz, 1.5)
    }

    @Test
    fun musicXmlExportIncludesTransposeAndValidNotes() {
        val score = MusicalScore(
            title = "Prueba Sib",
            composer = "Autor",
            instrumentKey = InstrumentSpec.TRUMPET_BB.key,
            tempoBpm = 120L,
            timeSigNumerator = 4L,
            timeSigDenominator = 4L,
            keyFifths = -2L,
            notesData = listOf(
                ScoreNote(58, 1.0, 0.0).toFirestoreMap(),
                ScoreNote(62, 1.0, 1.0).toFirestoreMap()
            )
        )
        val xml = ScoreExporter.generateMusicXml(score, InstrumentSpec.TRUMPET_BB)
        assertTrue(xml.contains("<score-partwise version=\"4.0\">"))
        assertTrue(xml.contains("<work-title>Prueba Sib</work-title>"))
        assertTrue(xml.contains("<chromatic>-2</chromatic>"))
        assertTrue(xml.contains("<step>C</step>"))
        assertTrue(xml.contains("<fifths>0</fifths>"))
    }
}
