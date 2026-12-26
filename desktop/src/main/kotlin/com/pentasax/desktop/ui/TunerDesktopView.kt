package com.pentasax.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pentasax.desktop.audio.AudioInputDevice
import com.pentasax.desktop.audio.DesktopMicrophoneTuner
import com.pentasax.desktop.audio.DesktopSynthEngine
import com.pentasax.desktop.domain.InstrumentSpec
import com.pentasax.desktop.domain.NotePitchHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun TunerDesktopView(
    synthEngine: DesktopSynthEngine,
    selectedInstrument: InstrumentSpec,
    onSelectInstrument: (InstrumentSpec) -> Unit
) {
    val micTuner = remember { DesktopMicrophoneTuner() }
    val devices = remember { micTuner.listInputDevices() }
    var selectedDevice by remember { mutableStateOf(devices.firstOrNull()) }
    var deviceMenuOpen by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var listenJob by remember { mutableStateOf<Job?>(null) }
    var isListening by remember { mutableStateOf(false) }
    var showWrittenPitch by remember { mutableStateOf(true) }
    var referenceA4Hz by remember { mutableDoubleStateOf(440.0) }
    var activeDroneMidi by remember { mutableStateOf<Int?>(null) }

    var detectedFreq by remember { mutableStateOf<Double?>(null) }
    var signalRms by remember { mutableStateOf(0.0) }
    var micError by remember { mutableStateOf<String?>(null) }
    val centsHistory = remember { mutableStateListOf<Float>() }

    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        isListening = false
        detectedFreq = null
        signalRms = 0.0
    }

    fun startListening() {
        stopListening()
        micError = null
        isListening = true
        listenJob = scope.launch {
            micTuner.observePitch(selectedDevice).collect { reading ->
                if (reading.errorMessage != null) {
                    micError = reading.errorMessage
                    stopListening()
                } else {
                    signalRms = reading.rms
                    detectedFreq = reading.frequencyHz
                    reading.frequencyHz?.let { freq ->
                        val midi = NotePitchHelper.frequencyToClosestMidi(freq, referenceA4Hz)
                        val cents = NotePitchHelper.centsDeviation(freq, midi, referenceA4Hz).toFloat().coerceIn(-50f, 50f)
                        if (centsHistory.size >= 56) centsHistory.removeAt(0)
                        centsHistory.add(cents)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopListening()
            synthEngine.stopDrone()
        }
    }

    val closestConcertMidi = detectedFreq?.let { NotePitchHelper.frequencyToClosestMidi(it, referenceA4Hz) }
    val centsDeviation = if (detectedFreq != null && closestConcertMidi != null) {
        NotePitchHelper.centsDeviation(detectedFreq!!, closestConcertMidi, referenceA4Hz).toFloat()
    } else 0f
    val displayMidi = closestConcertMidi?.let {
        if (showWrittenPitch) selectedInstrument.concertToWrittenMidi(it) else it
    }
    val inTune = detectedFreq != null && abs(centsDeviation) <= 5f
    val statusText = when {
        micError != null -> micError!!
        !isListening -> "Presiona Iniciar afinador para activar el micrófono"
        detectedFreq == null -> "Toca una nota sostenida frente al micrófono…"
        inTune -> "Afinado perfecto"
        centsDeviation < -5f -> "Bajo · Sube la afinación o mete la boquilla/bomba"
        else -> "Alto · Baja la afinación o saca la boquilla/bomba"
    }
    val statusColor = when {
        micError != null -> TuneRed
        detectedFreq == null -> MaterialTheme.colorScheme.onSurfaceVariant
        inTune -> TuneGreen
        abs(centsDeviation) <= 15f -> TuneAmber
        else -> TuneRed
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Afinador Cromático en Vivo",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Instrumento activo: ${selectedInstrument.displayName} (${selectedInstrument.tuningLabel})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { if (isListening) stopListening() else startListening() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isListening) TuneRed else MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(if (isListening) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (isListening) "Detener micrófono" else "Iniciar afinador")
            }
        }

        // Instrument chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InstrumentSpec.entries.forEach { inst ->
                FilterChip(
                    selected = inst == selectedInstrument,
                    onClick = {
                        onSelectInstrument(inst)
                        if (activeDroneMidi != null) {
                            activeDroneMidi = null
                            synthEngine.stopDrone()
                        }
                    },
                    label = { Text(inst.shortName) }
                )
            }
        }

        // Main tuner card + calibration card side by side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Card(
                modifier = Modifier.weight(1.4f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DesktopTunerGaugeCanvas(cents = centsDeviation, isActive = detectedFreq != null)

                    Text(
                        text = displayMidi?.let { NotePitchHelper.latinName(it, useFlats = true, includeOctave = true) } ?: "--",
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (inTune) TuneGreen else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (detectedFreq != null && displayMidi != null) {
                            val eng = NotePitchHelper.englishName(displayMidi, useFlats = true)
                            val sign = if (centsDeviation >= 0) "+" else ""
                            "${eng}  ·  ${String.format(Locale.US, "%.1f", detectedFreq)} Hz  ·  ${sign}${String.format(Locale.US, "%.1f", centsDeviation)} ¢"
                        } else {
                            "La4 = ${referenceA4Hz.roundToInt()} Hz"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )

                    Spacer(Modifier.height(4.dp))
                    // Mini stability curve
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(8.dp)
                    ) {
                        val lineColor = MaterialTheme.colorScheme.outline
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val midY = size.height / 2f
                            drawLine(
                                color = TuneGreen.copy(alpha = 0.55f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.5.dp.toPx()
                            )
                            if (centsHistory.size >= 2) {
                                val stepX = size.width / (centsHistory.size - 1).coerceAtLeast(1)
                                val path = Path()
                                centsHistory.forEachIndexed { i, c ->
                                    val x = i * stepX
                                    val y = midY - (c / 50f) * (size.height / 2f - 4f)
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path,
                                    color = BrassGold,
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                                )
                            } else {
                                drawLine(
                                    color = lineColor.copy(alpha = 0.4f),
                                    start = Offset(0f, midY + 12f),
                                    end = Offset(size.width, midY + 12f),
                                    strokeWidth = 1f
                                )
                            }
                        }
                    }

                    // Input RMS level bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        val level = (signalRms * 5.0).toFloat().coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(level)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (level > 0.85f) TuneRed else TuneGreen)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Configuración de entrada", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        Box {
                            OutlinedButton(
                                onClick = { deviceMenuOpen = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(selectedDevice?.name ?: "Micrófono predeterminado", maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = deviceMenuOpen,
                                onDismissRequest = { deviceMenuOpen = false }
                            ) {
                                devices.forEach { dev ->
                                    DropdownMenuItem(
                                        text = { Text(dev.name) },
                                        onClick = {
                                            selectedDevice = dev
                                            deviceMenuOpen = false
                                            if (isListening) startListening()
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Mostrar nota escrita", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    if (showWrittenPitch) "Transpuesto para ${selectedInstrument.shortName}" else "Tono de concierto (Do)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = showWrittenPitch, onCheckedChange = { showWrittenPitch = it })
                        }

                        Column {
                            Text(
                                "Calibración La4: ${referenceA4Hz.roundToInt()} Hz",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Slider(
                                value = referenceA4Hz.toFloat(),
                                onValueChange = { referenceA4Hz = it.roundToInt().toDouble() },
                                valueRange = 432f..446f
                            )
                        }
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Tonos guía (Drone)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            selectedInstrument.tipEs,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            selectedInstrument.tuningConcertMidis.forEach { concertMidi ->
                                val written = selectedInstrument.concertToWrittenMidi(concertMidi)
                                val label = NotePitchHelper.latinName(written, useFlats = true)
                                val active = activeDroneMidi == concertMidi
                                OutlinedButton(
                                    onClick = {
                                        if (active) {
                                            activeDroneMidi = null
                                            synthEngine.stopDrone()
                                        } else {
                                            activeDroneMidi = concertMidi
                                            synthEngine.startDrone(concertMidi, selectedInstrument.timbre, referenceA4Hz)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (active) Icons.Default.Stop else Icons.Default.MusicNote,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
