package com.omari.sitereport.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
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
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProjectSetupSettingsScreen(
    initialProject: SiteProject?,
    initialMasterProjectId: String?,
    allMasterProjects: List<MasterProject>,
    intervenantsByProject: Map<String, List<ProjectIntervenant>>,
    globalCompanyProfile: CompanyProfile?,
    onEditParentProject: (String) -> Unit,
    onCreateNewMasterProject: () -> Unit,
    onSave: (project: SiteProject) -> Unit,
    onBack: () -> Unit
) {
    val isEditing = initialProject != null
    val isArchived = initialProject?.parsedStatus == ProjectStatus.ARCHIVED

    val todayFormatted = remember {
        SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
    }

    var selectedMasterProjectId by remember(initialProject?.id, initialMasterProjectId, allMasterProjects) {
        mutableStateOf(
            initialProject?.masterProjectId?.takeIf { it.isNotBlank() }
                ?: initialMasterProjectId?.takeIf { it.isNotBlank() }
                ?: allMasterProjects.firstOrNull()?.id.orEmpty()
        )
    }

    val selectedMaster = remember(selectedMasterProjectId, allMasterProjects) {
        allMasterProjects.firstOrNull { it.id == selectedMasterProjectId }
    }
    val effectiveCompanyProfile = remember(selectedMaster, globalCompanyProfile) {
        selectedMaster?.resolveEffectiveCompanyProfile(globalCompanyProfile) ?: globalCompanyProfile
    }
    val projectIntervenants = remember(selectedMasterProjectId, intervenantsByProject) {
        intervenantsByProject[selectedMasterProjectId].orEmpty()
    }

    var visitTitle by remember(initialProject?.id) {
        mutableStateOf(initialProject?.visitTitle.orEmpty())
    }
    var visitDate by remember(initialProject?.id) {
        mutableStateOf(initialProject?.visitDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var inspectorName by remember(initialProject?.id, selectedMaster?.id) {
        mutableStateOf(
            initialProject?.inspectorName?.ifBlank {
                selectedMaster?.defaultInspectorName?.ifBlank {
                    effectiveCompanyProfile?.inspectorName.orEmpty()
                }.orEmpty()
            } ?: selectedMaster?.defaultInspectorName?.ifBlank {
                effectiveCompanyProfile?.inspectorName.orEmpty()
            }.orEmpty()
        )
    }
    var weatherConditions by remember(initialProject?.id) {
        mutableStateOf(initialProject?.weatherConditions.orEmpty())
    }
    var projectStatus by remember(initialProject?.id) {
        mutableStateOf(initialProject?.parsedStatus ?: ProjectStatus.IN_PROGRESS)
    }
    val selectedAttendeeIds = remember(initialProject?.id, selectedMasterProjectId) {
        mutableStateListOf<String>().apply {
            if (initialProject != null) {
                addAll(initialProject.attendeeIntervenantIds)
            } else {
                // Pre-select all project intervenants by default for convenience
                addAll(projectIntervenants.map { it.id })
            }
        }
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val previewBrandColor = parseHexColor(effectiveCompanyProfile?.brandColorHex ?: "#1E3A5F")
    val hasLogo = !effectiveCompanyProfile?.logoLocalPath.isNullOrBlank() ||
        !effectiveCompanyProfile?.logoBase64.isNullOrBlank()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isEditing) "Visit Settings" else "New Site Visit",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = selectedMaster?.name ?: "Select a project for this visit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("project_setup_back_button")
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
                            if (isArchived) {
                                onBack()
                                return@Button
                            }
                            when {
                                selectedMaster == null -> {
                                    validationError = "Please create or select a Project first."
                                    return@Button
                                }
                                visitDate.isBlank() -> {
                                    validationError = "Please enter the visit date."
                                    return@Button
                                }
                            }
                            val master = selectedMaster!!
                            val payload = (initialProject ?: SiteProject()).copy(
                                masterProjectId = master.id,
                                visitTitle = visitTitle.trim().take(120),
                                projectName = master.name,
                                projectCode = master.projectCode,
                                clientName = master.clientName,
                                clientContactName = master.clientContactName,
                                clientEmail = master.clientEmail,
                                clientPhone = master.clientPhone,
                                siteAddress = master.siteAddress,
                                visitDate = visitDate.trim().take(40),
                                inspectorName = inspectorName.trim().take(100),
                                weatherConditions = weatherConditions.trim().take(80),
                                status = projectStatus.name,
                                attendeeIntervenantIds = selectedAttendeeIds.toList()
                            )
                            onSave(payload)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("project_setup_save_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                isArchived -> "Done"
                                isEditing -> "Save Visit Settings"
                                else -> "Create Site Visit"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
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
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isArchived) {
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
                                text = "This visit is archived and locked from editing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // SECTION 01: PARENT PROJECT & SHARED DATA
                SetupSectionCard(stepNumber = "01", title = "Project & Shared Data") {
                    if (allMasterProjects.isEmpty()) {
                        Text(
                            text = "No projects yet. Create a Project first to define shared client details, intervenants, and company branding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onCreateNewMasterProject,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text("Create First Project")
                        }
                    } else {
                        if (!isEditing && allMasterProjects.size > 1) {
                            Text(
                                text = "Select Project",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                allMasterProjects.forEach { mp ->
                                    FilterChip(
                                        selected = mp.id == selectedMasterProjectId,
                                        onClick = {
                                            selectedMasterProjectId = mp.id
                                            val ivs = intervenantsByProject[mp.id].orEmpty()
                                            selectedAttendeeIds.clear()
                                            selectedAttendeeIds.addAll(ivs.map { it.id })
                                            if (inspectorName.isBlank()) {
                                                inspectorName = mp.defaultInspectorName
                                            }
                                            validationError = null
                                        },
                                        label = { Text(mp.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("select_master_project_${mp.id}")
                                    )
                                }
                            }
                        }

                        selectedMaster?.let { master ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .background(previewBrandColor)
                                    )
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (hasLogo && effectiveCompanyProfile != null) {
                                                SiteImageView(
                                                    localPath = effectiveCompanyProfile.logoLocalPath,
                                                    base64Fallback = effectiveCompanyProfile.logoBase64,
                                                    contentDescription = stringResource(R.string.cd_company_logo),
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(8.dp)),
                                                    contentScale = ContentScale.Fit
                                                )
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = previewBrandColor.copy(alpha = 0.12f),
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Icon(Icons.Filled.Business, contentDescription = null, tint = previewBrandColor)
                                                    }
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = effectiveCompanyProfile?.companyName?.ifBlank { "Global Company" } ?: "Global Company",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = previewBrandColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (master.useGlobalCompanyProfile) "Using Global Company Profile" else "Using Project-Specific Company Profile",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF525D6E)
                                                )
                                            }
                                            TextButton(
                                                onClick = { onEditParentProject(master.id) },
                                                modifier = Modifier.testTag("edit_parent_project_shortcut")
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Edit")
                                            }
                                        }
                                        HorizontalDivider(color = previewBrandColor.copy(alpha = 0.25f))
                                        Text(
                                            text = master.name + if (master.projectCode.isNotBlank()) " (${master.projectCode})" else "",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color(0xFF171D26)
                                        )
                                        Text(
                                            text = "Client: ${master.clientName}" +
                                                if (master.siteAddress.isNotBlank()) " • ${master.siteAddress}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF525D6E)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // SECTION 02: VISIT DETAILS
                SetupSectionCard(stepNumber = "02", title = "Visit Details") {
                    OutlinedTextField(
                        value = visitTitle,
                        onValueChange = { visitTitle = it.take(120) },
                        enabled = !isArchived,
                        label = { Text("Visit Label / Title (optional)") },
                        placeholder = { Text("e.g., Visit #2 – Structural & MEP Walkthrough") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_visit_title_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = visitDate,
                            onValueChange = { visitDate = it.take(40); validationError = null },
                            enabled = !isArchived,
                            label = { Text(stringResource(R.string.project_field_date)) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("setup_visit_date_input")
                        )
                        OutlinedTextField(
                            value = weatherConditions,
                            onValueChange = { weatherConditions = it.take(80) },
                            enabled = !isArchived,
                            label = { Text(stringResource(R.string.project_field_weather)) },
                            placeholder = { Text("Clear, 21°C") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("setup_weather_input")
                        )
                    }

                    OutlinedTextField(
                        value = inspectorName,
                        onValueChange = { inspectorName = it.take(100) },
                        enabled = !isArchived,
                        label = { Text(stringResource(R.string.project_field_inspector)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_inspector_input")
                    )

                    if (isEditing && !isArchived) {
                        Text(
                            text = "Visit Status",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProjectStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = projectStatus == status,
                                    onClick = { projectStatus = status },
                                    label = { Text(status.label) },
                                    modifier = Modifier.testTag("setup_status_${status.name}")
                                )
                            }
                        }
                    }
                }

                // SECTION 03: ATTENDING INTERVENANTS
                SetupSectionCard(stepNumber = "03", title = "Intervenants Present on Site") {
                    if (projectIntervenants.isEmpty()) {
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
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "No intervenants configured for this project yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            selectedMaster?.let { master ->
                                TextButton(onClick = { onEditParentProject(master.id) }) {
                                    Text("Add")
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Select which project intervenants attended this visit:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    if (selectedAttendeeIds.size == projectIntervenants.size) {
                                        selectedAttendeeIds.clear()
                                    } else {
                                        selectedAttendeeIds.clear()
                                        selectedAttendeeIds.addAll(projectIntervenants.map { it.id })
                                    }
                                }
                            ) {
                                Text(if (selectedAttendeeIds.size == projectIntervenants.size) "Clear" else "Select All")
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            projectIntervenants.forEach { iv ->
                                val isPresent = iv.id in selectedAttendeeIds
                                FilterChip(
                                    selected = isPresent,
                                    enabled = !isArchived,
                                    onClick = {
                                        if (isPresent) selectedAttendeeIds.remove(iv.id)
                                        else selectedAttendeeIds.add(iv.id)
                                    },
                                    label = { Text(iv.displayLabel) },
                                    modifier = Modifier.testTag("attendee_chip_${iv.id}")
                                )
                            }
                        }
                    }
                }

                validationError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SetupSectionCard(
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
