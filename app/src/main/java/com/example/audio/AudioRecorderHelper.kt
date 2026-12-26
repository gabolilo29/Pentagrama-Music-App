package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Records M4A/AAC microphone clips ready for Firebase AI Logic audio transcription
 * (keeps files compact, well under the 20MB inline multimodal limit).
 */
class AudioRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    val isRecording: Boolean get() = recorder != null

    fun startRecording(): File? {
        stopRecording()
        val file = File(context.cacheDir, "transcription_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioEncodingBitRate(64000)
            mr.setAudioSamplingRate(22050)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            outputFile = file
            file
        } catch (e: Exception) {
            Log.e("AudioRecorder", "Failed to start recording", e)
            try {
                mr.release()
            } catch (_: Exception) {
            }
            file.delete()
            null
        }
    }

    fun getMaxAmplitudeNormalized(): Float {
        val amp = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: Exception) {
            0
        }
        return (amp / 22000f).coerceIn(0f, 1f)
    }

    fun stopRecording(): File? {
        val mr = recorder ?: return null
        val file = outputFile
        recorder = null
        outputFile = null
        return try {
            mr.stop()
            mr.release()
            file?.takeIf { it.exists() && it.length() > 100L }
        } catch (e: Exception) {
            Log.e("AudioRecorder", "Failed to stop recording cleanly", e)
            try {
                mr.release()
            } catch (_: Exception) {
            }
            file?.delete()
            null
        }
    }
}
