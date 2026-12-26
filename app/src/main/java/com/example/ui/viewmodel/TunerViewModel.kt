package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.InstrumentSynthEngine
import com.example.audio.MicrophoneTunerEngine
import com.example.audio.TunerReading
import com.example.domain.InstrumentSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TunerViewModel(
    private val tunerEngine: MicrophoneTunerEngine,
    private val synthEngine: InstrumentSynthEngine
) : ViewModel() {

    private val _selectedInstrument = MutableStateFlow(InstrumentSpec.SAX_ALTO_EB)
    val selectedInstrument: StateFlow<InstrumentSpec> = _selectedInstrument.asStateFlow()

    private val _referenceA4Hz = MutableStateFlow(440.0)
    val referenceA4Hz: StateFlow<Double> = _referenceA4Hz.asStateFlow()

    private val _lockedConcertMidi = MutableStateFlow<Int?>(null)
    val lockedConcertMidi: StateFlow<Int?> = _lockedConcertMidi.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _reading = MutableStateFlow(TunerReading())
    val reading: StateFlow<TunerReading> = _reading.asStateFlow()

    private val _centsHistory = MutableStateFlow<List<Float>>(emptyList())
    val centsHistory: StateFlow<List<Float>> = _centsHistory.asStateFlow()

    private val _droneConcertMidi = MutableStateFlow<Int?>(null)
    val droneConcertMidi: StateFlow<Int?> = _droneConcertMidi.asStateFlow()

    private val _showWrittenPitch = MutableStateFlow(true)
    val showWrittenPitch: StateFlow<Boolean> = _showWrittenPitch.asStateFlow()

    private var tunerJob: Job? = null
    private var droneJob: Job? = null

    fun selectInstrument(instrument: InstrumentSpec) {
        _selectedInstrument.value = instrument
        // If a locked note was set, switch to the instrument's primary tuning note
        if (_lockedConcertMidi.value != null) {
            _lockedConcertMidi.value = instrument.tuningConcertMidis.firstOrNull()
        }
        // If drone is playing, restart drone with new instrument's timbre
        _droneConcertMidi.value?.let { midi ->
            startDrone(midi)
        }
    }

    fun setReferenceA4Hz(hz: Double) {
        _referenceA4Hz.value = hz.coerceIn(415.0, 466.0)
        _droneConcertMidi.value?.let { midi ->
            startDrone(midi)
        }
    }

    fun toggleWrittenPitchDisplay(showWritten: Boolean) {
        _showWrittenPitch.value = showWritten
    }

    fun toggleLockNote(concertMidi: Int?) {
        _lockedConcertMidi.value = if (_lockedConcertMidi.value == concertMidi) null else concertMidi
    }

    fun startListening() {
        if (_isListening.value) return
        _isListening.value = true
        tunerJob?.cancel()
        tunerJob = viewModelScope.launch {
            tunerEngine.observePitch(
                referenceA4HzProvider = { _referenceA4Hz.value },
                lockedConcertMidiProvider = { _lockedConcertMidi.value }
            ).collect { sample ->
                _reading.value = sample
                if (sample.isSignalDetected) {
                    val current = _centsHistory.value.toMutableList()
                    current.add(sample.centsOff.toFloat())
                    if (current.size > 48) current.removeAt(0)
                    _centsHistory.value = current
                }
            }
        }
    }

    fun stopListening() {
        tunerJob?.cancel()
        tunerJob = null
        _isListening.value = false
        _reading.value = TunerReading()
    }

    fun toggleDrone(concertMidi: Int) {
        if (_droneConcertMidi.value == concertMidi) {
            stopDrone()
        } else {
            startDrone(concertMidi)
        }
    }

    private fun startDrone(concertMidi: Int) {
        droneJob?.cancel()
        _droneConcertMidi.value = concertMidi
        val timbre = _selectedInstrument.value.timbre
        val refA4 = _referenceA4Hz.value
        droneJob = viewModelScope.launch {
            synthEngine.playDrone(concertMidi, timbre, refA4)
        }
    }

    fun stopDrone() {
        droneJob?.cancel()
        droneJob = null
        _droneConcertMidi.value = null
    }

    override fun onCleared() {
        super.onCleared()
        stopListening()
        stopDrone()
    }
}
