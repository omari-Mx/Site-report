package com.omari.sitereport.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omari.sitereport.R
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.media.PdfPlanHelper
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.VisaStatusBadge
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private enum class PlanInteractionMode {
    INSPECT,
    PLACE_EXISTING,
    CREATE_NEW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitePlanPinScreen(
    project: SiteProject?,
    plans: List<ProjectPlan>,
    observations: List<SiteObservation>,
    isArchived: Boolean = false,
    initialFocusObservationId: String? = null,
    pickOnlyMode: Boolean = false,
    pickInitialPlanId: String = "",
    pickInitialPageIndex: Int = 0,
    pickInitialPinX: Float = -1f,
    pickInitialPinY: Float = -1f,
    pickBadgeNumber: Int = 0,
    onImportPdfPlan: (Uri) -> Unit,
    onDeletePlan: (ProjectPlan) -> Unit,
    onUpdateObservationPin: (observationId: String, planId: String, pageIndex: Int, x: Float, y: Float) -> Unit,
    onClearObservationPin: (observationId: String) -> Unit,
    onOpenObservation: (String) -> Unit,
    onCreateObservationAtPin: (planId: String, pageIndex: Int, x: Float, y: Float) -> Unit,
    onCoordinatesPicked: ((planId: String, pageIndex: Int, x: Float, y: Float) -> Unit)? = null,
    onBack: () -> Unit
) {
    // Observation number map (1-based matching OBS-01, OBS-02, ...)
    val obsNumberById = remember(observations) {
        observations.mapIndexed { idx, obs -> obs.id to (idx + 1) }.toMap()
    }

    val focusedObs = remember(observations, initialFocusObservationId) {
        initialFocusObservationId?.takeIf { it.isNotBlank() }?.let { id ->
            observations.firstOrNull { it.id == id }
        }
    }

    var selectedPlanId by remember(plans, focusedObs, pickInitialPlanId) {
        mutableStateOf(
            when {
                pickOnlyMode && pickInitialPlanId.isNotBlank() && plans.any { it.id == pickInitialPlanId } ->
                    pickInitialPlanId
                focusedObs != null && focusedObs.hasPlanPin && plans.any { it.id == focusedObs.planId } ->
                    focusedObs.planId
                else -> plans.firstOrNull()?.id.orEmpty()
            }
        )
    }

    // Keep selectedPlanId synced when plans are added or deleted
    LaunchedEffect(plans) {
        if (plans.isEmpty()) {
            selectedPlanId = ""
        } else if (selectedPlanId.isBlank() || plans.none { it.id == selectedPlanId }) {
            selectedPlanId = plans.last().id
        }
    }

    val activePlan = remember(plans, selectedPlanId) {
        plans.firstOrNull { it.id == selectedPlanId } ?: plans.firstOrNull()
    }

    var currentPageIndex by remember(activePlan?.id, focusedObs, pickInitialPageIndex) {
        mutableIntStateOf(
            when {
                pickOnlyMode && activePlan != null && activePlan.id == pickInitialPlanId ->
                    pickInitialPageIndex.coerceIn(0, (activePlan.pageCount - 1).coerceAtLeast(0))
                focusedObs != null && focusedObs.hasPlanPin && activePlan?.id == focusedObs.planId ->
                    focusedObs.planPageIndex.coerceIn(0, (activePlan.pageCount - 1).coerceAtLeast(0))
                else -> 0
            }
        )
    }

    var mode by remember(pickOnlyMode) {
        mutableStateOf(if (pickOnlyMode) PlanInteractionMode.PLACE_EXISTING else PlanInteractionMode.INSPECT)
    }
    var selectedPinObsId by remember(initialFocusObservationId) {
        mutableStateOf(initialFocusObservationId?.takeIf { it.isNotBlank() })
    }
    var activePlacementObsId by remember(observations) {
        mutableStateOf(
            observations.firstOrNull { !it.hasPlanPin }?.id ?: observations.firstOrNull()?.id
        )
    }

    // Pending point for pickOnlyMode or CREATE_NEW confirmation
    var pendingPinCoords by remember(pickOnlyMode, pickInitialPlanId, pickInitialPageIndex, pickInitialPinX, pickInitialPinY) {
        mutableStateOf(
            if (pickOnlyMode && pickInitialPinX in 0f..1f && pickInitialPinY in 0f..1f) {
                Offset(pickInitialPinX, pickInitialPinY)
            } else {
                null
            }
        )
    }
    var pendingPinPlanId by remember(pickOnlyMode, pickInitialPlanId) {
        mutableStateOf(pickInitialPlanId)
    }
    var pendingPinPageIndex by remember(pickOnlyMode, pickInitialPageIndex) {
        mutableIntStateOf(pickInitialPageIndex)
    }

    var planToDelete by remember { mutableStateOf<ProjectPlan?>(null) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPage by remember { mutableStateOf(false) }

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // Reset zoom/pan when changing plan or page
    LaunchedEffect(activePlan?.id, currentPageIndex) {
        zoomScale = 1f
        panOffset = Offset.Zero
        if (activePlan == null) {
            renderedBitmap = null
            isRenderingPage = false
        } else {
            isRenderingPage = true
            renderedBitmap = PdfPlanHelper.renderPdfPage(
                pdfLocalPath = activePlan.pdfLocalPath,
                pageIndex = currentPageIndex,
                maxSidePx = 1900
            )
            isRenderingPage = false
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportPdfPlan(uri)
        }
    }

    val pinsOnCurrentPage = remember(observations, activePlan?.id, currentPageIndex) {
        val planId = activePlan?.id ?: return@remember emptyList()
        observations.filter { obs ->
            obs.hasPlanPin && obs.planId == planId && obs.planPageIndex == currentPageIndex
        }
    }

    val selectedObservation = remember(observations, selectedPinObsId) {
        selectedPinObsId?.let { id -> observations.firstOrNull { it.id == id } }
    }

    val totalPinnedCount = remember(observations) { observations.count { it.hasPlanPin } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (pickOnlyMode) {
                                stringResource(R.string.plan_pick_location_title)
                            } else {
                                activePlan?.title ?: stringResource(R.string.plan_screen_title)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = buildString {
                                if (project != null) {
                                    append(project.displayVisitTitle)
                                    append(" • ")
                                }
                                append("$totalPinnedCount/${observations.size} points liés")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("plan_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour"
                        )
                    }
                },
                actions = {
                    if (!isArchived) {
                        IconButton(
                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            modifier = Modifier.testTag("plan_import_pdf_action")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.UploadFile,
                                contentDescription = stringResource(R.string.plan_inject_pdf_cta)
                            )
                        }
                        if (activePlan != null && !pickOnlyMode) {
                            IconButton(
                                onClick = { planToDelete = activePlan },
                                modifier = Modifier.testTag("plan_delete_action")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Supprimer ce plan"
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (activePlan != null) {
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (pickOnlyMode) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (pendingPinCoords != null && pendingPinPlanId == activePlan.id && pendingPinPageIndex == currentPageIndex) {
                                            "Emplacement sélectionné (p.${currentPageIndex + 1})"
                                        } else {
                                            "Touchez le plan pour placer la remarque"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Pincez pour zoomer, puis touchez l'emplacement exact.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = {
                                        val coords = pendingPinCoords
                                        if (coords != null) {
                                            onCoordinatesPicked?.invoke(
                                                pendingPinPlanId.ifBlank { activePlan.id },
                                                pendingPinPageIndex,
                                                coords.x,
                                                coords.y
                                            )
                                        }
                                    },
                                    enabled = pendingPinCoords != null,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("plan_confirm_pick_button")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Valider")
                                }
                            }
                        } else {
                            // Mode switcher strip (hidden if archived)
                            if (!isArchived) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = mode == PlanInteractionMode.INSPECT,
                                        onClick = {
                                            mode = PlanInteractionMode.INSPECT
                                            pendingPinCoords = null
                                        },
                                        label = { Text("Consulter") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier.testTag("plan_mode_inspect")
                                    )
                                    FilterChip(
                                        selected = mode == PlanInteractionMode.PLACE_EXISTING,
                                        onClick = {
                                            mode = PlanInteractionMode.PLACE_EXISTING
                                            pendingPinCoords = null
                                            if (activePlacementObsId == null) {
                                                activePlacementObsId = observations.firstOrNull { !it.hasPlanPin }?.id
                                                    ?: observations.firstOrNull()?.id
                                            }
                                        },
                                        label = { Text("Placer remarque") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier.testTag("plan_mode_place")
                                    )
                                    FilterChip(
                                        selected = mode == PlanInteractionMode.CREATE_NEW,
                                        onClick = {
                                            mode = PlanInteractionMode.CREATE_NEW
                                            selectedPinObsId = null
                                        },
                                        label = { Text("+ Nouvelle remarque") },
                                        leadingIcon = {
                                            Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        modifier = Modifier.testTag("plan_mode_create")
                                    )
                                }
                            }

                            when (mode) {
                                PlanInteractionMode.INSPECT -> {
                                    if (selectedObservation != null) {
                                        LinkedObservationBottomCard(
                                            observation = selectedObservation,
                                            number = obsNumberById[selectedObservation.id] ?: 1,
                                            isArchived = isArchived,
                                            onOpenObservation = { onOpenObservation(selectedObservation.id) },
                                            onMovePin = {
                                                activePlacementObsId = selectedObservation.id
                                                mode = PlanInteractionMode.PLACE_EXISTING
                                            },
                                            onRemovePin = {
                                                onClearObservationPin(selectedObservation.id)
                                                selectedPinObsId = null
                                            },
                                            onDismiss = { selectedPinObsId = null }
                                        )
                                    } else {
                                        Text(
                                            text = if (pinsOnCurrentPage.isEmpty()) {
                                                "Aucun point placé sur cette page. Passez en mode « Placer remarque » ou « + Nouvelle remarque »."
                                            } else {
                                                "Touchez un numéro sur le plan pour ouvrir le commentaire lié (${pinsOnCurrentPage.size} sur cette page)."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                PlanInteractionMode.PLACE_EXISTING -> {
                                    if (observations.isEmpty()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Aucune remarque dans cette visite.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            FilledTonalButton(
                                                onClick = { mode = PlanInteractionMode.CREATE_NEW },
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Text("+ Créer sur le plan")
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Sélectionnez une remarque puis touchez son emplacement sur le plan :",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            observations.forEachIndexed { idx, obs ->
                                                val num = idx + 1
                                                val isChosen = activePlacementObsId == obs.id
                                                FilterChip(
                                                    selected = isChosen,
                                                    onClick = {
                                                        activePlacementObsId = obs.id
                                                        if (obs.hasPlanPin && obs.planId == activePlan.id) {
                                                            currentPageIndex = obs.planPageIndex
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            text = "#$num ${obs.title.take(20)}",
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = if (obs.hasPlanPin) Icons.Filled.LocationOn else Icons.Filled.AddLocationAlt,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("plan_obs_chip_$num")
                                                )
                                            }
                                        }
                                    }
                                }

                                PlanInteractionMode.CREATE_NEW -> {
                                    val hasPending = pendingPinCoords != null &&
                                        pendingPinPlanId == activePlan.id &&
                                        pendingPinPageIndex == currentPageIndex
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (hasPending) {
                                                "Nouveau point #${observations.size + 1} prêt sur la page ${currentPageIndex + 1}."
                                            } else {
                                                "Touchez n'importe quel endroit sur le plan pour positionner la remarque #${observations.size + 1}."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (hasPending) {
                                            Button(
                                                onClick = {
                                                    val pt = pendingPinCoords ?: return@Button
                                                    onCreateObservationAtPin(
                                                        activePlan.id,
                                                        currentPageIndex,
                                                        pt.x,
                                                        pt.y
                                                    )
                                                },
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("plan_create_obs_confirm_button")
                                            ) {
                                                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Créer")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            if (activePlan == null) {
                EmptyPlansPlaceholder(
                    isArchived = isArchived,
                    onImportPdf = { pdfPickerLauncher.launch(arrayOf("application/pdf")) }
                )
            } else {
                // Plan switcher + Page controls bar
                if (plans.size > 1 || activePlan.pageCount > 1) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (plans.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    plans.forEach { plan ->
                                        val countOnPlan = observations.count { it.hasPlanPin && it.planId == plan.id }
                                        FilterChip(
                                            selected = plan.id == activePlan.id,
                                            onClick = {
                                                selectedPlanId = plan.id
                                                currentPageIndex = 0
                                            },
                                            label = {
                                                Text(
                                                    text = if (countOnPlan > 0) "${plan.title} ($countOnPlan)" else plan.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                        )
                                    }
                                }
                            }
                            if (activePlan.pageCount > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (currentPageIndex > 0) currentPageIndex -= 1
                                        },
                                        enabled = currentPageIndex > 0,
                                        modifier = Modifier.testTag("plan_prev_page_button")
                                    ) {
                                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Page précédente")
                                    }
                                    Text(
                                        text = "Page ${currentPageIndex + 1} / ${activePlan.pageCount}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    IconButton(
                                        onClick = {
                                            if (currentPageIndex < activePlan.pageCount - 1) currentPageIndex += 1
                                        },
                                        enabled = currentPageIndex < activePlan.pageCount - 1,
                                        modifier = Modifier.testTag("plan_next_page_button")
                                    ) {
                                        Icon(Icons.Filled.ChevronRight, contentDescription = "Page suivante")
                                    }
                                }
                            }
                        }
                    }
                }

                // Interactive Zoomable PDF Canvas + Numbered Pins
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                        .background(Color(0xFFE9EEF5))
                        .testTag("plan_interactive_canvas")
                ) {
                    val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val density = LocalDensity.current

                    val bmp = renderedBitmap
                    val fitMetrics = remember(bmp, viewportW, viewportH) {
                        if (bmp == null || bmp.width <= 0 || bmp.height <= 0) {
                            null
                        } else {
                            val fitScale = min(viewportW / bmp.width.toFloat(), viewportH / bmp.height.toFloat())
                            val baseW = bmp.width * fitScale
                            val baseH = bmp.height * fitScale
                            val baseLeft = (viewportW - baseW) / 2f
                            val baseTop = (viewportH - baseH) / 2f
                            PlanFitMetrics(baseLeft, baseTop, baseW, baseH)
                        }
                    }

                    fun clampPan(rawPan: Offset, scale: Float): Offset {
                        val maxX = ((viewportW * scale) - viewportW).coerceAtLeast(0f) / 2f + viewportW * 0.15f
                        val maxY = ((viewportH * scale) - viewportH).coerceAtLeast(0f) / 2f + viewportH * 0.15f
                        return Offset(
                            x = rawPan.x.coerceIn(-maxX, maxX),
                            y = rawPan.y.coerceIn(-maxY, maxY)
                        )
                    }

                    // Gesture surface for zoom/pan and tap-to-pin
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activePlan.id, currentPageIndex, viewportW, viewportH) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (zoomScale * zoom).coerceIn(1f, 5f)
                                    val nextPan = if (nextScale <= 1.01f) {
                                        Offset.Zero
                                    } else {
                                        clampPan(panOffset + pan, nextScale)
                                    }
                                    zoomScale = nextScale
                                    panOffset = nextPan
                                }
                            }
                            .pointerInput(
                                activePlan.id,
                                currentPageIndex,
                                mode,
                                pickOnlyMode,
                                activePlacementObsId,
                                isArchived,
                                fitMetrics
                            ) {
                                detectTapGestures { tapOffset ->
                                    val metrics = fitMetrics ?: return@detectTapGestures
                                    if (isArchived && !pickOnlyMode) return@detectTapGestures

                                    val px0 = viewportW / 2f + (tapOffset.x - viewportW / 2f - panOffset.x) / zoomScale
                                    val py0 = viewportH / 2f + (tapOffset.y - viewportH / 2f - panOffset.y) / zoomScale
                                    val nx = (px0 - metrics.baseLeft) / metrics.baseW
                                    val ny = (py0 - metrics.baseTop) / metrics.baseH
                                    if (nx !in 0f..1f || ny !in 0f..1f) return@detectTapGestures

                                    when {
                                        pickOnlyMode -> {
                                            pendingPinCoords = Offset(nx, ny)
                                            pendingPinPlanId = activePlan.id
                                            pendingPinPageIndex = currentPageIndex
                                        }
                                        mode == PlanInteractionMode.PLACE_EXISTING -> {
                                            val obsId = activePlacementObsId ?: return@detectTapGestures
                                            onUpdateObservationPin(obsId, activePlan.id, currentPageIndex, nx, ny)
                                            selectedPinObsId = obsId
                                        }
                                        mode == PlanInteractionMode.CREATE_NEW -> {
                                            pendingPinCoords = Offset(nx, ny)
                                            pendingPinPlanId = activePlan.id
                                            pendingPinPageIndex = currentPageIndex
                                        }
                                        mode == PlanInteractionMode.INSPECT -> {
                                            selectedPinObsId = null
                                        }
                                    }
                                }
                            }
                    ) {
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Plan PDF ${activePlan.title}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = panOffset.x,
                                        translationY = panOffset.y
                                    )
                            )
                        } else if (isRenderingPage) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator()
                                    Text(
                                        text = "Chargement du plan PDF…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Fichier PDF introuvable sur l'appareil. Réimportez le plan.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }

                        // Numbered pin overlays in exact screen coordinates (constant 48.dp touch target)
                        if (fitMetrics != null) {
                            val pinBoxSizePx = with(density) { 48.dp.toPx() }
                            val pinTipOffsetY = pinBoxSizePx * 0.88f

                            pinsOnCurrentPage.forEach { obs ->
                                val num = obsNumberById[obs.id] ?: 1
                                val px0 = fitMetrics.baseLeft + obs.planPinX * fitMetrics.baseW
                                val py0 = fitMetrics.baseTop + obs.planPinY * fitMetrics.baseH
                                val screenX = viewportW / 2f + (px0 - viewportW / 2f) * zoomScale + panOffset.x
                                val screenY = viewportH / 2f + (py0 - viewportH / 2f) * zoomScale + panOffset.y
                                val isSelected = selectedPinObsId == obs.id ||
                                    (mode == PlanInteractionMode.PLACE_EXISTING && activePlacementObsId == obs.id)

                                PlanPinBadgeOverlay(
                                    number = num,
                                    visaStatus = obs.parsedVisaStatus,
                                    isSelected = isSelected,
                                    contentDescription = "Remarque numéro $num : ${obs.title}",
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                x = (screenX - pinBoxSizePx / 2f).roundToInt(),
                                                y = (screenY - pinTipOffsetY).roundToInt()
                                            )
                                        }
                                        .testTag("plan_pin_marker_$num"),
                                    onClick = {
                                        if (!pickOnlyMode) {
                                            selectedPinObsId = obs.id
                                            if (mode == PlanInteractionMode.CREATE_NEW) {
                                                mode = PlanInteractionMode.INSPECT
                                            }
                                        }
                                    }
                                )
                            }

                            // Pending pin preview (pickOnlyMode or CREATE_NEW)
                            val showPending = pendingPinCoords != null &&
                                pendingPinPlanId == activePlan.id &&
                                pendingPinPageIndex == currentPageIndex &&
                                (pickOnlyMode || mode == PlanInteractionMode.CREATE_NEW)
                            if (showPending) {
                                val pt = pendingPinCoords!!
                                val px0 = fitMetrics.baseLeft + pt.x * fitMetrics.baseW
                                val py0 = fitMetrics.baseTop + pt.y * fitMetrics.baseH
                                val screenX = viewportW / 2f + (px0 - viewportW / 2f) * zoomScale + panOffset.x
                                val screenY = viewportH / 2f + (py0 - viewportH / 2f) * zoomScale + panOffset.y
                                val previewNum = if (pickOnlyMode && pickBadgeNumber > 0) {
                                    pickBadgeNumber
                                } else {
                                    observations.size + 1
                                }
                                PlanPinBadgeOverlay(
                                    number = previewNum,
                                    visaStatus = ObservationVisaStatus.VO,
                                    isSelected = true,
                                    isPending = true,
                                    contentDescription = "Emplacement en attente #$previewNum",
                                    modifier = Modifier
                                        .offset {
                                            IntOffset(
                                                x = (screenX - pinBoxSizePx / 2f).roundToInt(),
                                                y = (screenY - pinTipOffsetY).roundToInt()
                                            )
                                        }
                                        .testTag("plan_pending_pin_marker"),
                                    onClick = {}
                                )
                            }
                        }
                    }

                    // Mode banner hint at top of canvas
                    val hintText = when {
                        pickOnlyMode -> "Touchez le plan pour positionner le point"
                        mode == PlanInteractionMode.PLACE_EXISTING && activePlacementObsId != null -> {
                            val num = obsNumberById[activePlacementObsId] ?: 1
                            "Touchez le plan pour placer la remarque #$num"
                        }
                        mode == PlanInteractionMode.CREATE_NEW ->
                            "Touchez le plan pour créer la remarque #${observations.size + 1}"
                        else -> null
                    }
                    if (hintText != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                            shadowElevation = 3.dp
                        ) {
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Floating Zoom controls (48.dp touch targets)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = {
                                    zoomScale = (zoomScale + 0.5f).coerceAtMost(5f)
                                },
                                modifier = Modifier.testTag("plan_zoom_in_button")
                            ) {
                                Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom avant")
                            }
                            Text(
                                text = "${(zoomScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    val next = (zoomScale - 0.5f).coerceAtLeast(1f)
                                    zoomScale = next
                                    if (next <= 1.01f) panOffset = Offset.Zero
                                },
                                modifier = Modifier.testTag("plan_zoom_out_button")
                            ) {
                                Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom arrière")
                            }
                            IconButton(
                                onClick = {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                },
                                modifier = Modifier.testTag("plan_zoom_reset_button")
                            ) {
                                Icon(Icons.Filled.MyLocation, contentDescription = "Réinitialiser le zoom")
                            }
                        }
                    }
                }
            }
        }
    }

    planToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { planToDelete = null },
            title = { Text("Supprimer ce plan PDF ?") },
            text = {
                Text(
                    "Le plan « ${target.title} » sera supprimé du projet et les repères positionnés sur ce plan seront détachés (vos remarques et photos seront conservées)."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlan(target)
                        planToDelete = null
                    }
                ) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { planToDelete = null }) {
                    Text("Annuler")
                }
            }
        )
    }
}

private data class PlanFitMetrics(
    val baseLeft: Float,
    val baseTop: Float,
    val baseW: Float,
    val baseH: Float
)

@Composable
private fun PlanPinBadgeOverlay(
    number: Int,
    visaStatus: ObservationVisaStatus,
    isSelected: Boolean,
    isPending: Boolean = false,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val fillColor = remember(visaStatus, isPending) {
        if (isPending) {
            Color(0xFF2563EB)
        } else {
            Color(PdfPlanHelper.visaColorInt(visaStatus))
        }
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val tipY = size.height * 0.88f
            val headR = if (isSelected) size.width * 0.30f else size.width * 0.25f
            val headCy = tipY - headR * 1.45f

            if (isSelected) {
                drawCircle(
                    color = fillColor.copy(alpha = 0.28f),
                    radius = headR * 1.48f,
                    center = Offset(cx, headCy)
                )
            }

            // Pointer triangle to exact tip
            val pointer = Path().apply {
                moveTo(cx, tipY)
                lineTo(cx - headR * 0.65f, headCy + headR * 0.4f)
                lineTo(cx + headR * 0.65f, headCy + headR * 0.4f)
                close()
            }
            drawPath(path = pointer, color = Color.White)
            drawPath(path = pointer, color = fillColor)

            // Outer white halo + colored circle
            drawCircle(
                color = Color.White,
                radius = headR + 2.5.dp.toPx(),
                center = Offset(cx, headCy)
            )
            drawCircle(
                color = fillColor,
                radius = headR,
                center = Offset(cx, headCy)
            )

            // Exact anchor point dot
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = Offset(cx, tipY)
            )
            drawCircle(
                color = fillColor,
                radius = 2.dp.toPx(),
                center = Offset(cx, tipY)
            )
        }

        // Crisp centered number label aligned to pin head
        Box(
            modifier = Modifier
                .padding(top = if (isSelected) 7.dp else 10.dp)
                .size(if (isSelected) 26.dp else 22.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number.toString(),
                color = Color.White,
                fontSize = if (number >= 100) 9.sp else if (number >= 10) 11.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LinkedObservationBottomCard(
    observation: SiteObservation,
    number: Int,
    isArchived: Boolean,
    onOpenObservation: () -> Unit,
    onMovePin: () -> Unit,
    onRemovePin: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_linked_observation_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (observation.photoLocalPath.isNotBlank() || observation.photoBase64.isNotBlank()) {
                    SiteImageView(
                        localPath = observation.photoLocalPath,
                        base64Fallback = observation.photoBase64,
                        contentDescription = observation.title,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(PdfPlanHelper.visaColorInt(observation.parsedVisaStatus))
                        ) {
                            Text(
                                text = "#$number",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "OBS-%02d", number),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        VisaStatusBadge(status = observation.parsedVisaStatus)
                    }
                    Text(
                        text = observation.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (observation.locationZone.isNotBlank()) {
                        Text(
                            text = observation.locationZone,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer l'aperçu")
                }
            }

            if (observation.effectiveReportText.isNotBlank()) {
                Text(
                    text = observation.effectiveReportText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenObservation,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("plan_open_linked_obs_button"),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ouvrir remarque", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!isArchived) {
                    OutlinedButton(
                        onClick = onMovePin,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("plan_move_pin_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.OpenWith, contentDescription = "Déplacer le repère", modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(
                        onClick = onRemovePin,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("plan_remove_pin_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp)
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

@Composable
private fun EmptyPlansPlaceholder(
    isArchived: Boolean,
    onImportPdf: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.plan_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.plan_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isArchived) {
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onImportPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("plan_empty_import_button")
                    ) {
                        Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.plan_inject_pdf_cta))
                    }
                }
            }
        }
    }
}
