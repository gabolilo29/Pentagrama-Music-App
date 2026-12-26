package com.pentasax.desktop.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.Mixer
import javax.sound.sampled.TargetDataLine

data class DesktopTunerReading(
    val frequencyHz: Double? = null,
    val confidence: Double = 0.0,
    val rms: Double = 0.0,
    val errorMessage: String? = null
)

data class AudioInputDevice(
    val id: String,
    val name: String,
    val mixerInfo: Mixer.Info?
)

/**
 * Real-time desktop microphone capture via Java Sound API (`javax.sound.sampled.TargetDataLine`).
 */
class DesktopMicrophoneTuner(
    private val sampleRate: Int = 44100,
    private val windowSize: Int = 4096
) {

    fun listInputDevices(): List<AudioInputDevice> {
        val format = audioFormat()
        val lineInfo = DataLine.Info(TargetDataLine::class.java, format)
        val devices = mutableListOf(AudioInputDevice("default", "Micrófono predeterminado del sistema", null))
        AudioSystem.getMixerInfo().forEach { info ->
            val mixer = runCatching { AudioSystem.getMixer(info) }.getOrNull() ?: return@forEach
            if (mixer.isLineSupported(lineInfo)) {
                devices.add(AudioInputDevice(info.name, info.name, info))
            }
        }
        return devices
    }

    fun observePitch(selectedDevice: AudioInputDevice? = null): Flow<DesktopTunerReading> = flow {
        val format = audioFormat()
        val lineInfo = DataLine.Info(TargetDataLine::class.java, format)

        val line: TargetDataLine = try {
            val mixerInfo = selectedDevice?.mixerInfo
            if (mixerInfo != null) {
                val mixer = AudioSystem.getMixer(mixerInfo)
                mixer.getLine(lineInfo) as TargetDataLine
            } else {
                AudioSystem.getLine(lineInfo) as TargetDataLine
            }
        } catch (e: Exception) {
            emit(DesktopTunerReading(errorMessage = "No se encontró un micrófono compatible en este equipo."))
            return@flow
        }

        try {
            line.open(format, windowSize * 4)
            line.start()
        } catch (e: LineUnavailableException) {
            emit(DesktopTunerReading(errorMessage = "El micrófono está ocupado o no tiene permisos de acceso."))
            runCatching { line.close() }
            return@flow
        } catch (e: Exception) {
            emit(DesktopTunerReading(errorMessage = "No fue posible iniciar la captura de audio: ${e.message ?: "error desconocido"}"))
            runCatching { line.close() }
            return@flow
        }

        val byteBuffer = ByteArray(windowSize * 2)
        val floatBuffer = FloatArray(windowSize)
        val smoothingWindow = ArrayDeque<Double>(5)

        try {
            while (currentCoroutineContext().isActive) {
                val bytesRead = line.read(byteBuffer, 0, byteBuffer.size)
                if (bytesRead <= 0) {
                    delay(12)
                    continue
                }
                val sampleCount = bytesRead / 2
                for (i in 0 until sampleCount) {
                    val low = byteBuffer[i * 2].toInt() and 0xFF
                    val high = byteBuffer[i * 2 + 1].toInt()
                    val pcm = (high shl 8) or low
                    floatBuffer[i] = pcm / 32768f
                }

                val slice = if (sampleCount == floatBuffer.size) floatBuffer else floatBuffer.copyOf(sampleCount)
                val rms = PitchDetector.computeRms(slice, sampleCount)
                val result = PitchDetector.detectPitch(slice, sampleRate)

                if (result != null && result.confidence >= 0.62) {
                    if (smoothingWindow.size >= 5) smoothingWindow.removeFirst()
                    smoothingWindow.addLast(result.frequencyHz)
                    val sorted = smoothingWindow.sorted()
                    val medianFreq = sorted[sorted.size / 2]
                    emit(
                        DesktopTunerReading(
                            frequencyHz = medianFreq,
                            confidence = result.confidence,
                            rms = rms
                        )
                    )
                } else {
                    if (rms < 0.012) smoothingWindow.clear()
                    emit(DesktopTunerReading(frequencyHz = null, confidence = 0.0, rms = rms))
                }
            }
        } finally {
            runCatching { line.stop() }
            runCatching { line.close() }
        }
    }.flowOn(Dispatchers.IO)

    private fun audioFormat(): AudioFormat = AudioFormat(
        /* sampleRate = */ sampleRate.toFloat(),
        /* sampleSizeInBits = */ 16,
        /* channels = */ 1,
        /* signed = */ true,
        /* bigEndian = */ false
    )
}
