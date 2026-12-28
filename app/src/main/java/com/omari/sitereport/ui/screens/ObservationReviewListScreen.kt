package com.omari.sitereport.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.PdfReportOptions
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.ui.components.PhotoAnnotatorDialog
import com.omari.sitereport.ui.components.ResolutionBadge
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectBadge
import com.omari.sitereport.ui.components.SubjectLotSelector
import com.omari.sitereport.ui.components.VisaStatusBadge
import com.omari.sitereport.ui.components.VisaStatusDistributionCard
import com.omari.sitereport.ui.components.VisaStatusSelector
import com.omari.sitereport.ui.theme.BlueprintNavy
import com.omari.sitereport.ui.theme.BlueprintNavyDark
import com.omari.sitereport.ui.theme.DraftingTeal
import com.omari.sitereport.ui.theme.SafetyAmber
import com.omari.sitereport.ui.viewmodel.BatchPolishState
import com.omari.sitereport.ui.viewmodel.WordExportState
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ReviewListFilter(val label: String) {
    ALL("All"),
    VSO("VSO"),
    VO("VO"),
    RF("RF"),
    NC("NC"),
    WITH_PHOTOS("With Photos"),
    AI_POLISHED("AI Polished"),
    NEEDS_POLISH("Needs AI Polish"),
    HIGH_PRIORITY("High & Critical")
}

private const val REVIEW_DOCX_MIME_TYPE =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ObservationReviewListScreen(
    project: SiteProject?,
    observations: List<SiteObservation>,
    isArchived: Boolean,
    batchPolishState: BatchPolishState,
    wordExportState: WordExportState,
    onMoveObservation: (index: Int, delta: Int) -> Unit,
    onQuickSaveObservation: (SiteObservation) -> Unit,
    onUpdateObservationPhoto: (SiteObservation, localPath: String, base64: String) -> Unit,
    onCycleVisaStatus: (SiteObservation) -> Unit,
    onCycleResolution: (SiteObservation) -> Unit,
    onDeleteObservation: (SiteObservation) -> Unit,
    onPolishAllDrafts: () -> Unit,
    onOpenAiStudio: (String) -> Unit,
    onOpenFullEditor: (String) -> Unit,
    onOpenPhotoCapture: () -> Unit,
    onExportWordDirect: (PdfReportOptions) -> Unit,
    onOpenReportPreview: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(ReviewListFilter.ALL) }
    var reorderMode by remember { mutableStateOf(false) }

    var editingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var annotatingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var photoTargetObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var deletingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var pendingWordShare by remember { mutableStateOf(false) }

    // Launch share sheet automatically when direct Word (.docx) export finishes
    LaunchedEffect(wordExportState, pendingWordShare) {
        if (pendingWordShare && wordExportState is WordExportState.Ready) {
            pendingWordShare = false
            val report = wordExportState.report
            val projectTitle = project?.projectName ?: "Site Visit"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = REVIEW_DOCX_MIME_TYPE
                putExtra(Intent.EXTRA_STREAM, report.shareUri)
                val email = project?.clientEmail.orEmpty()
                if (email.isNotBlank()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                }
                putExtra(Intent.EXTRA_SUBJECT, "Site Visit Report – $projectTitle")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Please find attached the Word (.docx) site visit inspection report for $projectTitle."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "Share Word Report (.docx)"))
            }.onFailure {
                Toast.makeText(context, "No app found to share Word documents.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Zero-permission Photo Picker for adding/replacing a photo directly on a review item
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = photoTargetObservation
        photoTargetObservation = null
        if (uri != null && target != null) {
            scope.launch {
                runCatching {
                    val saved = PhotoStorageHelper.saveObservationPhoto(context, uri)
                    onUpdateObservationPhoto(target, saved.localPath, saved.base64Thumbnail)
                }.onFailure {
                    Toast.makeText(context, "Unable to attach site photo.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val totalCount = observations.size
    val photoCount = remember(observations) {
        observations.count { it.photoLocalPath.isNotBlank() || it.photoBase64.isNotBlank() }
    }
    val polishedCount = remember(observations) {
        observations.count { it.professionalComment.isNotBlank() }
    }
    val draftCount = remember(observations) {
        observations.count { obs ->
            obs.professionalComment.isBlank() &&
                (obs.rawComment.isNotBlank() || obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank())
        }
    }

    val displayedObservations = remember(observations, selectedFilter, searchQuery, reorderMode) {
        if (reorderMode) {
            observations
        } else {
            val q = searchQuery.trim().lowercase(Locale.US)
            observations.filter { obs ->
                val matchesFilter = when (selectedFilter) {
                    ReviewListFilter.ALL -> true
                    ReviewListFilter.VSO -> obs.parsedVisaStatus == ObservationVisaStatus.VSO
                    ReviewListFilter.VO -> obs.parsedVisaStatus == ObservationVisaStatus.VO
                    ReviewListFilter.RF -> obs.parsedVisaStatus == ObservationVisaStatus.RF
                    ReviewListFilter.NC -> obs.parsedVisaStatus == ObservationVisaStatus.NC
                    ReviewListFilter.WITH_PHOTOS -> obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank()
                    ReviewListFilter.AI_POLISHED -> obs.professionalComment.isNotBlank()
                    ReviewListFilter.NEEDS_POLISH -> obs.professionalComment.isBlank()
                    ReviewListFilter.HIGH_PRIORITY ->
                        obs.parsedSeverity == ObservationSeverity.HIGH ||
                            obs.parsedSeverity == ObservationSeverity.CRITICAL
                }
                val matchesQuery = q.isBlank() ||
                    obs.title.lowercase(Locale.US).contains(q) ||
                    obs.locationZone.lowercase(Locale.US).contains(q) ||
                    obs.subject.lowercase(Locale.US).contains(q) ||
                    obs.parsedVisaStatus.code.lowercase(Locale.US).contains(q) ||
                    obs.parsedVisaStatus.label.lowercase(Locale.US).contains(q) ||
                    obs.rawComment.lowercase(Locale.US).contains(q) ||
                    obs.professionalComment.lowercase(Locale.US).contains(q) ||
                    obs.recommendedAction.lowercase(Locale.US).contains(q)
                matchesFilter && matchesQuery
            }
        }
    }

    val canReorder = !isArchived && (reorderMode || (selectedFilter == ReviewListFilter.ALL && searchQuery.isBlank())) && observations.size > 1
    val isBatchRunning = batchPolishState is BatchPolishState.Running
    val isWordBusy = wordExportState is WordExportState.Generating

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.obs_review_list_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (project != null) {
                            Text(
                                text = project.projectName,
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
                        modifier = Modifier.testTag("review_list_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (!isArchived && observations.size > 1) {
                        TextButton(
                            onClick = { reorderMode = !reorderMode },
                            modifier = Modifier.testTag("review_toggle_reorder_mode")
                        ) {
                            Icon(
                                imageVector = if (reorderMode) Icons.Filled.Check else Icons.Filled.SwapVert,
                                contentDescription = null,
                                tint = if (reorderMode) DraftingTeal else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (reorderMode) "Done" else "Reorder")
                        }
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
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (wordExportState is WordExportState.Error) {
                        Text(
                            text = wordExportState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pendingWordShare = true
                                onExportWordDirect(PdfReportOptions())
                            },
                            enabled = !isWordBusy && project != null,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("review_export_word_button")
                        ) {
                            if (isWordBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Word…", maxLines = 1)
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Word (.docx)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Button(
                            onClick = onOpenReportPreview,
                            enabled = project != null,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("review_open_report_preview_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Preview & Export", maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Pre-Report Readiness Summary Card
                item(key = "readiness_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BlueprintNavyDark,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(listOf(BlueprintNavy, BlueprintNavyDark))
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (reorderMode) "REORDER REPORT SEQUENCE" else "PRE-REPORT CHECKLIST",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFE4D2)
                                )
                                Text(
                                    text = "$polishedCount / $totalCount AI-polished",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ReadinessMetricTile("OBSERVATIONS", totalCount.toString(), Modifier.weight(1f))
                                ReadinessMetricTile("SITE PHOTOS", photoCount.toString(), Modifier.weight(1f))
                                ReadinessMetricTile("AI POLISHED", polishedCount.toString(), Modifier.weight(1f))
                            }

                            if (totalCount > 0) {
                                val fraction = polishedCount.toFloat() / totalCount.toFloat()
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = SafetyAmber,
                                    trackColor = Color.White.copy(alpha = 0.18f)
                                )
                            }

                            if (!isArchived && (draftCount > 0 || isBatchRunning)) {
                                Button(
                                    onClick = onPolishAllDrafts,
                                    enabled = !isBatchRunning,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SafetyAmber,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("review_polish_all_button")
                                ) {
                                    if (isBatchRunning) {
                                        val run = batchPolishState as BatchPolishState.Running
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Polishing ${run.current} of ${run.total}…")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Polish All $draftCount Draft${if (draftCount == 1) "" else "s"} with AI")
                                    }
                                }
                            }

                            if (batchPolishState is BatchPolishState.Error) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = batchPolishState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Status Percentage Diagram (% État: VSO, VO, RF, NC)
                if (!reorderMode && observations.isNotEmpty()) {
                    item(key = "review_visa_diagram") {
                        VisaStatusDistributionCard(observations = observations)
                    }
                }

                // Search & Filter Bar (hidden in focused Reorder Mode)
                if (!reorderMode && observations.isNotEmpty()) {
                    item(key = "search_and_filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search observations, zones, or paragraphs…") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null)
                                },
                                trailingIcon = if (searchQuery.isNotBlank()) {
                                    {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("review_search_input")
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ReviewListFilter.entries) { filter ->
                                    FilterChip(
                                        selected = selectedFilter == filter,
                                        onClick = { selectedFilter = filter },
                                        label = { Text(filter.label) },
                                        modifier = Modifier.testTag("review_filter_${filter.name.lowercase(Locale.US)}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Empty State
                if (observations.isEmpty()) {
                    item(key = "review_empty") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = "No observations to review yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Capture site photos or dictate field notes first, then return here to arrange and review your report items.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isArchived) {
                                    Button(
                                        onClick = onOpenPhotoCapture,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("Open Site Camera")
                                    }
                                }
                            }
                        }
                    }
                } else if (displayedObservations.isEmpty()) {
                    item(key = "review_filtered_empty") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No observations match your current filter or search.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else if (reorderMode) {
                    // Compact Reorder Cards
                    itemsIndexed(displayedObservations, key = { _, obs -> obs.id }) { idx, obs ->
                        ReorderObservationRow(
                            index = idx + 1,
                            observation = obs,
                            canMoveUp = idx > 0,
                            canMoveDown = idx < displayedObservations.lastIndex,
                            onMoveUp = { onMoveObservation(idx, -1) },
                            onMoveDown = { onMoveObservation(idx, 1) }
                        )
                    }
                } else {
                    // Full Review & Photo Cards
                    itemsIndexed(displayedObservations, key = { _, obs -> obs.id }) { idx, obs ->
                        val originalIndex = observations.indexOfFirst { it.id == obs.id }.coerceAtLeast(idx)
                        ObservationReviewCard(
                            reportIndex = originalIndex + 1,
                            observation = obs,
                            canModify = !isArchived,
                            canMoveUp = canReorder && originalIndex > 0,
                            canMoveDown = canReorder && originalIndex < observations.lastIndex,
                            onMoveUp = { onMoveObservation(originalIndex, -1) },
                            onMoveDown = { onMoveObservation(originalIndex, 1) },
                            onCycleVisaStatus = { onCycleVisaStatus(obs) },
                            onCycleResolution = { onCycleResolution(obs) },
                            onAnnotatePhoto = { annotatingObservation = obs },
                            onReplacePhoto = {
                                photoTargetObservation = obs
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onQuickEdit = { editingObservation = obs },
                            onOpenAiStudio = { onOpenAiStudio(obs.id) },
                            onOpenFullEditor = { onOpenFullEditor(obs.id) },
                            onDelete = { deletingObservation = obs }
                        )
                    }
                }
            }
        }
    }

    // Inline Quick Edit Dialog
    editingObservation?.let { target ->
        QuickEditObservationDialog(
            observation = target,
            onDismiss = { editingObservation = null },
            onSave = { updated ->
                onQuickSaveObservation(updated)
                editingObservation = null
            }
        )
    }

    // Direct Photo Markup Studio
    annotatingObservation?.let { target ->
        PhotoAnnotatorDialog(
            localPath = target.photoLocalPath,
            base64Fallback = target.photoBase64,
            onDismiss = { annotatingObservation = null },
            onSaved = { asset ->
                onUpdateObservationPhoto(target, asset.localPath, asset.base64Thumbnail)
                annotatingObservation = null
            }
        )
    }

    // Delete Confirmation Dialog
    deletingObservation?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingObservation = null },
            title = { Text("Delete Observation?") },
            text = { Text("Remove \"${target.title}\" and its photo from the final report?") },
            confirmButton = {
                Button(
                    onClick = {
                        val obs = target
                        deletingObservation = null
                        onDeleteObservation(obs)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingObservation = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ReadinessMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.1f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReorderObservationRow(
    index: Int,
    observation: SiteObservation,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reorder_row_${observation.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (observation.photoLocalPath.isNotBlank() || observation.photoBase64.isNotBlank()) {
                SiteImageView(
                    localPath = observation.photoLocalPath,
                    base64Fallback = observation.photoBase64,
                    contentDescription = observation.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = String.format(Locale.US, "%02d", index),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = String.format(Locale.US, "OBS-%02d", index),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = observation.title.ifBlank { "Site Observation" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (observation.locationZone.isNotBlank()) {
                    Text(
                        text = observation.locationZone,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.testTag("reorder_up_${observation.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Move observation up"
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.testTag("reorder_down_${observation.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = "Move observation down"
                    )
                }
            }
        }
    }
}

@Composable
private fun ObservationReviewCard(
    reportIndex: Int,
    observation: SiteObservation,
    canModify: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCycleVisaStatus: () -> Unit,
    onCycleResolution: () -> Unit,
    onAnnotatePhoto: () -> Unit,
    onReplacePhoto: () -> Unit,
    onQuickEdit: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenFullEditor: () -> Unit,
    onDelete: () -> Unit
) {
    val hasPhoto = observation.photoLocalPath.isNotBlank() || observation.photoBase64.isNotBlank()
    val isPolished = observation.professionalComment.isNotBlank()
    var showRawNote by remember(observation.id) { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_card_${observation.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header: Sequence + Visa Status + Optional Subject + Severity + Quick Reorder
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = String.format(Locale.US, "OBS-%02d", reportIndex),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    VisaStatusBadge(
                        status = observation.parsedVisaStatus,
                        onClick = if (canModify) onCycleVisaStatus else null,
                        modifier = Modifier.testTag("review_visa_${observation.id}")
                    )
                    if (observation.subject.isNotBlank()) {
                        SubjectBadge(subject = observation.subject)
                    }
                    SeverityBadge(severity = observation.parsedSeverity)
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isPolished) {
                            DraftingTeal.copy(alpha = 0.14f)
                        } else {
                            SafetyAmber.copy(alpha = 0.15f)
                        }
                    ) {
                        Text(
                            text = if (isPolished) "AI" else "Draft",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPolished) DraftingTeal else SafetyAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }

                if (canModify && (canMoveUp || canMoveDown)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (canMoveUp) {
                            IconButton(
                                onClick = onMoveUp,
                                modifier = Modifier.testTag("review_move_up_${observation.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Move up",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (canMoveDown) {
                            IconButton(
                                onClick = onMoveDown,
                                modifier = Modifier.testTag("review_move_down_${observation.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Move down",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Site Photo Section
            if (hasPhoto) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    SiteImageView(
                        localPath = observation.photoLocalPath,
                        base64Fallback = observation.photoBase64,
                        contentDescription = stringResource(R.string.cd_site_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (canModify) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = onAnnotatePhoto,
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.testTag("review_annotate_${observation.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Draw,
                                        contentDescription = "Annotate photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Markup",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            Surface(
                                onClick = onReplacePhoto,
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier.testTag("review_replace_photo_${observation.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AddPhotoAlternate,
                                        contentDescription = "Replace photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Replace",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (canModify) {
                OutlinedButton(
                    onClick = onReplacePhoto,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Attach Site Photo")
                }
            }

            // Title + Zone + Resolution Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = observation.title.ifBlank { "Untitled Observation" },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val meta = listOfNotNull(
                        observation.parsedCategory.label,
                        observation.locationZone.takeIf { it.isNotBlank() },
                        observation.assignedTo.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    onClick = { if (canModify) onCycleResolution() },
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Transparent,
                    modifier = Modifier.testTag("review_resolution_${observation.id}")
                ) {
                    Box(modifier = Modifier.padding(4.dp)) {
                        ResolutionBadge(status = observation.parsedResolution)
                    }
                }
            }

            // Formal Observation Paragraph
            Text(
                text = observation.effectiveReportText.ifBlank {
                    "No observation paragraph recorded yet. Tap Quick Edit or AI Polish to add wording."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Expandable Original Spoken Note when AI-polished
            if (isPolished && observation.rawComment.isNotBlank()) {
                TextButton(
                    onClick = { showRawNote = !showRawNote },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (showRawNote) "Hide original dictated note" else "Compare with original dictated note",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (showRawNote) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${observation.rawComment}\"",
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // Recommended Action Preview
            if (observation.recommendedAction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "RECOMMENDED ACTION",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = observation.recommendedAction,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (canModify) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = onQuickEdit,
                            modifier = Modifier.testTag("review_quick_edit_${observation.id}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Quick Edit")
                        }
                        TextButton(
                            onClick = onOpenAiStudio,
                            modifier = Modifier.testTag("review_ai_polish_${observation.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("AI Polish")
                        }
                        TextButton(
                            onClick = onOpenFullEditor,
                            modifier = Modifier.testTag("review_full_edit_${observation.id}")
                        ) {
                            Text("Details")
                        }
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("review_delete_${observation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickEditObservationDialog(
    observation: SiteObservation,
    onDismiss: () -> Unit,
    onSave: (SiteObservation) -> Unit
) {
    var title by remember(observation.id) { mutableStateOf(observation.title) }
    var locationZone by remember(observation.id) { mutableStateOf(observation.locationZone) }
    var paragraph by remember(observation.id) {
        mutableStateOf(observation.professionalComment.ifBlank { observation.rawComment })
    }
    var action by remember(observation.id) { mutableStateOf(observation.recommendedAction) }
    var severity by remember(observation.id) { mutableStateOf(observation.parsedSeverity) }
    var visaStatus by remember(observation.id) { mutableStateOf(observation.parsedVisaStatus) }
    var subject by remember(observation.id) { mutableStateOf(observation.subject) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Edit Observation") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(150) },
                    label = { Text("Headline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = locationZone,
                    onValueChange = { locationZone = it.take(120) },
                    label = { Text("Location / Zone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                VisaStatusSelector(
                    selectedStatus = visaStatus,
                    onSelect = { visaStatus = it }
                )
                SubjectLotSelector(
                    subject = subject,
                    onSubjectChange = { subject = it }
                )
                OutlinedTextField(
                    value = paragraph,
                    onValueChange = { paragraph = it.take(5000) },
                    label = { Text("Observation Paragraph") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = action,
                    onValueChange = { action = it.take(2000) },
                    label = { Text("Recommended Action") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Priority",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ObservationSeverity.entries.forEach { sev ->
                        FilterChip(
                            selected = severity == sev,
                            onClick = { severity = sev },
                            label = { Text(sev.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        observation.copy(
                            title = title.trim().ifBlank { observation.title }.take(150),
                            locationZone = locationZone.trim().take(120),
                            professionalComment = paragraph.trim().take(5000),
                            recommendedAction = action.trim().take(2000),
                            severity = severity.name,
                            visaStatus = visaStatus.name,
                            subject = subject.trim().take(80)
                        )
                    )
                }
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
