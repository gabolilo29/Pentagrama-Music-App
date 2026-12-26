package com.pentasax.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pentasax.desktop.audio.DesktopSynthEngine
import com.pentasax.desktop.domain.DesktopScore
import com.pentasax.desktop.domain.InstrumentSpec
import com.pentasax.desktop.domain.NotePitchHelper
import com.pentasax.desktop.domain.ScoreNote
import com.pentasax.desktop.export.DesktopScoreExporter
import com.pentasax.desktop.storage.LocalScoreStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.roundToInt

private enum class DesktopTab(val label: String) {
    SCORES("Partituras"),
    TUNER("Afinador"),
    TRANSPOSER("Transpositor")
}

@Composable
fun DesktopApp() {
    var darkTheme by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(DesktopTab.SCORES) }

    val store = remember { LocalScoreStore() }
    val synthEngine = remember { DesktopSynthEngine() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var scores by remember { mutableStateOf(store.loadAll()) }
    var selectedScoreId by remember { mutableStateOf(scores.firstOrNull()?.id) }
    var viewInstrument by remember { mutableStateOf(InstrumentSpec.SAX_ALTO_EB) }
    var isPlaying by remember { mutableStateOf(false) }
    var enableMetronome by remember { mutableStateOf(true) }
    var activeNoteIndex by remember { mutableStateOf<Int?>(null) }
    var selectedNoteIndex by remember { mutableStateOf<Int?>(null) }

    val selectedScore = scores.firstOrNull { it.id == selectedScoreId }

    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun stopPlayback() {
        synthEngine.stopAll()
        isPlaying = false
        activeNoteIndex = null
    }

    fun togglePlayback(score: DesktopScore) {
        if (isPlaying) {
            stopPlayback()
        } else {
            isPlaying = true
            synthEngine.playScore(
                score = score,
                timbre = viewInstrument.timbre,
                enableMetronome = enableMetronome,
                onActiveNoteIndex = { idx -> scope.launch { activeNoteIndex = idx } },
                onFinished = {
                    scope.launch {
                        isPlaying = false
                        activeNoteIndex = null
                    }
                }
            )
        }
    }

    fun updateScore(updated: DesktopScore, persist: Boolean = true) {
        scores = scores.map { if (it.id == updated.id) updated else it }
        if (persist) store.save(updated)
    }

    fun createNewScore() {
        val created = DesktopScore(
            id = UUID.randomUUID().toString(),
            title = "Estudio en Mib #${scores.size + 1}",
            composer = "Penta Sax",
            instrumentKey = InstrumentSpec.SAX_ALTO_EB.key,
            tempoBpm = 104,
            keyFifths = -3,
            notes = NotePitchHelper.normalizeStartBeats(
                listOf(
                    ScoreNote(concertMidi = 63, durationBeats = 1.0),
                    ScoreNote(concertMidi = 67, durationBeats = 1.0),
                    ScoreNote(concertMidi = 70, durationBeats = 1.0),
                    ScoreNote(concertMidi = 72, durationBeats = 1.0)
                )
            )
        )
        store.save(created)
        scores = listOf(created) + scores
        selectedScoreId = created.id
        viewInstrument = InstrumentSpec.SAX_ALTO_EB
        selectedNoteIndex = null
        activeTab = DesktopTab.SCORES
        notify("Nueva partitura creada para Saxofón Alto en Mib.")
    }

    fun importMusicXmlFile() {
        scope.launch {
            val file = withContext(Dispatchers.Swing) {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Importar partitura MusicXML"
                    fileFilter = FileNameExtensionFilter("MusicXML (*.musicxml, *.xml)", "musicxml", "xml")
                }
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
            } ?: return@launch

            val xmlText = runCatching { file.readText(StandardCharsets.UTF_8) }.getOrElse {
                notify("No se pudo leer el archivo: ${it.message}")
                return@launch
            }
            DesktopScoreExporter.importMusicXml(
                xmlText = xmlText,
                fallbackInstrument = InstrumentSpec.SAX_ALTO_EB,
                fallbackTitle = file.nameWithoutExtension
            ).onSuccess { imported ->
                store.save(imported)
                scores = listOf(imported) + scores
                selectedScoreId = imported.id
                viewInstrument = imported.instrument
                selectedNoteIndex = null
                notify("Importada: ${imported.title} (${imported.instrument.shortName})")
            }.onFailure { err ->
                notify("Error al importar MusicXML: ${err.message}")
            }
        }
    }

    fun exportPdf(score: DesktopScore) {
        scope.launch {
            val defaultName = DesktopScoreExporter.safeFileName(score.title, viewInstrument, "pdf")
            val targetFile = withContext(Dispatchers.Swing) {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Exportar partitura a PDF (A4)"
                    selectedFile = File(defaultName)
                    fileFilter = FileNameExtensionFilter("PDF (*.pdf)", "pdf")
                }
                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                    val f = chooser.selectedFile
                    if (f.extension.equals("pdf", true)) f else File(f.parentFile, "${f.name}.pdf")
                } else null
            } ?: return@launch

            runCatching {
                DesktopScoreExporter.writePdfToFile(targetFile, score, viewInstrument)
            }.onSuccess {
                notify("PDF guardado en: ${targetFile.absolutePath}")
            }.onFailure { err ->
                notify("No se pudo guardar el PDF: ${err.message}")
            }
        }
    }

    fun exportMusicXml(score: DesktopScore) {
        scope.launch {
            val defaultName = DesktopScoreExporter.safeFileName(score.title, viewInstrument, "musicxml")
            val targetFile = withContext(Dispatchers.Swing) {
                val chooser = JFileChooser().apply {
                    dialogTitle = "Exportar partitura a MusicXML 4.0"
                    selectedFile = File(defaultName)
                    fileFilter = FileNameExtensionFilter("MusicXML (*.musicxml)", "musicxml")
                }
                if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) {
                    val f = chooser.selectedFile
                    if (f.extension.equals("musicxml", true)) f else File(f.parentFile, "${f.name}.musicxml")
                } else null
            } ?: return@launch

            runCatching {
                val xml = DesktopScoreExporter.generateMusicXml(score, viewInstrument)
                targetFile.writeText(xml, StandardCharsets.UTF_8)
            }.onSuccess {
                notify("MusicXML guardado en: ${targetFile.absolutePath}")
            }.onFailure { err ->
                notify("No se pudo guardar el MusicXML: ${err.message}")
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { synthEngine.stopAll() }
    }

    PentaSaxDesktopTheme(darkTheme = darkTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            modifier = Modifier
                .fillMaxSize()
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Spacebar &&
                        activeTab == DesktopTab.SCORES && selectedScore != null
                    ) {
                        togglePlayback(selectedScore)
                        true
                    } else false
                }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(BrassNavy),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("PS", color = BrassGoldBright, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Penta Sax", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                ) {
                    NavigationRailItem(
                        selected = activeTab == DesktopTab.SCORES,
                        onClick = { activeTab = DesktopTab.SCORES },
                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Partituras") },
                        label = { Text("Partituras") }
                    )
                    NavigationRailItem(
                        selected = activeTab == DesktopTab.TUNER,
                        onClick = {
                            stopPlayback()
                            activeTab = DesktopTab.TUNER
                        },
                        icon = { Icon(Icons.Default.Tune, contentDescription = "Afinador") },
                        label = { Text("Afinador") }
                    )
                    NavigationRailItem(
                        selected = activeTab == DesktopTab.TRANSPOSER,
                        onClick = {
                            stopPlayback()
                            activeTab = DesktopTab.TRANSPOSER
                        },
                        icon = { Icon(Icons.Default.SwapHoriz, contentDescription = "Transpositor") },
                        label = { Text("Transpositor") }
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { darkTheme = !darkTheme }) {
                        Icon(
                            if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Cambiar tema"
                        )
                    }
                }

                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                when (activeTab) {
                    DesktopTab.SCORES -> {
                        // Split-pane Desktop Library + Score Studio
                        Row(modifier = Modifier.fillMaxSize()) {
                            // Left Sidebar: Score Library
                            Column(
                                modifier = Modifier
                                    .width(290.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Biblioteca Local",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = ::createNewScore,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Nueva")
                                    }
                                    OutlinedButton(
                                        onClick = ::importMusicXmlFile,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Importar")
                                    }
                                }

                                HorizontalDivider()

                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(scores, key = { it.id }) { item ->
                                        val isCurrent = item.id == selectedScoreId
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isCurrent) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    stopPlayback()
                                                    selectedScoreId = item.id
                                                    viewInstrument = item.instrument
                                                    selectedNoteIndex = null
                                                }
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Text(
                                                    item.title,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    "${item.instrument.shortName}  ·  ${item.tempoBpm} BPM  ·  ${item.notes.size} notas",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }

                                Text(
                                    "Guardado en: ${store.directoryPath()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }

                            VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))

                            // Right Pane: Interactive Score Studio
                            if (selectedScore == null) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    Text("Selecciona o crea una partitura para comenzar.")
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                        .padding(22.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    // Header + Primary Export / Playback bar
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                selectedScore.title,
                                                style = MaterialTheme.typography.headlineMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            val writtenFifths = viewInstrument.transposedKeyFifths(selectedScore.keyFifths)
                                            Text(
                                                "Vista: ${viewInstrument.displayName}  ·  Tonalidad escrita: ${NotePitchHelper.keySignatureLabel(writtenFifths)}  ·  ${selectedScore.timeSigNumerator}/${selectedScore.timeSigDenominator}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { togglePlayback(selectedScore) }) {
                                                Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isPlaying) "Detener" else "Reproducir")
                                            }
                                            OutlinedButton(onClick = { exportPdf(selectedScore) }) {
                                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("PDF")
                                            }
                                            OutlinedButton(onClick = { exportMusicXml(selectedScore) }) {
                                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("MusicXML")
                                            }
                                        }
                                    }

                                    // Instrument transposition selector
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        InstrumentSpec.entries.forEach { inst ->
                                            FilterChip(
                                                selected = inst == viewInstrument,
                                                onClick = { viewInstrument = inst },
                                                label = { Text(inst.shortName) }
                                            )
                                        }
                                    }

                                    // Sheet Music Canvas
                                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            DesktopSheetMusicCanvas(
                                                score = selectedScore,
                                                targetInstrument = viewInstrument,
                                                activeNoteIndex = activeNoteIndex,
                                                selectedNoteIndex = selectedNoteIndex,
                                                onNoteClick = { idx ->
                                                    selectedNoteIndex = idx
                                                    val note = selectedScore.notes.getOrNull(idx)
                                                    if (note != null && !note.isRest) {
                                                        synthEngine.playSingleNote(
                                                            concertMidi = note.concertMidi,
                                                            timbre = viewInstrument.timbre,
                                                            referenceA4Hz = selectedScore.referenceA4Hz
                                                        )
                                                    }
                                                }
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "Haz clic en cualquier nota para seleccionarla y escucharla · Espacio: Reproducir / Detener",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text("Metrónomo", style = MaterialTheme.typography.labelMedium)
                                                    Spacer(Modifier.width(6.dp))
                                                    Switch(checked = enableMetronome, onCheckedChange = { enableMetronome = it })
                                                }
                                            }
                                        }
                                    }

                                    // Editing Controls + Note Editor
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Card(
                                            modifier = Modifier.weight(1f),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text("Detalles de la partitura", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                OutlinedTextField(
                                                    value = selectedScore.title,
                                                    onValueChange = { updateScore(selectedScore.copy(title = it)) },
                                                    label = { Text("Título") },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                OutlinedTextField(
                                                    value = selectedScore.composer,
                                                    onValueChange = { updateScore(selectedScore.copy(composer = it)) },
                                                    label = { Text("Compositor / Arreglista") },
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Text("Tempo: ${selectedScore.tempoBpm} BPM", style = MaterialTheme.typography.labelLarge)
                                                Slider(
                                                    value = selectedScore.tempoBpm.toFloat(),
                                                    onValueChange = { updateScore(selectedScore.copy(tempoBpm = it.roundToInt())) },
                                                    valueRange = 40f..200f
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            updateScore(selectedScore.copy(instrumentKey = viewInstrument.key))
                                                            notify("Instrumento base guardado como ${viewInstrument.shortName}.")
                                                        }
                                                    ) {
                                                        Text("Fijar ${viewInstrument.shortName}")
                                                    }
                                                    TextButton(
                                                        onClick = {
                                                            stopPlayback()
                                                            store.delete(selectedScore.id)
                                                            scores = scores.filterNot { it.id == selectedScore.id }
                                                            selectedScoreId = scores.firstOrNull()?.id
                                                            notify("Partitura eliminada.")
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = null, tint = TuneRed)
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Eliminar", color = TuneRed)
                                                    }
                                                }
                                            }
                                        }

                                        Card(
                                            modifier = Modifier.weight(1f),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text("Editor rápido de notas", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                val idx = selectedNoteIndex
                                                val selNote = idx?.let { selectedScore.notes.getOrNull(it) }
                                                if (selNote != null && idx != null) {
                                                    val written = if (selNote.isRest) 0 else viewInstrument.concertToWrittenMidi(selNote.concertMidi)
                                                    Text(
                                                        "Nota #${idx + 1}: ${if (selNote.isRest) "Silencio" else NotePitchHelper.latinName(written, true)} (${NotePitchHelper.durationLabel(selNote.durationBeats)})",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        OutlinedButton(
                                                            enabled = !selNote.isRest,
                                                            onClick = {
                                                                val newMidi = (selNote.concertMidi + 1).coerceAtMost(96)
                                                                val newNotes = selectedScore.notes.toMutableList().apply {
                                                                    this[idx] = selNote.copy(concertMidi = newMidi)
                                                                }
                                                                updateScore(selectedScore.copy(notes = newNotes))
                                                                synthEngine.playSingleNote(newMidi, viewInstrument.timbre)
                                                            }
                                                        ) {
                                                            Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Text("+½ tono")
                                                        }
                                                        OutlinedButton(
                                                            enabled = !selNote.isRest,
                                                            onClick = {
                                                                val newMidi = (selNote.concertMidi - 1).coerceAtLeast(36)
                                                                val newNotes = selectedScore.notes.toMutableList().apply {
                                                                    this[idx] = selNote.copy(concertMidi = newMidi)
                                                                }
                                                                updateScore(selectedScore.copy(notes = newNotes))
                                                                synthEngine.playSingleNote(newMidi, viewInstrument.timbre)
                                                            }
                                                        ) {
                                                            Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Text("-½ tono")
                                                        }
                                                        TextButton(
                                                            onClick = {
                                                                val remaining = selectedScore.notes.toMutableList().apply { removeAt(idx) }
                                                                updateScore(selectedScore.copy(notes = NotePitchHelper.normalizeStartBeats(remaining)))
                                                                selectedNoteIndex = null
                                                            }
                                                        ) {
                                                            Text("Quitar", color = TuneRed)
                                                        }
                                                    }
                                                } else {
                                                    Text(
                                                        "Selecciona una nota en el pentagrama para modificar su altura o quitarla.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }

                                                HorizontalDivider()
                                                Text("Añadir al final:", style = MaterialTheme.typography.labelLarge)
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val nextNotes = NotePitchHelper.normalizeStartBeats(
                                                                selectedScore.notes + ScoreNote(concertMidi = 63, durationBeats = 1.0)
                                                            )
                                                            updateScore(selectedScore.copy(notes = nextNotes))
                                                            selectedNoteIndex = nextNotes.lastIndex
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Text("Negra")
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            val nextNotes = NotePitchHelper.normalizeStartBeats(
                                                                selectedScore.notes + ScoreNote(concertMidi = 67, durationBeats = 2.0)
                                                            )
                                                            updateScore(selectedScore.copy(notes = nextNotes))
                                                            selectedNoteIndex = nextNotes.lastIndex
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Text("Blanca")
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            val nextNotes = NotePitchHelper.normalizeStartBeats(
                                                                selectedScore.notes + ScoreNote(concertMidi = 0, durationBeats = 1.0)
                                                            )
                                                            updateScore(selectedScore.copy(notes = nextNotes))
                                                            selectedNoteIndex = nextNotes.lastIndex
                                                        }
                                                    ) {
                                                        Text("Silencio")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DesktopTab.TUNER -> {
                        TunerDesktopView(
                            synthEngine = synthEngine,
                            selectedInstrument = viewInstrument,
                            onSelectInstrument = { viewInstrument = it }
                        )
                    }

                    DesktopTab.TRANSPOSER -> {
                        TransposerDesktopView(
                            synthEngine = synthEngine,
                            defaultInstrument = InstrumentSpec.SAX_ALTO_EB
                        )
                    }
                }
            }
        }
    }
}
