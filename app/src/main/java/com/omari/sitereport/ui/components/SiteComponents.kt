package com.omari.sitereport.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.omari.sitereport.R
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.ui.theme.DraftingTeal
import com.omari.sitereport.ui.theme.DraftingTealContainer
import com.omari.sitereport.ui.theme.SafetyAmber
import com.omari.sitereport.ui.theme.SafetyAmberContainer
import com.omari.sitereport.ui.theme.SeverityCritical
import com.omari.sitereport.ui.theme.SeverityCriticalContainer
import com.omari.sitereport.ui.theme.SeverityHigh
import com.omari.sitereport.ui.theme.SeverityHighContainer
import com.omari.sitereport.ui.theme.SeverityInfo
import com.omari.sitereport.ui.theme.SeverityInfoContainer
import com.omari.sitereport.ui.theme.SeverityLow
import com.omari.sitereport.ui.theme.SeverityLowContainer
import com.omari.sitereport.ui.theme.SeverityMedium
import com.omari.sitereport.ui.theme.SeverityMediumContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BrandSwatch(
    val name: String,
    val hex: String,
    val color: Color
)

val ArchitecturalBrandSwatches = listOf(
    BrandSwatch("Blueprint Navy", "#1E3A5F", Color(0xFF1E3A5F)),
    BrandSwatch("Slate Charcoal", "#263238", Color(0xFF263238)),
    BrandSwatch("Terracotta", "#B84A27", Color(0xFFB84A27)),
    BrandSwatch("Forest Eng.", "#1F5C4A", Color(0xFF1F5C4A)),
    BrandSwatch("Cobalt Steel", "#1D4ED8", Color(0xFF1D4ED8)),
    BrandSwatch("Deep Plum", "#5B2C6F", Color(0xFF5B2C6F))
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF1E3A5F)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

@Composable
fun SiteImageView(
    localPath: String,
    base64Fallback: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val localFile = remember(localPath) {
        if (localPath.isNotBlank()) File(localPath).takeIf { it.exists() && it.length() > 0L } else null
    }
    var decodedBitmap by remember(base64Fallback) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(localFile, base64Fallback) {
        if (localFile == null && base64Fallback.isNotBlank()) {
            decodedBitmap = withContext(Dispatchers.Default) {
                PhotoStorageHelper.decodeBase64ToBitmap(base64Fallback)
            }
        } else {
            decodedBitmap = null
        }
    }

    when {
        localFile != null -> {
            AsyncImage(
                model = localFile,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        decodedBitmap != null -> {
            Image(
                bitmap = decodedBitmap!!.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
        else -> {
            Box(
                modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.BrokenImage,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun SeverityBadge(
    severity: ObservationSeverity,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (severity) {
        ObservationSeverity.CRITICAL -> SeverityCriticalContainer to SeverityCritical
        ObservationSeverity.HIGH -> SeverityHighContainer to SeverityHigh
        ObservationSeverity.MEDIUM -> SeverityMediumContainer to SeverityMedium
        ObservationSeverity.LOW -> SeverityLowContainer to SeverityLow
        ObservationSeverity.INFO -> SeverityInfoContainer to SeverityInfo
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = severity.label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ResolutionBadge(
    status: ResolutionStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val (bg, fg, icon) = when (status) {
        ResolutionStatus.OPEN -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.RadioButtonUnchecked
        )
        ResolutionStatus.IN_PROGRESS -> Triple(
            SafetyAmberContainer,
            SafetyAmber,
            Icons.Outlined.HourglassTop
        )
        ResolutionStatus.RESOLVED -> Triple(
            DraftingTealContainer,
            DraftingTeal,
            Icons.Filled.CheckCircle
        )
    }
    val interactiveModifier = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = interactiveModifier,
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ProjectStatusPill(
    status: ProjectStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (status) {
        ProjectStatus.DRAFT -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        ProjectStatus.IN_PROGRESS -> SafetyAmberContainer to SafetyAmber
        ProjectStatus.READY -> DraftingTealContainer to DraftingTeal
        ProjectStatus.ARCHIVED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrandColorSwatchPicker(
    selectedHex: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ArchitecturalBrandSwatches.forEach { swatch ->
            val isSelected = selectedHex.equals(swatch.hex, ignoreCase = true)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(swatch.color)
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(swatch.hex) }
                    .testTag("brand_swatch_${swatch.hex}"),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = swatch.name,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectEditorSheet(
    initialProject: SiteProject?,
    defaultInspectorName: String,
    onDismiss: () -> Unit,
    onSave: (SiteProject) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayFormatted = remember {
        SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
    }

    var projectName by remember(initialProject) { mutableStateOf(initialProject?.projectName.orEmpty()) }
    var projectCode by remember(initialProject) { mutableStateOf(initialProject?.projectCode.orEmpty()) }
    var clientName by remember(initialProject) { mutableStateOf(initialProject?.clientName.orEmpty()) }
    var siteAddress by remember(initialProject) { mutableStateOf(initialProject?.siteAddress.orEmpty()) }
    var visitDate by remember(initialProject) {
        mutableStateOf(initialProject?.visitDate?.ifBlank { todayFormatted } ?: todayFormatted)
    }
    var inspectorName by remember(initialProject, defaultInspectorName) {
        mutableStateOf(
            initialProject?.inspectorName?.ifBlank { defaultInspectorName } ?: defaultInspectorName
        )
    }
    var weatherConditions by remember(initialProject) {
        mutableStateOf(initialProject?.weatherConditions.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialProject == null) "New Site Visit" else "Edit Site Visit",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "These project details appear in the header of your exported client PDF report.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = projectName,
                onValueChange = { projectName = it.take(150); validationError = null },
                label = { Text(stringResource(R.string.project_field_name)) },
                placeholder = { Text("e.g., Harborview Tower – Phase 2") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_name_input")
            )

            OutlinedTextField(
                value = clientName,
                onValueChange = { clientName = it.take(150); validationError = null },
                label = { Text(stringResource(R.string.project_field_client)) },
                placeholder = { Text("e.g., Meridian Property Group") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_client_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = visitDate,
                    onValueChange = { visitDate = it.take(40); validationError = null },
                    label = { Text(stringResource(R.string.project_field_date)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("project_date_input")
                )
                OutlinedTextField(
                    value = projectCode,
                    onValueChange = { projectCode = it.take(50) },
                    label = { Text(stringResource(R.string.project_field_code)) },
                    placeholder = { Text("PRJ-104") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("project_code_input")
                )
            }

            OutlinedTextField(
                value = siteAddress,
                onValueChange = { siteAddress = it.take(250) },
                label = { Text(stringResource(R.string.project_field_address)) },
                placeholder = { Text("Street, building, or site coordinates") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_address_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = inspectorName,
                    onValueChange = { inspectorName = it.take(100) },
                    label = { Text(stringResource(R.string.project_field_inspector)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("project_inspector_input")
                )
                OutlinedTextField(
                    value = weatherConditions,
                    onValueChange = { weatherConditions = it.take(80) },
                    label = { Text(stringResource(R.string.project_field_weather)) },
                    placeholder = { Text("Clear, 20°C") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("project_weather_input")
                )
            }

            validationError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("project_cancel_button")
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        when {
                            projectName.isBlank() -> validationError = "Please enter a project name."
                            clientName.isBlank() -> validationError = "Please enter a client name."
                            visitDate.isBlank() -> validationError = "Please enter the visit date."
                            else -> {
                                val updated = (initialProject ?: SiteProject()).copy(
                                    projectName = projectName.trim(),
                                    projectCode = projectCode.trim(),
                                    clientName = clientName.trim(),
                                    siteAddress = siteAddress.trim(),
                                    visitDate = visitDate.trim(),
                                    inspectorName = inspectorName.trim(),
                                    weatherConditions = weatherConditions.trim()
                                )
                                onSave(updated)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("project_save_button")
                ) {
                    Text(if (initialProject == null) "Create Visit" else "Save Changes")
                }
            }
        }
    }
}
