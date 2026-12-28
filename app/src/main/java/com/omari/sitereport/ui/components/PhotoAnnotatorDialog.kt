package com.omari.sitereport.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.media.SavedMediaAsset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private enum class AnnotationTool(val label: String) {
    ARROW("Arrow"),
    CIRCLE("Circle"),
    FREEHAND("Pen")
}

private data class MarkupStroke(
    val tool: AnnotationTool,
    val color: Color,
    val points: List<Offset> // Normalized 0f..1f coordinates
)

private val MarkupPalette = listOf(
    "Red" to Color(0xFFE53935),
    "Amber" to Color(0xFFF57C00),
    "Blue" to Color(0xFF1E88E5),
    "Green" to Color(0xFF43A047),
    "White" to Color(0xFFFFFFFF)
)

@Composable
fun PhotoAnnotatorDialog(
    localPath: String,
    base64Fallback: String,
    onDismiss: () -> Unit,
    onSaved: (SavedMediaAsset) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var selectedTool by remember { mutableStateOf(AnnotationTool.ARROW) }
    var selectedColor by remember { mutableStateOf(MarkupPalette.first().second) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val committedStrokes = remember { mutableStateListOf<MarkupStroke>() }
    var activeStroke by remember { mutableStateOf<MarkupStroke?>(null) }

    LaunchedEffect(localPath, base64Fallback) {
        isLoading = true
        sourceBitmap = PhotoStorageHelper.loadBitmapForProcessing(
            localPath = localPath,
            base64Fallback = base64Fallback,
            maxSide = 1400
        )
        isLoading = false
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF10161F)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("annotator_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close photo annotator",
                            tint = Color.White
                        )
                    }
                    Text(
                        text = "Annotate Photo",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (committedStrokes.isNotEmpty()) {
                                committedStrokes.removeAt(committedStrokes.lastIndex)
                            }
                        },
                        enabled = committedStrokes.isNotEmpty() && !isSaving,
                        modifier = Modifier.testTag("annotator_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo last annotation",
                            tint = if (committedStrokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = { committedStrokes.clear() },
                        enabled = committedStrokes.isNotEmpty() && !isSaving,
                        modifier = Modifier.testTag("annotator_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear all annotations",
                            tint = if (committedStrokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = {
                            val bmp = sourceBitmap ?: return@Button
                            isSaving = true
                            val snapshot = committedStrokes.toList()
                            scope.launch {
                                val asset = withContext(Dispatchers.Default) {
                                    val rendered = renderAnnotationsToBitmap(bmp, snapshot)
                                    try {
                                        PhotoStorageHelper.saveAnnotatedObservationBitmap(context, rendered)
                                    } finally {
                                        if (rendered !== bmp) rendered.recycle()
                                    }
                                }
                                isSaving = false
                                onSaved(asset)
                            }
                        },
                        enabled = sourceBitmap != null && committedStrokes.isNotEmpty() && !isSaving,
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("annotator_apply_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Apply")
                        }
                    }
                }

                // Canvas Workspace
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = sourceBitmap
                    when {
                        isLoading -> CircularProgressIndicator(color = Color.White)
                        bmp == null -> Text(
                            text = "Unable to load photo for annotation.",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        else -> {
                            val aspectRatio = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.35f, 3.0f)
                            Box(
                                modifier = Modifier
                                    .aspectRatio(aspectRatio)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                                    .onSizeChanged { canvasSize = it }
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Site photo being annotated",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(selectedTool, selectedColor, canvasSize) {
                                            if (canvasSize.width <= 0 || canvasSize.height <= 0) return@pointerInput
                                            fun normalize(offset: Offset): Offset = Offset(
                                                x = (offset.x / canvasSize.width.toFloat()).coerceIn(0f, 1f),
                                                y = (offset.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
                                            )
                                            detectDragGestures(
                                                onDragStart = { start ->
                                                    val norm = normalize(start)
                                                    activeStroke = MarkupStroke(
                                                        tool = selectedTool,
                                                        color = selectedColor,
                                                        points = listOf(norm, norm)
                                                    )
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val current = activeStroke ?: return@detectDragGestures
                                                    val norm = normalize(change.position)
                                                    activeStroke = when (current.tool) {
                                                        AnnotationTool.FREEHAND -> current.copy(points = current.points + norm)
                                                        AnnotationTool.ARROW,
                                                        AnnotationTool.CIRCLE -> current.copy(points = listOf(current.points.first(), norm))
                                                    }
                                                },
                                                onDragEnd = {
                                                    activeStroke?.let { stroke ->
                                                        if (stroke.points.size >= 2) {
                                                            committedStrokes.add(stroke)
                                                        }
                                                    }
                                                    activeStroke = null
                                                },
                                                onDragCancel = {
                                                    activeStroke = null
                                                }
                                            )
                                        }
                                        .testTag("annotator_canvas")
                                ) {
                                    val strokeWidthPx = (min(size.width, size.height) * 0.014f).coerceIn(5f, 14f)
                                    committedStrokes.forEach { stroke ->
                                        drawMarkupStroke(stroke, strokeWidthPx)
                                    }
                                    activeStroke?.let { stroke ->
                                        drawMarkupStroke(stroke, strokeWidthPx)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Tool & Color Controls
                Surface(
                    color = Color(0xFF17202D),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnnotationTool.entries.forEach { tool ->
                                val icon = when (tool) {
                                    AnnotationTool.ARROW -> Icons.Filled.NorthEast
                                    AnnotationTool.CIRCLE -> Icons.Outlined.Circle
                                    AnnotationTool.FREEHAND -> Icons.Filled.Create
                                }
                                FilterChip(
                                    selected = selectedTool == tool,
                                    onClick = { selectedTool = tool },
                                    label = { Text(tool.label) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color(0xFF222E3F),
                                        labelColor = Color.White,
                                        iconColor = Color.White,
                                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    ),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("annotator_tool_${tool.name.lowercase()}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MarkupPalette.forEach { (name, color) ->
                                val isSelected = selectedColor == color
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.5.dp,
                                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.35f),
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColor = color }
                                        .testTag("annotator_color_${name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "$name ink selected",
                                            tint = if (color == Color.White) Color.Black else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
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

private fun DrawScope.drawMarkupStroke(stroke: MarkupStroke, strokeWidthPx: Float) {
    if (stroke.points.size < 2) return
    fun denorm(pt: Offset): Offset = Offset(pt.x * size.width, pt.y * size.height)

    when (stroke.tool) {
        AnnotationTool.FREEHAND -> {
            val path = Path()
            val first = denorm(stroke.points.first())
            path.moveTo(first.x, first.y)
            for (i in 1 until stroke.points.size) {
                val p = denorm(stroke.points[i])
                path.lineTo(p.x, p.y)
            }
            drawPath(
                path = path,
                color = stroke.color,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        AnnotationTool.CIRCLE -> {
            val start = denorm(stroke.points.first())
            val end = denorm(stroke.points.last())
            val radius = hypot(end.x - start.x, end.y - start.y)
            if (radius > 2f) {
                drawCircle(
                    color = stroke.color,
                    radius = radius,
                    center = start,
                    style = Stroke(width = strokeWidthPx)
                )
            }
        }
        AnnotationTool.ARROW -> {
            val start = denorm(stroke.points.first())
            val end = denorm(stroke.points.last())
            drawLine(
                color = stroke.color,
                start = start,
                end = end,
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round
            )
            val dx = end.x - start.x
            val dy = end.y - start.y
            val len = hypot(dx, dy)
            if (len > 12f) {
                val angle = atan2(dy, dx)
                val headLen = (strokeWidthPx * 4.2f).coerceAtMost(len * 0.45f)
                val wingAngle = Math.toRadians(28.0)
                val leftWing = Offset(
                    x = end.x - headLen * cos(angle - wingAngle).toFloat(),
                    y = end.y - headLen * sin(angle - wingAngle).toFloat()
                )
                val rightWing = Offset(
                    x = end.x - headLen * cos(angle + wingAngle).toFloat(),
                    y = end.y - headLen * sin(angle + wingAngle).toFloat()
                )
                drawLine(stroke.color, end, leftWing, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
                drawLine(stroke.color, end, rightWing, strokeWidth = strokeWidthPx, cap = StrokeCap.Round)
            }
        }
    }
}

private fun renderAnnotationsToBitmap(source: Bitmap, strokes: List<MarkupStroke>): Bitmap {
    val output = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(output)
    val width = output.width.toFloat()
    val height = output.height.toFloat()
    val strokeWidth = (min(width, height) * 0.014f).coerceIn(6f, 22f)

    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        this.strokeWidth = strokeWidth
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }

    strokes.forEach { stroke ->
        if (stroke.points.size < 2) return@forEach
        paint.color = stroke.color.toArgb()

        when (stroke.tool) {
            AnnotationTool.FREEHAND -> {
                val path = AndroidPath()
                val first = stroke.points.first()
                path.moveTo(first.x * width, first.y * height)
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    path.lineTo(p.x * width, p.y * height)
                }
                canvas.drawPath(path, paint)
            }
            AnnotationTool.CIRCLE -> {
                val sx = stroke.points.first().x * width
                val sy = stroke.points.first().y * height
                val ex = stroke.points.last().x * width
                val ey = stroke.points.last().y * height
                val radius = hypot(ex - sx, ey - sy)
                if (radius > 2f) {
                    canvas.drawCircle(sx, sy, radius, paint)
                }
            }
            AnnotationTool.ARROW -> {
                val sx = stroke.points.first().x * width
                val sy = stroke.points.first().y * height
                val ex = stroke.points.last().x * width
                val ey = stroke.points.last().y * height
                canvas.drawLine(sx, sy, ex, ey, paint)

                val dx = ex - sx
                val dy = ey - sy
                val len = hypot(dx, dy)
                if (len > 12f) {
                    val angle = atan2(dy, dx)
                    val headLen = (strokeWidth * 4.2f).coerceAtMost(len * 0.45f)
                    val wingAngle = Math.toRadians(28.0)
                    val lx = ex - headLen * cos(angle - wingAngle).toFloat()
                    val ly = ey - headLen * sin(angle - wingAngle).toFloat()
                    val rx = ex - headLen * cos(angle + wingAngle).toFloat()
                    val ry = ey - headLen * sin(angle + wingAngle).toFloat()
                    canvas.drawLine(ex, ey, lx, ly, paint)
                    canvas.drawLine(ex, ey, rx, ry, paint)
                }
            }
        }
    }
    return output
}
