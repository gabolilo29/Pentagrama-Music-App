package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.audio.TunerReading
import com.example.domain.InstrumentSpec
import com.example.domain.NotePitchHelper
import com.example.ui.components.TunerGaugeCanvas
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.TuningAmber
import com.example.ui.theme.TuningCrimson
import com.example.ui.theme.TuningEmerald
import com.example.ui.theme.TuningEmeraldDark
import java.util.Locale
import kotlin.math.abs

@Composable
fun TunerScreen(
    selectedInstrument: InstrumentSpec,
    referenceA4Hz: Double,
    isListening: Boolean,
    reading: TunerReading,
    centsHistory: List<Float>,
    lockedConcertMidi: Int?,
    droneConcertMidi: Int?,
    showWrittenPitch: Boolean,
    onSelectInstrument: (InstrumentSpec) -> Unit,
    onChangeReferenceA4: (Double) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onToggleWrittenPitch: (Boolean) -> Unit,
    onToggleLockNote: (Int?) -> Unit,
    onToggleDrone: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val emerald = if (isDark) TuningEmeraldDark else TuningEmerald

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) onStartListening()
    }

    DisposableEffect(Unit) {
        onDispose {
            onStopListening()
        }
    }

    val displayConcertMidi = when {
        lockedConcertMidi != null -> lockedConcertMidi
        reading.isSignalDetected -> reading.concertMidi
        else -> 0
    }
    val displayWrittenMidi = if (displayConcertMidi > 0) {
        selectedInstrument.concertToWrittenMidi(displayConcertMidi)
    } else 0
    val primaryMidi = if (showWrittenPitch) displayWrittenMidi else displayConcertMidi
    val secondaryMidi = if (showWrittenPitch) displayConcertMidi else displayWrittenMidi

    val statusText = when {
        !isListening -> "En espera"
        !reading.isSignalDetected -> "Toca una nota…"
        abs(reading.centsOff) <= 5.0 -> "AFINADO"
        reading.centsOff < -5.0 -> "BAJO · Ajusta hacia adentro"
        else -> "ALTO · Saca la bomba / boquilla"
    }
    val statusColor by animateColorAsState(
        targetValue = when {
            !isListening || !reading.isSignalDetected -> MaterialTheme.colorScheme.onSurfaceVariant
            abs(reading.centsOff) <= 5.0 -> emerald
            abs(reading.centsOff) <= 14.0 -> TuningAmber
            else -> TuningCrimson
        },
        label = "tuner_badge_color"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "AFINACIÓN EN TIEMPO REAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Afinador",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                // Mic toggle button
                Surface(
                    onClick = {
                        if (isListening) {
                            onStopListening()
                        } else if (hasMicPermission) {
                            onStartListening()
                        } else {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = CircleShape,
                    color = if (isListening) emerald else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("tuner_mic_toggle_button")
                ) {
                    Box(
                        modifier = Modifier.size(54.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = if (isListening) "Pausar micrófono" else "Activar micrófono",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Instrument selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InstrumentSpec.entries.forEach { spec ->
                    FilterChip(
                        selected = spec == selectedInstrument,
                        onClick = { onSelectInstrument(spec) },
                        label = { Text(spec.shortName) },
                        modifier = Modifier.testTag("tuner_inst_${spec.key.lowercase()}")
                    )
                }
            }

            if (!hasMicPermission) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Permiso de micrófono necesario",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Pentagrama analiza la frecuencia de tu trompeta, trombón o saxofón directamente en el dispositivo, sin grabar ni subir audio.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            modifier = Modifier.testTag("grant_mic_permission_button")
                        ) {
                            Text("Activar micrófono")
                        }
                    }
                }
            }

            // Main Precision Tuner Dial Card
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = if (reading.isInTune) 2.dp else 1.dp,
                    color = if (reading.isInTune) emerald else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Written vs Concert toggle for transposing instruments
                    if (selectedInstrument.writtenSemitonesFromConcert != 0) {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            SegmentedButton(
                                selected = showWrittenPitch,
                                onClick = { onToggleWrittenPitch(true) },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) {
                                Text("Escrita (${selectedInstrument.tuningLabel})", maxLines = 1)
                            }
                            SegmentedButton(
                                selected = !showWrittenPitch,
                                onClick = { onToggleWrittenPitch(false) },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) {
                                Text("Concierto (Do)", maxLines = 1)
                            }
                        }
                    }

                    // Status pill
                    Surface(
                        color = statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("tuner_status_badge")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Giant Note Readout
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (primaryMidi > 0) NotePitchHelper.latinName(primaryMidi, useFlats = true, includeOctave = true) else "—",
                            fontFamily = PlayfairDisplayFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 58.sp,
                            color = if (reading.isInTune) emerald else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("tuner_detected_note")
                        )
                        if (primaryMidi > 0) {
                            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                                Text(
                                    text = NotePitchHelper.englishName(primaryMidi, useFlats = true, includeOctave = true),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (selectedInstrument.writtenSemitonesFromConcert != 0 && secondaryMidi > 0) {
                                    Text(
                                        text = if (showWrittenPitch) {
                                            "Concierto: ${NotePitchHelper.latinName(secondaryMidi, useFlats = true, includeOctave = true)}"
                                        } else {
                                            "Escrita: ${NotePitchHelper.latinName(secondaryMidi, useFlats = true, includeOctave = true)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Semicircular precision needle gauge
                    TunerGaugeCanvas(
                        centsOff = reading.centsOff,
                        isSignalDetected = reading.isSignalDetected
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Frequency Hz & Cents numeric bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MetricReadout(
                            label = "FRECUENCIA",
                            value = if (reading.isSignalDetected) String.format(Locale.US, "%.1f Hz", reading.frequencyHz) else "— Hz"
                        )
                        MetricReadout(
                            label = "DESVIACIÓN",
                            value = if (reading.isSignalDetected) {
                                val sign = if (reading.centsOff >= 0) "+" else ""
                                String.format(Locale.US, "%s%.0f ¢", sign, reading.centsOff)
                            } else "0 ¢"
                        )
                        MetricReadout(
                            label = "OBJETIVO",
                            value = if (displayConcertMidi > 0) {
                                String.format(Locale.US, "%.1f Hz", NotePitchHelper.midiToFrequency(displayConcertMidi.toDouble(), referenceA4Hz))
                            } else "—"
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Signal level meter
                    LinearProgressIndicator(
                        progress = { if (isListening) reading.rmsLevel.toFloat() else 0f },
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }
            }

            // Live Pitch Stability Ribbon
            if (centsHistory.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "ESTABILIDAD DE AFINACIÓN",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        PitchHistoryChart(
                            centsHistory = centsHistory,
                            lineColor = emerald,
                            centerColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }

            // Reference Tuning Notes & Drone Tone Pad
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notas de afinación · ${selectedInstrument.shortName}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = selectedInstrument.tipEs,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        selectedInstrument.tuningConcertMidis.forEach { concertMidi ->
                            val writtenMidi = selectedInstrument.concertToWrittenMidi(concertMidi)
                            val isDrone = droneConcertMidi == concertMidi
                            val isLocked = lockedConcertMidi == concertMidi
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isDrone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("drone_note_$concertMidi")
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = NotePitchHelper.latinName(writtenMidi, useFlats = true),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isDrone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (selectedInstrument.writtenSemitonesFromConcert != 0) {
                                        Text(
                                            text = "Do: ${NotePitchHelper.latinName(concertMidi, useFlats = true)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDrone) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.Center) {
                                        IconButton(onClick = { onToggleDrone(concertMidi) }) {
                                            Icon(
                                                imageVector = if (isDrone) Icons.Rounded.GraphicEq else Icons.Rounded.VolumeUp,
                                                contentDescription = "Reproducir tono de referencia",
                                                tint = if (isDrone) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(onClick = { onToggleLockNote(concertMidi) }) {
                                            Icon(
                                                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                                contentDescription = "Fijar nota objetivo",
                                                tint = if (isDrone) MaterialTheme.colorScheme.onPrimary else if (isLocked) emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // A4 Calibration Control
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), MaterialTheme.shapes.medium)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Calibración La4",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f Hz", referenceA4Hz),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onChangeReferenceA4(referenceA4Hz - 1.0) },
                                modifier = Modifier.testTag("a4_minus_button")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Bajar calibración")
                            }
                            OutlinedButton(
                                onClick = { onChangeReferenceA4(440.0) },
                                modifier = Modifier.testTag("a4_reset_button")
                            ) {
                                Text("440")
                            }
                            IconButton(
                                onClick = { onChangeReferenceA4(referenceA4Hz + 1.0) },
                                modifier = Modifier.testTag("a4_plus_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Subir calibración")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MetricReadout(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PitchHistoryChart(
    centsHistory: List<Float>,
    lineColor: androidx.compose.ui.graphics.Color,
    centerColor: androidx.compose.ui.graphics.Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        val midY = size.height / 2f
        drawLine(
            color = centerColor,
            start = Offset(0f, midY),
            end = Offset(size.width, midY),
            strokeWidth = 2f
        )
        if (centsHistory.size < 2) return@Canvas
        val path = Path()
        val stepX = size.width / (centsHistory.size - 1).coerceAtLeast(1)
        centsHistory.forEachIndexed { idx, cents ->
            val x = idx * stepX
            val normalized = (cents / 50f).coerceIn(-1f, 1f)
            val y = midY - normalized * (size.height * 0.44f)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }
}
