package com.omari.sitereport.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omari.sitereport.R
import com.omari.sitereport.data.model.DictationLanguage
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ReformulatedObservation
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.media.VoiceDictationController
import com.omari.sitereport.ui.components.PhotoAnnotatorDialog
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectLotSelector
import com.omari.sitereport.ui.components.VisaStatusSelector
import com.omari.sitereport.ui.viewmodel.AiActionState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ObservationEditorScreen(
    projectName: String,
    initialObservation: SiteObservation?,
    reportLanguage: ReportLanguage,
    onChangeLanguage: (ReportLanguage) -> Unit,
    aiState: AiActionState<ReformulatedObservation>,
    onResetAiState: () -> Unit,
    onReformulateWithAi: (
        rawComment: String,
        locationZone: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String
    ) -> Unit,
    onSave: (SiteObservation) -> Unit,
    onBack: () -> Unit,
    projectIntervenants: List<ProjectIntervenant> = emptyList(),
    projectPlans: List<ProjectPlan> = emptyList(),
    allVisitObservations: List<SiteObservation> = emptyList(),
    initialPlanId: String = "",
    initialPlanPageIndex: Int = 0,
    initialPinX: Float = -1f,
    initialPinY: Float = -1f,
    onImportPdfPlan: ((Uri) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.title.orEmpty())
    }
    var locationZone by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.locationZone.orEmpty())
    }
    var category by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.parsedCategory ?: ObservationCategory.GENERAL)
    }
    var severity by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.parsedSeverity ?: ObservationSeverity.MEDIUM)
    }
    var visaStatus by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.parsedVisaStatus ?: ObservationVisaStatus.VO)
    }
    var subject by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.subject.orEmpty())
    }
    var resolutionStatus by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.parsedResolution ?: ResolutionStatus.OPEN)
    }
    var assignedTo by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.assignedTo.orEmpty())
    }
    var dueDate by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.dueDate.orEmpty())
    }
    var rawComment by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.rawComment.orEmpty())
    }
    var professionalComment by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.professionalComment.orEmpty())
    }
    var recommendedAction by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.recommendedAction.orEmpty())
    }
    var photoLocalPath by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.photoLocalPath.orEmpty())
    }
    var photoBase64 by remember(initialObservation?.id) {
        mutableStateOf(initialObservation?.photoBase64.orEmpty())
    }
    var planId by remember(initialObservation?.id, initialPlanId) {
        mutableStateOf(
            initialObservation?.planId?.ifBlank { initialPlanId } ?: initialPlanId
        )
    }
    var planPageIndex by remember(initialObservation?.id, initialPlanPageIndex) {
        mutableIntStateOf(
            if (initialObservation != null && initialObservation.hasPlanPin) {
                initialObservation.planPageIndex
            } else {
                initialPlanPageIndex
            }
        )
    }
    var planPinX by remember(initialObservation?.id, initialPinX) {
        mutableFloatStateOf(
            if (initialObservation != null && initialObservation.hasPlanPin) {
                initialObservation.planPinX
            } else {
                initialPinX
            }
        )
    }
    var planPinY by remember(initialObservation?.id, initialPinY) {
        mutableFloatStateOf(
            if (initialObservation != null && initialObservation.hasPlanPin) {
                initialObservation.planPinY
            } else {
                initialPinY
            }
        )
    }
    var showPlanPickerDialog by remember { mutableStateOf(false) }
    var selectedTone by remember { mutableStateOf(ReformulationTone.FORMAL_ENGINEERING) }
    var dictationLanguage by remember {
        mutableStateOf(DictationLanguage.defaultForReportLanguage(reportLanguage))
    }
    var showAnnotator by remember { mutableStateOf(false) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Camera capture URI holder
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Voice dictation controller
    val dictationController = remember(context) {
        VoiceDictationController(context) { spokenSegment ->
            rawComment = if (rawComment.isBlank()) {
                spokenSegment
            } else {
                "${rawComment.trimEnd()} $spokenSegment"
            }.take(3000)
        }
    }
    val dictationState by dictationController.state.collectAsStateWithLifecycle()

    DisposableEffect(dictationController) {
        onDispose {
            dictationController.releaseRecognizer()
            onResetAiState()
        }
    }

    // Apply AI reformulation results directly into editable fields
    LaunchedEffect(aiState) {
        if (aiState is AiActionState.Success) {
            val result = aiState.result
            if (result.suggestedTitle.isNotBlank()) title = result.suggestedTitle
            if (result.professionalComment.isNotBlank()) professionalComment = result.professionalComment
            if (result.recommendedAction.isNotBlank()) recommendedAction = result.recommendedAction
            category = result.suggestedCategory
            severity = result.suggestedSeverity
            validationError = null
        }
    }

    fun persistPhotoUri(uri: Uri) {
        scope.launch {
            isSavingPhoto = true
            mediaError = null
            try {
                val saved = PhotoStorageHelper.saveObservationPhoto(context, uri)
                photoLocalPath = saved.localPath
                photoBase64 = saved.base64Thumbnail
            } catch (e: Exception) {
                mediaError = e.localizedMessage ?: "Failed to save site photo."
            } finally {
                isSavingPhoto = false
            }
        }
    }

    // System camera launcher
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            persistPhotoUri(captured)
        }
        pendingCameraUri = null
    }

    // Runtime CAMERA permission launcher
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (uri, _) = PhotoStorageHelper.createTempCameraCapture(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            mediaError = "Camera permission denied. You can choose an existing photo instead."
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            persistPhotoUri(uri)
        }
    }

    // Runtime RECORD_AUDIO permission launcher
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            dictationController.startListening(dictationLanguage.languageTag)
        } else {
            mediaError = "Microphone permission is required for voice dictation. You can type your note instead."
        }
    }

    fun handleTakePhotoClick() {
        mediaError = null
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            val (uri, _) = PhotoStorageHelper.createTempCameraCapture(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun handleMicToggle() {
        mediaError = null
        dictationController.clearError()
        if (dictationState.listening) {
            dictationController.stopListening()
        } else {
            val hasMicPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMicPerm) {
                dictationController.startListening(dictationLanguage.languageTag)
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (initialObservation == null) {
                            stringResource(R.string.obs_new_title)
                        } else {
                            stringResource(R.string.obs_edit_title)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("obs_editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            val effectiveTitle = title.trim().ifBlank {
                                rawComment.trim().take(60).ifBlank { "Site Observation" }
                            }
                            if (effectiveTitle.isBlank()) {
                                validationError = "Please provide an observation title or comment."
                                return@Button
                            }
                            val updated = (initialObservation ?: SiteObservation()).copy(
                                title = effectiveTitle.take(150),
                                locationZone = locationZone.trim().take(120),
                                category = category.name,
                                severity = severity.name,
                                visaStatus = visaStatus.name,
                                subject = subject.trim().take(80),
                                resolutionStatus = resolutionStatus.name,
                                assignedTo = assignedTo.trim().take(120),
                                dueDate = dueDate.trim().take(40),
                                rawComment = rawComment.trim().take(3000),
                                professionalComment = professionalComment.trim().take(5000),
                                recommendedAction = recommendedAction.trim().take(2000),
                                photoLocalPath = photoLocalPath,
                                photoBase64 = photoBase64,
                                planId = if (planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f) planId else "",
                                planPageIndex = if (planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f) planPageIndex else 0,
                                planPinX = if (planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f) planPinX else -1f,
                                planPinY = if (planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f) planPinY else -1f
                            )
                            onSave(updated)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_observation_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.obs_save), style = MaterialTheme.typography.labelLarge)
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
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // --- STEP 1: SITE PHOTO ---
                StepSectionCard(stepNumber = "01", title = "Site Photo") {
                    val hasPhoto = photoLocalPath.isNotBlank() || photoBase64.isNotBlank()
                    if (hasPhoto) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            SiteImageView(
                                localPath = photoLocalPath,
                                base64Fallback = photoBase64,
                                contentDescription = stringResource(R.string.cd_site_photo),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        photoLocalPath = ""
                                        photoBase64 = ""
                                    },
                                    modifier = Modifier.testTag("remove_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove photo",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = { showAnnotator = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("annotate_photo_button")
                        ) {
                            Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Annotate Photo (Arrows, Circles & Markup)")
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSavingPhoto) {
                                CircularProgressIndicator()
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "Capture or attach a photo of the area",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { handleTakePhotoClick() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("take_photo_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.obs_take_photo))
                        }
                        OutlinedButton(
                            onClick = {
                                mediaError = null
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("choose_photo_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.obs_choose_photo))
                        }
                    }

                    mediaError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // --- STEP 2: SPEAK OR TYPE FIELD OBSERVATION ---
                StepSectionCard(stepNumber = "02", title = "Speak or Record Field Comment") {
                    val pulseScale by animateFloatAsState(
                        targetValue = if (dictationState.listening) 1.0f + (dictationState.audioLevel * 0.25f) else 1.0f,
                        label = "micPulse"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (dictationState.listening) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .scale(pulseScale)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f))
                                )
                            }
                            Surface(
                                onClick = { handleMicToggle() },
                                shape = CircleShape,
                                color = if (dictationState.listening) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("voice_record_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (dictationState.listening) Icons.Filled.Stop else Icons.Filled.Mic,
                                        contentDescription = stringResource(R.string.cd_record_voice),
                                        tint = MaterialTheme.colorScheme.onSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (dictationState.listening) {
                                    "Listening… speak your site observation"
                                } else {
                                    stringResource(R.string.obs_voice_start)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (dictationState.listening) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = if (dictationState.partialTranscript.isNotBlank()) {
                                    "\"${dictationState.partialTranscript}\""
                                } else {
                                    "Speak in Darija, Arabic, French, or English (${dictationLanguage.label}) — AI understands & reformulates cleanly."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DictationLanguage.entries.forEach { dLang ->
                            FilterChip(
                                selected = dictationLanguage == dLang,
                                onClick = { dictationLanguage = dLang },
                                label = { Text(dLang.label) },
                                modifier = Modifier.testTag("editor_dictation_lang_${dLang.name}")
                            )
                        }
                    }

                    dictationState.errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    OutlinedTextField(
                        value = rawComment,
                        onValueChange = { rawComment = it.take(3000); validationError = null },
                        label = { Text("Raw Field Note / Voice Transcript") },
                        placeholder = { Text("Tap the microphone to dictate or type rough field notes here…") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("raw_comment_input")
                    )

                    OutlinedTextField(
                        value = locationZone,
                        onValueChange = { locationZone = it.take(120) },
                        label = { Text("Location / Zone (optional)") },
                        placeholder = { Text("e.g., Level 2 – North Elevation, Room 204") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("location_zone_input")
                    )

                    // PDF Plan Pin Link Section
                    val hasPin = planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f
                    val linkedPlan = projectPlans.firstOrNull { it.id == planId }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasPin) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (hasPin) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasPin) Icons.Filled.LocationOn else Icons.Filled.Map,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasPin) {
                                            "Repère lié au Plan PDF"
                                        } else {
                                            "Emplacement sur le Plan PDF"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (hasPin) {
                                            "${linkedPlan?.title ?: "Plan PDF"} • Page ${planPageIndex + 1} (${(planPinX * 100).toInt()}%, ${(planPinY * 100).toInt()}%)"
                                        } else if (projectPlans.isEmpty()) {
                                            "Injectez un plan PDF pour placer un repère numéroté lié à ce commentaire."
                                        } else {
                                            "Aucun point positionné sur le plan pour cette remarque."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { showPlanPickerDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("obs_pick_plan_pin_button")
                                ) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (hasPin) "Déplacer le repère" else "Placer sur le Plan PDF")
                                }
                                if (hasPin) {
                                    OutlinedButton(
                                        onClick = {
                                            planId = ""
                                            planPageIndex = 0
                                            planPinX = -1f
                                            planPinY = -1f
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("obs_clear_plan_pin_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.LocationOff,
                                            contentDescription = "Retirer le repère du plan",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // --- STEP 3: AI PROFESSIONAL REFORMULATION ---
                StepSectionCard(stepNumber = "03", title = "AI Professional Reformulation") {
                    Text(
                        text = "Report Tone",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReformulationTone.entries.forEach { tone ->
                            FilterChip(
                                selected = selectedTone == tone,
                                onClick = { selectedTone = tone },
                                label = { Text(tone.label) },
                                modifier = Modifier.testTag("tone_chip_${tone.name}")
                            )
                        }
                    }

                    Text(
                        text = "Output Language",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReportLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = reportLanguage == lang,
                                onClick = { onChangeLanguage(lang) },
                                label = { Text(lang.label) },
                                modifier = Modifier.testTag("language_chip_${lang.name}")
                            )
                        }
                    }

                    val isAiLoading = aiState is AiActionState.Loading
                    Button(
                        onClick = {
                            onReformulateWithAi(
                                rawComment,
                                locationZone,
                                selectedTone,
                                reportLanguage,
                                photoLocalPath,
                                photoBase64
                            )
                        },
                        enabled = !isAiLoading && (rawComment.isNotBlank() || photoLocalPath.isNotBlank() || photoBase64.isNotBlank()),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("ai_reformulate_button")
                    ) {
                        if (isAiLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onSecondary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(stringResource(R.string.obs_ai_generating))
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.obs_ai_reformulate))
                        }
                    }

                    if (aiState is AiActionState.Error) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(150); validationError = null },
                        label = { Text("Observation Headline") },
                        placeholder = { Text("AI suggests a clear headline, or type your own") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("observation_title_input")
                    )

                    OutlinedTextField(
                        value = professionalComment,
                        onValueChange = { professionalComment = it.take(5000) },
                        label = { Text("Professional Client Report Observation") },
                        placeholder = { Text("Tap 'Reformulate with AI' to generate polished wording for your client PDF…") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("professional_comment_input")
                    )

                    OutlinedTextField(
                        value = recommendedAction,
                        onValueChange = { recommendedAction = it.take(2000) },
                        label = { Text("Recommended Action") },
                        placeholder = { Text("Suggested corrective step for contractor or team") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recommended_action_input")
                    )

                    // Visa Status (VSO / VO / RF / NC) & Optional Technical Subject (ELEC / STR / FLD / CVC / PLB / EVAC / PCI / SPK)
                    VisaStatusSelector(
                        selectedStatus = visaStatus,
                        onSelect = { visaStatus = it }
                    )

                    SubjectLotSelector(
                        subject = subject,
                        onSubjectChange = { subject = it }
                    )

                    // Category & Severity selectors
                    Text(
                        text = "Trade / Category",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ObservationCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) },
                                modifier = Modifier.testTag("category_chip_${cat.name}")
                            )
                        }
                    }

                    Text(
                        text = "Priority / Severity",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ObservationSeverity.entries.forEach { sev ->
                            FilterChip(
                                selected = severity == sev,
                                onClick = { severity = sev },
                                label = { Text(sev.label) },
                                modifier = Modifier.testTag("severity_chip_${sev.name}")
                            )
                        }
                    }

                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // --- STEP 4: TRACKING & ASSIGNMENT ---
                StepSectionCard(stepNumber = "04", title = "Tracking & Assignment") {
                    Text(
                        text = "Resolution Status",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResolutionStatus.entries.forEach { res ->
                            FilterChip(
                                selected = resolutionStatus == res,
                                onClick = { resolutionStatus = res },
                                label = { Text(res.label) },
                                modifier = Modifier.testTag("resolution_chip_${res.name}")
                            )
                        }
                    }

                    if (projectIntervenants.isNotEmpty()) {
                        Text(
                            text = "Assign to Project Intervenant",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            projectIntervenants.forEach { iv ->
                                val label = iv.displayLabel
                                val isSelected = assignedTo.equals(label, ignoreCase = true) ||
                                    assignedTo.equals(iv.name, ignoreCase = true)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { assignedTo = label.take(120) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("assign_intervenant_chip_${iv.id}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = assignedTo,
                            onValueChange = { assignedTo = it.take(120) },
                            label = { Text("Assigned To") },
                            placeholder = { Text("e.g., Electrical Team") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("assigned_to_input")
                        )
                        OutlinedTextField(
                            value = dueDate,
                            onValueChange = { dueDate = it.take(40) },
                            label = { Text("Due Date") },
                            placeholder = { Text("Jan 15, 2027") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("due_date_input")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAnnotator && (photoLocalPath.isNotBlank() || photoBase64.isNotBlank())) {
        PhotoAnnotatorDialog(
            localPath = photoLocalPath,
            base64Fallback = photoBase64,
            onDismiss = { showAnnotator = false },
            onSaved = { asset ->
                photoLocalPath = asset.localPath
                photoBase64 = asset.base64Thumbnail
                showAnnotator = false
            }
        )
    }

    if (showPlanPickerDialog) {
        val currentIdx = initialObservation?.id?.let { id ->
            val found = allVisitObservations.indexOfFirst { it.id == id }
            if (found >= 0) found + 1 else allVisitObservations.size + 1
        } ?: (allVisitObservations.size + 1)

        Dialog(
            onDismissRequest = { showPlanPickerDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            SitePlanPinScreen(
                project = null,
                plans = projectPlans,
                observations = allVisitObservations,
                isArchived = false,
                pickOnlyMode = true,
                pickInitialPlanId = planId,
                pickInitialPageIndex = planPageIndex,
                pickInitialPinX = planPinX,
                pickInitialPinY = planPinY,
                pickBadgeNumber = currentIdx,
                onImportPdfPlan = { uri -> onImportPdfPlan?.invoke(uri) },
                onDeletePlan = {},
                onUpdateObservationPin = { _, _, _, _, _ -> },
                onClearObservationPin = {},
                onOpenObservation = {},
                onCreateObservationAtPin = { _, _, _, _ -> },
                onCoordinatesPicked = { pickedPlanId, pickedPage, pickedX, pickedY ->
                    planId = pickedPlanId
                    planPageIndex = pickedPage
                    planPinX = pickedX
                    planPinY = pickedY
                    showPlanPickerDialog = false
                },
                onBack = { showPlanPickerDialog = false }
            )
        }
    }
}

@Composable
private fun StepSectionCard(
    stepNumber: String,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}
