package com.pentasax.desktop.domain

import java.util.UUID
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

data class ScoreNote(
    val concertMidi: Int = 0,
    val durationBeats: Double = 1.0,
    val startBeat: Double = 0.0
) {
    val isRest: Boolean get() = concertMidi <= 0
}

data class DesktopScore(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Nueva partitura",
    val composer: String = "Penta Sax",
    val instrumentKey: String = InstrumentSpec.SAX_ALTO_EB.key,
    val tempoBpm: Int = 104,
    val timeSigNumerator: Int = 4,
    val timeSigDenominator: Int = 4,
    val keyFifths: Int = -3,
    val referenceA4Hz: Double = 440.0,
    val notes: List<ScoreNote> = emptyList()
) {
    val instrument: InstrumentSpec get() = InstrumentSpec.fromKey(instrumentKey)
    val totalBeats: Double
        get() = notes.maxOfOrNull { it.startBeat + it.durationBeats } ?: timeSigNumerator.toDouble()
    val measureCount: Int
        get() = max(1, ceil(totalBeats / timeSigNumerator.toDouble().coerceAtLeast(1.0)).toInt())
}

object NotePitchHelper {
    private val LATIN_SHARP = listOf("Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si")
    private val LATIN_FLAT = listOf("Do", "Reb", "Re", "Mib", "Mi", "Fa", "Solb", "Sol", "Lab", "La", "Sib", "Si")
    private val ENGLISH_SHARP = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val ENGLISH_FLAT = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    private val STEP_SHARP = listOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
    private val ALTER_SHARP = listOf(0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0)
    private val STEP_FLAT = listOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)
    private val ALTER_FLAT = listOf(0, -1, 0, -1, 0, 0, -1, 0, -1, 0, -1, 0)
    private val XML_STEPS = listOf("C", "D", "E", "F", "G", "A", "B")

    private val SHARP_ORDER_PC = listOf(5, 0, 7, 2, 9, 4, 11)
    private val FLAT_ORDER_PC = listOf(11, 4, 9, 2, 7, 0, 5)

    fun midiToFrequency(midi: Double, referenceA4Hz: Double = 440.0): Double =
        referenceA4Hz * 2.0.pow((midi - 69.0) / 12.0)

    fun frequencyToExactMidi(freqHz: Double, referenceA4Hz: Double = 440.0): Double =
        69.0 + 12.0 * ln(freqHz / referenceA4Hz) / ln(2.0)

    fun frequencyToClosestMidi(freqHz: Double, referenceA4Hz: Double = 440.0): Int =
        frequencyToExactMidi(freqHz, referenceA4Hz).roundToInt()

    fun centsDeviation(freqHz: Double, targetMidi: Int, referenceA4Hz: Double = 440.0): Double {
        val targetFreq = midiToFrequency(targetMidi.toDouble(), referenceA4Hz)
        return 1200.0 * ln(freqHz / targetFreq) / ln(2.0)
    }

    fun prefersFlats(keyFifths: Int): Boolean = keyFifths < 0

    fun latinName(midi: Int, useFlats: Boolean = true, includeOctave: Boolean = true): String {
        if (midi <= 0) return "Silencio"
        val pc = ((midi % 12) + 12) % 12
        val octave = (midi / 12) - 1
        val name = if (useFlats) LATIN_FLAT[pc] else LATIN_SHARP[pc]
        return if (includeOctave) "$name$octave" else name
    }

    fun englishName(midi: Int, useFlats: Boolean = true, includeOctave: Boolean = true): String {
        if (midi <= 0) return "Rest"
        val pc = ((midi % 12) + 12) % 12
        val octave = (midi / 12) - 1
        val name = if (useFlats) ENGLISH_FLAT[pc] else ENGLISH_SHARP[pc]
        return if (includeOctave) "$name$octave" else name
    }

    data class SpelledPitch(
        val diatonicStep: Int,
        val octave: Int,
        val alter: Int,
        val xmlStep: String
    ) {
        val absoluteDiatonic: Int get() = octave * 7 + diatonicStep
    }

    fun spellMidi(midi: Int, useFlats: Boolean): SpelledPitch {
        val pc = ((midi % 12) + 12) % 12
        val octave = (midi / 12) - 1
        val step = if (useFlats) STEP_FLAT[pc] else STEP_SHARP[pc]
        val alter = if (useFlats) ALTER_FLAT[pc] else ALTER_SHARP[pc]
        return SpelledPitch(step, octave, alter, XML_STEPS[step])
    }

    fun xmlPitchToMidi(step: String, alter: Int, octave: Int): Int {
        val base = when (step.uppercase()) {
            "C" -> 0; "D" -> 2; "E" -> 4; "F" -> 5; "G" -> 7; "A" -> 9; "B" -> 11
            else -> 0
        }
        return ((octave + 1) * 12 + base + alter).coerceIn(21, 108)
    }

    fun keyAlterationForStep(diatonicStep: Int, keyFifths: Int): Int {
        val stepBasePc = when (diatonicStep) {
            0 -> 0; 1 -> 2; 2 -> 4; 3 -> 5; 4 -> 7; 5 -> 9; else -> 11
        }
        return when {
            keyFifths > 0 -> if (stepBasePc in SHARP_ORDER_PC.take(keyFifths.coerceAtMost(7))) 1 else 0
            keyFifths < 0 -> if (stepBasePc in FLAT_ORDER_PC.take((-keyFifths).coerceAtMost(7))) -1 else 0
            else -> 0
        }
    }

    fun keySignatureLabel(fifths: Int): String = when (fifths.coerceIn(-6, 6)) {
        -6 -> "Solb Mayor"
        -5 -> "Reb Mayor"
        -4 -> "Lab Mayor"
        -3 -> "Mib Mayor"
        -2 -> "Sib Mayor"
        -1 -> "Fa Mayor"
        0 -> "Do Mayor"
        1 -> "Sol Mayor"
        2 -> "Re Mayor"
        3 -> "La Mayor"
        4 -> "Mi Mayor"
        5 -> "Si Mayor"
        6 -> "Fa# Mayor"
        else -> "Do Mayor"
    }

    fun durationLabel(beats: Double): String = when {
        beats >= 3.5 -> "Redonda"
        beats >= 2.5 -> "Blanca con puntillo"
        beats >= 1.75 -> "Blanca"
        beats >= 1.25 -> "Negra con puntillo"
        beats >= 0.85 -> "Negra"
        beats >= 0.6 -> "Corchea con puntillo"
        beats >= 0.4 -> "Corchea"
        else -> "Semicorchea"
    }

    fun normalizeStartBeats(notes: List<ScoreNote>): List<ScoreNote> {
        var cursor = 0.0
        return notes.map { note ->
            val updated = note.copy(startBeat = cursor)
            cursor += note.durationBeats
            updated
        }
    }
}
