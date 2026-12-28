package com.omari.sitereport.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
import com.omari.sitereport.data.ai.AiAccountConfig
import com.omari.sitereport.data.ai.OnDeviceAiAvailability
import com.omari.sitereport.data.backup.LocalBackupManager
import com.omari.sitereport.data.backup.StorageSummary
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.ui.components.BrandColorSwatchPicker
import com.omari.sitereport.ui.components.PersonalAiAccountCard
import com.omari.sitereport.ui.components.SignaturePadDialog
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.parseHexColor
import com.omari.sitereport.ui.viewmodel.AiConnectionTestState
import com.omari.sitereport.ui.viewmodel.BackupOperationState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CompanyProfileScreen(
    companyProfile: CompanyProfile?,
    storageSummary: StorageSummary,
    backupState: BackupOperationState,
    reportLanguage: ReportLanguage,
    onChangeReportLanguage: (ReportLanguage) -> Unit,
    aiAccountConfig: AiAccountConfig,
    aiConnectionTestState: AiConnectionTestState,
    onDeviceAiAvailability: OnDeviceAiAvailability = OnDeviceAiAvailability.UNAVAILABLE,
    onDeviceDownloadMessage: String? = null,
    onDownloadOnDeviceAi: () -> Unit = {},
    onRefreshStorageSummary: () -> Unit,
    onSaveProfile: (CompanyProfile) -> Unit,
    onExportBackupToUri: (Uri) -> Unit,
    onPrepareDriveBackupShare: () -> Unit,
    onShareBackupZip: () -> Unit = onPrepareDriveBackupShare,
    onRestoreBackupFromUri: (Uri) -> Unit,
    onSaveAiAccountConfig: (AiAccountConfig) -> Unit,
    onTestAiConnection: (AiAccountConfig) -> Unit,
    onClearAiAccountConfig: () -> Unit,
    onResetAiConnectionTestState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var companyName by remember { mutableStateOf(companyProfile?.companyName.orEmpty()) }
    var tagline by remember { mutableStateOf(companyProfile?.tagline.orEmpty()) }
    var inspectorName by remember { mutableStateOf(companyProfile?.inspectorName.orEmpty()) }
    var inspectorTitle by remember { mutableStateOf(companyProfile?.inspectorTitle.orEmpty()) }
    var contactEmail by remember { mutableStateOf(companyProfile?.contactEmail.orEmpty()) }
    var contactPhone by remember { mutableStateOf(companyProfile?.contactPhone.orEmpty()) }
    var address by remember { mutableStateOf(companyProfile?.address.orEmpty()) }
    var logoLocalPath by remember { mutableStateOf(companyProfile?.logoLocalPath.orEmpty()) }
    var logoBase64 by remember { mutableStateOf(companyProfile?.logoBase64.orEmpty()) }
    var signatureBase64 by remember { mutableStateOf(companyProfile?.signatureBase64.orEmpty()) }
    var brandColorHex by remember {
        mutableStateOf(companyProfile?.brandColorHex?.ifBlank { "#1E3A5F" } ?: "#1E3A5F")
    }
    var showSignaturePad by remember { mutableStateOf(false) }
    var isProcessingLogo by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        onRefreshStorageSummary()
    }

    // Hydrate once profile loads from local Room database
    LaunchedEffect(companyProfile?.updatedAt) {
        if (companyProfile != null) {
            companyName = companyProfile.companyName
            tagline = companyProfile.tagline
            inspectorName = companyProfile.inspectorName
            inspectorTitle = companyProfile.inspectorTitle
            contactEmail = companyProfile.contactEmail
            contactPhone = companyProfile.contactPhone
            address = companyProfile.address
            logoLocalPath = companyProfile.logoLocalPath
            logoBase64 = companyProfile.logoBase64
            signatureBase64 = companyProfile.signatureBase64
            brandColorHex = companyProfile.brandColorHex.ifBlank { "#1E3A5F" }
        }
    }

    // Zero-permission Android Photo Picker for Company Logo
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingLogo = true
                validationError = null
                try {
                    val saved = PhotoStorageHelper.saveCompanyLogo(context, uri)
                    logoLocalPath = saved.localPath
                    logoBase64 = saved.base64Thumbnail
                } catch (e: Exception) {
                    validationError = e.localizedMessage ?: "Failed to load selected logo."
                } finally {
                    isProcessingLogo = false
                }
            }
        }
    }

    // Zero-permission SAF picker for saving full backup ZIP to Google Drive or Device Storage
    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportBackupToUri(uri)
        }
    }

    // Zero-permission SAF picker for restoring full backup ZIP from Google Drive or Device Storage
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onRestoreBackupFromUri(uri)
        }
    }

    val previewBrandColor = parseHexColor(brandColorHex)
    val hasLogo = logoLocalPath.isNotBlank() || logoBase64.isNotBlank()
    val isBackupWorking = backupState is BackupOperationState.Working

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "GLOBAL COMPANY PROFILE & LOCAL STORAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.branding_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Applies to all projects by default. You can also set custom company details per project.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // On-Device Storage & Optional Google Drive Backup Card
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhoneAndroid,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.storage_card_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.storage_local_badge),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "All site visits, photos, and reports stay privately on your phone. Optionally back up or restore anytime with Google Drive or local device storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StorageStatChip(
                            label = "VISITS",
                            value = storageSummary.projectCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        StorageStatChip(
                            label = "PHOTOS",
                            value = storageSummary.mediaFileCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        StorageStatChip(
                            label = "ON DEVICE",
                            value = formatStorageSize(storageSummary.totalBytes),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (storageSummary.lastBackupTimestamp > 0L) {
                        val formattedDate = remember(storageSummary.lastBackupTimestamp) {
                            SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault())
                                .format(Date(storageSummary.lastBackupTimestamp))
                        }
                        Text(
                            text = "Last backup: $formattedDate (${storageSummary.lastBackupDestination.ifBlank { "Backup ZIP" }})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    when (backupState) {
                        is BackupOperationState.Working -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(
                                    text = backupState.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        is BackupOperationState.Success -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = backupState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        is BackupOperationState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = backupState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        BackupOperationState.Idle -> Unit
                    }

                    Button(
                        onClick = {
                            runCatching {
                                createBackupLauncher.launch(LocalBackupManager.suggestedBackupFileName())
                            }.onFailure {
                                Toast.makeText(context, "Unable to open file picker.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !isBackupWorking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_backup_drive_device_button")
                    ) {
                        Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.storage_save_backup))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onShareBackupZip,
                            enabled = !isBackupWorking,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_backup_zip_button")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.storage_share_backup))
                        }

                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    restoreBackupLauncher.launch(
                                        arrayOf("application/zip", "application/octet-stream", "*/*")
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "Unable to open file picker.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isBackupWorking,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("restore_backup_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.storage_restore_backup))
                        }
                    }

                    OutlinedButton(
                        onClick = onPrepareDriveBackupShare,
                        enabled = !isBackupWorking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("upload_google_drive_button")
                    ) {
                        Icon(Icons.Filled.AddToDrive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.storage_upload_drive))
                    }
                }
            }

            // Unified Report Language Setting (French / English)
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.report_language_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = stringResource(R.string.report_language_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReportLanguage.entries.forEach { lang ->
                            val selected = reportLanguage == lang
                            FilterChip(
                                selected = selected,
                                onClick = { onChangeReportLanguage(lang) },
                                label = { Text(lang.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_report_lang_${lang.name.lowercase(Locale.US)}")
                            )
                        }
                    }
                }
            }

            // Zero-Key On-Device AI & Optional Custom Gemini API Key Card
            PersonalAiAccountCard(
                aiAccountConfig = aiAccountConfig,
                connectionTestState = aiConnectionTestState,
                onDeviceAiAvailability = onDeviceAiAvailability,
                onDeviceDownloadMessage = onDeviceDownloadMessage,
                onDownloadOnDeviceAi = onDownloadOnDeviceAi,
                onSaveConfig = onSaveAiAccountConfig,
                onTestConnection = onTestAiConnection,
                onClearConfig = onClearAiAccountConfig,
                onResetTestState = onResetAiConnectionTestState
            )

            // Live Letterhead Preview Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .background(previewBrandColor)
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "LIVE PDF HEADER PREVIEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF6B7280)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (hasLogo) {
                                SiteImageView(
                                    localPath = logoLocalPath,
                                    base64Fallback = logoBase64,
                                    contentDescription = stringResource(R.string.cd_company_logo),
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = previewBrandColor.copy(alpha = 0.12f),
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Business,
                                            contentDescription = null,
                                            tint = previewBrandColor
                                        )
                                    }
                                }
                            }
                            Column {
                                Text(
                                    text = companyName.ifBlank { "Your Company Name" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = previewBrandColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = tagline.ifBlank { "Architecture • Engineering • Site Supervision" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF525D6E)
                                )
                                val previewContact = listOfNotNull(
                                    contactEmail.takeIf { it.isNotBlank() },
                                    contactPhone.takeIf { it.isNotBlank() }
                                ).joinToString(" | ")
                                if (previewContact.isNotBlank()) {
                                    Text(
                                        text = previewContact,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF525D6E)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = previewBrandColor, thickness = 1.2.dp)
                    }
                }
            }

            // Logo Upload Section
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
                    Text(
                        text = "Company Logo",
                        style = MaterialTheme.typography.titleMedium
                    )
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
                                .testTag("upload_logo_button")
                        ) {
                            if (isProcessingLogo) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (hasLogo) stringResource(R.string.branding_change_logo)
                                    else stringResource(R.string.branding_upload_logo)
                                )
                            }
                        }

                        if (hasLogo) {
                            TextButton(
                                onClick = {
                                    logoLocalPath = ""
                                    logoBase64 = ""
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("remove_logo_button")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.branding_remove_logo))
                            }
                        }
                    }

                    Text(
                        text = "Report Brand Color",
                        style = MaterialTheme.typography.titleSmall
                    )
                    BrandColorSwatchPicker(
                        selectedHex = brandColorHex,
                        onSelect = { brandColorHex = it }
                    )
                }
            }

            // Inspector Signature Section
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
                    Text(
                        text = "Inspector Signature",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Capture your handwritten sign-off once to automatically stamp exported PDF and Word reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (signatureBase64.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                        ) {
                            SiteImageView(
                                localPath = "",
                                base64Fallback = signatureBase64,
                                contentDescription = "Saved inspector signature",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showSignaturePad = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("draw_signature_button")
                        ) {
                            Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (signatureBase64.isBlank()) "Draw Signature" else "Redraw Signature")
                        }
                        if (signatureBase64.isNotBlank()) {
                            TextButton(
                                onClick = { signatureBase64 = "" },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("remove_signature_button")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            // Company & Inspector Details Form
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
                    Text(
                        text = "Company & Inspector Details",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it.take(120); validationError = null },
                        label = { Text("Company Name *") },
                        placeholder = { Text("e.g., Meridian Structural Associates") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("company_name_input")
                    )

                    OutlinedTextField(
                        value = tagline,
                        onValueChange = { tagline = it.take(160) },
                        label = { Text("Tagline / Discipline") },
                        placeholder = { Text("e.g., Civil & Architectural Supervision") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("company_tagline_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = inspectorName,
                            onValueChange = { inspectorName = it.take(100) },
                            label = { Text("Default Inspector") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("inspector_name_input")
                        )
                        OutlinedTextField(
                            value = inspectorTitle,
                            onValueChange = { inspectorTitle = it.take(100) },
                            label = { Text("Title / License") },
                            placeholder = { Text("PE / AIA") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("inspector_title_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = contactEmail,
                            onValueChange = { contactEmail = it.take(160) },
                            label = { Text("Contact Email") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("company_email_input")
                        )
                        OutlinedTextField(
                            value = contactPhone,
                            onValueChange = { contactPhone = it.take(60) },
                            label = { Text("Phone") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("company_phone_input")
                        )
                    }

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.take(240) },
                        label = { Text("Office Address") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("company_address_input")
                    )

                    validationError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = {
                            if (companyName.isBlank()) {
                                validationError = "Please enter your company name."
                                return@Button
                            }
                            onSaveProfile(
                                (companyProfile ?: CompanyProfile()).copy(
                                    companyName = companyName.trim(),
                                    tagline = tagline.trim(),
                                    inspectorName = inspectorName.trim(),
                                    inspectorTitle = inspectorTitle.trim(),
                                    contactEmail = contactEmail.trim(),
                                    contactPhone = contactPhone.trim(),
                                    address = address.trim(),
                                    logoLocalPath = logoLocalPath,
                                    logoBase64 = logoBase64,
                                    signatureBase64 = signatureBase64,
                                    brandColorHex = brandColorHex
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_company_profile_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.branding_save))
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSaveSignature = { encoded ->
                signatureBase64 = encoded
                showSignaturePad = false
            }
        )
    }
}

@Composable
private fun StorageStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatStorageSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}
