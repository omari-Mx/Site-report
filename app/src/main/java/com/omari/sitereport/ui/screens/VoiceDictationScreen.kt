package com.omari.sitereport.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omari.sitereport.R
import com.omari.sitereport.data.model.DictationLanguage
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReformulatedObservation
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.media.VoiceDictationController
import com.omari.sitereport.media.VoiceMemoRecorder
import com.omari.sitereport.ui.components.AudioWaveformCanvas
import com.omari.sitereport.ui.components.PulsingRecordButton
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectLotSelector
import com.omari.sitereport.ui.components.VisaStatusSelector
import com.omari.sitereport.ui.theme.BlueprintNavy
import com.omari.sitereport.ui.theme.BlueprintNavyDark
import com.omari.sitereport.ui.theme.DarkBlueprintSurface
import com.omari.sitereport.ui.theme.SafetyAmber
import com.omari.sitereport.ui.viewmodel.AiActionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class VoiceCaptureMode(val label: String) {
    LIVE_DICTATION("Live Dictation"),
    AUDIO_MEMO("Audio Memo")
}

private val QUICK_ZONES = listOf(
    "Level 1",
    "Level 2",
    "Facade",
    "Roof",
    "MEP Room",
    "Lobby",
    "Basement"
)

private val QUICK_SITE_PHRASES = listOf(
    "Hairline crack observed",
    "Water intrusion / dampness",
    "Safety guardrail missing",
    "Incomplete installation",
    "Exposed wiring / conduit",
    "Re-inspection required"
)

private const val WAVEFORM_BAR_COUNT = 36

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceDictationScreen(
    projectName: String,
    observations: List<SiteObservation>,
    initialObservationId: String?,
    isArchived: Boolean,
    reportLanguage: ReportLanguage,
    onChangeLanguage: (ReportLanguage) -> Unit,
    aiState: AiActionState<ReformulatedObservation>,
    onResetAiState: () -> Unit,
    onReformulateTextWithAi: (
        rawComment: String,
        locationZone: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String
    ) -> Unit,
    onTranscribeAndReformulateAudio: (
        audioFilePath: String,
        existingNotes: String,
        locationZone: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String
    ) -> Unit,
    onSaveObservation: (SiteObservation, closeAfterSave: Boolean) -> Unit,
    onOpenAiStudio: (String?) -> Unit,
    onOpenFullEditor: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedObservationId by remember(initialObservationId) {
        mutableStateOf(initialObservationId)
    }
    val linkedObservation = remember(observations, selectedObservationId) {
        selectedObservationId?.let { id -> observations.firstOrNull { it.id == id } }
    }

    var title by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.title.orEmpty())
    }
    var locationZone by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.locationZone.orEmpty())
    }
    var rawTranscript by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.rawComment.orEmpty())
    }
    var professionalComment by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.professionalComment.orEmpty())
    }
    var recommendedAction by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.recommendedAction.orEmpty())
    }
    var category by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.parsedCategory ?: ObservationCategory.GENERAL)
    }
    var severity by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.parsedSeverity ?: ObservationSeverity.MEDIUM)
    }
    var visaStatus by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.parsedVisaStatus ?: ObservationVisaStatus.VO)
    }
    var subject by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.subject.orEmpty())
    }
    var photoLocalPath by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.photoLocalPath.orEmpty())
    }
    var photoBase64 by remember(linkedObservation?.id) {
        mutableStateOf(linkedObservation?.photoBase64.orEmpty())
    }

    var captureMode by remember { mutableStateOf(VoiceCaptureMode.LIVE_DICTATION) }
    var selectedTone by remember { mutableStateOf(ReformulationTone.FORMAL_ENGINEERING) }
    var dictationLanguage by remember {
        mutableStateOf(DictationLanguage.defaultForReportLanguage(reportLanguage))
    }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    // Live dictation controller
    val dictationController = remember(context) {
        VoiceDictationController(context) { spokenSegment ->
            rawTranscript = if (rawTranscript.isBlank()) {
                spokenSegment
            } else {
                "${rawTranscript.trimEnd()} $spokenSegment"
            }.take(3000)
        }
    }
    val dictationState by dictationController.state.collectAsStateWithLifecycle()

    // Field voice memo recorder
    val memoRecorder = remember(context) {
        VoiceMemoRecorder(context, scope)
    }
    val memoState by memoRecorder.state.collectAsStateWithLifecycle()

    // Elapsed dictation timer
    var dictationElapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dictationState.listening) {
        if (dictationState.listening) {
            val startTime = System.currentTimeMillis()
            while (dictationState.listening) {
                dictationElapsedMs = System.currentTimeMillis() - startTime
                delay(200L)
            }
        } else {
            dictationElapsedMs = 0L
        }
    }

    // Rolling waveform amplitude buffer
    val waveformBars = remember {
        mutableStateListOf<Float>().apply {
            repeat(WAVEFORM_BAR_COUNT) { idx ->
                add(0.18f + (idx % 5) * 0.06f)
            }
        }
    }

    val isRecordingActive = dictationState.listening || memoState.isRecording
    val activeAudioLevel = when {
        dictationState.listening -> dictationState.audioLevel
        memoState.isRecording -> memoState.amplitude
        else -> 0f
    }

    LaunchedEffect(isRecordingActive, memoState.isPlaying) {
        var tick = 0
        while (isRecordingActive || memoState.isPlaying) {
            val nextSample = if (isRecordingActive) {
                (activeAudioLevel * 0.85f + 0.12f).coerceIn(0.1f, 1f)
            } else {
                // Smooth rhythmic motion during playback
                (0.25f + 0.45f * kotlin.math.abs(kotlin.math.sin(tick * 0.45))).toFloat()
            }
            if (waveformBars.size >= WAVEFORM_BAR_COUNT) {
                waveformBars.removeAt(0)
            }
            waveformBars.add(nextSample)
            tick++
            delay(85L)
        }
    }

    DisposableEffect(dictationController, memoRecorder) {
        onDispose {
            dictationController.releaseRecognizer()
            memoRecorder.release()
            onResetAiState()
        }
    }

    // Apply AI reformulation / audio transcription results directly into fields
    LaunchedEffect(aiState) {
        if (aiState is AiActionState.Success) {
            val result = aiState.result
            if (result.transcribedSpeech.isNotBlank()) {
                rawTranscript = if (rawTranscript.isBlank()) {
                    result.transcribedSpeech
                } else if (!rawTranscript.contains(result.transcribedSpeech, ignoreCase = true)) {
                    "${rawTranscript.trimEnd()}\n${result.transcribedSpeech}".take(3000)
                } else {
                    rawTranscript
                }
            }
            if (result.suggestedTitle.isNotBlank()) title = result.suggestedTitle
            if (result.professionalComment.isNotBlank()) professionalComment = result.professionalComment
            if (result.recommendedAction.isNotBlank()) recommendedAction = result.recommendedAction
            category = result.suggestedCategory
            severity = result.suggestedSeverity
            localError = null
        }
    }

    // Zero-permission Photo Picker for attaching a site photo to a voice observation
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isSavingPhoto = true
                localError = null
                try {
                    val saved = PhotoStorageHelper.saveObservationPhoto(context, uri)
                    photoLocalPath = saved.localPath
                    photoBase64 = saved.base64Thumbnail
                } catch (e: Exception) {
                    localError = e.localizedMessage ?: "Unable to attach site photo."
                } finally {
                    isSavingPhoto = false
                }
            }
        }
    }

    fun triggerVoiceCapture() {
        localError = null
        dictationController.clearError()
        memoRecorder.clearError()
        when (captureMode) {
            VoiceCaptureMode.LIVE_DICTATION -> {
                if (dictationState.listening) {
                    dictationController.stopListening()
                } else {
                    memoRecorder.stopPlayback()
                    dictationController.startListening(dictationLanguage.languageTag)
                }
            }
            VoiceCaptureMode.AUDIO_MEMO -> {
                if (memoState.isRecording) {
                    memoRecorder.stopRecording()
                } else {
                    dictationController.stopListening()
                    memoRecorder.startRecording()
                }
            }
        }
    }

    // Runtime RECORD_AUDIO permission request
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            triggerVoiceCapture()
        } else {
            localError = "Microphone permission is required for voice recording. You can still type your observation below."
        }
    }

    fun requestMicAndToggle() {
        if (isArchived) return
        if (isRecordingActive) {
            triggerVoiceCapture()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            triggerVoiceCapture()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun resetForNextObservation() {
        selectedObservationId = null
        title = ""
        rawTranscript = ""
        professionalComment = ""
        recommendedAction = ""
        category = ObservationCategory.GENERAL
        severity = ObservationSeverity.MEDIUM
        visaStatus = ObservationVisaStatus.VO
        subject = ""
        photoLocalPath = ""
        photoBase64 = ""
        memoRecorder.discardRecording()
        onResetAiState()
        localError = null
    }

    fun buildAndSave(closeAfterSave: Boolean) {
        if (rawTranscript.isBlank() && professionalComment.isBlank() && photoLocalPath.isBlank() && photoBase64.isBlank()) {
            localError = "Speak or type an observation note before saving."
            return
        }
        if (dictationState.listening) dictationController.stopListening()
        if (memoState.isRecording) memoRecorder.stopRecording()
        memoRecorder.stopPlayback()

        val resolvedTitle = title.trim().ifBlank {
            val baseText = professionalComment.ifBlank { rawTranscript }.trim()
            val snippet = baseText.lineSequence().firstOrNull().orEmpty().take(54).trim()
            when {
                snippet.isNotBlank() -> snippet
                locationZone.isNotBlank() -> "Voice Note – ${locationZone.trim()}"
                else -> "Site Voice Observation"
            }
        }

        val observationToSave = (linkedObservation ?: SiteObservation()).copy(
            title = resolvedTitle.take(150),
            locationZone = locationZone.trim().take(120),
            category = category.name,
            severity = severity.name,
            visaStatus = visaStatus.name,
            subject = subject.trim().take(80),
            rawComment = rawTranscript.trim().take(3000),
            professionalComment = professionalComment.trim().take(5000),
            recommendedAction = recommendedAction.trim().take(2000),
            photoLocalPath = photoLocalPath,
            photoBase64 = photoBase64
        )
        onSaveObservation(observationToSave, closeAfterSave)
        if (!closeAfterSave) {
            resetForNextObservation()
        }
    }

    val isAiBusy = aiState is AiActionState.Loading
    val hasRecordedMemo = !memoState.recordedFilePath.isNullOrBlank()
    val hasContentToPolish = hasRecordedMemo || rawTranscript.isNotBlank() || photoLocalPath.isNotBlank() || photoBase64.isNotBlank()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.voice_screen_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (projectName.isNotBlank()) {
                            Text(
                                text = projectName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("voice_dictation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    val existingId = linkedObservation?.id
                    if (!existingId.isNullOrBlank()) {
                        TextButton(
                            onClick = { onOpenFullEditor(existingId) },
                            modifier = Modifier.testTag("voice_open_full_editor_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Full Editor")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            if (!isArchived) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { buildAndSave(closeAfterSave = false) },
                            enabled = !isAiBusy && !isRecordingActive,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("voice_save_and_next_button")
                        ) {
                            Text(
                                text = "Save & Next",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { buildAndSave(closeAfterSave = true) },
                            enabled = !isAiBusy && !isRecordingActive,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("voice_save_observation_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (linkedObservation != null) "Update Note" else "Save to Report",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Target Observation / Site Photo Linker Strip
                ObservationLinkStrip(
                    observations = observations,
                    selectedObservationId = selectedObservationId,
                    onSelectNew = {
                        if (!isRecordingActive) {
                            selectedObservationId = null
                            onResetAiState()
                        }
                    },
                    onSelectExisting = { obs ->
                        if (!isRecordingActive) {
                            selectedObservationId = obs.id
                            onResetAiState()
                        }
                    }
                )

                // 2. Architectural Acoustic Recording Studio Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = BlueprintNavyDark,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(BlueprintNavy, BlueprintNavyDark, DarkBlueprintSurface)
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Capture Mode Segmented Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            VoiceCaptureMode.entries.forEach { mode ->
                                val selected = captureMode == mode
                                Surface(
                                    onClick = {
                                        if (!isRecordingActive) {
                                            captureMode = mode
                                            localError = null
                                            dictationController.clearError()
                                            memoRecorder.clearError()
                                        }
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) Color.White else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("voice_mode_${mode.name.lowercase(Locale.US)}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = if (mode == VoiceCaptureMode.LIVE_DICTATION) {
                                                Icons.Filled.RecordVoiceOver
                                            } else {
                                                Icons.Filled.GraphicEq
                                            },
                                            contentDescription = null,
                                            tint = if (selected) BlueprintNavyDark else Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) BlueprintNavyDark else Color.White.copy(alpha = 0.9f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        // Status Pill + Elapsed Timer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val statusLabel = when {
                                dictationState.listening -> "LISTENING LIVE"
                                memoState.isRecording -> "RECORDING MEMO"
                                memoState.isPlaying -> "PLAYING MEMO"
                                hasRecordedMemo -> "MEMO READY"
                                else -> "READY TO SPEAK"
                            }
                            val statusDotColor = when {
                                isRecordingActive -> SafetyAmber
                                memoState.isPlaying -> Color(0xFF8EC0F2)
                                hasRecordedMemo -> Color(0xFF5EEAD4)
                                else -> Color.White.copy(alpha = 0.45f)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor)
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }

                            val displayMs = when {
                                dictationState.listening -> dictationElapsedMs
                                memoState.isRecording -> memoState.elapsedMs
                                memoState.isPlaying -> memoState.playbackPositionMs
                                hasRecordedMemo -> memoState.durationMs
                                else -> 0L
                            }
                            Text(
                                text = formatElapsedMs(displayMs),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isRecordingActive) SafetyAmber else Color.White
                            )
                        }

                        // Live Acoustic Waveform Canvas
                        AudioWaveformCanvas(
                            amplitudes = waveformBars,
                            isActive = isRecordingActive,
                            isPlayback = memoState.isPlaying
                        )

                        // Streaming Partial Transcript Preview (Live Dictation)
                        if (dictationState.listening || dictationState.partialTranscript.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = dictationState.partialTranscript.ifBlank {
                                        "Speak your observation clearly…"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = Color(0xFFFFE4D2),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }

                        // Centerpiece Pulsing Microphone Record/Stop Trigger
                        PulsingRecordButton(
                            isActive = isRecordingActive,
                            audioLevel = activeAudioLevel,
                            enabled = !isArchived,
                            contentDescription = if (isRecordingActive) {
                                stringResource(R.string.obs_voice_stop)
                            } else {
                                stringResource(R.string.cd_record_voice)
                            },
                            testTag = "voice_studio_record_button",
                            onClick = { requestMicAndToggle() }
                        )

                        Text(
                            text = when {
                                isArchived -> "This site visit is archived and read-only."
                                dictationState.listening -> "Tap stop when finished — spoken text appends to your notes."
                                memoState.isRecording -> "Recording high-clarity site audio memo — tap stop to finish."
                                captureMode == VoiceCaptureMode.LIVE_DICTATION -> "Tap the mic to speak in ${dictationLanguage.label} — AI reformulates to ${reportLanguage.label}"
                                else -> "Record a voice memo (Darija, Arabic, FR, EN) — AI transcribes & reformulates to ${reportLanguage.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )

                        // Recorded Audio Memo Playback Controls
                        if (captureMode == VoiceCaptureMode.AUDIO_MEMO && hasRecordedMemo && !memoState.isRecording) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    IconButton(
                                        onClick = { memoRecorder.togglePlayback() },
                                        modifier = Modifier.testTag("voice_memo_play_button")
                                    ) {
                                        Icon(
                                            imageVector = if (memoState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (memoState.isPlaying) "Pause voice memo" else "Play voice memo",
                                            tint = Color.White
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Recorded Field Memo (${formatElapsedMs(memoState.durationMs)})",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val progress = if (memoState.durationMs > 0L) {
                                            (memoState.playbackPositionMs.toFloat() / memoState.durationMs.toFloat())
                                                .coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            color = SafetyAmber,
                                            trackColor = Color.White.copy(alpha = 0.2f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { memoRecorder.discardRecording() },
                                        modifier = Modifier.testTag("voice_memo_discard_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Discard voice memo",
                                            tint = Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                        }

                        // Spoken Input Language Strip (Darija / Arabic / French / English)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "SPOKEN LANGUAGE (SPEAK IN DARIJA, ARABIC, FR, EN)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(DictationLanguage.entries) { _, dLang ->
                                    FilterChip(
                                        selected = dictationLanguage == dLang,
                                        onClick = { dictationLanguage = dLang },
                                        label = { Text(dLang.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.08f),
                                            labelColor = Color.White.copy(alpha = 0.85f),
                                            selectedContainerColor = Color(0xFF0F766E),
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = dictationLanguage == dLang,
                                            borderColor = Color.White.copy(alpha = 0.18f),
                                            selectedBorderColor = Color(0xFF14B8A6)
                                        ),
                                        modifier = Modifier.testTag("dictation_lang_${dLang.name.lowercase(Locale.US)}")
                                    )
                                }
                            }
                            Text(
                                text = "REPORT OUTPUT LANGUAGE (AI REFORMULATION)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(ReportLanguage.entries) { _, lang ->
                                    FilterChip(
                                        selected = reportLanguage == lang,
                                        onClick = { onChangeLanguage(lang) },
                                        label = { Text(lang.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.08f),
                                            labelColor = Color.White.copy(alpha = 0.85f),
                                            selectedContainerColor = SafetyAmber,
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = reportLanguage == lang,
                                            borderColor = Color.White.copy(alpha = 0.18f),
                                            selectedBorderColor = SafetyAmber
                                        ),
                                        modifier = Modifier.testTag("voice_lang_${lang.name.lowercase(Locale.US)}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Error Banner (Dictation / Audio / Local Validation)
                val activeError = localError ?: dictationState.errorMessage ?: memoState.errorMessage
                if (!activeError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = activeError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    localError = null
                                    dictationController.clearError()
                                    memoRecorder.clearError()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // 3. Spoken Transcript & Field Notes Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Spoken Field Notes",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val wordCount = remember(rawTranscript) {
                                    rawTranscript.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                                }
                                Text(
                                    text = "$wordCount ${if (wordCount == 1) "word" else "words"} captured",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (rawTranscript.isNotBlank() && !isArchived) {
                                TextButton(
                                    onClick = { rawTranscript = "" },
                                    modifier = Modifier.testTag("voice_clear_transcript_button")
                                ) {
                                    Text("Clear")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = rawTranscript,
                            onValueChange = { rawTranscript = it.take(3000) },
                            enabled = !isArchived,
                            placeholder = {
                                Text("Your spoken inspection notes will appear here as you dictate. You can also edit or type directly…")
                            },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_transcript_input")
                        )

                        // Quick Site Phrase Chips
                        if (!isArchived) {
                            Text(
                                text = "Quick Field Tags",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(QUICK_SITE_PHRASES) { idx, phrase ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            rawTranscript = if (rawTranscript.isBlank()) {
                                                "$phrase."
                                            } else {
                                                "${rawTranscript.trimEnd()} $phrase."
                                            }.take(3000)
                                        },
                                        label = { Text("+ $phrase") },
                                        modifier = Modifier.testTag("voice_quick_phrase_$idx")
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Site Zone & Linked Photo Context Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Place,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Zone & Photo Context",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            if (!isArchived) {
                                TextButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isSavingPhoto,
                                    modifier = Modifier.testTag("voice_attach_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (photoLocalPath.isNotBlank() || photoBase64.isNotBlank()) "Change Photo" else "Attach Photo")
                                }
                            }
                        }

                        if (photoLocalPath.isNotBlank() || photoBase64.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteImageView(
                                    localPath = photoLocalPath,
                                    base64Fallback = photoBase64,
                                    contentDescription = stringResource(R.string.cd_site_photo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = linkedObservation?.title?.ifBlank { "Attached Site Photo" }
                                            ?: "Attached Site Photo",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "AI will analyze this photo together with your voice note.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!isArchived && linkedObservation == null) {
                                    IconButton(
                                        onClick = {
                                            photoLocalPath = ""
                                            photoBase64 = ""
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove attached photo"
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = locationZone,
                            onValueChange = { locationZone = it.take(120) },
                            enabled = !isArchived,
                            label = { Text("Location / Zone") },
                            placeholder = { Text("e.g., Level 2 – North Corridor") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_zone_input")
                        )

                        if (!isArchived) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(QUICK_ZONES) { idx, zone ->
                                    FilterChip(
                                        selected = locationZone.equals(zone, ignoreCase = true),
                                        onClick = { locationZone = zone },
                                        label = { Text(zone) },
                                        modifier = Modifier.testTag("voice_zone_chip_$idx")
                                    )
                                }
                            }

                            VisaStatusSelector(
                                selectedStatus = visaStatus,
                                onSelect = { visaStatus = it }
                            )

                            SubjectLotSelector(
                                subject = subject,
                                onSubjectChange = { subject = it }
                            )
                        }
                    }
                }

                // 5. AI Professional Reformulation Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "AI Professional Reformulation",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            if (!isArchived) {
                                TextButton(
                                    onClick = { onOpenAiStudio(selectedObservationId) },
                                    modifier = Modifier.testTag("voice_open_ai_studio_button")
                                ) {
                                    Text("Studio")
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ReformulationTone.entries.forEach { tone ->
                                FilterChip(
                                    selected = selectedTone == tone,
                                    onClick = { selectedTone = tone },
                                    label = { Text(tone.label) },
                                    modifier = Modifier.testTag("voice_tone_${tone.name.lowercase(Locale.US)}")
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (dictationState.listening) dictationController.stopListening()
                                if (memoState.isRecording) memoRecorder.stopRecording()
                                memoRecorder.stopPlayback()
                                val audioPath = memoState.recordedFilePath
                                if (captureMode == VoiceCaptureMode.AUDIO_MEMO && !audioPath.isNullOrBlank()) {
                                    onTranscribeAndReformulateAudio(
                                        audioPath,
                                        rawTranscript,
                                        locationZone,
                                        selectedTone,
                                        reportLanguage,
                                        photoLocalPath,
                                        photoBase64
                                    )
                                } else {
                                    onReformulateTextWithAi(
                                        rawTranscript,
                                        locationZone,
                                        selectedTone,
                                        reportLanguage,
                                        photoLocalPath,
                                        photoBase64
                                    )
                                }
                            },
                            enabled = !isArchived && !isAiBusy && !isRecordingActive && hasContentToPolish,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("voice_ai_polish_button")
                        ) {
                            if (isAiBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasRecordedMemo && captureMode == VoiceCaptureMode.AUDIO_MEMO) {
                                        "Transcribing & Refining…"
                                    } else {
                                        stringResource(R.string.obs_ai_generating)
                                    }
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasRecordedMemo && captureMode == VoiceCaptureMode.AUDIO_MEMO) {
                                        "Transcribe Audio & Polish with AI"
                                    } else {
                                        "Reformulate Note with AI"
                                    }
                                )
                            }
                        }

                        if (aiState is AiActionState.Error) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (professionalComment.isNotBlank() || title.isNotBlank() || recommendedAction.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SeverityBadge(severity = severity)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = title,
                                onValueChange = { title = it.take(150) },
                                enabled = !isArchived,
                                label = { Text("Observation Headline") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_polished_title_input")
                            )

                            OutlinedTextField(
                                value = professionalComment,
                                onValueChange = { professionalComment = it.take(5000) },
                                enabled = !isArchived,
                                label = { Text("Client-Ready Professional Wording") },
                                minLines = 3,
                                maxLines = 7,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_polished_comment_input")
                            )

                            OutlinedTextField(
                                value = recommendedAction,
                                onValueChange = { recommendedAction = it.take(2000) },
                                enabled = !isArchived,
                                label = { Text("Recommended Action") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_polished_action_input")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ObservationLinkStrip(
    observations: List<SiteObservation>,
    selectedObservationId: String?,
    onSelectNew: () -> Unit,
    onSelectExisting: (SiteObservation) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Attach Voice Note To",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            item(key = "new_voice_note") {
                val isSelected = selectedObservationId == null
                Surface(
                    onClick = onSelectNew,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("voice_link_new_observation")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "New Voice Note",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            itemsIndexed(observations, key = { _, obs -> obs.id }) { index, obs ->
                val isSelected = selectedObservationId == obs.id
                val needsNote = obs.rawComment.isBlank() && obs.professionalComment.isBlank()
                Surface(
                    onClick = { onSelectExisting(obs) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("voice_link_obs_${obs.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank()) {
                            SiteImageView(
                                localPath = obs.photoLocalPath,
                                base64Fallback = obs.photoBase64,
                                contentDescription = "Observation thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(verticalArrangement = Arrangement.Center) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "OBS-%02d", index + 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (needsNote) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(SafetyAmber)
                                    )
                                }
                            }
                            Text(
                                text = obs.locationZone.ifBlank { obs.title.ifBlank { "Site Photo" } },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 110.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsedMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
