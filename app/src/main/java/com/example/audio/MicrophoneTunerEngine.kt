package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.example.domain.NotePitchHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlin.math.abs

data class TunerReading(
    val isSignalDetected: Boolean = false,
    val frequencyHz: Double = 0.0,
    val concertMidi: Int = 0,
    val centsOff: Double = 0.0,
    val rmsLevel: Double = 0.0,
    val confidence: Double = 0.0
) {
    val isInTune: Boolean get() = isSignalDetected && abs(centsOff) <= 5.0
    val isClose: Boolean get() = isSignalDetected && abs(centsOff) <= 12.0
}

class MicrophoneTunerEngine(
    private val sampleRate: Int = 44100
) {
    private val detector = PitchDetector(sampleRate)

    @SuppressLint("MissingPermission")
    fun observePitch(
        referenceA4HzProvider: () -> Double,
        lockedConcertMidiProvider: () -> Int?
    ): Flow<TunerReading> = flow {
        val windowSize = 4096
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            Log.e("TunerEngine", "AudioRecord unsupported sample rate or format: $minBuf")
            emit(TunerReading())
            return@flow
        }
        val bufferSizeBytes = maxOf(minBuf * 2, windowSize * 2)
        val audioRecord = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSizeBytes
            )
        } catch (e: Exception) {
            Log.e("TunerEngine", "Failed to create AudioRecord", e)
            emit(TunerReading())
            return@flow
        }

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            Log.e("TunerEngine", "AudioRecord not initialized")
            audioRecord.release()
            emit(TunerReading())
            return@flow
        }

        val readBuffer = ShortArray(windowSize / 2)
        val analysisWindow = ShortArray(windowSize)
        val freqHistory = ArrayDeque<Double>(5)
        var silentFrames = 0

        try {
            audioRecord.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = audioRecord.read(readBuffer, 0, readBuffer.size)
                if (read <= 0) continue

                // Sliding 50% overlap buffer for responsive updates (~21 Hz refresh)
                System.arraycopy(analysisWindow, read, analysisWindow, 0, windowSize - read)
                System.arraycopy(readBuffer, 0, analysisWindow, windowSize - read, read)

                val result = detector.detect(analysisWindow, windowSize)
                val refA4 = referenceA4HzProvider()
                val lockedMidi = lockedConcertMidiProvider()

                if (result != null && result.confidence >= 0.62) {
                    silentFrames = 0
                    // Reset smoothing if jumping to a different note (> 4%)
                    if (freqHistory.isNotEmpty()) {
                        val prev = freqHistory.last()
                        if (abs(result.frequencyHz - prev) / prev > 0.04) {
                            freqHistory.clear()
                        }
                    }
                    freqHistory.addLast(result.frequencyHz)
                    if (freqHistory.size > 5) freqHistory.removeFirst()

                    val smoothedFreq = freqHistory.sorted()[freqHistory.size / 2]
                    val targetMidi = lockedMidi ?: NotePitchHelper.frequencyToClosestMidi(smoothedFreq, refA4)
                    val cents = NotePitchHelper.centsDeviation(smoothedFreq, targetMidi, refA4)
                        .coerceIn(-50.0, 50.0)

                    emit(
                        TunerReading(
                            isSignalDetected = true,
                            frequencyHz = smoothedFreq,
                            concertMidi = targetMidi,
                            centsOff = cents,
                            rmsLevel = (result.rms * 5.0).coerceIn(0.0, 1.0),
                            confidence = result.confidence
                        )
                    )
                } else {
                    silentFrames++
                    if (silentFrames > 6) {
                        freqHistory.clear()
                        emit(TunerReading(isSignalDetected = false, rmsLevel = 0.0))
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("TunerEngine", "AudioRecord loop error", e)
        } finally {
            try {
                audioRecord.stop()
            } catch (_: Exception) {
            }
            audioRecord.release()
        }
    }.flowOn(Dispatchers.IO)
}
