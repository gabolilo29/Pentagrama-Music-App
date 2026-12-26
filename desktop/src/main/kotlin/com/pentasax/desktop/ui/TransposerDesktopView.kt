package com.pentasax.desktop.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pentasax.desktop.audio.DesktopSynthEngine
import com.pentasax.desktop.domain.InstrumentSpec
import com.pentasax.desktop.domain.NotePitchHelper
import java.util.Locale

@Composable
fun TransposerDesktopView(
    synthEngine: DesktopSynthEngine,
    defaultInstrument: InstrumentSpec = InstrumentSpec.SAX_ALTO_EB
) {
    var sourceInstrument by remember { mutableStateOf(InstrumentSpec.PIANO_C) }
    var targetInstrument by remember { mutableStateOf(defaultInstrument) }
    var sourceWrittenMidi by remember { mutableIntStateOf(60) } // C4 concert -> A4 on Alto Sax Eb

    val concertMidi = sourceInstrument.writtenToConcertMidi(sourceWrittenMidi)
    val targetWrittenMidi = targetInstrument.concertToWrittenMidi(concertMidi)
    val freqHz = NotePitchHelper.midiToFrequency(concertMidi.toDouble())
    val intervalDiff = targetInstrument.writtenSemitonesFromConcert - sourceInstrument.writtenSemitonesFromConcert

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            "Transpositor Instantáneo de Vientos",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Convierte al instante cualquier nota entre Saxofón Alto (Mib), Saxofón Tenor, Trompeta, Trombón y los demás instrumentos.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("1. Instrumento de origen", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InstrumentSpec.entries.forEach { inst ->
                        FilterChip(
                            selected = inst == sourceInstrument,
                            onClick = { sourceInstrument = inst },
                            label = { Text(inst.shortName) }
                        )
                    }
                }

                Text("Nota escrita en ${sourceInstrument.shortName}", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (55..79).forEach { midi ->
                        FilterChip(
                            selected = midi == sourceWrittenMidi,
                            onClick = {
                                sourceWrittenMidi = midi
                                synthEngine.playSingleNote(
                                    concertMidi = sourceInstrument.writtenToConcertMidi(midi),
                                    timbre = sourceInstrument.timbre
                                )
                            },
                            label = { Text(NotePitchHelper.latinName(midi, useFlats = true)) }
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("2. Instrumento destino", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InstrumentSpec.entries.forEach { inst ->
                        FilterChip(
                            selected = inst == targetInstrument,
                            onClick = { targetInstrument = inst },
                            label = { Text(inst.shortName) }
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(sourceInstrument.shortName, style = MaterialTheme.typography.labelLarge)
                    Text(
                        NotePitchHelper.latinName(sourceWrittenMidi, useFlats = true),
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(NotePitchHelper.englishName(sourceWrittenMidi, useFlats = true), style = MaterialTheme.typography.bodySmall)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    Text(
                        "${if (intervalDiff >= 0) "+" else ""}$intervalDiff semitonos",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Concierto: ${NotePitchHelper.latinName(concertMidi, true)} (${String.format(Locale.US, "%.1f", freqHz)} Hz)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(targetInstrument.shortName, style = MaterialTheme.typography.labelLarge)
                    Text(
                        NotePitchHelper.latinName(targetWrittenMidi, useFlats = true),
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrassGold
                    )
                    Text(NotePitchHelper.englishName(targetWrittenMidi, useFlats = true), style = MaterialTheme.typography.bodySmall)
                }

                Button(
                    onClick = {
                        synthEngine.playSingleNote(concertMidi = concertMidi, timbre = targetInstrument.timbre, durationMs = 900)
                    }
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Escuchar")
                }
            }
        }
    }
}
