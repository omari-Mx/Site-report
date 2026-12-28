package com.omari.sitereport.ui.components

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.omari.sitereport.media.PhotoStorageHelper
import java.io.File

private const val CAMERA_TAG = "SiteCameraPreview"

class SiteCameraController {
    internal var imageCapture: ImageCapture? = null
    internal var hasFrontCamera: Boolean = false
    internal var hasBackCamera: Boolean = false

    fun takePicture(
        context: Context,
        onCaptured: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture
        if (capture == null) {
            onError("Camera is still initializing. Try again or use gallery import.")
            return
        }
        val (contentUri, outputFile) = PhotoStorageHelper.createTempCameraCapture(context)
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        val mainExecutor = ContextCompat.getMainExecutor(context)

        capture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val resolvedUri = outputFileResults.savedUri ?: contentUri
                    if (outputFile.exists() && outputFile.length() > 0L) {
                        onCaptured(contentUri)
                    } else {
                        onCaptured(resolvedUri)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(CAMERA_TAG, "Image capture failed", exception)
                    runCatching { outputFile.delete() }
                    onError(exception.localizedMessage ?: "Failed to capture photo.")
                }
            }
        )
    }
}

@Composable
fun SiteCameraPreviewBox(
    controller: SiteCameraController,
    lensFacing: Int,
    flashMode: Int,
    showGrid: Boolean,
    modifier: Modifier = Modifier,
    onAvailabilityChanged: (hasBack: Boolean, hasFront: Boolean) -> Unit = { _, _ -> },
    onCameraError: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var bindError by remember { mutableStateOf<String?>(null) }

    // Obtain ProcessCameraProvider asynchronously
    DisposableEffect(context) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        val listener = Runnable {
            runCatching {
                val provider = future.get()
                cameraProvider = provider
                val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                controller.hasBackCamera = hasBack
                controller.hasFrontCamera = hasFront
                onAvailabilityChanged(hasBack, hasFront)
            }.onFailure { err ->
                Log.e(CAMERA_TAG, "Unable to initialize CameraX provider", err)
                val msg = "Live camera unavailable on this device. Use System Camera or Gallery Import."
                bindError = msg
                onCameraError(msg)
            }
        }
        future.addListener(listener, executor)
        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            controller.imageCapture = null
        }
    }

    // Bind camera use-cases whenever provider, lensFacing, or flashMode changes
    LaunchedEffect(cameraProvider, lensFacing, flashMode, lifecycleOwner) {
        val provider = cameraProvider ?: return@LaunchedEffect
        try {
            val selector = when {
                lensFacing == CameraSelector.LENS_FACING_FRONT &&
                    runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                    CameraSelector.DEFAULT_FRONT_CAMERA
                runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
                    CameraSelector.DEFAULT_BACK_CAMERA
                runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                    CameraSelector.DEFAULT_FRONT_CAMERA
                else -> {
                    val msg = "No camera hardware detected. Import site photos from gallery below."
                    bindError = msg
                    onCameraError(msg)
                    return@LaunchedEffect
                }
            }

            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setFlashMode(flashMode)
                .build()

            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            controller.imageCapture = imageCapture
            bindError = null
            onCameraError(null)
        } catch (e: Exception) {
            Log.e(CAMERA_TAG, "Failed to bind CameraX use cases", e)
            val msg = "Could not start live camera preview. You can still capture or import photos below."
            bindError = msg
            onCameraError(msg)
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF0E141D)),
        contentAlignment = Alignment.Center
    ) {
        if (bindError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            if (showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = Color.White.copy(alpha = 0.28f)
                    val strokeW = 1.5f
                    // Vertical rule-of-thirds lines
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeW)
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeW)
                    // Horizontal rule-of-thirds lines
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeW)
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeW)
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NoPhotography,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = bindError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
