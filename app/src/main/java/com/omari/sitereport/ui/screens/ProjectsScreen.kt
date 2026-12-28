package com.omari.sitereport.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.ui.components.ProjectStatusPill
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.parseHexColor
import com.omari.sitereport.ui.viewmodel.UiState

private data class ProjectWithVisits(
    val masterProject: MasterProject,
    val intervenants: List<ProjectIntervenant>,
    val visits: List<SiteProject>,
    val totalVisitsCount: Int
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectsScreen(
    masterProjectsState: UiState<List<MasterProject>>,
    projectsState: UiState<List<SiteProject>>,
    intervenantsByProject: Map<String, List<ProjectIntervenant>>,
    globalCompanyProfile: CompanyProfile?,
    onNewMasterProject: () -> Unit,
    onEditMasterProject: (String) -> Unit,
    onDeleteMasterProject: (String) -> Unit,
    onNewVisitForProject: (String) -> Unit,
    onOpenVisit: (String) -> Unit,
    onPreviewReport: (String) -> Unit,
    onOpenVisitSettings: (String) -> Unit,
    onDuplicateVisit: (SiteProject) -> Unit,
    onDeleteVisit: (String) -> Unit,
    onOpenBranding: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<ProjectStatus?>(null) }
    var masterPendingDelete by remember { mutableStateOf<MasterProject?>(null) }
    var visitPendingDelete by remember { mutableStateOf<SiteProject?>(null) }
    val collapsedProjects = remember { mutableStateMapOf<String, Boolean>() }

    val globalBrandColor = parseHexColor(globalCompanyProfile?.brandColorHex ?: "#1E3A5F")

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNewMasterProject,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.cd_add_project)
                    )
                },
                text = { Text(stringResource(R.string.projects_new_project)) },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier.testTag("new_master_project_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                masterProjectsState is UiState.Loading || projectsState is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                masterProjectsState is UiState.Error -> {
                    ErrorBannerBox(message = masterProjectsState.message)
                }
                projectsState is UiState.Error -> {
                    ErrorBannerBox(message = projectsState.message)
                }
                else -> {
                    val allMasterProjects = (masterProjectsState as? UiState.Success)?.data.orEmpty()
                    val allVisits = (projectsState as? UiState.Success)?.data.orEmpty()

                    val groupedProjects = remember(
                        allMasterProjects,
                        allVisits,
                        intervenantsByProject,
                        searchQuery,
                        selectedFilter
                    ) {
                        val visitsByMaster = allVisits.groupBy { it.masterProjectId }
                        val q = searchQuery.trim().lowercase()

                        allMasterProjects.mapNotNull { master ->
                            val ivs = intervenantsByProject[master.id].orEmpty()
                            val masterVisits = visitsByMaster[master.id].orEmpty()
                                .sortedWith(
                                    compareByDescending<SiteProject> { it.visitNumber }
                                        .thenByDescending { it.updatedAt }
                                )

                            val statusFilteredVisits = if (selectedFilter == null) {
                                masterVisits
                            } else {
                                masterVisits.filter { it.parsedStatus == selectedFilter }
                            }

                            val masterMatchesQuery = q.isBlank() ||
                                master.name.lowercase().contains(q) ||
                                master.projectCode.lowercase().contains(q) ||
                                master.clientName.lowercase().contains(q) ||
                                master.siteAddress.lowercase().contains(q) ||
                                master.customCompanyName.lowercase().contains(q) ||
                                ivs.any {
                                    it.name.lowercase().contains(q) ||
                                        it.roleOrLot.lowercase().contains(q) ||
                                        it.company.lowercase().contains(q)
                                }

                            val matchingVisits = if (masterMatchesQuery) {
                                statusFilteredVisits
                            } else {
                                statusFilteredVisits.filter { v ->
                                    v.displayVisitTitle.lowercase().contains(q) ||
                                        v.visitDate.lowercase().contains(q) ||
                                        v.inspectorName.lowercase().contains(q) ||
                                        v.projectName.lowercase().contains(q)
                                }
                            }

                            val shouldInclude = when {
                                selectedFilter != null -> matchingVisits.isNotEmpty()
                                q.isBlank() -> true
                                else -> masterMatchesQuery || matchingVisits.isNotEmpty()
                            }

                            if (shouldInclude) {
                                ProjectWithVisits(
                                    masterProject = master,
                                    intervenants = ivs,
                                    visits = matchingVisits,
                                    totalVisitsCount = masterVisits.size
                                )
                            } else {
                                null
                            }
                        }
                    }

                    // Any legacy visits whose masterProjectId is blank or not matched
                    val masterIds = remember(allMasterProjects) { allMasterProjects.map { it.id }.toSet() }
                    val ungroupedVisits = remember(allVisits, masterIds, searchQuery, selectedFilter) {
                        val q = searchQuery.trim().lowercase()
                        allVisits.filter { v ->
                            val isOrphan = v.masterProjectId.isBlank() || v.masterProjectId !in masterIds
                            val matchesStatus = selectedFilter == null || v.parsedStatus == selectedFilter
                            val matchesQuery = q.isBlank() ||
                                v.projectName.lowercase().contains(q) ||
                                v.displayVisitTitle.lowercase().contains(q) ||
                                v.clientName.lowercase().contains(q)
                            isOrphan && matchesStatus && matchesQuery
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top Branded Workspace Header
                        item(key = "header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = globalCompanyProfile?.companyName?.ifBlank { "SiteReport Studio" }
                                            ?: "SiteReport Studio",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = stringResource(R.string.projects_title),
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = onOpenBranding,
                                        modifier = Modifier.testTag("projects_backup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AddToDrive,
                                            contentDescription = stringResource(R.string.cd_backup_storage),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Surface(
                                        onClick = onOpenBranding,
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.testTag("company_branding_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val hasLogo = !globalCompanyProfile?.logoLocalPath.isNullOrBlank() ||
                                                !globalCompanyProfile?.logoBase64.isNullOrBlank()
                                            if (hasLogo && globalCompanyProfile != null) {
                                                SiteImageView(
                                                    localPath = globalCompanyProfile.logoLocalPath,
                                                    base64Fallback = globalCompanyProfile.logoBase64,
                                                    contentDescription = stringResource(R.string.cd_company_logo),
                                                    modifier = Modifier
                                                        .size(28.dp)
                                                        .clip(RoundedCornerShape(6.dp)),
                                                    contentScale = ContentScale.Fit
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Filled.Business,
                                                    contentDescription = stringResource(R.string.cd_company_logo),
                                                    tint = globalBrandColor,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Text(
                                                text = "Global Co.",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // KPI Summary Strip
                        item(key = "kpis") {
                            val totalObs = allVisits.sumOf { it.observationCount }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                KpiTile(
                                    label = "PROJECTS",
                                    value = allMasterProjects.size.toString(),
                                    accent = true,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiTile(
                                    label = "VISITS",
                                    value = allVisits.size.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                                KpiTile(
                                    label = "OBSERVATIONS",
                                    value = totalObs.toString(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Search & Filter Bar
                        if (allMasterProjects.isNotEmpty() || allVisits.isNotEmpty()) {
                            item(key = "search_filters") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Search project, client, intervenant, or visit…") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.Search, contentDescription = null)
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("projects_search_input")
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            FilterChip(
                                                selected = selectedFilter == null,
                                                onClick = { selectedFilter = null },
                                                label = { Text("All (${allVisits.size})") },
                                                modifier = Modifier.testTag("filter_all")
                                            )
                                        }
                                        items(ProjectStatus.entries) { status ->
                                            FilterChip(
                                                selected = selectedFilter == status,
                                                onClick = {
                                                    selectedFilter = if (selectedFilter == status) null else status
                                                },
                                                label = { Text(status.label) },
                                                modifier = Modifier.testTag("filter_${status.name}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Empty State or Grouped Project Cards
                        if (allMasterProjects.isEmpty() && allVisits.isEmpty()) {
                            item(key = "empty") {
                                EmptyProjectsCard(
                                    onCreateProjectClick = onNewMasterProject,
                                    onSetupBrandingClick = onOpenBranding
                                )
                            }
                        } else if (groupedProjects.isEmpty() && ungroupedVisits.isEmpty()) {
                            item(key = "no_matches") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No matching projects or visits",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "Try clearing your search query or visit status filter.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(groupedProjects, key = { it.masterProject.id }) { group ->
                                val isCollapsed = collapsedProjects[group.masterProject.id] == true
                                val effectiveProfile = group.masterProject.resolveEffectiveCompanyProfile(globalCompanyProfile)
                                val effectiveBrandColor = parseHexColor(
                                    effectiveProfile?.brandColorHex ?: globalCompanyProfile?.brandColorHex ?: "#1E3A5F"
                                )
                                MasterProjectGroupCard(
                                    group = group,
                                    effectiveProfile = effectiveProfile,
                                    effectiveBrandColor = effectiveBrandColor,
                                    isExpanded = !isCollapsed,
                                    onToggleExpand = {
                                        collapsedProjects[group.masterProject.id] = !isCollapsed
                                    },
                                    onEditMasterProject = { onEditMasterProject(group.masterProject.id) },
                                    onDeleteMasterProject = { masterPendingDelete = group.masterProject },
                                    onNewVisit = { onNewVisitForProject(group.masterProject.id) },
                                    onOpenVisit = onOpenVisit,
                                    onPreviewReport = onPreviewReport,
                                    onOpenVisitSettings = onOpenVisitSettings,
                                    onDuplicateVisit = onDuplicateVisit,
                                    onDeleteVisit = { visitPendingDelete = it }
                                )
                            }

                            if (ungroupedVisits.isNotEmpty()) {
                                item(key = "ungrouped_header") {
                                    Text(
                                        text = "Other Visits (${ungroupedVisits.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                items(ungroupedVisits, key = { it.id }) { visit ->
                                    VisitRowCard(
                                        visit = visit,
                                        intervenants = emptyList(),
                                        onOpen = { onOpenVisit(visit.id) },
                                        onPreviewReport = { onPreviewReport(visit.id) },
                                        onOpenSettings = { onOpenVisitSettings(visit.id) },
                                        onDuplicate = { onDuplicateVisit(visit) },
                                        onDelete = { visitPendingDelete = visit }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    masterPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { masterPendingDelete = null },
            title = { Text("Delete Project & All Visits?") },
            text = {
                Text(
                    "This permanently deletes \"${target.name}\", all of its intervenants, and every site visit and observation inside it."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = target.id
                        masterPendingDelete = null
                        onDeleteMasterProject(id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_master_project_button")
                ) {
                    Text("Delete Project")
                }
            },
            dismissButton = {
                TextButton(onClick = { masterPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    visitPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { visitPendingDelete = null },
            title = { Text("Delete Site Visit?") },
            text = {
                Text(
                    "This permanently deletes \"${target.displayVisitTitle}\" (${target.projectName}) and all its observations."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = target.id
                        visitPendingDelete = null
                        onDeleteVisit(id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_project_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { visitPendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MasterProjectGroupCard(
    group: ProjectWithVisits,
    effectiveProfile: CompanyProfile?,
    effectiveBrandColor: Color,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onEditMasterProject: () -> Unit,
    onDeleteMasterProject: () -> Unit,
    onNewVisit: () -> Unit,
    onOpenVisit: (String) -> Unit,
    onPreviewReport: (String) -> Unit,
    onOpenVisitSettings: (String) -> Unit,
    onDuplicateVisit: (SiteProject) -> Unit,
    onDeleteVisit: (SiteProject) -> Unit
) {
    val master = group.masterProject
    val companyBadgeLabel = if (master.useGlobalCompanyProfile) {
        val globalName = effectiveProfile?.companyName?.takeIf { it.isNotBlank() }
        if (globalName != null) "Global: $globalName" else "Global Company"
    } else {
        "Project Co.: ${master.customCompanyName.ifBlank { "Custom" }}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("master_project_card_${master.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            // Effective Brand Accent Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(effectiveBrandColor)
            )

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header row: Code + Company badge + Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (master.projectCode.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = effectiveBrandColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = master.projectCode,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = effectiveBrandColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Global vs Project-specific Company Badge
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (master.useGlobalCompanyProfile) {
                                MaterialTheme.colorScheme.surfaceVariant
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (master.useGlobalCompanyProfile) {
                                        Icons.Filled.Public
                                    } else {
                                        Icons.Filled.Business
                                    },
                                    contentDescription = null,
                                    tint = if (master.useGlobalCompanyProfile) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = companyBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (master.useGlobalCompanyProfile) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEditMasterProject,
                            modifier = Modifier.testTag("edit_master_project_${master.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit project, intervenants and company details",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDeleteMasterProject,
                            modifier = Modifier.testTag("delete_master_project_${master.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleExpand,
                            modifier = Modifier.testTag("toggle_master_project_${master.id}")
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse visits" else "Expand visits",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Project Name & Shared Metadata
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onToggleExpand),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hasLogo = !effectiveProfile?.logoLocalPath.isNullOrBlank() ||
                        !effectiveProfile?.logoBase64.isNullOrBlank()
                    if (hasLogo && effectiveProfile != null) {
                        SiteImageView(
                            localPath = effectiveProfile.logoLocalPath,
                            base64Fallback = effectiveProfile.logoBase64,
                            contentDescription = stringResource(R.string.cd_company_logo),
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = master.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (master.clientName.isNotBlank()) {
                            MetaIconLine(
                                icon = Icons.Filled.PersonOutline,
                                text = "Client: ${master.clientName}"
                            )
                        }
                        if (master.siteAddress.isNotBlank()) {
                            MetaIconLine(
                                icon = Icons.Filled.LocationOn,
                                text = master.siteAddress
                            )
                        }
                    }
                }

                // Intervenants Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    if (group.intervenants.isEmpty()) {
                        Text(
                            text = "No intervenants yet — tap Edit to add stakeholders",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            group.intervenants.take(4).forEach { iv ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = iv.roleOrLot.ifBlank { iv.name },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (group.intervenants.size > 4) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "+${group.intervenants.size - 4}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Action Bar: Manage Project / Add Visit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onNewVisit,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("new_visit_for_project_${master.id}")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Visit")
                    }
                    OutlinedButton(
                        onClick = onEditMasterProject,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("manage_project_btn_${master.id}")
                    ) {
                        Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Intervenants (${group.intervenants.size})")
                    }
                }

                // Visits List sorted inside the Project
                AnimatedVisibility(visible = isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SITE VISITS (${group.visits.size}${if (group.visits.size != group.totalVisitsCount) " of ${group.totalVisitsCount}" else ""})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Sorted latest first",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (group.visits.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No site visits logged for this project yet. Tap \"New Visit\" to start Visit #1.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            group.visits.forEach { visit ->
                                VisitRowCard(
                                    visit = visit,
                                    intervenants = group.intervenants,
                                    onOpen = { onOpenVisit(visit.id) },
                                    onPreviewReport = { onPreviewReport(visit.id) },
                                    onOpenSettings = { onOpenVisitSettings(visit.id) },
                                    onDuplicate = { onDuplicateVisit(visit) },
                                    onDelete = { onDeleteVisit(visit) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisitRowCard(
    visit: SiteProject,
    intervenants: List<ProjectIntervenant>,
    onOpen: () -> Unit,
    onPreviewReport: () -> Unit,
    onOpenSettings: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val attendingCount = if (visit.attendeeIntervenantIds.isNotEmpty() && intervenants.isNotEmpty()) {
        val ids = visit.attendeeIntervenantIds.toSet()
        intervenants.count { it.id in ids }
    } else {
        0
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("project_card_${visit.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = visit.displayVisitTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ProjectStatusPill(status = visit.parsedStatus)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_project_${visit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Visit settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier.testTag("duplicate_project_${visit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Create follow-up visit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_project_${visit.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetaIconLine(
                    icon = Icons.Filled.CalendarToday,
                    text = visit.visitDate
                )
                MetaIconLine(
                    icon = Icons.Filled.PhotoCamera,
                    text = "${visit.observationCount} obs"
                )
                if (attendingCount > 0) {
                    MetaIconLine(
                        icon = Icons.Filled.Groups,
                        text = "$attendingCount present"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpen,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Open Visit")
                }
                OutlinedButton(
                    onClick = onPreviewReport,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("project_pdf_btn_${visit.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Report")
                }
            }
        }
    }
}

@Composable
private fun ErrorBannerBox(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(20.dp)
            )
        }
    }
}

@Composable
private fun KpiTile(
    label: String,
    value: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (accent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = if (accent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (accent) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun MetaIconLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyProjectsCard(
    onCreateProjectClick: () -> Unit,
    onSetupBrandingClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_projects_1797895636689),
                contentDescription = "Site inspection desk illustration",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )
            Text(
                text = stringResource(R.string.projects_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.projects_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCreateProjectClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_create_visit_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Create Project")
                }
                OutlinedButton(
                    onClick = onSetupBrandingClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_setup_branding_button")
                ) {
                    Icon(Icons.Filled.Business, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Global Co.")
                }
            }
        }
    }
}
