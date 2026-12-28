package com.omari.sitereport.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.omari.sitereport.R
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.ui.components.PhotoAnnotatorDialog
import com.omari.sitereport.ui.components.ResolutionBadge
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteCameraController
import com.omari.sitereport.ui.components.SiteCameraPreviewBox
import com.omari.sitereport.ui.components.SiteImageView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class CaptureScreenTab {
    CAMERA,
    GALLERY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitePhotoCaptureScreen(
    projectName: String,
    observations: List<SiteObservation>,
    isArchived: Boolean,
    onPhotoCaptured: (locationZone: String, localPath: String, base64: String) -> Unit,
    onUpdateObservationPhoto: (SiteObservation, localPath: String, base64: String) -> Unit,
    onOpenVoiceDictation: (SiteObservation) -> Unit,
    onOpenObservationEditor: (SiteObservation) -> Unit,
    onDeleteObservation: (SiteObservation) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val photoObservations = remember(observations) {
        observations.filter { it.photoLocalPath.isNotBlank() || it.photoBase64.isNotBlank() }
    }

    var activeTab by remember {
        mutableStateOf(if (isArchived) CaptureScreenTab.GALLERY else CaptureScreenTab.CAMERA)
    }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraController = remember { SiteCameraController() }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var showGrid by remember { mutableStateOf(true) }
    var canSwitchLens by remember { mutableStateOf(false) }

    var activeZoneTag by remember { mutableStateOf("") }
    var showZoneDialog by remember { mutableStateOf(false) }
    var isProcessingCapture by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    var previewingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var annotatingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var deletingObservation by remember { mutableStateOf<SiteObservation?>(null) }
    var pendingSystemCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun ingestCapturedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            isProcessingCapture = true
            statusError = null
            var failed = 0
            uris.forEach { uri ->
                try {
                    val saved = PhotoStorageHelper.saveObservationPhoto(context, uri)
                    onPhotoCaptured(activeZoneTag, saved.localPath, saved.base64Thumbnail)
                } catch (e: Exception) {
                    failed++
                    statusError = e.localizedMessage ?: "Failed to save site photo."
                }
            }
            if (failed == 0) statusError = null
            isProcessingCapture = false
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            statusError = "Camera permission denied. You can still import photos from your device gallery."
        }
    }

    // Zero-permission Android Photo Picker (supports batch selection up to 10 site photos)
    val multiPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            ingestCapturedUris(uris)
        }
    }

    // System Camera fallback launcher if live viewfinder is unavailable
    val systemCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingSystemCameraUri
        if (success && uri != null) {
            ingestCapturedUris(listOf(uri))
        }
        pendingSystemCameraUri = null
    }

    // Request camera permission automatically when entering Camera tab
    LaunchedEffect(activeTab) {
        if (activeTab == CaptureScreenTab.CAMERA && !hasCameraPermission && !isArchived) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(130)
            showShutterFlash = false
        }
    }

    val isCameraDarkChrome = activeTab == CaptureScreenTab.CAMERA

    Scaffold(
        containerColor = if (isCameraDarkChrome) Color(0xFF0E141D) else MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (activeTab == CaptureScreenTab.CAMERA) "Site Photo Capture" else "Inspection Gallery",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isCameraDarkChrome) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                        if (projectName.isNotBlank()) {
                            Text(
                                text = projectName,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCameraDarkChrome) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("photo_capture_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = if (isCameraDarkChrome) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                actions = {
                    if (!isArchived) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            FilterChip(
                                selected = activeTab == CaptureScreenTab.CAMERA,
                                onClick = { activeTab = CaptureScreenTab.CAMERA },
                                label = { Text("Camera") },
                                colors = if (isCameraDarkChrome) {
                                    FilterChipDefaults.filterChipColors(
                                        containerColor = Color(0xFF1C2736),
                                        labelColor = Color.White,
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = Color.White
                                    )
                                } else {
                                    FilterChipDefaults.filterChipColors()
                                },
                                modifier = Modifier.testTag("capture_tab_camera")
                            )
                            FilterChip(
                                selected = activeTab == CaptureScreenTab.GALLERY,
                                onClick = { activeTab = CaptureScreenTab.GALLERY },
                                label = { Text("Gallery (${photoObservations.size})") },
                                colors = if (isCameraDarkChrome) {
                                    FilterChipDefaults.filterChipColors(
                                        containerColor = Color(0xFF1C2736),
                                        labelColor = Color.White,
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = Color.White
                                    )
                                } else {
                                    FilterChipDefaults.filterChipColors()
                                },
                                modifier = Modifier.testTag("capture_tab_gallery")
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (isCameraDarkChrome) Color(0xFF0E141D) else MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (activeTab == CaptureScreenTab.CAMERA && !isArchived) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
            ) {
                // Live CameraX Viewfinder Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                ) {
                    if (hasCameraPermission) {
                        SiteCameraPreviewBox(
                            controller = cameraController,
                            lensFacing = lensFacing,
                            flashMode = flashMode,
                            showGrid = showGrid,
                            modifier = Modifier.fillMaxSize(),
                            onAvailabilityChanged = { hasBack, hasFront ->
                                canSwitchLens = hasBack && hasFront
                            },
                            onCameraError = { err -> statusError = err }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF151E2B))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "Camera access lets you capture site inspection photos directly into your project gallery.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                                Button(
                                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("grant_camera_permission_button")
                                ) {
                                    Text("Enable Camera")
                                }
                            }
                        }
                    }

                    // Shutter capture flash animation
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showShutterFlash,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = 0.55f))
                        )
                    }

                    // Top Viewfinder Toolbar (Flash, Grid, Lens Switch)
                    if (hasCameraPermission) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Active Zone Tag Chip
                            Surface(
                                onClick = { showZoneDialog = true },
                                shape = RoundedCornerShape(20.dp),
                                color = Color.Black.copy(alpha = 0.58f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier.testTag("camera_zone_tag_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Place,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = activeZoneTag.ifBlank { "Tag Zone / Area" },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.52f)
                                ) {
                                    IconButton(
                                        onClick = {
                                            flashMode = when (flashMode) {
                                                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                                else -> ImageCapture.FLASH_MODE_AUTO
                                            }
                                        },
                                        modifier = Modifier.testTag("camera_flash_button")
                                    ) {
                                        val flashIcon = when (flashMode) {
                                            ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                                            ImageCapture.FLASH_MODE_OFF -> Icons.Filled.FlashOff
                                            else -> Icons.Filled.FlashAuto
                                        }
                                        Icon(
                                            imageVector = flashIcon,
                                            contentDescription = "Cycle camera flash mode",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.52f)
                                ) {
                                    IconButton(
                                        onClick = { showGrid = !showGrid },
                                        modifier = Modifier.testTag("camera_grid_button")
                                    ) {
                                        Icon(
                                            imageVector = if (showGrid) Icons.Filled.GridOn else Icons.Filled.GridOff,
                                            contentDescription = "Toggle viewfinder grid",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                if (canSwitchLens) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                                    CameraSelector.LENS_FACING_FRONT
                                                } else {
                                                    CameraSelector.LENS_FACING_BACK
                                                }
                                            },
                                            modifier = Modifier.testTag("camera_switch_lens_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Cameraswitch,
                                                contentDescription = "Switch front and back camera",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    statusError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Live Thumbnail Filmstrip
                if (photoObservations.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CAPTURED SITE PHOTOS (${photoObservations.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap photo to speak note or annotate",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(photoObservations.reversed(), key = { _, obs -> obs.id }) { revIdx, obs ->
                                val seq = photoObservations.size - revIdx
                                val hasNote = obs.professionalComment.isNotBlank() || obs.rawComment.isNotBlank()
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = 1.5.dp,
                                            color = if (hasNote) Color(0xFF2DD4BF) else Color.White.copy(alpha = 0.35f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { previewingObservation = obs }
                                        .testTag("filmstrip_thumb_${obs.id}")
                                ) {
                                    SiteImageView(
                                        localPath = obs.photoLocalPath,
                                        base64Fallback = obs.photoBase64,
                                        contentDescription = obs.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(bottomEnd = 6.dp),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    ) {
                                        Text(
                                            text = "#$seq",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    if (!hasNote) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.secondary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Bottom Tactile Shutter & Import Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Zero-permission multi-photo gallery importer
                    Surface(
                        onClick = {
                            multiPhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1C2736),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("camera_import_gallery_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = "Import photos from device gallery",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Primary 72dp Camera Shutter Button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .border(3.5.dp, Color.White, CircleShape)
                            .padding(5.dp)
                    ) {
                        Surface(
                            onClick = {
                                if (isProcessingCapture) return@Surface
                                if (!hasCameraPermission) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    return@Surface
                                }
                                if (cameraController.imageCapture != null) {
                                    showShutterFlash = true
                                    isProcessingCapture = true
                                    cameraController.takePicture(
                                        context = context,
                                        onCaptured = { uri -> ingestCapturedUris(listOf(uri)) },
                                        onError = { msg ->
                                            isProcessingCapture = false
                                            statusError = msg
                                        }
                                    )
                                } else {
                                    // Fallback to system camera intent if CameraX preview couldn't bind
                                    val (uri, _) = PhotoStorageHelper.createTempCameraCapture(context)
                                    pendingSystemCameraUri = uri
                                    systemCameraLauncher.launch(uri)
                                }
                            },
                            shape = CircleShape,
                            color = if (isProcessingCapture) Color.White.copy(alpha = 0.5f) else Color.White,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("camera_shutter_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isProcessingCapture) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.5.dp,
                                        color = Color(0xFF1E3A5F)
                                    )
                                }
                            }
                        }
                    }

                    // Switch to Full Inspection Gallery Grid
                    Surface(
                        onClick = { activeTab = CaptureScreenTab.GALLERY },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1C2736),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("camera_open_gallery_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Collections,
                                contentDescription = "Open thumbnail gallery grid",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            if (photoObservations.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = photoObservations.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // FULL THUMBNAIL GALLERY GRID VIEW
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isArchived) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { activeTab = CaptureScreenTab.CAMERA },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gallery_open_camera_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Photo")
                        }
                        OutlinedButton(
                            onClick = {
                                multiPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gallery_import_photos_button")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import Batch")
                        }
                    }
                }

                if (photoObservations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Collections,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "No inspection photos yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Use the live site camera or batch-import photos from your device to build your visual inspection log.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(photoObservations, key = { _, obs -> obs.id }) { idx, obs ->
                            GalleryThumbnailCard(
                                index = idx + 1,
                                observation = obs,
                                onClick = { previewingObservation = obs }
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Location / Zone Tag Dialog
    if (showZoneDialog) {
        var draftZone by remember(activeZoneTag) { mutableStateOf(activeZoneTag) }
        AlertDialog(
            onDismissRequest = { showZoneDialog = false },
            title = { Text("Tag Active Inspection Zone") },
            text = {
                OutlinedTextField(
                    value = draftZone,
                    onValueChange = { draftZone = it.take(120) },
                    label = { Text("Location / Floor / Zone") },
                    placeholder = { Text("e.g., Level 2 – North Elevation") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        activeZoneTag = draftZone.trim()
                        showZoneDialog = false
                    }
                ) {
                    Text("Set Tag")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        activeZoneTag = ""
                        showZoneDialog = false
                    }
                ) {
                    Text("Clear")
                }
            }
        )
    }

    // Full-Screen Inspection Photo Lightbox Dialog
    previewingObservation?.let { selected ->
        val latestObs = observations.firstOrNull { it.id == selected.id } ?: selected
        PhotoLightboxDialog(
            observation = latestObs,
            canModify = !isArchived,
            onDismiss = { previewingObservation = null },
            onSpeakAndAi = {
                previewingObservation = null
                onOpenVoiceDictation(latestObs)
            },
            onOpenEditor = {
                previewingObservation = null
                onOpenObservationEditor(latestObs)
            },
            onAnnotate = {
                previewingObservation = null
                annotatingObservation = latestObs
            },
            onDelete = {
                previewingObservation = null
                deletingObservation = latestObs
            }
        )
    }

    // Direct Photo Markup Studio from Gallery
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

    // Confirm Delete Photo Observation
    deletingObservation?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingObservation = null },
            title = { Text("Delete Inspection Photo?") },
            text = { Text("Remove \"${target.title}\" and its photo from this site visit?") },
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
private fun GalleryThumbnailCard(
    index: Int,
    observation: SiteObservation,
    onClick: () -> Unit
) {
    val hasAi = observation.professionalComment.isNotBlank()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("gallery_card_${observation.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
            ) {
                SiteImageView(
                    localPath = observation.photoLocalPath,
                    base64Fallback = observation.photoBase64,
                    contentDescription = observation.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Surface(
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "OBS-%02d".format(Locale.US, index),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                if (hasAi) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "AI polished",
                                tint = MaterialTheme.colorScheme.onTertiary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = observation.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SeverityBadge(severity = observation.parsedSeverity)
                    ResolutionBadge(status = observation.parsedResolution)
                }
            }
        }
    }
}

@Composable
private fun PhotoLightboxDialog(
    observation: SiteObservation,
    canModify: Boolean,
    onDismiss: () -> Unit,
    onSpeakAndAi: () -> Unit,
    onOpenEditor: () -> Unit,
    onAnnotate: () -> Unit,
    onDelete: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = observation.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (observation.locationZone.isNotBlank()) {
                            Text(
                                text = observation.locationZone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("lightbox_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview")
                    }
                }

                SiteImageView(
                    localPath = observation.photoLocalPath,
                    base64Fallback = observation.photoBase64,
                    contentDescription = observation.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Fit
                )

                val bodyPreview = observation.effectiveReportText
                Text(
                    text = if (bodyPreview.isNotBlank()) bodyPreview else "No field comment recorded yet. Tap below to dictate and polish with AI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )

                if (canModify) {
                    Button(
                        onClick = onSpeakAndAi,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("lightbox_speak_ai_button")
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Record Voice Comment & AI Polish")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onAnnotate,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("lightbox_annotate_button")
                        ) {
                            Icon(Icons.Filled.Draw, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Annotate", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenEditor,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("lightbox_edit_button")
                        ) {
                            Text("Edit Details", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onDelete,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("lightbox_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete photo",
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
