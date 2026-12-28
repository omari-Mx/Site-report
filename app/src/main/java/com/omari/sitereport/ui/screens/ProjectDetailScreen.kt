package com.omari.sitereport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.ui.components.ProjectStatusPill
import com.omari.sitereport.ui.components.ResolutionBadge
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectBadge
import com.omari.sitereport.ui.components.VisaStatusBadge
import com.omari.sitereport.ui.components.VisaStatusDistributionCard
import com.omari.sitereport.ui.viewmodel.AiActionState
import com.omari.sitereport.ui.viewmodel.BatchPolishState
import com.omari.sitereport.ui.viewmodel.UiState
import java.util.Locale

private enum class ObservationFilter(val label: String) {
    ALL("All"),
    VSO("VSO"),
    VO("VO"),
    RF("RF"),
    NC("NC"),
    OPEN("Open"),
    HIGH_PRIORITY("Critical & High"),
    RESOLVED("Resolved")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectDetailScreen(
    project: SiteProject?,
    observationsState: UiState<List<SiteObservation>>,
    aiSummaryState: AiActionState<String>,
    batchPolishState: BatchPolishState,
    reportLanguage: ReportLanguage,
    defaultInspectorName: String,
    intervenants: List<ProjectIntervenant> = emptyList(),
    plans: List<ProjectPlan> = emptyList(),
    usesGlobalCompany: Boolean = true,
    effectiveCompanyName: String = "",
    onEditParentProject: (() -> Unit)? = null,
    onOpenPlanPinScreen: (focusObsId: String?) -> Unit = {},
    onBack: () -> Unit,
    onChangeLanguage: (ReportLanguage) -> Unit,
    onOpenProjectSettings: () -> Unit,
    onUpdateStatus: (ProjectStatus) -> Unit,
    onDuplicateProject: (SiteProject) -> Unit,
    onSaveExecutiveSummary: (String) -> Unit,
    onGenerateAiSummary: (SiteProject, List<SiteObservation>) -> Unit,
    onPolishAllDrafts: (SiteProject, List<SiteObservation>) -> Unit,
    onAddObservation: () -> Unit,
    onEditObservation: (SiteObservation) -> Unit,
    onCycleVisaStatus: (SiteObservation) -> Unit,
    onCycleResolution: (SiteObservation) -> Unit,
    onMoveObservation: (index: Int, delta: Int) -> Unit,
    onDeleteObservation: (SiteObservation) -> Unit,
    onOpenPhotoCapture: () -> Unit,
    onOpenVoiceDictation: () -> Unit,
    onOpenAiStudio: (String?) -> Unit,
    onOpenReviewList: () -> Unit,
    onOpenReportPreview: () -> Unit
) {
    var showStatusMenu by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var obsPendingDelete by remember { mutableStateOf<SiteObservation?>(null) }
    var selectedFilter by remember { mutableStateOf(ObservationFilter.ALL) }

    val isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED
    val currentObservations = (observationsState as? UiState.Success)?.data.orEmpty()
    val filteredObservations = remember(currentObservations, selectedFilter) {
        when (selectedFilter) {
            ObservationFilter.ALL -> currentObservations
            ObservationFilter.VSO -> currentObservations.filter { it.parsedVisaStatus == ObservationVisaStatus.VSO }
            ObservationFilter.VO -> currentObservations.filter { it.parsedVisaStatus == ObservationVisaStatus.VO }
            ObservationFilter.RF -> currentObservations.filter { it.parsedVisaStatus == ObservationVisaStatus.RF }
            ObservationFilter.NC -> currentObservations.filter { it.parsedVisaStatus == ObservationVisaStatus.NC }
            ObservationFilter.OPEN -> currentObservations.filter { it.parsedResolution != ResolutionStatus.RESOLVED }
            ObservationFilter.HIGH_PRIORITY -> currentObservations.filter {
                it.parsedSeverity == ObservationSeverity.CRITICAL || it.parsedSeverity == ObservationSeverity.HIGH
            }
            ObservationFilter.RESOLVED -> currentObservations.filter { it.parsedResolution == ResolutionStatus.RESOLVED }
        }
    }
    val draftObservationsCount = remember(currentObservations) {
        currentObservations.count { obs ->
            obs.professionalComment.isBlank() &&
                (obs.rawComment.isNotBlank() || obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank())
        }
    }
    val photoCount = remember(currentObservations) {
        currentObservations.count { it.photoLocalPath.isNotBlank() || it.photoBase64.isNotBlank() }
    }
    val pinnedCount = remember(currentObservations) {
        currentObservations.count { it.hasPlanPin }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (project != null) {
                                "${project.displayVisitTitle} — ${project.projectName}"
                            } else {
                                "Site Visit"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (project != null) {
                            Text(
                                text = "${project.clientName} • ${project.visitDate}",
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
                        modifier = Modifier.testTag("project_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    if (project != null) {
                        IconButton(
                            onClick = onOpenPhotoCapture,
                            modifier = Modifier.testTag("open_photo_capture_topbar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = "Open site camera and photo gallery",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (!isArchived) {
                            IconButton(
                                onClick = onOpenVoiceDictation,
                                modifier = Modifier.testTag("open_voice_dictation_topbar_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = stringResource(R.string.cd_record_voice),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenReportPreview,
                        modifier = Modifier.testTag("open_report_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = stringResource(R.string.cd_share_pdf),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (project != null) {
                        IconButton(
                            onClick = onOpenProjectSettings,
                            modifier = Modifier.testTag("project_settings_topbar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Project settings"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showStatusMenu = true },
                                modifier = Modifier.testTag("project_more_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Project options"
                                )
                            }
                            DropdownMenu(
                                expanded = showStatusMenu,
                                onDismissRequest = { showStatusMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Project & Branding Settings") },
                                    leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                    onClick = {
                                        showStatusMenu = false
                                        onOpenProjectSettings()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Create Follow-Up Visit") },
                                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showStatusMenu = false
                                        onDuplicateProject(project)
                                    }
                                )
                                if (!isArchived) {
                                    ProjectStatus.entries.forEach { status ->
                                        DropdownMenuItem(
                                            text = { Text("Mark as ${status.label}") },
                                            onClick = {
                                                showStatusMenu = false
                                                onUpdateStatus(status)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (project != null && !isArchived) {
                ExtendedFloatingActionButton(
                    onClick = onAddObservation,
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.AddAPhoto,
                            contentDescription = "Add observation"
                        )
                    },
                    text = { Text("Add Photo & Note") },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("add_observation_fab")
                )
            }
        }
    ) { innerPadding ->
        if (project == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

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
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Archived lock banner
                if (isArchived) {
                    item(key = "archived_banner") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "This site visit is archived and locked for audit integrity. You can still export its PDF report.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                // Project Metadata Card + Report CTA
                item(key = "project_overview") {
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
                                ProjectStatusPill(status = project.parsedStatus)
                                if (project.projectCode.isNotBlank()) {
                                    Text(
                                        text = project.projectCode,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (project.siteAddress.isNotBlank()) {
                                Text(
                                    text = project.siteAddress,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            val clientContactSummary = listOfNotNull(
                                project.clientContactName.takeIf { it.isNotBlank() },
                                project.clientEmail.takeIf { it.isNotBlank() },
                                project.clientPhone.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (clientContactSummary.isNotBlank()) {
                                Text(
                                    text = "Client Contact: $clientContactSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (project.inspectorName.isNotBlank()) {
                                    Text(
                                        text = "Inspector: ${project.inspectorName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (project.weatherConditions.isNotBlank()) {
                                    Text(
                                        text = "Weather: ${project.weatherConditions}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Effective Company & Intervenants Context Bar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (usesGlobalCompany) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (usesGlobalCompany) Icons.Filled.Public else Icons.Filled.Business,
                                            contentDescription = null,
                                            tint = if (usesGlobalCompany) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (usesGlobalCompany) {
                                                if (effectiveCompanyName.isNotBlank()) "Global Co.: $effectiveCompanyName"
                                                else "Global Company Profile"
                                            } else {
                                                "Project Co.: ${effectiveCompanyName.ifBlank { "Custom" }}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (usesGlobalCompany) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            }
                                        )
                                    }
                                }

                                if (onEditParentProject != null) {
                                    TextButton(
                                        onClick = onEditParentProject,
                                        modifier = Modifier.testTag("edit_parent_project_from_detail")
                                    ) {
                                        Text("Project & Team")
                                    }
                                }
                            }

                            if (intervenants.isNotEmpty()) {
                                val attendeeSet = project.attendeeIntervenantIds.toSet()
                                val displayedIvs = if (attendeeSet.isNotEmpty()) {
                                    intervenants.filter { it.id in attendeeSet }.ifEmpty { intervenants }
                                } else {
                                    intervenants
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Groups,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = if (attendeeSet.isNotEmpty()) {
                                                "Attending Intervenants (${displayedIvs.size}/${intervenants.size})"
                                            } else {
                                                "Project Intervenants (${intervenants.size})"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        displayedIvs.forEach { iv ->
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                            ) {
                                                Text(
                                                    text = iv.displayLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (currentObservations.isNotEmpty()) {
                                val resolvedCount = currentObservations.count {
                                    it.parsedResolution == ResolutionStatus.RESOLVED
                                }
                                val polishedCount = currentObservations.count {
                                    it.professionalComment.isNotBlank()
                                }
                                val resolutionFraction = resolvedCount.toFloat() / currentObservations.size.toFloat()
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Resolution Progress: $resolvedCount/${currentObservations.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "AI-Polished: $polishedCount/${currentObservations.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { resolutionFraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = MaterialTheme.colorScheme.tertiary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = onOpenPhotoCapture,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("open_photo_capture_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (photoCount > 0) "Photos ($photoCount)" else "Camera",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isArchived) {
                                        FilledTonalButton(
                                            onClick = onOpenVoiceDictation,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("open_voice_dictation_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Mic,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Voice Notes",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                FilledTonalButton(
                                    onClick = { onOpenPlanPinScreen(null) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("open_pdf_plan_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Map,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            pinnedCount > 0 -> "Plan PDF ($pinnedCount repères liés)"
                                            plans.isNotEmpty() -> "Plan PDF (${plans.size} plan${if (plans.size > 1) "s" else ""})"
                                            else -> "Injecter un Plan PDF & Repères"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Button(
                                    onClick = onOpenReportPreview,
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("preview_export_pdf_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Preview & Export PDF / Word",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Status Percentage Diagram (% État: VSO, VO, RF, NC)
                if (currentObservations.isNotEmpty()) {
                    item(key = "visa_status_diagram") {
                        VisaStatusDistributionCard(
                            observations = currentObservations,
                            language = reportLanguage
                        )
                    }
                }

                // AI Executive Summary Card
                item(key = "executive_summary") {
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Executive Summary",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                if (!isArchived) {
                                    TextButton(
                                        onClick = { showSummaryDialog = true },
                                        modifier = Modifier.testTag("edit_summary_button")
                                    ) {
                                        Text("Edit")
                                    }
                                }
                            }

                            val displayedSummary = when (aiSummaryState) {
                                is AiActionState.Streaming -> aiSummaryState.partialText
                                is AiActionState.Success -> aiSummaryState.result
                                else -> project.executiveSummary
                            }

                            if (displayedSummary.isNotBlank()) {
                                Text(
                                    text = displayedSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            } else {
                                Text(
                                    text = "Record your site observations, then let AI draft a polished Executive Summary for your client report.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (aiSummaryState is AiActionState.Error) {
                                Text(
                                    text = aiSummaryState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (!isArchived) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(ReportLanguage.entries) { lang ->
                                        FilterChip(
                                            selected = reportLanguage == lang,
                                            onClick = { onChangeLanguage(lang) },
                                            label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                                            modifier = Modifier.testTag("summary_lang_${lang.name}")
                                        )
                                    }
                                }

                                val isGenerating = aiSummaryState is AiActionState.Loading ||
                                    aiSummaryState is AiActionState.Streaming
                                FilledTonalButton(
                                    onClick = { onGenerateAiSummary(project, currentObservations) },
                                    enabled = !isGenerating && currentObservations.isNotEmpty(),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("generate_ai_summary_button")
                                ) {
                                    if (isGenerating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Drafting Summary in ${reportLanguage.label}…")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${stringResource(R.string.report_generate_summary)} (${reportLanguage.label})")
                                    }
                                }
                            }
                        }
                    }
                }

                // Observations Header + Batch Polish + Filters
                item(key = "obs_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Observations (${currentObservations.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = onOpenReviewList,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.testTag("open_review_list_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Reorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Review")
                                }
                                if (!isArchived) {
                                    TextButton(
                                        onClick = { onOpenAiStudio(null) },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.testTag("open_ai_studio_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("AI Studio")
                                    }
                                }
                            }
                        }

                        // Batch Polish All Drafts with AI
                        val isBatchRunning = batchPolishState is BatchPolishState.Running
                        if (!isArchived && (draftObservationsCount > 0 || isBatchRunning)) {
                            Button(
                                onClick = { onPolishAllDrafts(project, currentObservations) },
                                enabled = !isBatchRunning,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("batch_polish_all_button")
                            ) {
                                if (isBatchRunning) {
                                    val runState = batchPolishState as BatchPolishState.Running
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Polishing ${runState.current} of ${runState.total} with AI…")
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Polish All $draftObservationsCount Draft${if (draftObservationsCount == 1) "" else "s"} with AI (${reportLanguage.label})")
                                }
                            }
                        }

                        if (batchPolishState is BatchPolishState.Error) {
                            Text(
                                text = batchPolishState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (currentObservations.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ObservationFilter.entries) { filter ->
                                    FilterChip(
                                        selected = selectedFilter == filter,
                                        onClick = { selectedFilter = filter },
                                        label = { Text(filter.label) },
                                        modifier = Modifier.testTag("obs_filter_${filter.name}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Observations List
                when (observationsState) {
                    is UiState.Loading -> {
                        item(key = "obs_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    is UiState.Error -> {
                        item(key = "obs_error") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = observationsState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }
                    is UiState.Success -> {
                        if (currentObservations.isEmpty()) {
                            item(key = "obs_empty") {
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
                                            imageVector = Icons.Filled.AddAPhoto,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Text(
                                            text = "No observations logged yet",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Take a photo, speak your comment, and let AI reformulate it into a crisp client observation.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!isArchived) {
                                            Button(
                                                onClick = onAddObservation,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("empty_add_observation_button")
                                            ) {
                                                Text("Capture First Observation")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (filteredObservations.isEmpty()) {
                            item(key = "obs_filtered_empty") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No observations match the \"${selectedFilter.label}\" filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        } else {
                            val canReorder = !isArchived && selectedFilter == ObservationFilter.ALL && currentObservations.size > 1
                            itemsIndexed(filteredObservations, key = { _, item -> item.id }) { index, obs ->
                                val originalIndex = currentObservations.indexOfFirst { it.id == obs.id }.coerceAtLeast(index)
                                ObservationListCard(
                                    index = originalIndex + 1,
                                    observation = obs,
                                    planTitle = plans.firstOrNull { it.id == obs.planId }?.title.orEmpty(),
                                    canModify = !isArchived,
                                    canMoveUp = canReorder && index > 0,
                                    canMoveDown = canReorder && index < currentObservations.lastIndex,
                                    onClick = { onEditObservation(obs) },
                                    onOpenPinOnPlan = { onOpenPlanPinScreen(obs.id) },
                                    onAiRefine = { onOpenAiStudio(obs.id) },
                                    onCycleVisaStatus = { onCycleVisaStatus(obs) },
                                    onCycleResolution = { onCycleResolution(obs) },
                                    onMoveUp = { onMoveObservation(index, -1) },
                                    onMoveDown = { onMoveObservation(index, 1) },
                                    onDelete = { obsPendingDelete = obs }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSummaryDialog && project != null) {
        var draftSummary by remember(project.executiveSummary) {
            mutableStateOf(project.executiveSummary)
        }
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            title = { Text("Edit Executive Summary") },
            text = {
                OutlinedTextField(
                    value = draftSummary,
                    onValueChange = { draftSummary = it.take(4000) },
                    minLines = 5,
                    maxLines = 10,
                    placeholder = { Text("Summarize overall site progress and priority findings…") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSummaryDialog = false
                        onSaveExecutiveSummary(draftSummary)
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSummaryDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    obsPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { obsPendingDelete = null },
            title = { Text("Delete Observation?") },
            text = { Text("Remove \"${target.title}\" from this site visit report?") },
            confirmButton = {
                Button(
                    onClick = {
                        val obs = target
                        obsPendingDelete = null
                        onDeleteObservation(obs)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { obsPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ObservationListCard(
    index: Int,
    observation: SiteObservation,
    planTitle: String,
    canModify: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onOpenPinOnPlan: () -> Unit,
    onAiRefine: () -> Unit,
    onCycleVisaStatus: () -> Unit,
    onCycleResolution: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit
) {
    val hasPhoto = observation.photoLocalPath.isNotBlank() || observation.photoBase64.isNotBlank()
    val hasAiPolish = observation.professionalComment.isNotBlank()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("observation_card_${observation.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "OBS-%02d".format(Locale.US, index),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    VisaStatusBadge(
                        status = observation.parsedVisaStatus,
                        onClick = if (canModify) onCycleVisaStatus else null,
                        modifier = Modifier.testTag("visa_badge_${observation.id}")
                    )
                    if (observation.subject.isNotBlank()) {
                        SubjectBadge(subject = observation.subject)
                    }
                    SeverityBadge(severity = observation.parsedSeverity)
                }
                if (canModify) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onAiRefine,
                            modifier = Modifier.testTag("ai_polish_obs_${observation.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Reformulate with AI Studio",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (canMoveUp) {
                            IconButton(
                                onClick = onMoveUp,
                                modifier = Modifier.testTag("move_up_obs_${observation.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "Move observation up",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (canMoveDown) {
                            IconButton(
                                onClick = onMoveDown,
                                modifier = Modifier.testTag("move_down_obs_${observation.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "Move observation down",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_obs_${observation.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                if (hasPhoto) {
                    SiteImageView(
                        localPath = observation.photoLocalPath,
                        base64Fallback = observation.photoBase64,
                        contentDescription = stringResource(R.string.cd_site_photo),
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = observation.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (observation.locationZone.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = observation.locationZone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (observation.hasPlanPin) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onOpenPinOnPlan)
                                .testTag("obs_plan_pin_badge_${observation.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = "Voir sur le plan PDF",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = buildString {
                                        append("Plan #$index")
                                        if (planTitle.isNotBlank()) {
                                            append(" • ")
                                            append(planTitle.take(18))
                                        }
                                        append(" (p.${observation.planPageIndex + 1})")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = observation.effectiveReportText.ifBlank { "No observation text recorded." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (observation.recommendedAction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "RECOMMENDED ACTION",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = observation.recommendedAction,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Footer tracking bar: Resolution badge (tappable), Assigned To / Due Date, AI indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ResolutionBadge(
                        status = observation.parsedResolution,
                        onClick = if (canModify) onCycleResolution else null,
                        modifier = Modifier.testTag("resolution_badge_${observation.id}")
                    )
                    if (observation.assignedTo.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PersonOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = observation.assignedTo,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (observation.dueDate.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = observation.dueDate,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (hasAiPolish) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
