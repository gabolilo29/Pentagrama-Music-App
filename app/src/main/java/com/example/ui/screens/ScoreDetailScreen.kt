package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.InstrumentSpec
import com.example.domain.MusicalScore
import com.example.domain.NotePitchHelper
import com.example.domain.ScoreNote
import com.example.export.ScoreExporter
import com.example.ui.components.SheetMusicCanvas
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreDetailScreen(
    score: MusicalScore,
    activePlayNoteIndex: Int,
    isPlayingThisScore: Boolean,
    onBack: () -> Unit,
    onPlayToggle: (List<ScoreNote>, Int, InstrumentSpec, Boolean, Boolean) -> Unit,
    onStopPlayback: () -> Unit,
    onPreviewNote: (Int, InstrumentSpec) -> Unit,
    onSaveChanges: (String, String, InstrumentSpec, Int, Int, List<ScoreNote>) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentInstrument by remember(score.id) { mutableStateOf(score.instrument) }
    var notes by remember(score.id) { mutableStateOf(NotePitchHelper.normalizeStartBeats(score.parsedNotes)) }
    var tempoBpm by remember(score.id) { mutableIntStateOf(score.tempoBpm.toInt().coerceIn(30, 260)) }
    var concertKeyFifths by remember(score.id) { mutableIntStateOf(score.keyFifths.toInt().coerceIn(-6, 6)) }
    var showConcertView by remember { mutableStateOf(false) }
    var metronomeEnabled by remember { mutableStateOf(false) }
    var loopEnabled by remember { mutableStateOf(false) }
    var selectedNoteIndex by remember(score.id) { mutableIntStateOf(if (notes.isNotEmpty()) 0 else -1) }
    var hasUnsavedChanges by remember(score.id) { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    BackHandler {
        onStopPlayback()
        onBack()
    }

    DisposableEffect(score.id) {
        onDispose { onStopPlayback() }
    }

    val draftScore = remember(score, currentInstrument, notes, tempoBpm, concertKeyFifths) {
        score.copy(
            instrumentKey = currentInstrument.key,
            tempoBpm = tempoBpm.toLong(),
            keyFifths = concertKeyFifths.toLong(),
            clef = currentInstrument.defaultClef.name,
            notesData = notes.map { it.toFirestoreMap() }
        )
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ScoreExporter.writePdfToStream(draftScore, currentInstrument, out)
                        }
                    }
                    onNotify("PDF guardado correctamente.")
                } catch (e: Exception) {
                    onNotify("No se pudo guardar el PDF: ${e.localizedMessage ?: "error"}")
                } finally {
                    isExporting = false
                }
            }
        }
    }

    val saveMusicXmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.recordare.musicxml+xml")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                try {
                    withContext(Dispatchers.IO) {
                        val xml = ScoreExporter.generateMusicXml(draftScore, currentInstrument)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(xml.toByteArray(Charsets.UTF_8))
                            out.flush()
                        }
                    }
                    onNotify("Archivo MusicXML guardado correctamente.")
                } catch (e: Exception) {
                    onNotify("No se pudo guardar MusicXML: ${e.localizedMessage ?: "error"}")
                } finally {
                    isExporting = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onStopPlayback()
                            onBack()
                        },
                        modifier = Modifier.testTag("score_detail_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = score.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentInstrument.displayName} · ${NotePitchHelper.keySignatureLabel(currentInstrument.transposedKeyFifths(concertKeyFifths))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (hasUnsavedChanges) {
                        IconButton(
                            onClick = {
                                onSaveChanges(
                                    score.title,
                                    score.composer,
                                    currentInstrument,
                                    tempoBpm,
                                    concertKeyFifths,
                                    notes
                                )
                                hasUnsavedChanges = false
                            },
                            modifier = Modifier.testTag("save_score_changes_button")
                        ) {
                            Icon(
                                Icons.Rounded.Save,
                                contentDescription = "Guardar cambios",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier.testTag("open_export_sheet_button")
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Exportar PDF o MusicXML"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Transposition Instrument Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Ver y escuchar transpuesta para:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InstrumentSpec.entries.forEach { spec ->
                            FilterChip(
                                selected = currentInstrument == spec,
                                onClick = {
                                    currentInstrument = spec
                                    hasUnsavedChanges = true
                                },
                                label = { Text(spec.shortName) },
                                modifier = Modifier.testTag("detail_inst_${spec.key.lowercase()}")
                            )
                        }
                    }
                }

                // View toggle: Written vs Concert
                if (currentInstrument.writtenSemitonesFromConcert != 0) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !showConcertView,
                            onClick = { showConcertView = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) {
                            Text("Escrita (${currentInstrument.tuningLabel})")
                        }
                        SegmentedButton(
                            selected = showConcertView,
                            onClick = { showConcertView = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) {
                            Text("Tono concierto (Do)")
                        }
                    }
                }

                // Engraved Interactive Sheet Music Canvas
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (showConcertView) "Clave de Sol · Do" else currentInstrument.defaultClef.labelEs} · ${score.timeSigNumerator}/${score.timeSigDenominator}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${notes.size} eventos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SheetMusicCanvas(
                            notes = notes,
                            concertKeyFifths = concertKeyFifths,
                            timeSigNumerator = score.timeSigNumerator.toInt(),
                            timeSigDenominator = score.timeSigDenominator.toInt(),
                            instrument = currentInstrument,
                            activeNoteIndex = if (isPlayingThisScore) activePlayNoteIndex else -1,
                            selectedNoteIndex = selectedNoteIndex,
                            onNoteClick = { idx ->
                                selectedNoteIndex = idx
                                val note = notes.getOrNull(idx)
                                if (note != null && !note.isRest) {
                                    onPreviewNote(note.concertMidi, currentInstrument)
                                }
                            },
                            showConcertView = showConcertView,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Audio Transport & Tempo Bar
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
                            Button(
                                onClick = {
                                    onPlayToggle(notes, tempoBpm, currentInstrument, metronomeEnabled, loopEnabled)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("detail_play_stop_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingThisScore) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingThisScore) "Detener" else "Escuchar")
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = metronomeEnabled,
                                    onClick = { metronomeEnabled = !metronomeEnabled },
                                    leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    label = { Text("Clic") },
                                    modifier = Modifier.testTag("metronome_toggle_chip")
                                )
                                FilterChip(
                                    selected = loopEnabled,
                                    onClick = { loopEnabled = !loopEnabled },
                                    leadingIcon = { Icon(Icons.Rounded.Loop, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    label = { Text("Bucle") },
                                    modifier = Modifier.testTag("loop_toggle_chip")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "$tempoBpm BPM",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Slider(
                                value = tempoBpm.toFloat(),
                                onValueChange = {
                                    tempoBpm = it.toInt()
                                    hasUnsavedChanges = true
                                },
                                valueRange = 40f..220f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tempo_bpm_slider")
                            )
                        }
                    }
                }

                // Interactive Note Editor Strip
                val selectedNote = notes.getOrNull(selectedNoteIndex)
                if (selectedNote != null) {
                    val displayedMidi = if (selectedNote.isRest) 0 else currentInstrument.concertToWrittenMidi(selectedNote.concertMidi)
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Nota #${selectedNoteIndex + 1} · ${if (selectedNote.isRest) "Silencio" else NotePitchHelper.latinName(displayedMidi, useFlats = true)}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = NotePitchHelper.durationLabel(selectedNote.durationBeats),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            if (!selectedNote.isRest) {
                                                val updated = selectedNote.copy(concertMidi = (selectedNote.concertMidi - 1).coerceAtLeast(28))
                                                notes = notes.toMutableList().apply { set(selectedNoteIndex, updated) }
                                                hasUnsavedChanges = true
                                                onPreviewNote(updated.concertMidi, currentInstrument)
                                            }
                                        },
                                        modifier = Modifier.testTag("note_pitch_down_button")
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar semitono")
                                    }
                                    IconButton(
                                        onClick = {
                                            if (!selectedNote.isRest) {
                                                val updated = selectedNote.copy(concertMidi = (selectedNote.concertMidi + 1).coerceAtMost(96))
                                                notes = notes.toMutableList().apply { set(selectedNoteIndex, updated) }
                                                hasUnsavedChanges = true
                                                onPreviewNote(updated.concertMidi, currentInstrument)
                                            }
                                        },
                                        modifier = Modifier.testTag("note_pitch_up_button")
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir semitono")
                                    }
                                    IconButton(
                                        onClick = {
                                            if (notes.size > 1) {
                                                val mutable = notes.toMutableList()
                                                mutable.removeAt(selectedNoteIndex)
                                                notes = NotePitchHelper.normalizeStartBeats(mutable)
                                                selectedNoteIndex = selectedNoteIndex.coerceIn(0, notes.lastIndex)
                                                hasUnsavedChanges = true
                                            }
                                        },
                                        modifier = Modifier.testTag("note_delete_button")
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar nota")
                                    }
                                }
                            }

                            // Duration selector chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    0.25 to "Semicorchea",
                                    0.5 to "Corchea",
                                    1.0 to "Negra",
                                    2.0 to "Blanca",
                                    4.0 to "Redonda"
                                ).forEach { (dur, label) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(selectedNote.durationBeats - dur) < 0.08,
                                        onClick = {
                                            val updated = selectedNote.copy(durationBeats = dur)
                                            notes = NotePitchHelper.normalizeStartBeats(
                                                notes.toMutableList().apply { set(selectedNoteIndex, updated) }
                                            )
                                            hasUnsavedChanges = true
                                        },
                                        label = { Text(label) }
                                    )
                                }
                                FilterChip(
                                    selected = selectedNote.isRest,
                                    onClick = {
                                        val toggled = if (selectedNote.isRest) {
                                            selectedNote.copy(concertMidi = 60)
                                        } else {
                                            selectedNote.copy(concertMidi = 0)
                                        }
                                        notes = notes.toMutableList().apply { set(selectedNoteIndex, toggled) }
                                        hasUnsavedChanges = true
                                    },
                                    label = { Text("Silencio") }
                                )
                            }

                            // Append note button
                            OutlinedButton(
                                onClick = {
                                    val base = if (selectedNote.isRest) 60 else selectedNote.concertMidi
                                    val mutable = notes.toMutableList()
                                    mutable.add(selectedNoteIndex + 1, ScoreNote(concertMidi = base, durationBeats = 1.0))
                                    notes = NotePitchHelper.normalizeStartBeats(mutable)
                                    selectedNoteIndex += 1
                                    hasUnsavedChanges = true
                                    onPreviewNote(base, currentInstrument)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_note_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Añadir nota después")
                            }
                        }
                    }
                }

                // Prominent Export CTA Card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exportar PDF")
                    }
                    OutlinedButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("export_musicxml_button")
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("MusicXML")
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showExportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExportSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Exportar partitura",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Se exportará con la transposición y clave de ${currentInstrument.displayName} (${currentInstrument.tuningLabel}).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // PDF Option Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text("PDF para impresión (A4)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Notación vectorial nítida con título, armadura, compás y números de compás.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val baseName = "${ScoreExporter.sanitizeFileName(score.title)}_${currentInstrument.key.lowercase()}.pdf"
                                    savePdfLauncher.launch(baseName)
                                },
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_pdf_document_button")
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val file = ScoreExporter.createShareablePdfFile(context, draftScore, currentInstrument)
                                            ScoreExporter.launchShareIntent(
                                                context,
                                                file,
                                                "application/pdf",
                                                "Compartir PDF de ${score.title}"
                                            )
                                        } catch (e: Exception) {
                                            onNotify("Error al compartir PDF: ${e.localizedMessage ?: "error"}")
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Compartir")
                            }
                        }
                    }
                }

                // MusicXML Option Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Column {
                                Text("MusicXML 4.0 (.musicxml)", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Compatible con MuseScore, Finale, Sibelius, Dorico y otros editores musicales.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val baseName = "${ScoreExporter.sanitizeFileName(score.title)}_${currentInstrument.key.lowercase()}.musicxml"
                                    saveMusicXmlLauncher.launch(baseName)
                                },
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_musicxml_document_button")
                            ) {
                                Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar")
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val file = ScoreExporter.createShareableMusicXmlFile(context, draftScore, currentInstrument)
                                            ScoreExporter.launchShareIntent(
                                                context,
                                                file,
                                                "application/vnd.recordare.musicxml+xml",
                                                "Compartir MusicXML de ${score.title}"
                                            )
                                        } catch (e: Exception) {
                                            onNotify("Error al compartir MusicXML: ${e.localizedMessage ?: "error"}")
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                                enabled = !isExporting,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("share_musicxml_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Compartir")
                            }
                        }
                    }
                }
            }
        }
    }
}
