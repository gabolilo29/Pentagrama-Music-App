package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.InstrumentSynthEngine
import com.example.audio.MicrophoneTunerEngine
import com.example.data.AudioTranscriptionRepository
import com.example.data.ScoreRepository
import com.example.domain.MusicalScore
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ScoreDetailScreen
import com.example.ui.screens.ScoresLibraryScreen
import com.example.ui.screens.TranscribeScreen
import com.example.ui.screens.TransposerScreen
import com.example.ui.screens.TunerScreen
import com.example.ui.theme.PentagramaTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.ScoresUiState
import com.example.ui.viewmodel.TunerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    SCORES(R.string.nav_scores, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_scores"),
    TRANSCRIBE(R.string.nav_transcribe, Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq, "nav_transcribe"),
    TUNER(R.string.nav_tuner, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_tuner"),
    TRANSPOSER(R.string.nav_transposer, Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz, "nav_transposer")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            PentagramaTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedStudio(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: user.email ?: "Músico"
            )
        }
    }
}

@Composable
private fun AuthenticatedStudio(
    currentUserId: String,
    userDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val mainViewModel: MainViewModel = viewModel(
        key = "main_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                MainViewModel(
                    scoreRepository = ScoreRepository(db),
                    transcriptionRepository = AudioTranscriptionRepository(),
                    synthEngine = InstrumentSynthEngine(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val tunerViewModel: TunerViewModel = viewModel(
        key = "tuner_$currentUserId",
        factory = viewModelFactory {
            initializer {
                TunerViewModel(
                    tunerEngine = MicrophoneTunerEngine(),
                    synthEngine = InstrumentSynthEngine()
                )
            }
        }
    )

    val scoresState by mainViewModel.scoresState.collectAsStateWithLifecycle()
    val selectedInstrument by mainViewModel.selectedInstrument.collectAsStateWithLifecycle()
    val referenceA4Hz by mainViewModel.referenceA4Hz.collectAsStateWithLifecycle()
    val transcriptionState by mainViewModel.transcriptionState.collectAsStateWithLifecycle()
    val playingScoreId by mainViewModel.playingScoreId.collectAsStateWithLifecycle()
    val activePlayNoteIndex by mainViewModel.activePlayNoteIndex.collectAsStateWithLifecycle()

    val tunerInstrument by tunerViewModel.selectedInstrument.collectAsStateWithLifecycle()
    val tunerA4 by tunerViewModel.referenceA4Hz.collectAsStateWithLifecycle()
    val tunerIsListening by tunerViewModel.isListening.collectAsStateWithLifecycle()
    val tunerReading by tunerViewModel.reading.collectAsStateWithLifecycle()
    val tunerHistory by tunerViewModel.centsHistory.collectAsStateWithLifecycle()
    val lockedMidi by tunerViewModel.lockedConcertMidi.collectAsStateWithLifecycle()
    val droneMidi by tunerViewModel.droneConcertMidi.collectAsStateWithLifecycle()
    val showWrittenPitch by tunerViewModel.showWrittenPitch.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.SCORES) }
    var openScoreId by rememberSaveable { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(mainViewModel) {
        mainViewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Resolve currently opened score from real-time Firestore stream
    val activeScore: MusicalScore? = remember(scoresState, openScoreId) {
        val id = openScoreId ?: return@remember null
        (scoresState as? ScoresUiState.Success)?.scores?.firstOrNull { it.id == id }
    }

    if (activeScore != null) {
        ScoreDetailScreen(
            score = activeScore,
            activePlayNoteIndex = activePlayNoteIndex,
            isPlayingThisScore = playingScoreId == activeScore.id,
            onBack = { openScoreId = null },
            onPlayToggle = { notes, bpm, inst, met, loop ->
                if (playingScoreId == activeScore.id) {
                    mainViewModel.stopPlayback()
                } else {
                    mainViewModel.playScore(
                        scoreId = activeScore.id,
                        notes = notes,
                        tempoBpm = bpm,
                        instrument = inst,
                        timeSigNumerator = activeScore.timeSigNumerator.toInt(),
                        metronomeEnabled = met,
                        loop = loop
                    )
                }
            },
            onStopPlayback = { mainViewModel.stopPlayback() },
            onPreviewNote = { midi, inst -> mainViewModel.previewNote(midi, inst) },
            onSaveChanges = { title, composer, inst, bpm, fifths, notes ->
                mainViewModel.saveScoreEdits(activeScore.id, title, composer, inst, bpm, fifths, notes)
            },
            onNotify = { msg -> mainViewModel.notifyMessage(msg) }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp
        if (useRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail {
                        Spacer(modifier = Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (currentTab == AppTab.TUNER && tab != AppTab.TUNER) {
                                        tunerViewModel.stopListening()
                                        tunerViewModel.stopDrone()
                                    }
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    TabContent(
                        currentTab = currentTab,
                        scoresState = scoresState,
                        userDisplayName = userDisplayName,
                        selectedInstrument = selectedInstrument,
                        referenceA4Hz = referenceA4Hz,
                        transcriptionState = transcriptionState,
                        playingScoreId = playingScoreId,
                        tunerInstrument = tunerInstrument,
                        tunerA4 = tunerA4,
                        tunerIsListening = tunerIsListening,
                        tunerReading = tunerReading,
                        tunerHistory = tunerHistory,
                        lockedMidi = lockedMidi,
                        droneMidi = droneMidi,
                        showWrittenPitch = showWrittenPitch,
                        mainViewModel = mainViewModel,
                        tunerViewModel = tunerViewModel,
                        onSwitchTab = { currentTab = it },
                        onOpenScoreId = { openScoreId = it },
                        onSignOut = {
                            tunerViewModel.stopListening()
                            tunerViewModel.stopDrone()
                            mainViewModel.stopPlayback()
                            signOut(credentialManager, scope)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (currentTab == AppTab.TUNER && tab != AppTab.TUNER) {
                                        tunerViewModel.stopListening()
                                        tunerViewModel.stopDrone()
                                    }
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                TabContent(
                    currentTab = currentTab,
                    scoresState = scoresState,
                    userDisplayName = userDisplayName,
                    selectedInstrument = selectedInstrument,
                    referenceA4Hz = referenceA4Hz,
                    transcriptionState = transcriptionState,
                    playingScoreId = playingScoreId,
                    tunerInstrument = tunerInstrument,
                    tunerA4 = tunerA4,
                    tunerIsListening = tunerIsListening,
                    tunerReading = tunerReading,
                    tunerHistory = tunerHistory,
                    lockedMidi = lockedMidi,
                    droneMidi = droneMidi,
                    showWrittenPitch = showWrittenPitch,
                    mainViewModel = mainViewModel,
                    tunerViewModel = tunerViewModel,
                    onSwitchTab = { currentTab = it },
                    onOpenScoreId = { openScoreId = it },
                    onSignOut = {
                        tunerViewModel.stopListening()
                        tunerViewModel.stopDrone()
                        mainViewModel.stopPlayback()
                        signOut(credentialManager, scope)
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun TabContent(
    currentTab: AppTab,
    scoresState: ScoresUiState,
    userDisplayName: String,
    selectedInstrument: com.example.domain.InstrumentSpec,
    referenceA4Hz: Double,
    transcriptionState: com.example.ui.viewmodel.TranscriptionState,
    playingScoreId: String?,
    tunerInstrument: com.example.domain.InstrumentSpec,
    tunerA4: Double,
    tunerIsListening: Boolean,
    tunerReading: com.example.audio.TunerReading,
    tunerHistory: List<Float>,
    lockedMidi: Int?,
    droneMidi: Int?,
    showWrittenPitch: Boolean,
    mainViewModel: MainViewModel,
    tunerViewModel: TunerViewModel,
    onSwitchTab: (AppTab) -> Unit,
    onOpenScoreId: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (currentTab) {
        AppTab.SCORES -> ScoresLibraryScreen(
            uiState = scoresState,
            userDisplayName = userDisplayName,
            selectedInstrument = selectedInstrument,
            playingScoreId = playingScoreId,
            onOpenScore = { onOpenScoreId(it.id) },
            onPlayToggle = { score ->
                if (playingScoreId == score.id) {
                    mainViewModel.stopPlayback()
                } else {
                    mainViewModel.playScore(
                        scoreId = score.id,
                        notes = score.parsedNotes,
                        tempoBpm = score.tempoBpm.toInt(),
                        instrument = score.instrument,
                        timeSigNumerator = score.timeSigNumerator.toInt(),
                        metronomeEnabled = false,
                        loop = false
                    )
                }
            },
            onDeleteScore = { mainViewModel.deleteScore(it) },
            onCreateBlankScore = { title, inst ->
                mainViewModel.createBlankScore(title, inst) { id -> onOpenScoreId(id) }
            },
            onAddStarterScore = { tpl ->
                mainViewModel.createStarterScore(tpl) { id -> onOpenScoreId(id) }
            },
            onGoToTranscribe = { onSwitchTab(AppTab.TRANSCRIBE) },
            onGoToTuner = { onSwitchTab(AppTab.TUNER) },
            onSignOut = onSignOut,
            modifier = modifier
        )

        AppTab.TRANSCRIBE -> TranscribeScreen(
            selectedInstrument = selectedInstrument,
            transcriptionState = transcriptionState,
            onSelectInstrument = { mainViewModel.selectDefaultInstrument(it) },
            onTranscribeAudio = { bytes, mime, inst, title, bpm, dur ->
                mainViewModel.transcribeAudioBytes(bytes, mime, inst, title, bpm, dur)
            },
            onTranscribeBitmap = { bmp, inst, title ->
                mainViewModel.transcribeScoreBitmap(bmp, inst, title)
            },
            onComposeFromText = { desc, inst, bpm ->
                mainViewModel.composeFromDescription(desc, inst, bpm)
            },
            onOpenGeneratedScore = { id -> onOpenScoreId(id) },
            onResetState = { mainViewModel.clearTranscriptionState() },
            modifier = modifier
        )

        AppTab.TUNER -> TunerScreen(
            selectedInstrument = tunerInstrument,
            referenceA4Hz = tunerA4,
            isListening = tunerIsListening,
            reading = tunerReading,
            centsHistory = tunerHistory,
            lockedConcertMidi = lockedMidi,
            droneConcertMidi = droneMidi,
            showWrittenPitch = showWrittenPitch,
            onSelectInstrument = {
                tunerViewModel.selectInstrument(it)
                mainViewModel.selectDefaultInstrument(it)
            },
            onChangeReferenceA4 = {
                tunerViewModel.setReferenceA4Hz(it)
                mainViewModel.setReferenceA4Hz(it)
            },
            onStartListening = { tunerViewModel.startListening() },
            onStopListening = { tunerViewModel.stopListening() },
            onToggleWrittenPitch = { tunerViewModel.toggleWrittenPitchDisplay(it) },
            onToggleLockNote = { tunerViewModel.toggleLockNote(it) },
            onToggleDrone = { tunerViewModel.toggleDrone(it) },
            modifier = modifier
        )

        AppTab.TRANSPOSER -> TransposerScreen(
            referenceA4Hz = referenceA4Hz,
            onPreviewNote = { midi, inst -> mainViewModel.previewNote(midi, inst) },
            modifier = modifier
        )
    }
}
