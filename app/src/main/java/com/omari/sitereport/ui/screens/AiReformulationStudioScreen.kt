package com.omari.sitereport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.ai.AiAccountConfig
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReformulatedObservation
import com.omari.sitereport.data.model.ReformulationRefinement
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectLotSelector
import com.omari.sitereport.ui.components.VisaStatusSelector
import com.omari.sitereport.ui.theme.BlueprintNavy
import com.omari.sitereport.ui.theme.BlueprintNavyDark
import com.omari.sitereport.ui.theme.DraftingTeal
import com.omari.sitereport.ui.theme.SafetyAmber
import com.omari.sitereport.ui.viewmodel.AiActionState
import com.omari.sitereport.ui.viewmodel.BatchPolishState
import java.util.Locale

private data class DraftSnapshot(
    val title: String,
    val professionalComment: String,
    val recommendedAction: String,
    val category: ObservationCategory,
    val severity: ObservationSeverity,
    val keyFindings: List<String>
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiReformulationStudioScreen(
    projectName: String,
    observations: List<SiteObservation>,
    initialObservationId: String?,
    isArchived: Boolean,
    reportLanguage: ReportLanguage,
    onChangeLanguage: (ReportLanguage) -> Unit,
    aiState: AiActionState<ReformulatedObservation>,
    batchPolishState: BatchPolishState,
    onResetAiState: () -> Unit,
    onReformulateWithAi: (
        rawComment: String,
        locationZone: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String,
        refinement: ReformulationRefinement?,
        previousDraft: String
    ) -> Unit,
    onPolishAllDrafts: () -> Unit,
    onSaveObservation: (SiteObservation, closeAfterSave: Boolean) -> Unit,
    onOpenVoiceDictation: (String?) -> Unit,
    aiAccountConfig: AiAccountConfig = AiAccountConfig(),
    onOpenAiAccountSetup: () -> Unit = {},
    onBack: () -> Unit
) {
    val defaultSelectionId = remember(initialObservationId, observations) {
        when {
            !initialObservationId.isNullOrBlank() -> initialObservationId
            else -> observations.firstOrNull { it.professionalComment.isBlank() }?.id
                ?: observations.firstOrNull()?.id
        }
    }

    var selectedObservationId by remember(defaultSelectionId) {
        mutableStateOf(defaultSelectionId)
    }
    val activeObservation = remember(observations, selectedObservationId) {
        selectedObservationId?.let { id -> observations.firstOrNull { it.id == id } }
    }

    var title by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.title.orEmpty())
    }
    var locationZone by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.locationZone.orEmpty())
    }
    var rawNote by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.rawComment.orEmpty())
    }
    var professionalParagraph by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.professionalComment.orEmpty())
    }
    var recommendedAction by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.recommendedAction.orEmpty())
    }
    var category by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.parsedCategory ?: ObservationCategory.GENERAL)
    }
    var severity by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.parsedSeverity ?: ObservationSeverity.MEDIUM)
    }
    var visaStatus by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.parsedVisaStatus ?: ObservationVisaStatus.VO)
    }
    var subject by remember(activeObservation?.id) {
        mutableStateOf(activeObservation?.subject.orEmpty())
    }
    var keyFindings by remember(activeObservation?.id) {
        mutableStateOf<List<String>>(emptyList())
    }

    var selectedTone by remember { mutableStateOf(ReformulationTone.FORMAL_ENGINEERING) }
    var activeRefinementLabel by remember { mutableStateOf<String?>(null) }
    var showCompareView by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Revision history stack so the inspector can undo after testing different AI tones/refinements
    val revisionStack = remember(activeObservation?.id) { mutableStateListOf<DraftSnapshot>() }

    DisposableEffect(Unit) {
        onDispose { onResetAiState() }
    }

    // Apply incoming Firebase AI Logic structured result
    LaunchedEffect(aiState) {
        if (aiState is AiActionState.Success) {
            if (professionalParagraph.isNotBlank()) {
                revisionStack.add(
                    DraftSnapshot(
                        title = title,
                        professionalComment = professionalParagraph,
                        recommendedAction = recommendedAction,
                        category = category,
                        severity = severity,
                        keyFindings = keyFindings
                    )
                )
            }
            val result = aiState.result
            if (result.suggestedTitle.isNotBlank()) title = result.suggestedTitle
            if (result.professionalComment.isNotBlank()) professionalParagraph = result.professionalComment
            if (result.recommendedAction.isNotBlank()) recommendedAction = result.recommendedAction
            category = result.suggestedCategory
            severity = result.suggestedSeverity
            keyFindings = result.keyFindings
            activeRefinementLabel = null
            validationError = null
        } else if (aiState is AiActionState.Error) {
            activeRefinementLabel = null
        }
    }

    val draftCount = remember(observations) {
        observations.count { obs ->
            obs.professionalComment.isBlank() &&
                (obs.rawComment.isNotBlank() || obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank())
        }
    }
    val nextDraftAfterCurrent = remember(observations, selectedObservationId) {
        observations.firstOrNull { obs ->
            obs.id != selectedObservationId &&
                obs.professionalComment.isBlank() &&
                (obs.rawComment.isNotBlank() || obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank())
        }
    }

    val isAiBusy = aiState is AiActionState.Loading
    val isBatchRunning = batchPolishState is BatchPolishState.Running
    val photoLocalPath = activeObservation?.photoLocalPath.orEmpty()
    val photoBase64 = activeObservation?.photoBase64.orEmpty()
    val canReformulate = !isArchived && !isAiBusy && !isBatchRunning &&
        (rawNote.isNotBlank() || photoLocalPath.isNotBlank() || photoBase64.isNotBlank())

    fun triggerReformulation(refinement: ReformulationRefinement? = null) {
        validationError = null
        activeRefinementLabel = refinement?.label
        onReformulateWithAi(
            rawNote,
            locationZone,
            selectedTone,
            reportLanguage,
            photoLocalPath,
            photoBase64,
            refinement,
            professionalParagraph
        )
    }

    fun undoLastRevision() {
        if (revisionStack.isNotEmpty()) {
            val prev = revisionStack.removeAt(revisionStack.lastIndex)
            title = prev.title
            professionalParagraph = prev.professionalComment
            recommendedAction = prev.recommendedAction
            category = prev.category
            severity = prev.severity
            keyFindings = prev.keyFindings
        }
    }

    fun saveCurrent(advanceToNextDraft: Boolean) {
        if (professionalParagraph.isBlank() && rawNote.isBlank()) {
            validationError = "Add a field note or generate a formal observation before saving."
            return
        }
        val resolvedTitle = title.trim().ifBlank {
            val snippet = professionalParagraph.ifBlank { rawNote }
                .lineSequence()
                .firstOrNull()
                .orEmpty()
                .take(56)
                .trim()
            snippet.ifBlank { "Site Inspection Observation" }
        }
        val toSave = (activeObservation ?: SiteObservation()).copy(
            title = resolvedTitle.take(150),
            locationZone = locationZone.trim().take(120),
            category = category.name,
            severity = severity.name,
            visaStatus = visaStatus.name,
            subject = subject.trim().take(80),
            rawComment = rawNote.trim().take(3000),
            professionalComment = professionalParagraph.trim().take(5000),
            recommendedAction = recommendedAction.trim().take(2000),
            photoLocalPath = photoLocalPath,
            photoBase64 = photoBase64
        )
        val shouldClose = !advanceToNextDraft
        onSaveObservation(toSave, shouldClose)
        if (advanceToNextDraft && nextDraftAfterCurrent != null) {
            onResetAiState()
            selectedObservationId = nextDraftAfterCurrent.id
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.ai_studio_title),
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
                        modifier = Modifier.testTag("ai_studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenAiAccountSetup,
                        modifier = Modifier.testTag("ai_studio_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = stringResource(R.string.ai_account_configure_cta),
                            tint = if (aiAccountConfig.isConfigured) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                    }
                    if (!isArchived && (draftCount > 1 || isBatchRunning)) {
                        TextButton(
                            onClick = onPolishAllDrafts,
                            enabled = !isBatchRunning && !isAiBusy,
                            modifier = Modifier.testTag("ai_studio_polish_all_button")
                        ) {
                            if (isBatchRunning) {
                                val run = batchPolishState as BatchPolishState.Running
                                Text("${run.current}/${run.total}")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Polish All ($draftCount)")
                            }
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
                        if (nextDraftAfterCurrent != null) {
                            OutlinedButton(
                                onClick = { saveCurrent(advanceToNextDraft = true) },
                                enabled = !isAiBusy && !isBatchRunning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ai_studio_save_next_button")
                            ) {
                                Text(
                                    text = "Save & Next",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Button(
                            onClick = { saveCurrent(advanceToNextDraft = false) },
                            enabled = !isAiBusy && !isBatchRunning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("ai_studio_approve_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Approve & Save",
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
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Project Observations Queue Strip
                if (observations.isNotEmpty()) {
                    StudioObservationQueueStrip(
                        observations = observations,
                        selectedId = selectedObservationId,
                        draftCount = draftCount,
                        onSelect = { obs ->
                            if (!isAiBusy) {
                                onResetAiState()
                                selectedObservationId = obs.id
                            }
                        }
                    )
                }

                // 2. Hero Editorial Header Banner
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = BlueprintNavyDark,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(BlueprintNavy, BlueprintNavyDark)
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = SafetyAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "ROUGH DICTATION → FORMAL SITE REPORT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFFE4D2)
                            )
                        }
                        Text(
                            text = "Convert spoken field notes and site photos into objective, client-ready construction observation paragraphs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                }

                // 3. Input Card: Rough Dictated Voice Note + Context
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
                            Text(
                                text = "1. Rough Dictated Voice Note",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (!isArchived) {
                                TextButton(
                                    onClick = { onOpenVoiceDictation(selectedObservationId) },
                                    modifier = Modifier.testTag("ai_studio_dictate_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Dictate")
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
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Visual Context Linked",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "AI inspects this site photo alongside your dictated note for technical accuracy.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = rawNote,
                            onValueChange = { rawNote = it.take(3000); validationError = null },
                            enabled = !isArchived,
                            label = { Text("Rough Field Note / Voice Transcript") },
                            placeholder = {
                                Text("e.g., \"Big damp stain on ceiling in level 2 east hallway by the fire door, looks like roof pipe leaking, painter can't finish until plumber fixes it\"")
                            },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_studio_raw_note_input")
                        )

                        OutlinedTextField(
                            value = locationZone,
                            onValueChange = { locationZone = it.take(120) },
                            enabled = !isArchived,
                            label = { Text("Location / Zone") },
                            placeholder = { Text("e.g., Level 2 – East Corridor") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_studio_zone_input")
                        )
                    }
                }

                // 4. AI Style, Language & Generate Controls
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "2. Writing Style & Report Language",
                                style = MaterialTheme.typography.titleMedium
                            )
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
                                    modifier = Modifier.testTag("ai_studio_tone_${tone.name.lowercase(Locale.US)}")
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(ReportLanguage.entries) { _, lang ->
                                FilterChip(
                                    selected = reportLanguage == lang,
                                    onClick = { onChangeLanguage(lang) },
                                    label = { Text(lang.label) },
                                    modifier = Modifier.testTag("ai_studio_lang_${lang.name.lowercase(Locale.US)}")
                                )
                            }
                        }

                        Button(
                            onClick = { triggerReformulation(refinement = null) },
                            enabled = canReformulate,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("ai_studio_generate_button")
                        ) {
                            if (isAiBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = activeRefinementLabel?.let { "Refining ($it)…" }
                                        ?: "Drafting Formal Observation…"
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (professionalParagraph.isBlank()) {
                                        "Convert to Formal Paragraph"
                                    } else {
                                        "Regenerate Formal Paragraph"
                                    }
                                )
                            }
                        }

                        if (aiState is AiActionState.Error) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = aiState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(onClick = onOpenAiAccountSetup) {
                                            Text("AI Settings")
                                        }
                                        TextButton(onClick = { triggerReformulation(null) }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Formal Construction Observation Output + Compare + Iterative Refinement
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (professionalParagraph.isNotBlank()) 1.5.dp else 1.dp,
                        color = if (professionalParagraph.isNotBlank()) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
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
                            Text(
                                text = "3. Formal Report Paragraph",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (revisionStack.isNotEmpty() && !isArchived) {
                                    IconButton(
                                        onClick = { undoLastRevision() },
                                        modifier = Modifier.testTag("ai_studio_undo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Undo,
                                            contentDescription = "Undo last AI revision"
                                        )
                                    }
                                }
                                if (professionalParagraph.isNotBlank() && rawNote.isNotBlank()) {
                                    FilterChip(
                                        selected = showCompareView,
                                        onClick = { showCompareView = !showCompareView },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (showCompareView) Icons.Filled.Edit else Icons.AutoMirrored.Filled.CompareArrows,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(if (showCompareView) "Edit" else "Compare") },
                                        modifier = Modifier.testTag("ai_studio_compare_toggle")
                                    )
                                }
                            }
                        }

                        // Key Verified Findings extracted by AI
                        if (keyFindings.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Verified Key Findings",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    keyFindings.forEach { finding ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                        ) {
                                            Text(
                                                text = "• $finding",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // One-Tap Iterative AI Refinement Chips (once a formal paragraph exists)
                        if (!isArchived && professionalParagraph.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "One-Tap AI Fine-Tuning",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(ReformulationRefinement.entries) { _, directive ->
                                        FilterChip(
                                            selected = activeRefinementLabel == directive.label,
                                            onClick = {
                                                if (!isAiBusy) {
                                                    triggerReformulation(refinement = directive)
                                                }
                                            },
                                            enabled = !isAiBusy && !isBatchRunning,
                                            label = { Text(directive.label) },
                                            modifier = Modifier.testTag("ai_refine_${directive.name.lowercase(Locale.US)}")
                                        )
                                    }
                                }
                            }
                        }

                        if (showCompareView && rawNote.isNotBlank() && professionalParagraph.isNotBlank()) {
                            // Editorial Before / After Comparison Card
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "BEFORE — ROUGH SPOKEN NOTE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "\"$rawNote\"",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "AFTER — FORMAL CONSTRUCTION PARAGRAPH",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (title.isNotBlank()) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Text(
                                        text = professionalParagraph,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (recommendedAction.isNotBlank()) {
                                        Text(
                                            text = "Recommended Action: $recommendedAction",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        } else {
                            // Editable Structured Fields
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                onValueChange = { title = it.take(150); validationError = null },
                                enabled = !isArchived,
                                label = { Text("Formal Headline") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_studio_title_input")
                            )

                            OutlinedTextField(
                                value = professionalParagraph,
                                onValueChange = { professionalParagraph = it.take(5000); validationError = null },
                                enabled = !isArchived,
                                label = { Text("Formal Inspection Observation Paragraph") },
                                placeholder = {
                                    Text("Tap 'Convert to Formal Paragraph' above to transform your rough note into client-ready construction terminology…")
                                },
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_studio_formal_paragraph_input")
                            )

                            OutlinedTextField(
                                value = recommendedAction,
                                onValueChange = { recommendedAction = it.take(2000) },
                                enabled = !isArchived,
                                label = { Text("Recommended Corrective Action") },
                                minLines = 2,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_studio_action_input")
                            )

                            VisaStatusSelector(
                                selectedStatus = visaStatus,
                                onSelect = { if (!isArchived) visaStatus = it }
                            )

                            SubjectLotSelector(
                                subject = subject,
                                onSubjectChange = { if (!isArchived) subject = it }
                            )

                            Text(
                                text = "Trade / Discipline",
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
                                        onClick = { if (!isArchived) category = cat },
                                        label = { Text(cat.label) },
                                        modifier = Modifier.testTag("ai_studio_cat_${cat.name.lowercase(Locale.US)}")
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
                                        onClick = { if (!isArchived) severity = sev },
                                        label = { Text(sev.label) },
                                        modifier = Modifier.testTag("ai_studio_sev_${sev.name.lowercase(Locale.US)}")
                                    )
                                }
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
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StudioObservationQueueStrip(
    observations: List<SiteObservation>,
    selectedId: String?,
    draftCount: Int,
    onSelect: (SiteObservation) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Visit Observations (${observations.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (draftCount > 0) "$draftCount awaiting AI polish" else "All polished",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (draftCount > 0) SafetyAmber else DraftingTeal
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            itemsIndexed(observations, key = { _, obs -> obs.id }) { index, obs ->
                val isSelected = obs.id == selectedId
                val isPolished = obs.professionalComment.isNotBlank()
                Surface(
                    onClick = { onSelect(obs) },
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
                        .height(54.dp)
                        .testTag("ai_studio_queue_${obs.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "OBS-%02d", index + 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (isPolished) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Polished",
                                        tint = DraftingTeal,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(SafetyAmber)
                                    )
                                }
                            }
                            Text(
                                text = obs.title.ifBlank { obs.locationZone.ifBlank { "Draft Note" } },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 120.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
