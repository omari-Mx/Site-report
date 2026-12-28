package com.omari.sitereport.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import com.omari.sitereport.data.model.ObservationVisaStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class ImportedPdfPlan(
    val title: String,
    val pdfLocalPath: String,
    val pageCount: Int
)

data class PlanPinMarker(
    val observationId: String,
    val number: Int,
    val label: String,
    val x: Float,
    val y: Float,
    val visaStatus: ObservationVisaStatus
)

object PdfPlanHelper {

    private const val PLANS_DIR_NAME = "project_plans"
    private val renderLock = Any()

    // Small bounded cache (up to ~16 MB) for rendered PDF pages to keep pan/zoom smooth.
    private val pageBitmapCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    suspend fun importPdfPlan(context: Context, sourceUri: Uri): ImportedPdfPlan =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            val rawName = resolveDisplayName(appCtx, sourceUri)
            val cleanTitle = rawName
                .removeSuffix(".pdf")
                .removeSuffix(".PDF")
                .trim()
                .ifBlank { "Plan PDF" }
                .take(140)

            val plansDir = File(appCtx.filesDir, PLANS_DIR_NAME).apply { mkdirs() }
            val destFile = File(plansDir, "plan_${UUID.randomUUID()}.pdf")

            val copiedBytes = appCtx.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalArgumentException("Impossible de lire le fichier PDF sélectionné.")

            if (copiedBytes <= 0L || !destFile.exists()) {
                destFile.delete()
                throw IllegalArgumentException("Le fichier PDF sélectionné est vide.")
            }

            val pageCount = try {
                readPdfPageCount(destFile)
            } catch (e: Exception) {
                destFile.delete()
                throw IllegalArgumentException(
                    "Fichier PDF invalide ou protégé par mot de passe : ${e.localizedMessage ?: "erreur de lecture"}"
                )
            }

            if (pageCount <= 0) {
                destFile.delete()
                throw IllegalArgumentException("Ce fichier PDF ne contient aucune page.")
            }

            ImportedPdfPlan(
                title = cleanTitle,
                pdfLocalPath = destFile.absolutePath,
                pageCount = pageCount
            )
        }

    fun readPdfPageCount(file: File): Int {
        synchronized(renderLock) {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    return renderer.pageCount
                }
            }
        }
    }

    /**
     * Renders a single page of a local PDF file onto a white background Bitmap.
     * Returned bitmap may be cached internally; callers MUST NOT recycle it.
     */
    suspend fun renderPdfPage(
        pdfLocalPath: String,
        pageIndex: Int,
        maxSidePx: Int = 1800
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (pdfLocalPath.isBlank()) return@withContext null
        val file = File(pdfLocalPath)
        if (!file.exists() || !file.canRead()) return@withContext null

        val safeMaxSide = maxSidePx.coerceIn(400, 2600)
        val cacheKey = "${file.absolutePath}|${file.lastModified()}|$pageIndex|$safeMaxSide"
        synchronized(renderLock) {
            val cached = pageBitmapCache.get(cacheKey)
            if (cached != null && !cached.isRecycled) {
                return@withContext cached
            }
        }

        synchronized(renderLock) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (renderer.pageCount <= 0) return@use null
                        val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
                        renderer.openPage(safeIndex).use { page ->
                            val pageW = page.width.coerceAtLeast(1)
                            val pageH = page.height.coerceAtLeast(1)
                            val scale = safeMaxSide.toFloat() / max(pageW, pageH).toFloat()
                            val targetW = (pageW * scale).roundToInt().coerceAtLeast(1)
                            val targetH = (pageH * scale).roundToInt().coerceAtLeast(1)

                            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            canvas.drawColor(Color.WHITE)
                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            pageBitmapCache.put(cacheKey, bitmap)
                            bitmap
                        }
                    }
                }
            }.getOrNull()
        }
    }

    /**
     * Produces a fresh mutable bitmap of the PDF page with numbered pins drawn on top.
     * Callers own the returned bitmap and may safely recycle it after export/encoding.
     */
    suspend fun renderAnnotatedPlanBitmap(
        pdfLocalPath: String,
        pageIndex: Int,
        pins: List<PlanPinMarker>,
        maxSidePx: Int = 1800
    ): Bitmap? = withContext(Dispatchers.IO) {
        val base = renderPdfPage(pdfLocalPath, pageIndex, maxSidePx) ?: return@withContext null
        val mutableCopy = base.copy(Bitmap.Config.ARGB_8888, true) ?: return@withContext null
        val canvas = Canvas(mutableCopy)
        val pinRadius = (max(mutableCopy.width, mutableCopy.height) * 0.017f).coerceIn(14f, 34f)
        pins.forEach { pin ->
            val cx = pin.x.coerceIn(0f, 1f) * mutableCopy.width
            val cy = pin.y.coerceIn(0f, 1f) * mutableCopy.height
            drawPinMarkerOnCanvas(
                canvas = canvas,
                cx = cx,
                cy = cy,
                number = pin.number,
                visaStatus = pin.visaStatus,
                radius = pinRadius,
                isSelected = false
            )
        }
        mutableCopy
    }

    fun visaColorInt(visaStatus: ObservationVisaStatus): Int = when (visaStatus) {
        ObservationVisaStatus.VSO -> Color.parseColor("#15803D")
        ObservationVisaStatus.VO -> Color.parseColor("#D97706")
        ObservationVisaStatus.RF -> Color.parseColor("#DC2626")
        ObservationVisaStatus.NC -> Color.parseColor("#64748B")
    }

    /**
     * Draws a crisp numbered map-style pin anchored with its tip at (cx, cy),
     * so the exact coordinate on the architectural plan is clearly indicated.
     */
    fun drawPinMarkerOnCanvas(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        number: Int,
        visaStatus: ObservationVisaStatus,
        radius: Float,
        isSelected: Boolean = false
    ) {
        val fillColor = visaColorInt(visaStatus)
        val headCenterY = cy - radius * 1.35f

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 15, 23, 42)
            style = Paint.Style.FILL
        }
        // Ground target dot + subtle ring
        canvas.drawCircle(cx, cy, radius * 0.24f, shadowPaint)

        // Pin pointer triangle connecting head circle to exact (cx, cy) anchor point
        val pointerPath = Path().apply {
            moveTo(cx, cy)
            lineTo(cx - radius * 0.68f, headCenterY + radius * 0.45f)
            lineTo(cx + radius * 0.68f, headCenterY + radius * 0.45f)
            close()
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }

        // Shadow under head
        canvas.drawCircle(cx + radius * 0.08f, headCenterY + radius * 0.12f, radius * 1.15f, shadowPaint)

        // White outer halo for pointer + head
        val haloStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.28f).coerceAtLeast(2f)
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(pointerPath, haloStroke)
        canvas.drawPath(pointerPath, fillPaint)

        if (isSelected) {
            val selectHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 37, 99, 235)
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, headCenterY, radius * 1.48f, selectHalo)
        }

        canvas.drawCircle(cx, headCenterY, radius * 1.14f, borderPaint)
        canvas.drawCircle(cx, headCenterY, radius, fillPaint)

        // Exact anchor dot at tip
        val tipDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, (radius * 0.22f).coerceAtLeast(2.2f), borderPaint)
        canvas.drawCircle(cx, cy, (radius * 0.15f).coerceAtLeast(1.5f), tipDot)

        // Number text centered in head
        val label = number.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = if (label.length >= 3) radius * 0.85f else if (label.length == 2) radius * 1.05f else radius * 1.2f
        }
        val fontMetrics = textPaint.fontMetrics
        val baselineY = headCenterY - (fontMetrics.ascent + fontMetrics.descent) / 2f
        canvas.drawText(label, cx, baselineY, textPaint)
    }

    fun clearCacheForPath(pdfLocalPath: String) {
        synchronized(renderLock) {
            val snapshot = pageBitmapCache.snapshot()
            snapshot.keys.filter { it.startsWith("$pdfLocalPath|") }.forEach { key ->
                pageBitmapCache.remove(key)
            }
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Plan PDF"
    }
}
