package com.omari.sitereport.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.INTERVENANT_ROLE_PRESETS
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.ui.components.BrandColorSwatchPicker
import com.omari.sitereport.ui.components.SignaturePadDialog
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.parseHexColor
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MasterProjectEditorScreen(
    initialProject: MasterProject?,
    initialIntervenants: List<ProjectIntervenant>,
    initialPlans: List<ProjectPlan> = emptyList(),
    globalCompanyProfile: CompanyProfile?,
    onSave: (MasterProject, List<ProjectIntervenant>) -> Unit,
    onImportPdfPlan: ((Uri) -> Unit)? = null,
    onDeletePlan: ((ProjectPlan) -> Unit)? = null,
    onOpenGlobalCompany: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = initialProject != null

    // Section 01: Shared Project Details
    var projectName by remember(initialProject?.id) { mutableStateOf(initialProject?.name.orEmpty()) }
    var projectCode by remember(initialProject?.id) { mutableStateOf(initialProject?.projectCode.orEmpty()) }
    var clientName by remember(initialProject?.id) { mutableStateOf(initialProject?.clientName.orEmpty()) }
    var clientContactName by remember(initialProject?.id) { mutableStateOf(initialProject?.clientContactName.orEmpty()) }
    var clientEmail by remember(initialProject?.id) { mutableStateOf(initialProject?.clientEmail.orEmpty()) }
    var clientPhone by remember(initialProject?.id) { mutableStateOf(initialProject?.clientPhone.orEmpty()) }
    var siteAddress by remember(initialProject?.id) { mutableStateOf(initialProject?.siteAddress.orEmpty()) }
    var defaultInspectorName by remember(initialProject?.id) {
        mutableStateOf(
            initialProject?.defaultInspectorName?.ifBlank { globalCompanyProfile?.inspectorName.orEmpty() }
                ?: globalCompanyProfile?.inspectorName.orEmpty()
        )
    }
    var description by remember(initialProject?.id) { mutableStateOf(initialProject?.description.orEmpty()) }

    // Section 02: Intervenants
    val intervenants = remember(initialProject?.id, initialIntervenants) {
        mutableStateListOf<ProjectIntervenant>().apply { addAll(initialIntervenants) }
    }
    var editingIntervenant by remember { mutableStateOf<ProjectIntervenant?>(null) }
    var showIntervenantDialog by remember { mutableStateOf(false) }

    // Section 03: Global vs Project-Specific Company Profile
    var useGlobalCompany by remember(initialProject?.id) {
        mutableStateOf(initialProject?.useGlobalCompanyProfile ?: true)
    }
    var customCompanyName by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customCompanyName.orEmpty())
    }
    var customCompanyTagline by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customCompanyTagline.orEmpty())
    }
    var customInspectorName by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customInspectorName.orEmpty())
    }
    var customInspectorTitle by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customInspectorTitle.orEmpty())
    }
    var customContactEmail by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customContactEmail.orEmpty())
    }
    var customContactPhone by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customContactPhone.orEmpty())
    }
    var customCompanyAddress by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customCompanyAddress.orEmpty())
    }
    var customLogoLocalPath by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customLogoLocalPath.orEmpty())
    }
    var customLogoBase64 by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customLogoBase64.orEmpty())
    }
    var customSignatureBase64 by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customSignatureBase64.orEmpty())
    }
    var customBrandColorHex by remember(initialProject?.id) {
        mutableStateOf(initialProject?.customBrandColorHex?.ifBlank { "#1E3A5F" } ?: "#1E3A5F")
    }

    var isProcessingLogo by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingLogo = true
                validationError = null
                try {
                    val saved = PhotoStorageHelper.saveCompanyLogo(context, uri)
                    customLogoLocalPath = saved.localPath
                    customLogoBase64 = saved.base64Thumbnail
                } catch (e: Exception) {
                    validationError = e.localizedMessage ?: "Failed to load selected logo."
                } finally {
                    isProcessingLogo = false
                }
            }
        }
    }

    val pdfPlanPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportPdfPlan?.invoke(uri)
        }
    }

    val effectivePreviewProfile = remember(
        useGlobalCompany,
        globalCompanyProfile,
        customCompanyName,
        customCompanyTagline,
        customContactEmail,
        customContactPhone,
        customLogoLocalPath,
        customLogoBase64,
        customBrandColorHex
    ) {
        if (useGlobalCompany) {
            globalCompanyProfile
        } else {
            CompanyProfile(
                companyName = customCompanyName,
                tagline = customCompanyTagline,
                contactEmail = customContactEmail,
                contactPhone = customContactPhone,
                logoLocalPath = customLogoLocalPath,
                logoBase64 = customLogoBase64,
                brandColorHex = customBrandColorHex
            )
        }
    }
    val previewColor = parseHexColor(effectivePreviewProfile?.brandColorHex ?: "#1E3A5F")
    val hasCustomLogo = customLogoLocalPath.isNotBlank() || customLogoBase64.isNotBlank()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isEditing) "Project Settings" else "New Project",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Shared data, intervenants & company details",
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
                        modifier = Modifier.testTag("master_project_back_button")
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
                            when {
                                projectName.isBlank() -> {
                                    validationError = "Please enter a project name."
                                    return@Button
                                }
                                clientName.isBlank() -> {
                                    validationError = "Please enter a client / Maître d'Ouvrage name."
                                    return@Button
                                }
                                !useGlobalCompany && customCompanyName.isBlank() -> {
                                    validationError = "Enter a custom company name for this project, or switch to Global Company."
                                    return@Button
                                }
                            }
                            val payload = (initialProject ?: MasterProject()).copy(
                                name = projectName.trim(),
                                projectCode = projectCode.trim(),
                                clientName = clientName.trim(),
                                clientContactName = clientContactName.trim(),
                                clientEmail = clientEmail.trim(),
                                clientPhone = clientPhone.trim(),
                                siteAddress = siteAddress.trim(),
                                defaultInspectorName = defaultInspectorName.trim(),
                                description = description.trim(),
                                useGlobalCompanyProfile = useGlobalCompany,
                                customCompanyName = customCompanyName.trim(),
                                customCompanyTagline = customCompanyTagline.trim(),
                                customInspectorName = customInspectorName.trim(),
                                customInspectorTitle = customInspectorTitle.trim(),
                                customContactEmail = customContactEmail.trim(),
                                customContactPhone = customContactPhone.trim(),
                                customCompanyAddress = customCompanyAddress.trim(),
                                customLogoLocalPath = customLogoLocalPath,
                                customLogoBase64 = customLogoBase64,
                                customSignatureBase64 = customSignatureBase64,
                                customBrandColorHex = customBrandColorHex
                            )
                            onSave(payload, intervenants.toList())
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("master_project_save_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isEditing) "Save Project & Intervenants" else "Create Project",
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
                // SECTION 01: SHARED PROJECT DATA
                ProjectEditorSectionCard(
                    stepNumber = "01",
                    title = "Shared Project Data",
                    subtitle = "Automatically shared across all site visits in this project."
                ) {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it.take(150); validationError = null },
                        label = { Text(stringResource(R.string.project_field_name)) },
                        placeholder = { Text("e.g., Résidence Les Cèdres – Lot B") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mp_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = projectCode,
                            onValueChange = { projectCode = it.take(50) },
                            label = { Text(stringResource(R.string.project_field_code)) },
                            placeholder = { Text("PRJ-204") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("mp_code_input")
                        )
                        OutlinedTextField(
                            value = defaultInspectorName,
                            onValueChange = { defaultInspectorName = it.take(100) },
                            label = { Text("Default Inspector") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("mp_inspector_input")
                        )
                    }

                    OutlinedTextField(
                        value = clientName,
                        onValueChange = { clientName = it.take(150); validationError = null },
                        label = { Text("Client / Maître d'Ouvrage *") },
                        placeholder = { Text("e.g., Meridian Property Group") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mp_client_name_input")
                    )

                    OutlinedTextField(
                        value = clientContactName,
                        onValueChange = { clientContactName = it.take(120) },
                        label = { Text("Client Contact Person") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mp_client_contact_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = clientEmail,
                            onValueChange = { clientEmail = it.take(160) },
                            label = { Text("Client Email") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("mp_client_email_input")
                        )
                        OutlinedTextField(
                            value = clientPhone,
                            onValueChange = { clientPhone = it.take(60) },
                            label = { Text("Client Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("mp_client_phone_input")
                        )
                    }

                    OutlinedTextField(
                        value = siteAddress,
                        onValueChange = { siteAddress = it.take(250) },
                        label = { Text(stringResource(R.string.project_field_address)) },
                        placeholder = { Text("Street address, building, or site coordinates") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mp_address_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(1000) },
                        label = { Text("Shared Project Notes / Scope (optional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mp_description_input")
                    )
                }

                // SECTION 02: PROJECT INTERVENANTS
                ProjectEditorSectionCard(
                    stepNumber = "02",
                    title = "Project Intervenants (${intervenants.size})",
                    subtitle = "Contractors, engineers, lots, and stakeholders dedicated to this project."
                ) {
                    if (intervenants.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "No intervenants added yet. Add project stakeholders to check them into visits and assign observations quickly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            intervenants.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = item.name.ifBlank { item.company },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                item.roleOrLot.takeIf { it.isNotBlank() },
                                                item.company.takeIf { it.isNotBlank() && it != item.name }
                                            ).joinToString(" • ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            val contact = listOfNotNull(
                                                item.email.takeIf { it.isNotBlank() },
                                                item.phone.takeIf { it.isNotBlank() }
                                            ).joinToString("  |  ")
                                            if (contact.isNotBlank()) {
                                                Text(
                                                    text = contact,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                editingIntervenant = item
                                                showIntervenantDialog = true
                                            },
                                            modifier = Modifier.testTag("edit_intervenant_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Edit,
                                                contentDescription = "Edit intervenant",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { intervenants.removeAll { it.id == item.id } },
                                            modifier = Modifier.testTag("delete_intervenant_${item.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Remove intervenant",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            editingIntervenant = null
                            showIntervenantDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_intervenant_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Intervenant")
                    }
                }

                // SECTION 03: COMPANY DETAILS (GLOBAL VS PROJECT-SPECIFIC)
                ProjectEditorSectionCard(
                    stepNumber = "03",
                    title = "Company Details for This Project",
                    subtitle = "Use your Global Company Profile across all projects, or customize branding specifically for this project."
                ) {
                    // Mode Switcher: Global vs Project-Specific
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            onClick = { useGlobalCompany = true; validationError = null },
                            shape = RoundedCornerShape(9.dp),
                            color = if (useGlobalCompany) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (useGlobalCompany) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("company_mode_global_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = if (useGlobalCompany) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Global Company",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (useGlobalCompany) FontWeight.Bold else FontWeight.Medium,
                                    color = if (useGlobalCompany) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                useGlobalCompany = false
                                validationError = null
                                if (customCompanyName.isBlank() && globalCompanyProfile != null) {
                                    customCompanyName = globalCompanyProfile.companyName
                                    customCompanyTagline = globalCompanyProfile.tagline
                                    customInspectorName = globalCompanyProfile.inspectorName
                                    customInspectorTitle = globalCompanyProfile.inspectorTitle
                                    customContactEmail = globalCompanyProfile.contactEmail
                                    customContactPhone = globalCompanyProfile.contactPhone
                                    customCompanyAddress = globalCompanyProfile.address
                                    customLogoLocalPath = globalCompanyProfile.logoLocalPath
                                    customLogoBase64 = globalCompanyProfile.logoBase64
                                    customSignatureBase64 = globalCompanyProfile.signatureBase64
                                    customBrandColorHex = globalCompanyProfile.brandColorHex.ifBlank { "#1E3A5F" }
                                }
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = if (!useGlobalCompany) MaterialTheme.colorScheme.surface else Color.Transparent,
                            shadowElevation = if (!useGlobalCompany) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("company_mode_custom_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Business,
                                    contentDescription = null,
                                    tint = if (!useGlobalCompany) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Project Custom",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (!useGlobalCompany) FontWeight.Bold else FontWeight.Medium,
                                    color = if (!useGlobalCompany) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Live Header Preview of Effective Company Branding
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
                                    .background(previewColor)
                            )
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val prevLogoPath = effectivePreviewProfile?.logoLocalPath.orEmpty()
                                val prevLogoB64 = effectivePreviewProfile?.logoBase64.orEmpty()
                                if (prevLogoPath.isNotBlank() || prevLogoB64.isNotBlank()) {
                                    SiteImageView(
                                        localPath = prevLogoPath,
                                        base64Fallback = prevLogoB64,
                                        contentDescription = stringResource(R.string.cd_company_logo),
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = previewColor.copy(alpha = 0.12f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Business, contentDescription = null, tint = previewColor)
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (useGlobalCompany) "USING GLOBAL COMPANY" else "PROJECT-SPECIFIC COMPANY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = effectivePreviewProfile?.companyName?.ifBlank { "Not configured yet" }
                                            ?: "Not configured yet",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = previewColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                    effectivePreviewProfile?.tagline?.takeIf { it.isNotBlank() }?.let { tag ->
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF525D6E),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (useGlobalCompany) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Updates to Global Company automatically apply to this project.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onOpenGlobalCompany,
                                modifier = Modifier.testTag("open_global_company_link")
                            ) {
                                Text("Edit Global")
                            }
                        }
                    } else {
                        if (globalCompanyProfile != null) {
                            TextButton(
                                onClick = {
                                    customCompanyName = globalCompanyProfile.companyName
                                    customCompanyTagline = globalCompanyProfile.tagline
                                    customInspectorName = globalCompanyProfile.inspectorName
                                    customInspectorTitle = globalCompanyProfile.inspectorTitle
                                    customContactEmail = globalCompanyProfile.contactEmail
                                    customContactPhone = globalCompanyProfile.contactPhone
                                    customCompanyAddress = globalCompanyProfile.address
                                    customLogoLocalPath = globalCompanyProfile.logoLocalPath
                                    customLogoBase64 = globalCompanyProfile.logoBase64
                                    customSignatureBase64 = globalCompanyProfile.signatureBase64
                                    customBrandColorHex = globalCompanyProfile.brandColorHex.ifBlank { "#1E3A5F" }
                                },
                                modifier = Modifier.testTag("copy_from_global_company_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy defaults from Global Company")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    logoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isProcessingLogo,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("mp_custom_upload_logo_button")
                            ) {
                                if (isProcessingLogo) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(if (hasCustomLogo) "Change Project Logo" else "Upload Project Logo")
                                }
                            }
                            if (hasCustomLogo) {
                                TextButton(
                                    onClick = {
                                        customLogoLocalPath = ""
                                        customLogoBase64 = ""
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Remove")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customCompanyName,
                            onValueChange = { customCompanyName = it.take(120); validationError = null },
                            label = { Text("Project Company Name *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mp_custom_company_name_input")
                        )

                        OutlinedTextField(
                            value = customCompanyTagline,
                            onValueChange = { customCompanyTagline = it.take(160) },
                            label = { Text("Tagline / Discipline") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customInspectorName,
                                onValueChange = { customInspectorName = it.take(100) },
                                label = { Text("Inspector Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customInspectorTitle,
                                onValueChange = { customInspectorTitle = it.take(100) },
                                label = { Text("Title / License") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customContactEmail,
                                onValueChange = { customContactEmail = it.take(160) },
                                label = { Text("Company Email") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                modifier = Modifier.weight(1.1f)
                            )
                            OutlinedTextField(
                                value = customContactPhone,
                                onValueChange = { customContactPhone = it.take(60) },
                                label = { Text("Company Phone") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        OutlinedTextField(
                            value = customCompanyAddress,
                            onValueChange = { customCompanyAddress = it.take(240) },
                            label = { Text("Office Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "Project Brand Color",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        BrandColorSwatchPicker(
                            selectedHex = customBrandColorHex,
                            onSelect = { customBrandColorHex = it }
                        )

                        OutlinedButton(
                            onClick = { showSignaturePad = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (customSignatureBase64.isBlank()) "Draw Project Signature (optional)" else "Redraw Project Signature")
                        }
                    }
                }

                // SECTION 04: PROJECT PDF PLANS
                ProjectEditorSectionCard(
                    stepNumber = "04",
                    title = "Plans PDF du projet (${initialPlans.size})",
                    subtitle = "Plans partagés sur toutes les visites de ce projet pour positionner les remarques numérotées."
                ) {
                    if (!isEditing) {
                        Text(
                            text = "Enregistrez d'abord ce projet, puis injectez vos plans PDF depuis les visites ou les paramètres du projet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (initialPlans.isEmpty()) {
                            Text(
                                text = "Aucun plan PDF importé pour ce projet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                initialPlans.forEach { plan ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PictureAsPdf,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = plan.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (plan.pageCount == 1) "1 page" else "${plan.pageCount} pages",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (onDeletePlan != null) {
                                                IconButton(
                                                    onClick = { onDeletePlan(plan) },
                                                    modifier = Modifier.testTag("mp_delete_plan_${plan.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.DeleteOutline,
                                                        contentDescription = "Supprimer ce plan",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (onImportPdfPlan != null) {
                            OutlinedButton(
                                onClick = { pdfPlanPickerLauncher.launch(arrayOf("application/pdf")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("mp_import_pdf_plan_button")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.plan_inject_pdf_cta))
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

    if (showIntervenantDialog) {
        IntervenantEditorDialog(
            initial = editingIntervenant,
            onDismiss = {
                showIntervenantDialog = false
                editingIntervenant = null
            },
            onSave = { saved ->
                val idx = intervenants.indexOfFirst { it.id == saved.id }
                if (idx >= 0) {
                    intervenants[idx] = saved
                } else {
                    intervenants.add(saved)
                }
                showIntervenantDialog = false
                editingIntervenant = null
            }
        )
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSaveSignature = { encoded ->
                customSignatureBase64 = encoded
                showSignaturePad = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IntervenantEditorDialog(
    initial: ProjectIntervenant?,
    onDismiss: () -> Unit,
    onSave: (ProjectIntervenant) -> Unit
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var roleOrLot by remember(initial?.id) { mutableStateOf(initial?.roleOrLot.orEmpty()) }
    var company by remember(initial?.id) { mutableStateOf(initial?.company.orEmpty()) }
    var email by remember(initial?.id) { mutableStateOf(initial?.email.orEmpty()) }
    var phone by remember(initial?.id) { mutableStateOf(initial?.phone.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Intervenant" else "Edit Intervenant") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(120); error = null },
                    label = { Text("Name / Contact *") },
                    placeholder = { Text("e.g., Karim Benali") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intervenant_name_input")
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it.take(120); error = null },
                    label = { Text("Company / Enterprise") },
                    placeholder = { Text("e.g., ElecPro Engineering") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intervenant_company_input")
                )
                OutlinedTextField(
                    value = roleOrLot,
                    onValueChange = { roleOrLot = it.take(100) },
                    label = { Text("Role / Lot") },
                    placeholder = { Text("e.g., Électricité, Bureau de Contrôle") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("intervenant_role_input")
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    INTERVENANT_ROLE_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = roleOrLot.equals(preset, ignoreCase = true),
                            onClick = { roleOrLot = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.take(160) },
                    label = { Text("Email") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(60) },
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() && company.isBlank()) {
                        error = "Enter a name or company for the intervenant."
                        return@Button
                    }
                    onSave(
                        ProjectIntervenant(
                            id = initial?.id?.ifBlank { UUID.randomUUID().toString() } ?: UUID.randomUUID().toString(),
                            masterProjectId = initial?.masterProjectId.orEmpty(),
                            name = name.trim(),
                            roleOrLot = roleOrLot.trim(),
                            company = company.trim(),
                            email = email.trim(),
                            phone = phone.trim(),
                            sortOrder = initial?.sortOrder ?: 0L
                        )
                    )
                },
                modifier = Modifier.testTag("save_intervenant_dialog_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ProjectEditorSectionCard(
    stepNumber: String,
    title: String,
    subtitle: String,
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
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}
