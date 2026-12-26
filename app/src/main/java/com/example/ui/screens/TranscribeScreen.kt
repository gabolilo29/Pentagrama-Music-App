package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.AudioRecorderHelper
import com.example.domain.InstrumentSpec
import com.example.ui.viewmodel.TranscriptionState
import kotlinx.coroutines.delay

private enum class TranscribeMode(val label: String) {
    MIC("Micrófono"),
    FILE("Audio"),
    PHOTO("Foto")
}

@Composable
fun TranscribeScreen(
    selectedInstrument: InstrumentSpec,
    transcriptionState: TranscriptionState,
    onSelectInstrument: (InstrumentSpec) -> Unit,
    onTranscribeAudio: (ByteArray, String, InstrumentSpec, String, Int?, Double) -> Unit,
    onTranscribeBitmap: (android.graphics.Bitmap, InstrumentSpec, String) -> Unit,
    onComposeFromText: (String, InstrumentSpec, Int?) -> Unit,
    onOpenGeneratedScore: (String) -> Unit,
    onResetState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(TranscribeMode.MIC) }
    var titleHint by remember { mutableStateOf("") }
    var bpmHintText by remember { mutableStateOf("") }
    var promptText by remember { mutableStateOf("") }

    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var liveLevel by remember { mutableFloatStateOf(0f) }
    val levelHistory = remember { mutableStateListOf<Float>() }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val recorder = remember(context) { AudioRecorderHelper(context) }
    DisposableEffect(recorder) {
        onDispose { recorder.stopRecording()?.delete() }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0
            levelHistory.clear()
            var ticks = 0
            while (isRecording) {
                liveLevel = recorder.getMaxAmplitudeNormalized()
                levelHistory.add(liveLevel.coerceAtLeast(0.08f))
                if (levelHistory.size > 28) levelHistory.removeAt(0)
                ticks++
                if (ticks % 10 == 0) {
                    recordSeconds = ticks / 10
                }
                delay(100L)
            }
        }
    }

    LaunchedEffect(transcriptionState) {
        if (transcriptionState is TranscriptionState.Success) {
            onOpenGeneratedScore(transcriptionState.scoreId)
            onResetState()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            val file = recorder.startRecording()
            isRecording = file != null
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null && bytes.isNotEmpty()) {
                val bpm = bpmHintText.toIntOrNull()?.takeIf { it in 30..260 }
                onTranscribeAudio(bytes, mime, selectedInstrument, titleHint, bpm, 0.0)
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
            if (bmp != null) {
                onTranscribeBitmap(bmp, selectedInstrument, titleHint)
            }
        }
    }

    val isWorking = transcriptionState is TranscriptionState.Working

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "AUDIO ↔ PARTITURA",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Transcribir",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Convierte una grabación, un archivo de audio o una foto en partitura transpuesta lista para escuchar y exportar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Instrument selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Instrumento destino (${selectedInstrument.tuningLabel})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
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
                            modifier = Modifier.testTag("transcribe_inst_${spec.key.lowercase()}")
                        )
                    }
                }
            }

            // Mode switcher
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TranscribeMode.entries.forEachIndexed { idx, item ->
                    SegmentedButton(
                        selected = mode == item,
                        onClick = {
                            if (isRecording) {
                                recorder.stopRecording()?.delete()
                                isRecording = false
                            }
                            mode = item
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, TranscribeMode.entries.size),
                        modifier = Modifier.testTag("transcribe_mode_${item.name.lowercase()}")
                    ) {
                        Text(item.label, maxLines = 1)
                    }
                }
            }

            // Optional Metadata Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = titleHint,
                    onValueChange = { titleHint = it },
                    label = { Text("Título (opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.7f)
                        .testTag("transcribe_title_input")
                )
                OutlinedTextField(
                    value = bpmHintText,
                    onValueChange = { txt -> bpmHintText = txt.filter { it.isDigit() }.take(3) },
                    label = { Text("BPM") },
                    placeholder = { Text("Auto") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("transcribe_bpm_input")
                )
            }

            // Main Action Panel
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (mode) {
                        TranscribeMode.MIC -> {
                            val pulseColor by animateColorAsState(
                                targetValue = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                label = "record_color"
                            )
                            Text(
                                text = if (isRecording) {
                                    "Grabando… ${recordSeconds / 60}:${(recordSeconds % 60).toString().padStart(2, '0')}"
                                } else {
                                    "Toca o tararea tu melodía"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            // Live level bars
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val bars = if (levelHistory.isEmpty()) List(20) { 0.12f } else levelHistory.takeLast(20)
                                bars.forEach { lvl ->
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .height((8 + lvl * 34).dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (isRecording) pulseColor else MaterialTheme.colorScheme.outlineVariant
                                            )
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    if (isWorking) return@Surface
                                    if (isRecording) {
                                        val duration = recordSeconds.toDouble()
                                        val file = recorder.stopRecording()
                                        isRecording = false
                                        if (file != null && file.exists()) {
                                            val bytes = file.readBytes()
                                            file.delete()
                                            val bpm = bpmHintText.toIntOrNull()?.takeIf { it in 30..260 }
                                            onTranscribeAudio(bytes, "audio/mp4", selectedInstrument, titleHint, bpm, duration)
                                        }
                                    } else {
                                        if (hasMicPermission) {
                                            val file = recorder.startRecording()
                                            isRecording = file != null
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                color = pulseColor,
                                modifier = Modifier.testTag("record_transcribe_button")
                            ) {
                                Box(
                                    modifier = Modifier.size(76.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                        contentDescription = if (isRecording) "Detener y transcribir" else "Grabar audio",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            Text(
                                text = if (isRecording) {
                                    "Pulsa detener para convertir automáticamente a partitura."
                                } else {
                                    "Recomendado: frases limpias de 5 a 45 segundos."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        TranscribeMode.FILE -> {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Importa un archivo de audio",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Formatos compatibles: MP3, M4A, WAV u OGG (máx. 18 MB). El selector del sistema no requiere permisos de almacenamiento.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { audioPickerLauncher.launch("audio/*") },
                                enabled = !isWorking,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("pick_audio_file_button")
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Elegir audio del dispositivo")
                            }
                        }

                        TranscribeMode.PHOTO -> {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Digitaliza una foto de partitura",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Selecciona una fotografía de una partitura impresa para escucharla, transponerla a ${selectedInstrument.shortName} y exportarla a MusicXML o PDF.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isWorking,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("pick_score_photo_button")
                            ) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Elegir imagen de la galería")
                            }
                        }
                    }
                }
            }

            // Status / Error Feedback
            when (transcriptionState) {
                is TranscriptionState.Working -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = transcriptionState.statusMessage,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                is TranscriptionState.Error -> {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Error de transcripción",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = transcriptionState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(onClick = onResetState) {
                                Text("Entendido")
                            }
                        }
                    }
                }

                else -> {}
            }

            // Quick Exercise / Melody Composer by Description
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Crear estudio o frase por texto",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    OutlinedTextField(
                        value = promptText,
                        onValueChange = { promptText = it },
                        placeholder = { Text("Ej. Escala blues en Sol para saxo alto con síncopas") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_prompt_input")
                    )
                    Button(
                        onClick = {
                            val bpm = bpmHintText.toIntOrNull()?.takeIf { it in 30..260 }
                            onComposeFromText(promptText, selectedInstrument, bpm)
                        },
                        enabled = !isWorking && promptText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("compose_from_text_button")
                    ) {
                        Text("Generar partitura para ${selectedInstrument.shortName}")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
