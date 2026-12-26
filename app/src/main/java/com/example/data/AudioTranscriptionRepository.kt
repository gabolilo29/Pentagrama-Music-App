package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.InstrumentSpec
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreNote
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class TranscribedScorePayload(
    val title: String,
    val composer: String,
    val tempoBpm: Int,
    val timeSigNumerator: Int,
    val timeSigDenominator: Int,
    val keyFifths: Int,
    val notes: List<ScoreNote>,
    val musicalSummary: String
)

private const val TAG = "AudioTranscriptionRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024 // Stay comfortably below 20MB limit

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Multimodal music transcription powered by Firebase AI Logic (Gemini):
 *  - Audio file / microphone clip -> Transcribed concert-pitch score JSON
 *  - Sheet music photo -> Digital transposed score JSON
 *  - Natural language description -> Playable brass/woodwind exercise or melody
 */
class AudioTranscriptionRepository {

    private val scoreSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Título descriptivo breve en español de la melodía o transcripción"),
            "composer" to Schema.string(description = "Nombre del compositor, intérprete o 'Transcripción Pentagrama'"),
            "tempoBpm" to Schema.integer(description = "Tempo estimado en negras por minuto entre 45 y 200"),
            "timeSigNumerator" to Schema.integer(description = "Numerador del compás (2, 3, 4, 6)"),
            "timeSigDenominator" to Schema.integer(description = "Denominador del compás (4 u 8)"),
            "keyFifths" to Schema.integer(description = "Armadura en círculo de quintas EN TONO DE CONCIERTO (-6 a 6)"),
            "musicalSummary" to Schema.string(description = "Breve nota en español sobre la tonalidad, carácter e instrumento"),
            "notes" to Schema.array(
                description = "Secuencia ordenada de notas y silencios en TONO DE CONCIERTO (concertMidi 0 = silencio)",
                items = Schema.obj(
                    properties = mapOf(
                        "concertMidi" to Schema.integer(description = "Número MIDI en tono de concierto (21-108), o 0 para silencio"),
                        "durationBeats" to Schema.double(description = "Duración en tiempos de negra (0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0)")
                    )
                )
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = scoreSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private suspend fun executeStructuredPrompt(prompt: Content): TranscribedScorePayload {
        val jsonText = runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("El modelo no devolvió ninguna transcripción. Intenta con un audio más claro.")
        }
        return parsePayload(jsonText)
    }

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        targetInstrument: InstrumentSpec,
        titleHint: String,
        bpmHint: Int?
    ): TranscribedScorePayload {
        if (audioBytes.isEmpty()) {
            throw IllegalArgumentException("El archivo de audio está vacío.")
        }
        if (audioBytes.size > MAX_INLINE_MEDIA_BYTES) {
            throw IllegalArgumentException("El audio supera el límite de 18 MB. Recorta el fragmento e inténtalo de nuevo.")
        }
        val safeMime = mimeType.ifBlank { "audio/mp4" }
        val bpmNote = bpmHint?.let { "Sugerencia de tempo del usuario: aproximadamente $it BPM." } ?: ""
        val titleNote = titleHint.trim().takeIf { it.isNotEmpty() }?.let { "Título sugerido: '$it'." } ?: ""

        val prompt = content {
            inlineData(audioBytes, safeMime)
            text(
                """
                Eres un transcriptor musical experto en instrumentos de viento metal y madera.
                Escucha cuidadosamente el audio adjunto y transcribe la línea melódica principal a una partitura estructurada.
                Instrumento objetivo del usuario: ${targetInstrument.displayName} (${targetInstrument.tuningLabel}).
                IMPORTANTE: Devuelve todas las notas en TONO DE CONCIERTO (MIDI estándar: C4 = 60, A4 = 69, Bb3 = 58, F3 = 53). La aplicación se encarga automáticamente de transponer la partitura escrita para ${targetInstrument.displayName}.
                Usa 0 en concertMidi para silencios. Usa duraciones rítmicas limpias y musicales en tiempos de negra (0.25, 0.5, 0.75, 1.0, 1.5, 2.0, 3.0, 4.0) y procura que estén dentro del rango confortable (${targetInstrument.minConcertMidi} a ${targetInstrument.maxConcertMidi} MIDI).
                $titleNote
                $bpmNote
                Responde únicamente con el JSON estructurado requerido.
                """.trimIndent()
            )
        }
        return executeStructuredPrompt(prompt)
    }

    suspend fun transcribeScoreImage(
        bitmap: Bitmap,
        targetInstrument: InstrumentSpec,
        titleHint: String
    ): TranscribedScorePayload {
        val titleNote = titleHint.trim().takeIf { it.isNotEmpty() }?.let { "Título sugerido: '$it'." } ?: ""
        val prompt = content {
            image(bitmap)
            text(
                """
                Eres un experto en lectura óptica de partituras musicales (OMR).
                Lee esta imagen de partitura y extrae fielmente la melodía principal, clave, armadura, compás y tempo.
                Ten en cuenta que la partitura mostrada podría estar escrita para ${targetInstrument.displayName} (${targetInstrument.tuningLabel}).
                IMPORTANTE: Convierte e informa TODAS las notas en TONO DE CONCIERTO (MIDI estándar: C4 = 60, A4 = 69).
                Usa concertMidi = 0 para silencios. Limita la transcripción a las primeras 96 notas si la página es muy larga.
                $titleNote
                Responde únicamente con el JSON estructurado requerido.
                """.trimIndent()
            )
        }
        return executeStructuredPrompt(prompt)
    }

    suspend fun generateFromDescription(
        description: String,
        targetInstrument: InstrumentSpec,
        bpmHint: Int?
    ): TranscribedScorePayload {
        val clean = description.trim()
        if (clean.isEmpty()) {
            throw IllegalArgumentException("Describe la melodía, escala o ejercicio que quieres crear.")
        }
        val bpmText = bpmHint?.let { "Tempo deseado: $it BPM." } ?: ""
        val prompt = content {
            text(
                """
                Eres un compositor y pedagogo especialista en trompeta, trombón y saxofón.
                Crea una partitura musical real, idiomática y agradable a partir de la siguiente solicitud:
                "$clean"
                Instrumento objetivo: ${targetInstrument.displayName} (${targetInstrument.tuningLabel}).
                Rango confortable en tono de concierto: MIDI ${targetInstrument.minConcertMidi} a ${targetInstrument.maxConcertMidi}.
                IMPORTANTE: Todas las notas del JSON deben estar en TONO DE CONCIERTO (MIDI estándar: C4 = 60). La app las transpone automáticamente para lectura en ${targetInstrument.tuningLabel}.
                Incluye entre 12 y 48 notas/silencios con frases claras y cadencia final. $bpmText
                Responde únicamente con el JSON estructurado requerido.
                """.trimIndent()
            )
        }
        return executeStructuredPrompt(prompt)
    }

    private fun parsePayload(jsonString: String): TranscribedScorePayload {
        val json = JSONObject(jsonString)
        val title = json.optString("title", "Transcripción").trim().ifBlank { "Transcripción" }.take(120)
        val composer = json.optString("composer", "Pentagrama").trim().ifBlank { "Pentagrama" }.take(100)
        val tempo = json.optInt("tempoBpm", 104).coerceIn(30, 260)
        val num = json.optInt("timeSigNumerator", 4).coerceIn(2, 12)
        val rawDen = json.optInt("timeSigDenominator", 4)
        val den = if (rawDen in listOf(2, 4, 8, 16)) rawDen else 4
        val fifths = json.optInt("keyFifths", 0).coerceIn(-6, 6)
        val summary = json.optString("musicalSummary", "").trim()

        val notesArray = json.optJSONArray("notes")
        val rawNotes = mutableListOf<ScoreNote>()
        if (notesArray != null) {
            val count = minOf(notesArray.length(), 512)
            for (i in 0 until count) {
                val obj = notesArray.optJSONObject(i) ?: continue
                val midi = obj.optInt("concertMidi", 0)
                val dur = obj.optDouble("durationBeats", 1.0).coerceIn(0.125, 8.0)
                rawNotes.add(
                    ScoreNote(
                        concertMidi = if (midi in 21..108) midi else 0,
                        durationBeats = dur
                    )
                )
            }
        }
        if (rawNotes.isEmpty()) {
            throw IllegalStateException("No se detectaron notas musicales claras en el contenido enviado.")
        }
        return TranscribedScorePayload(
            title = title,
            composer = composer,
            tempoBpm = tempo,
            timeSigNumerator = num,
            timeSigDenominator = den,
            keyFifths = fifths,
            notes = NotePitchHelper.normalizeStartBeats(rawNotes),
            musicalSummary = summary
        )
    }
}
