package com.pentasax.desktop.audio

import com.pentasax.desktop.domain.DesktopScore
import com.pentasax.desktop.domain.NotePitchHelper
import com.pentasax.desktop.domain.SynthTimbre
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Polyphonic-friendly additive harmonic synthesizer using Java Sound `SourceDataLine`.
 * Mirrors all 9 brass/woodwind/concert timbres from the Android Penta Sax app.
 */
class DesktopSynthEngine(
    private val sampleRate: Int = 22050
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var playbackJob: Job? = null
    @Volatile
    private var droneJob: Job? = null

    fun stopAll() {
        playbackJob?.cancel()
        playbackJob = null
        droneJob?.cancel()
        droneJob = null
    }

    fun stopDrone() {
        droneJob?.cancel()
        droneJob = null
    }

    fun playSingleNote(
        concertMidi: Int,
        timbre: SynthTimbre,
        referenceA4Hz: Double = 440.0,
        durationMs: Int = 650
    ) {
        if (concertMidi <= 0) return
        val freq = NotePitchHelper.midiToFrequency(concertMidi.toDouble(), referenceA4Hz)
        scope.launch {
            val pcm = synthesizeNoteBytes(freq, durationMs / 1000.0, timbre, volume = 0.62)
            writeOneShot(pcm)
        }
    }

    fun startDrone(concertMidi: Int, timbre: SynthTimbre, referenceA4Hz: Double = 440.0) {
        stopDrone()
        val freq = NotePitchHelper.midiToFrequency(concertMidi.toDouble(), referenceA4Hz)
        droneJob = scope.launch {
            val line = openOutputLine() ?: return@launch
            try {
                val harmonics = timbreProfile(timbre)
                val chunkSamples = 1024
                val buffer = ByteArray(chunkSamples * 2)
                var phase = 0.0
                val phaseInc = 2.0 * PI * freq / sampleRate
                while (currentCoroutineContext().isActive) {
                    for (i in 0 until chunkSamples) {
                        var sample = 0.0
                        for (h in harmonics.indices) {
                            sample += harmonics[h] * sin(phase * (h + 1))
                        }
                        val v = (sample * 0.28).coerceIn(-0.98, 0.98)
                        val pcm = (v * Short.MAX_VALUE).toInt()
                        buffer[i * 2] = (pcm and 0xFF).toByte()
                        buffer[i * 2 + 1] = ((pcm shr 8) and 0xFF).toByte()
                        phase += phaseInc
                        if (phase > 2.0 * PI) phase -= 2.0 * PI
                    }
                    line.write(buffer, 0, buffer.size)
                }
            } finally {
                runCatching { line.drain() }
                runCatching { line.stop() }
                runCatching { line.close() }
            }
        }
    }

    fun playScore(
        score: DesktopScore,
        timbre: SynthTimbre,
        enableMetronome: Boolean = false,
        onActiveNoteIndex: (Int?) -> Unit,
        onFinished: () -> Unit
    ) {
        stopAll()
        playbackJob = scope.launch {
            val line = openOutputLine()
            if (line == null) {
                onActiveNoteIndex(null)
                onFinished()
                return@launch
            }
            try {
                val beatSeconds = 60.0 / score.tempoBpm.coerceIn(40, 220)
                val beatsPerMeasure = score.timeSigNumerator.coerceAtLeast(1)
                val sortedNotes = score.notes.withIndex().sortedBy { it.value.startBeat }
                var cursorBeat = 0.0

                for ((originalIdx, note) in sortedNotes) {
                    if (!currentCoroutineContext().isActive) break

                    if (note.startBeat > cursorBeat + 0.001) {
                        val gapBytes = silenceBytes((note.startBeat - cursorBeat) * beatSeconds)
                        line.write(gapBytes, 0, gapBytes.size)
                        cursorBeat = note.startBeat
                    }

                    onActiveNoteIndex(originalIdx)
                    val durSec = (note.durationBeats * beatSeconds).coerceAtLeast(0.08)
                    val bytes = if (note.isRest) {
                        silenceBytes(durSec)
                    } else {
                        val freq = NotePitchHelper.midiToFrequency(note.concertMidi.toDouble(), score.referenceA4Hz)
                        val isDownbeat = enableMetronome && (note.startBeat % beatsPerMeasure < 0.05)
                        synthesizeNoteBytes(
                            frequencyHz = freq,
                            durationSec = durSec,
                            timbre = timbre,
                            volume = 0.58,
                            clickOnAttack = isDownbeat,
                            softClick = enableMetronome && !isDownbeat && (note.startBeat % 1.0 < 0.05)
                        )
                    }
                    line.write(bytes, 0, bytes.size)
                    cursorBeat = note.startBeat + note.durationBeats
                }
                line.drain()
            } catch (_: CancellationException) {
                // Normal stop request.
            } finally {
                runCatching { line.stop() }
                runCatching { line.close() }
                onActiveNoteIndex(null)
                onFinished()
            }
        }
    }

    private fun openOutputLine(): SourceDataLine? = runCatching {
        val format = AudioFormat(sampleRate.toFloat(), 16, 1, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        (AudioSystem.getLine(info) as SourceDataLine).apply {
            open(format, sampleRate)
            start()
        }
    }.getOrNull()

    private fun writeOneShot(bytes: ByteArray) {
        val line = openOutputLine() ?: return
        try {
            line.write(bytes, 0, bytes.size)
            line.drain()
        } finally {
            runCatching { line.stop() }
            runCatching { line.close() }
        }
    }

    private fun silenceBytes(seconds: Double): ByteArray {
        val sampleCount = (seconds * sampleRate).toInt().coerceAtLeast(1)
        return ByteArray(sampleCount * 2)
    }

    private fun synthesizeNoteBytes(
        frequencyHz: Double,
        durationSec: Double,
        timbre: SynthTimbre,
        volume: Double,
        clickOnAttack: Boolean = false,
        softClick: Boolean = false
    ): ByteArray {
        val totalSamples = (durationSec * sampleRate).toInt().coerceAtLeast(64)
        val buffer = ByteArray(totalSamples * 2)
        val harmonics = timbreProfile(timbre)
        val attackSamples = (attackSeconds(timbre) * sampleRate).toInt().coerceIn(20, totalSamples / 3)
        val releaseSamples = (0.06 * sampleRate).toInt().coerceIn(20, totalSamples / 2)
        val norm = harmonics.sum().coerceAtLeast(1.0)
        val twoPiFreq = 2.0 * PI * frequencyHz / sampleRate

        for (i in 0 until totalSamples) {
            val env = when {
                i < attackSamples -> i.toDouble() / attackSamples
                i > totalSamples - releaseSamples -> ((totalSamples - i).toDouble() / releaseSamples).coerceAtLeast(0.0)
                else -> if (timbre == SynthTimbre.PIANO) exp(-2.4 * i / sampleRate) else 0.92
            }

            val vib = if (timbre == SynthTimbre.SAX_ALTO || timbre == SynthTimbre.SAX_TENOR || timbre == SynthTimbre.FLUTE) {
                val t = i.toDouble() / sampleRate
                if (t > 0.14) 0.003 * sin(2.0 * PI * 5.2 * t) else 0.0
            } else 0.0

            var sum = 0.0
            for (h in harmonics.indices) {
                sum += harmonics[h] * sin(twoPiFreq * (1.0 + vib) * i * (h + 1))
            }
            var sample = (sum / norm) * env * volume

            if (clickOnAttack || softClick) {
                val clickLen = (0.018 * sampleRate).toInt()
                if (i < clickLen) {
                    val clickFreq = if (clickOnAttack) 1250.0 else 880.0
                    val clickGain = if (clickOnAttack) 0.24 else 0.13
                    sample += sin(2.0 * PI * clickFreq * i / sampleRate) * exp(-180.0 * i / sampleRate) * clickGain
                }
            }

            val pcm = (sample.coerceIn(-0.98, 0.98) * Short.MAX_VALUE).toInt()
            buffer[i * 2] = (pcm and 0xFF).toByte()
            buffer[i * 2 + 1] = ((pcm shr 8) and 0xFF).toByte()
        }
        return buffer
    }

    private fun attackSeconds(timbre: SynthTimbre): Double = when (timbre) {
        SynthTimbre.PIANO -> 0.008
        SynthTimbre.TRUMPET -> 0.025
        SynthTimbre.SAX_ALTO, SynthTimbre.SAX_TENOR -> 0.032
        SynthTimbre.CLARINET -> 0.035
        SynthTimbre.TROMBONE, SynthTimbre.HORN, SynthTimbre.TUBA -> 0.045
        SynthTimbre.FLUTE -> 0.05
    }

    private fun timbreProfile(timbre: SynthTimbre): DoubleArray = when (timbre) {
        SynthTimbre.SAX_ALTO -> doubleArrayOf(1.0, 0.72, 0.56, 0.34, 0.24, 0.14, 0.08)
        SynthTimbre.SAX_TENOR -> doubleArrayOf(1.0, 0.85, 0.45, 0.30, 0.18, 0.08)
        SynthTimbre.TRUMPET -> doubleArrayOf(1.0, 0.82, 0.68, 0.52, 0.38, 0.26, 0.16, 0.10)
        SynthTimbre.TROMBONE -> doubleArrayOf(1.0, 0.78, 0.48, 0.30, 0.18, 0.10)
        SynthTimbre.HORN -> doubleArrayOf(1.0, 0.62, 0.34, 0.16, 0.08)
        SynthTimbre.CLARINET -> doubleArrayOf(1.0, 0.08, 0.68, 0.06, 0.42, 0.04, 0.22)
        SynthTimbre.FLUTE -> doubleArrayOf(1.0, 0.22, 0.08, 0.03)
        SynthTimbre.TUBA -> doubleArrayOf(1.0, 0.68, 0.38, 0.22, 0.10)
        SynthTimbre.PIANO -> doubleArrayOf(1.0, 0.55, 0.30, 0.18, 0.10, 0.05)
    }
}
