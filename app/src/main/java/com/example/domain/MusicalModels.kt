package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

enum class ScoreSource {
    AUDIO_TRANSCRIPTION,
    MANUAL,
    SAMPLE;

    companion object {
        fun fromRaw(raw: String?): ScoreSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
data class ScoreNote(
    /** MIDI note number in CONCERT pitch (0 represents a rest). */
    val concertMidi: Int = 0,
    /** Duration in quarter-note beats (e.g. 0.5 = eighth, 1.0 = quarter, 2.0 = half, 4.0 = whole). */
    val durationBeats: Double = 1.0,
    /** Start offset in quarter-note beats from beginning of score. */
    val startBeat: Double = 0.0,
    /** Optional accidental display hint: "", "sharp", "flat", "natural". */
    val accidental: String = ""
) {
    val isRest: Boolean get() = concertMidi <= 0

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "concertMidi" to concertMidi,
        "durationBeats" to durationBeats,
        "startBeat" to startBeat,
        "accidental" to accidental
    )

    companion object {
        fun fromMap(map: Map<*, *>): ScoreNote {
            val midi = (map["concertMidi"] as? Number)?.toInt() ?: 0
            val dur = (map["durationBeats"] as? Number)?.toDouble() ?: 1.0
            val start = (map["startBeat"] as? Number)?.toDouble() ?: 0.0
            val acc = map["accidental"] as? String ?: ""
            return ScoreNote(
                concertMidi = if (midi in 21..108) midi else 0,
                durationBeats = dur.coerceIn(0.125, 16.0),
                startBeat = start.coerceAtLeast(0.0),
                accidental = acc
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class MusicalScore(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val composer: String = "",
    val instrumentKey: String = InstrumentSpec.SAX_ALTO_EB.key,
    val tempoBpm: Long = 108L,
    val timeSigNumerator: Long = 4L,
    val timeSigDenominator: Long = 4L,
    val keyFifths: Long = 0L,
    val clef: String = ScoreClef.TREBLE.name,
    val referenceA4Hz: Double = 440.0,
    val notesData: List<Map<String, Any>> = emptyList(),
    val source: String = ScoreSource.MANUAL.name,
    val audioDurationSec: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val instrument: InstrumentSpec get() = InstrumentSpec.fromKey(instrumentKey)
    val scoreClef: ScoreClef get() = ScoreClef.entries.firstOrNull { it.name == clef } ?: instrument.defaultClef
    val scoreSource: ScoreSource get() = ScoreSource.fromRaw(source)
    val parsedNotes: List<ScoreNote> get() = notesData.map { ScoreNote.fromMap(it) }
    val totalBeats: Double
        get() = parsedNotes.maxOfOrNull { it.startBeat + it.durationBeats } ?: (timeSigNumerator.toDouble())
    val measureCount: Int
        get() = kotlin.math.max(1, kotlin.math.ceil(totalBeats / timeSigNumerator.toDouble().coerceAtLeast(1.0)).toInt())
}

@Keep
@IgnoreExtraProperties
data class TuningPreference(
    val userId: String = "",
    val defaultInstrumentKey: String = InstrumentSpec.SAX_ALTO_EB.key,
    val referenceA4Hz: Double = 440.0,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object NotePitchHelper {
    private val LATIN_SHARP = listOf("Do", "Do♯", "Re", "Re♯", "Mi", "Fa", "Fa♯", "Sol", "Sol♯", "La", "La♯", "Si")
    private val LATIN_FLAT = listOf("Do", "Re♭", "Re", "Mi♭", "Mi", "Fa", "Sol♭", "Sol", "La♭", "La", "Si♭", "Si")
    private val ENGLISH_SHARP = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val ENGLISH_FLAT = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

    // Diatonic step index (0=C, 1=D, 2=E, 3=F, 4=G, 5=A, 6=B)
    private val STEP_SHARP = listOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
    private val ALTER_SHARP = listOf(0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0)
    private val STEP_FLAT = listOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)
    private val ALTER_FLAT = listOf(0, -1, 0, -1, 0, 0, -1, 0, -1, 0, -1, 0)
    private val XML_STEPS = listOf("C", "D", "E", "F", "G", "A", "B")

    // Key signature pitch-class alterations (MusicXML circle of fifths)
    private val SHARP_ORDER_PC = listOf(5, 0, 7, 2, 9, 4, 11) // F C G D A E B
    private val FLAT_ORDER_PC = listOf(11, 4, 9, 2, 7, 0, 5)  // B E A D G C F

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
        val diatonicStep: Int, // 0=C .. 6=B
        val octave: Int,
        val alter: Int, // -1 flat, 0 natural, +1 sharp
        val xmlStep: String
    ) {
        /** Absolute diatonic index (C0 = 0, D0 = 1, ..., C4 = 28). */
        val absoluteDiatonic: Int get() = octave * 7 + diatonicStep
    }

    fun spellMidi(midi: Int, useFlats: Boolean): SpelledPitch {
        val pc = ((midi % 12) + 12) % 12
        val octave = (midi / 12) - 1
        val step = if (useFlats) STEP_FLAT[pc] else STEP_SHARP[pc]
        val alter = if (useFlats) ALTER_FLAT[pc] else ALTER_SHARP[pc]
        return SpelledPitch(
            diatonicStep = step,
            octave = octave,
            alter = alter,
            xmlStep = XML_STEPS[step]
        )
    }

    fun keyAlterationForStep(diatonicStep: Int, keyFifths: Int): Int {
        val stepBasePc = when (diatonicStep) {
            0 -> 0; 1 -> 2; 2 -> 4; 3 -> 5; 4 -> 7; 5 -> 9; else -> 11
        }
        return when {
            keyFifths > 0 -> {
                val active = SHARP_ORDER_PC.take(keyFifths.coerceAtMost(7))
                if (stepBasePc in active) 1 else 0
            }
            keyFifths < 0 -> {
                val active = FLAT_ORDER_PC.take((-keyFifths).coerceAtMost(7))
                if (stepBasePc in active) -1 else 0
            }
            else -> 0
        }
    }

    fun keySignatureLabel(fifths: Int): String = when (fifths.coerceIn(-6, 6)) {
        -6 -> "Sol♭ Mayor"
        -5 -> "Re♭ Mayor"
        -4 -> "La♭ Mayor"
        -3 -> "Mi♭ Mayor"
        -2 -> "Si♭ Mayor"
        -1 -> "Fa Mayor"
        0 -> "Do Mayor"
        1 -> "Sol Mayor"
        2 -> "Re Mayor"
        3 -> "La Mayor"
        4 -> "Mi Mayor"
        5 -> "Si Mayor"
        6 -> "Fa♯ Mayor"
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
