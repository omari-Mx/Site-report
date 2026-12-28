package com.omari.sitereport.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omari.sitereport.media.PhotoStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SignatureInkColor = Color(0xFF10243E)

@Composable
fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onSaveSignature: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var activeStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isEncoding by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { if (!isEncoding) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Inspector Signature",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sign below. Your signature will appear on exported client PDFs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            strokes.clear()
                            activeStroke = emptyList()
                        },
                        enabled = strokes.isNotEmpty() && !isEncoding,
                        modifier = Modifier.testTag("signature_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Clear,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .onSizeChanged { canvasSize = it },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(canvasSize) {
                                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@pointerInput
                                    fun normalize(pt: Offset): Offset = Offset(
                                        x = (pt.x / canvasSize.width.toFloat()).coerceIn(0f, 1f),
                                        y = (pt.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                    )
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            val n = normalize(start)
                                            activeStroke = listOf(n, n)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeStroke = activeStroke + normalize(change.position)
                                        },
                                        onDragEnd = {
                                            if (activeStroke.size >= 2) {
                                                strokes.add(activeStroke)
                                            }
                                            activeStroke = emptyList()
                                        },
                                        onDragCancel = {
                                            activeStroke = emptyList()
                                        }
                                    )
                                }
                                .testTag("signature_canvas")
                        ) {
                            // Subtle drafting baseline
                            val baselineY = size.height * 0.78f
                            drawLine(
                                color = Color(0xFFDCE2EC),
                                start = Offset(24f, baselineY),
                                end = Offset(size.width - 24f, baselineY),
                                strokeWidth = 2f
                            )

                            fun drawPoly(points: List<Offset>) {
                                if (points.size < 2) return
                                val path = Path()
                                path.moveTo(points.first().x * size.width, points.first().y * size.height)
                                for (i in 1 until points.size) {
                                    path.lineTo(points[i].x * size.width, points[i].y * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = SignatureInkColor,
                                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            strokes.forEach { drawPoly(it) }
                            drawPoly(activeStroke)
                        }

                        if (strokes.isEmpty() && activeStroke.isEmpty()) {
                            Text(
                                text = "Sign here with your finger",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 18.dp, bottom = 14.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isEncoding,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("signature_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (strokes.isEmpty()) return@Button
                            isEncoding = true
                            val snapshot = strokes.toList()
                            scope.launch {
                                val base64 = withContext(Dispatchers.Default) {
                                    val bmp = renderSignatureBitmap(snapshot)
                                    try {
                                        PhotoStorageHelper.encodeSignatureBitmap(bmp)
                                    } finally {
                                        bmp.recycle()
                                    }
                                }
                                isEncoding = false
                                onSaveSignature(base64)
                            }
                        },
                        enabled = strokes.isNotEmpty() && !isEncoding,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("signature_save_button")
                    ) {
                        if (isEncoding) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Signature")
                        }
                    }
                }
            }
        }
    }
}

private fun renderSignatureBitmap(strokes: List<List<Offset>>): Bitmap {
    val width = 600
    val height = 220
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(16, 36, 62)
        style = AndroidPaint.Style.STROKE
        strokeWidth = 6.5f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    strokes.forEach { points ->
        if (points.size < 2) return@forEach
        val path = AndroidPath()
        path.moveTo(points.first().x * width, points.first().y * height)
        for (i in 1 until points.size) {
            path.lineTo(points[i].x * width, points[i].y * height)
        }
        canvas.drawPath(path, paint)
    }
    return bitmap
}
