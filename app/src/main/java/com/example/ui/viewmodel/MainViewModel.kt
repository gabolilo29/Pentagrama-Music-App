package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.InstrumentSynthEngine
import com.example.data.AudioTranscriptionRepository
import com.example.data.ScoreRepository
import com.example.domain.InstrumentSpec
import com.example.domain.MusicalScore
import com.example.domain.NotePitchHelper
import com.example.domain.SampleScores
import com.example.domain.ScoreClef
import com.example.domain.ScoreNote
import com.example.domain.ScoreSource
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ScoresUiState {
    data object Loading : ScoresUiState
    data class Success(val scores: List<MusicalScore>) : ScoresUiState
    data class Error(val message: String) : ScoresUiState
}

sealed interface TranscriptionState {
    data object Idle : TranscriptionState
    data class Working(val statusMessage: String) : TranscriptionState
    data class Success(val scoreId: String, val summary: String) : TranscriptionState
    data class Error(val message: String) : TranscriptionState
}

class MainViewModel(
    private val scoreRepository: ScoreRepository,
    private val transcriptionRepository: AudioTranscriptionRepository,
    private val synthEngine: InstrumentSynthEngine,
    private val currentUserId: String
) : ViewModel() {

    val scoresState: StateFlow<ScoresUiState> = scoreRepository.observeScores(currentUserId)
        .map<List<MusicalScore>, ScoresUiState> { ScoresUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing scores", rootError)
            emit(ScoresUiState.Error(rootError.message ?: "No se pudieron cargar las partituras."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ScoresUiState.Loading
        )

    private val _selectedInstrument = MutableStateFlow(InstrumentSpec.SAX_ALTO_EB)
    val selectedInstrument: StateFlow<InstrumentSpec> = _selectedInstrument.asStateFlow()

    private val _referenceA4Hz = MutableStateFlow(440.0)
    val referenceA4Hz: StateFlow<Double> = _referenceA4Hz.asStateFlow()

    private val _transcriptionState = MutableStateFlow<TranscriptionState>(TranscriptionState.Idle)
    val transcriptionState: StateFlow<TranscriptionState> = _transcriptionState.asStateFlow()

    private val _activePlayNoteIndex = MutableStateFlow(-1)
    val activePlayNoteIndex: StateFlow<Int> = _activePlayNoteIndex.asStateFlow()

    private val _playingScoreId = MutableStateFlow<String?>(null)
    val playingScoreId: StateFlow<String?> = _playingScoreId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var playbackJob: Job? = null

    init {
        viewModelScope.launch {
            scoreRepository.observeTuningPreference(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Could not observe tuning preference", error)
                }
                .collect { pref ->
                    if (pref != null) {
                        _selectedInstrument.value = InstrumentSpec.fromKey(pref.defaultInstrumentKey)
                        _referenceA4Hz.value = pref.referenceA4Hz.coerceIn(415.0, 466.0)
                    }
                }
        }
    }

    fun selectDefaultInstrument(instrument: InstrumentSpec) {
        _selectedInstrument.value = instrument
        viewModelScope.launch {
            scoreRepository.saveTuningPreference(instrument, _referenceA4Hz.value)
        }
    }

    fun setReferenceA4Hz(freqHz: Double) {
        val clamped = freqHz.coerceIn(415.0, 466.0)
        _referenceA4Hz.value = clamped
        viewModelScope.launch {
            scoreRepository.saveTuningPreference(_selectedInstrument.value, clamped)
        }
    }

    fun clearTranscriptionState() {
        _transcriptionState.value = TranscriptionState.Idle
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun createStarterScore(template: SampleScores.StarterScoreTemplate, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = scoreRepository.createScore(
                title = template.title,
                composer = template.composer,
                instrument = template.instrument,
                tempoBpm = template.tempoBpm.toInt(),
                timeSigNumerator = template.timeSigNumerator.toInt(),
                timeSigDenominator = template.timeSigDenominator.toInt(),
                keyFifths = template.keyFifths.toInt(),
                clef = template.instrument.defaultClef,
                referenceA4Hz = _referenceA4Hz.value,
                notes = template.notes,
                source = ScoreSource.SAMPLE
            )
            result.onSuccess { id ->
                _snackbarEvents.tryEmit("Añadida «${template.title}» a tus partituras.")
                onCreated(id)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "No se pudo crear la partitura de ejemplo.")
            }
        }
    }

    fun createBlankScore(title: String, instrument: InstrumentSpec, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val baseMidi = when (instrument.defaultClef) {
                ScoreClef.BASS -> 53 // F3
                ScoreClef.TREBLE -> 60 // C4
            }
            val initialNotes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(baseMidi, 1.0),
                    ScoreNote(baseMidi + 2, 1.0),
                    ScoreNote(baseMidi + 4, 1.0),
                    ScoreNote(baseMidi + 5, 1.0)
                )
            )
            val result = scoreRepository.createScore(
                title = title.ifBlank { "Estudio en ${instrument.shortName}" },
                composer = "Partitura propia",
                instrument = instrument,
                tempoBpm = 100,
                timeSigNumerator = 4,
                timeSigDenominator = 4,
                keyFifths = 0,
                clef = instrument.defaultClef,
                referenceA4Hz = _referenceA4Hz.value,
                notes = initialNotes,
                source = ScoreSource.MANUAL
            )
            result.onSuccess { id ->
                onCreated(id)
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "No se pudo crear la partitura.")
            }
        }
    }

    fun transcribeAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        targetInstrument: InstrumentSpec,
        titleHint: String,
        bpmHint: Int?,
        durationSec: Double
    ) {
        viewModelScope.launch {
            _transcriptionState.value = TranscriptionState.Working("Analizando melodía, ritmo y tonalidad…")
            try {
                val payload = transcriptionRepository.transcribeAudio(
                    audioBytes = audioBytes,
                    mimeType = mimeType,
                    targetInstrument = targetInstrument,
                    titleHint = titleHint,
                    bpmHint = bpmHint
                )
                _transcriptionState.value = TranscriptionState.Working("Guardando partitura transpuesta…")
                val saved = scoreRepository.createScore(
                    title = payload.title,
                    composer = payload.composer,
                    instrument = targetInstrument,
                    tempoBpm = payload.tempoBpm,
                    timeSigNumerator = payload.timeSigNumerator,
                    timeSigDenominator = payload.timeSigDenominator,
                    keyFifths = payload.keyFifths,
                    clef = targetInstrument.defaultClef,
                    referenceA4Hz = _referenceA4Hz.value,
                    notes = payload.notes,
                    source = ScoreSource.AUDIO_TRANSCRIPTION,
                    audioDurationSec = durationSec
                )
                saved.onSuccess { id ->
                    _transcriptionState.value = TranscriptionState.Success(id, payload.musicalSummary)
                }.onFailure { err ->
                    _transcriptionState.value = TranscriptionState.Error(
                        err.message ?: "Se transcribió el audio pero no pudo guardarse."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _transcriptionState.value = TranscriptionState.Error(
                    e.localizedMessage ?: "No se pudo transcribir el audio. Verifica tu conexión e inténtalo de nuevo."
                )
            }
        }
    }

    fun transcribeScoreBitmap(
        bitmap: Bitmap,
        targetInstrument: InstrumentSpec,
        titleHint: String
    ) {
        viewModelScope.launch {
            _transcriptionState.value = TranscriptionState.Working("Leyendo notas y armadura de la imagen…")
            try {
                val payload = transcriptionRepository.transcribeScoreImage(
                    bitmap = bitmap,
                    targetInstrument = targetInstrument,
                    titleHint = titleHint
                )
                val saved = scoreRepository.createScore(
                    title = payload.title,
                    composer = payload.composer,
                    instrument = targetInstrument,
                    tempoBpm = payload.tempoBpm,
                    timeSigNumerator = payload.timeSigNumerator,
                    timeSigDenominator = payload.timeSigDenominator,
                    keyFifths = payload.keyFifths,
                    clef = targetInstrument.defaultClef,
                    referenceA4Hz = _referenceA4Hz.value,
                    notes = payload.notes,
                    source = ScoreSource.AUDIO_TRANSCRIPTION
                )
                saved.onSuccess { id ->
                    _transcriptionState.value = TranscriptionState.Success(id, payload.musicalSummary)
                }.onFailure { err ->
                    _transcriptionState.value = TranscriptionState.Error(
                        err.message ?: "No se pudo guardar la partitura digitalizada."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image OMR failed", e)
                _transcriptionState.value = TranscriptionState.Error(
                    e.localizedMessage ?: "No se pudo leer la foto de la partitura."
                )
            }
        }
    }

    fun composeFromDescription(
        description: String,
        targetInstrument: InstrumentSpec,
        bpmHint: Int?
    ) {
        viewModelScope.launch {
            _transcriptionState.value = TranscriptionState.Working("Componiendo frase para ${targetInstrument.shortName}…")
            try {
                val payload = transcriptionRepository.generateFromDescription(
                    description = description,
                    targetInstrument = targetInstrument,
                    bpmHint = bpmHint
                )
                val saved = scoreRepository.createScore(
                    title = payload.title,
                    composer = payload.composer,
                    instrument = targetInstrument,
                    tempoBpm = payload.tempoBpm,
                    timeSigNumerator = payload.timeSigNumerator,
                    timeSigDenominator = payload.timeSigDenominator,
                    keyFifths = payload.keyFifths,
                    clef = targetInstrument.defaultClef,
                    referenceA4Hz = _referenceA4Hz.value,
                    notes = payload.notes,
                    source = ScoreSource.MANUAL
                )
                saved.onSuccess { id ->
                    _transcriptionState.value = TranscriptionState.Success(id, payload.musicalSummary)
                }.onFailure { err ->
                    _transcriptionState.value = TranscriptionState.Error(
                        err.message ?: "No se pudo guardar la partitura generada."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Composition failed", e)
                _transcriptionState.value = TranscriptionState.Error(
                    e.localizedMessage ?: "No se pudo crear la melodía solicitada."
                )
            }
        }
    }

    fun saveScoreEdits(
        scoreId: String,
        title: String,
        composer: String,
        instrument: InstrumentSpec,
        tempoBpm: Int,
        keyFifths: Int,
        notes: List<ScoreNote>
    ) {
        viewModelScope.launch {
            val normalized = NotePitchHelper.normalizeStartBeats(notes)
            val result = scoreRepository.updateScore(
                scoreId = scoreId,
                title = title,
                composer = composer,
                instrument = instrument,
                tempoBpm = tempoBpm,
                keyFifths = keyFifths,
                clef = instrument.defaultClef,
                notes = normalized
            )
            result.onSuccess {
                _snackbarEvents.tryEmit("Cambios guardados en la nube.")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "Error al guardar los cambios.")
            }
        }
    }

    fun deleteScore(scoreId: String) {
        if (_playingScoreId.value == scoreId) stopPlayback()
        viewModelScope.launch {
            val result = scoreRepository.deleteScore(scoreId)
            result.onSuccess {
                _snackbarEvents.tryEmit("Partitura eliminada.")
            }.onFailure { err ->
                _snackbarEvents.tryEmit(err.message ?: "No se pudo eliminar la partitura.")
            }
        }
    }

    fun playScore(
        scoreId: String,
        notes: List<ScoreNote>,
        tempoBpm: Int,
        instrument: InstrumentSpec,
        timeSigNumerator: Int,
        metronomeEnabled: Boolean,
        loop: Boolean
    ) {
        stopPlayback()
        _playingScoreId.value = scoreId
        playbackJob = viewModelScope.launch {
            try {
                do {
                    synthEngine.playScore(
                        notes = notes,
                        tempoBpm = tempoBpm,
                        timbre = instrument.timbre,
                        referenceA4Hz = _referenceA4Hz.value,
                        metronomeEnabled = metronomeEnabled,
                        beatsPerMeasure = timeSigNumerator,
                        onActiveNoteIndex = { idx -> _activePlayNoteIndex.value = idx }
                    )
                } while (loop && playbackJob?.isActive == true)
            } finally {
                _activePlayNoteIndex.value = -1
                _playingScoreId.value = null
            }
        }
    }

    fun previewNote(concertMidi: Int, instrument: InstrumentSpec, durationSec: Double = 0.55) {
        viewModelScope.launch {
            synthEngine.playSingleNote(
                concertMidi = concertMidi,
                timbre = instrument.timbre,
                referenceA4Hz = _referenceA4Hz.value,
                durationSec = durationSec
            )
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _activePlayNoteIndex.value = -1
        _playingScoreId.value = null
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
