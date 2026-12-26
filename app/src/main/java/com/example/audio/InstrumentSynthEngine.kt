package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreNote
import com.example.domain.SynthTimbre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight additive-synthesis AudioTrack engine that gives Trumpet, Trombone, Saxophones,
 * Horn, Clarinet, Flute, Tuba, and Piano distinctive warm musical timbres for:
 *  - Playing full transcribed sheet music (Partitura -> Audio)
 *  - Previewing individual notes
 *  - Sustaining continuous tuner reference drones
 */
class InstrumentSynthEngine(private val sampleRate: Int = 22050) {

    private data class HarmonicsProfile(
        val amps: DoubleArray,
        val attackSec: Double,
        val releaseSec: Double,
        val vibratoHz: Double,
        val vibratoDepth: Double
    )

    private fun profileFor(timbre: SynthTimbre): HarmonicsProfile = when (timbre) {
        SynthTimbre.TRUMPET -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.72, 0.56, 0.36, 0.24, 0.14, 0.07),
            attackSec = 0.032, releaseSec = 0.065, vibratoHz = 5.2, vibratoDepth = 0.0025
        )
        SynthTimbre.TROMBONE -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.85, 0.60, 0.38, 0.20, 0.10),
            attackSec = 0.055, releaseSec = 0.085, vibratoHz = 4.6, vibratoDepth = 0.002
        )
        SynthTimbre.SAX_ALTO -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.55, 0.42, 0.26, 0.18, 0.12, 0.05),
            attackSec = 0.045, releaseSec = 0.075, vibratoHz = 5.5, vibratoDepth = 0.004
        )
        SynthTimbre.SAX_TENOR -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.62, 0.48, 0.28, 0.16, 0.08),
            attackSec = 0.052, releaseSec = 0.085, vibratoHz = 5.0, vibratoDepth = 0.0038
        )
        SynthTimbre.HORN -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.68, 0.35, 0.16, 0.06),
            attackSec = 0.065, releaseSec = 0.095, vibratoHz = 4.5, vibratoDepth = 0.002
        )
        SynthTimbre.CLARINET -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.12, 0.64, 0.08, 0.32, 0.04, 0.14), // Odd harmonics dominant
            attackSec = 0.040, releaseSec = 0.070, vibratoHz = 4.8, vibratoDepth = 0.002
        )
        SynthTimbre.FLUTE -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.28, 0.09, 0.03),
            attackSec = 0.060, releaseSec = 0.080, vibratoHz = 5.4, vibratoDepth = 0.0035
        )
        SynthTimbre.TUBA -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.78, 0.44, 0.20, 0.09),
            attackSec = 0.070, releaseSec = 0.110, vibratoHz = 4.0, vibratoDepth = 0.0015
        )
        SynthTimbre.PIANO -> HarmonicsProfile(
            amps = doubleArrayOf(1.0, 0.42, 0.20, 0.10, 0.04),
            attackSec = 0.008, releaseSec = 0.120, vibratoHz = 0.0, vibratoDepth = 0.0
        )
    }

    private fun renderTone(
        freqHz: Double,
        durationSec: Double,
        profile: HarmonicsProfile,
        gain: Double = 0.42,
        isPianoDecay: Boolean = false
    ): ShortArray {
        val sampleCount = (durationSec * sampleRate).toInt().coerceAtLeast(1)
        val out = ShortArray(sampleCount)
        val norm = profile.amps.sum().coerceAtLeast(1.0)
        val attackSamples = (profile.attackSec * sampleRate).toInt().coerceAtLeast(1)
        val releaseSamples = (profile.releaseSec * sampleRate).toInt().coerceAtLeast(1)

        var phase = 0.0
        val twoPiOverSr = 2.0 * PI / sampleRate
        val nyquistGuard = sampleRate * 0.44

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / sampleRate
            val vib = if (profile.vibratoHz > 0.0) {
                1.0 + profile.vibratoDepth * sin(2.0 * PI * profile.vibratoHz * t)
            } else 1.0
            phase += twoPiOverSr * freqHz * vib

            var sample = 0.0
            for (h in profile.amps.indices) {
                val hFreq = freqHz * (h + 1)
                if (hFreq >= nyquistGuard) break
                sample += profile.amps[h] * sin(phase * (h + 1))
            }
            sample /= norm

            val env = when {
                i < attackSamples -> i.toDouble() / attackSamples
                i > sampleCount - releaseSamples -> ((sampleCount - i).toDouble() / releaseSamples).coerceAtLeast(0.0)
                isPianoDecay -> kotlin.math.exp(-2.8 * (t - profile.attackSec).coerceAtLeast(0.0))
                else -> 1.0
            }
            val value = (sample * env * gain * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = value.toShort()
        }
        return out
    }

    private fun renderSilence(durationSec: Double): ShortArray =
        ShortArray((durationSec * sampleRate).toInt().coerceAtLeast(1))

    private fun renderMetronomeClick(accent: Boolean): ShortArray {
        val count = (0.025 * sampleRate).toInt()
        val out = ShortArray(count)
        val freq = if (accent) 1320.0 else 920.0
        for (i in 0 until count) {
            val env = kotlin.math.exp(-i / (count * 0.25))
            out[i] = (sin(2.0 * PI * freq * i / sampleRate) * env * 0.22 * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    private fun createTrack(bufferBytes: Int): AudioTrack {
        val minSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minSize, bufferBytes))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    suspend fun playSingleNote(
        concertMidi: Int,
        timbre: SynthTimbre,
        referenceA4Hz: Double = 440.0,
        durationSec: Double = 0.65
    ) = withContext(Dispatchers.IO) {
        if (concertMidi <= 0) return@withContext
        val freq = NotePitchHelper.midiToFrequency(concertMidi.toDouble(), referenceA4Hz)
        val pcm = renderTone(freq, durationSec, profileFor(timbre), gain = 0.45, isPianoDecay = timbre == SynthTimbre.PIANO)
        val track = createTrack(pcm.size * 2)
        try {
            track.play()
            track.write(pcm, 0, pcm.size)
            // Wait for audio buffer drain
            kotlinx.coroutines.delay((durationSec * 1000).toLong() + 40L)
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            track.release()
        }
    }

    suspend fun playDrone(
        concertMidi: Int,
        timbre: SynthTimbre,
        referenceA4Hz: Double = 440.0
    ) = withContext(Dispatchers.IO) {
        val freq = NotePitchHelper.midiToFrequency(concertMidi.toDouble(), referenceA4Hz)
        val profile = profileFor(timbre)
        val cycleCount = ((sampleRate / freq) * 24).toInt().coerceAtLeast(1024)
        val norm = profile.amps.sum().coerceAtLeast(1.0)
        val chunk = ShortArray(cycleCount)
        var phase = 0.0
        val twoPiOverSr = 2.0 * PI / sampleRate
        val nyquistGuard = sampleRate * 0.44
        val fadeSamples = (0.04 * sampleRate).toInt().coerceAtMost(cycleCount)
        var first = true

        val track = createTrack(chunk.size * 2)
        try {
            track.play()
            while (currentCoroutineContext().isActive) {
                for (i in 0 until cycleCount) {
                    phase += twoPiOverSr * freq
                    var sample = 0.0
                    for (h in profile.amps.indices) {
                        val hFreq = freq * (h + 1)
                        if (hFreq >= nyquistGuard) break
                        sample += profile.amps[h] * sin(phase * (h + 1))
                    }
                    sample /= norm
                    val env = if (first && i < fadeSamples) i.toDouble() / fadeSamples else 1.0
                    chunk[i] = (sample * env * 0.36 * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
                first = false
                track.write(chunk, 0, chunk.size)
            }
        } finally {
            try {
                track.stop()
            } catch (_: Exception) {
            }
            track.release()
        }
    }

    suspend fun playScore(
        notes: List<ScoreNote>,
        tempoBpm: Int,
        timbre: SynthTimbre,
        referenceA4Hz: Double,
        metronomeEnabled: Boolean,
        beatsPerMeasure: Int,
        onActiveNoteIndex: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (notes.isEmpty()) return@withContext
        val secPerBeat = 60.0 / tempoBpm.coerceIn(30, 260)
        val profile = profileFor(timbre)
        val track = createTrack(sampleRate * 2)
        val clickAccent = renderMetronomeClick(accent = true)
        val clickSoft = renderMetronomeClick(accent = false)

        try {
            track.play()
            for ((idx, note) in notes.withIndex()) {
                if (!currentCoroutineContext().isActive) break
                onActiveNoteIndex(idx)
                val durSec = (note.durationBeats * secPerBeat).coerceAtLeast(0.08)
                val pcm = if (note.isRest) {
                    renderSilence(durSec)
                } else {
                    val freq = NotePitchHelper.midiToFrequency(note.concertMidi.toDouble(), referenceA4Hz)
                    renderTone(freq, durSec, profile, gain = 0.42, isPianoDecay = timbre == SynthTimbre.PIANO)
                }
                if (metronomeEnabled) {
                    val beatNum = note.startBeat.toInt()
                    val isWholeBeat = kotlin.math.abs(note.startBeat - beatNum) < 0.08
                    if (isWholeBeat) {
                        val click = if (beatNum % beatsPerMeasure.coerceAtLeast(1) == 0) clickAccent else clickSoft
                        val mixLen = minOf(click.size, pcm.size)
                        for (i in 0 until mixLen) {
                            pcm[i] = (pcm[i].toInt() + click[i].toInt())
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                .toShort()
                        }
                    }
                }
                track.write(pcm, 0, pcm.size)
            }
            // Allow final buffer tail to finish gracefully
            kotlinx.coroutines.delay(140L)
        } finally {
            onActiveNoteIndex(-1)
            try {
                track.stop()
            } catch (_: Exception) {
            }
            track.release()
        }
    }
}
