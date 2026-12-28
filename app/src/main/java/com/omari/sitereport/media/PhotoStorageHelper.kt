package com.omari.sitereport.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class SavedMediaAsset(
    val localPath: String,
    val base64Thumbnail: String
)

object PhotoStorageHelper {

    fun createTempCameraCapture(context: Context): Pair<Uri, File> {
        val captureDir = File(context.cacheDir, "camera_captures")
        if (!captureDir.exists()) captureDir.mkdirs()
        val photoFile = File(captureDir, "site_${UUID.randomUUID()}.jpg")
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
        return contentUri to photoFile
    }

    suspend fun saveObservationPhoto(context: Context, sourceUri: Uri): SavedMediaAsset =
        withContext(Dispatchers.IO) {
            val oriented = loadOrientedBitmapFromUri(context, sourceUri, targetMaxPx = 1600)
                ?: throw IllegalStateException("Could not decode the selected image.")
            val folder = File(context.filesDir, "site_photos")
            if (!folder.exists()) folder.mkdirs()
            val destination = File(folder, "obs_${UUID.randomUUID()}.jpg")
            FileOutputStream(destination).use { output ->
                oriented.compress(Bitmap.CompressFormat.JPEG, 85, output)
            }
            val compactBase64 = encodeCompactBase64(
                source = oriented,
                maxSide = 700,
                maxPayloadBytes = 140_000,
                preferPng = false
            )
            oriented.recycle()
            SavedMediaAsset(
                localPath = destination.absolutePath,
                base64Thumbnail = compactBase64
            )
        }

    suspend fun saveCompanyLogo(context: Context, sourceUri: Uri): SavedMediaAsset =
        withContext(Dispatchers.IO) {
            val oriented = loadOrientedBitmapFromUri(context, sourceUri, targetMaxPx = 640)
                ?: throw IllegalStateException("Could not decode the company logo image.")
            val folder = File(context.filesDir, "company_assets")
            if (!folder.exists()) folder.mkdirs()
            val destination = File(folder, "logo_${System.currentTimeMillis()}.png")
            FileOutputStream(destination).use { output ->
                oriented.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            val compactBase64 = encodeCompactBase64(
                source = oriented,
                maxSide = 400,
                maxPayloadBytes = 110_000,
                preferPng = true
            )
            oriented.recycle()
            SavedMediaAsset(
                localPath = destination.absolutePath,
                base64Thumbnail = compactBase64
            )
        }

    suspend fun saveAnnotatedObservationBitmap(context: Context, annotatedBitmap: Bitmap): SavedMediaAsset =
        withContext(Dispatchers.IO) {
            val folder = File(context.filesDir, "site_photos")
            if (!folder.exists()) folder.mkdirs()
            val destination = File(folder, "obs_marked_${UUID.randomUUID()}.jpg")
            FileOutputStream(destination).use { output ->
                annotatedBitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            val compactBase64 = encodeCompactBase64(
                source = annotatedBitmap,
                maxSide = 700,
                maxPayloadBytes = 140_000,
                preferPng = false
            )
            SavedMediaAsset(
                localPath = destination.absolutePath,
                base64Thumbnail = compactBase64
            )
        }

    suspend fun encodeSignatureBitmap(signatureBitmap: Bitmap): String =
        withContext(Dispatchers.IO) {
            encodeCompactBase64(
                source = signatureBitmap,
                maxSide = 480,
                maxPayloadBytes = 55_000,
                preferPng = true
            )
        }

    suspend fun loadBitmapForProcessing(
        localPath: String,
        base64Fallback: String,
        maxSide: Int = 1024
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (localPath.isNotBlank()) {
            val file = File(localPath)
            if (file.exists() && file.length() > 0L) {
                val fromDisk = loadScaledFromFile(file, maxSide)
                if (fromDisk != null) return@withContext fromDisk
            }
        }
        if (base64Fallback.isNotBlank()) {
            val raw = decodeBase64ToBitmap(base64Fallback) ?: return@withContext null
            return@withContext resizeIfOversized(raw, maxSide)
        }
        null
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return runCatching {
            val decodedBytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        }.getOrNull()
    }

    private fun loadOrientedBitmapFromUri(context: Context, uri: Uri, targetMaxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = computeSubsamplingFactor(bounds.outWidth, bounds.outHeight, targetMaxPx)
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        } ?: return null

        val exifTag = context.contentResolver.openInputStream(uri)?.use { input ->
            runCatching {
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val upright = applyExifTransform(decoded, exifTag)
        if (upright !== decoded) decoded.recycle()
        return resizeIfOversized(upright, targetMaxPx)
    }

    private fun loadScaledFromFile(file: File, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeSubsamplingFactor(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        return resizeIfOversized(bitmap, maxSide)
    }

    private fun computeSubsamplingFactor(width: Int, height: Int, maxTarget: Int): Int {
        var factor = 1
        val longest = max(width, height)
        while ((longest / factor) > maxTarget * 2) {
            factor *= 2
        }
        return factor
    }

    private fun resizeIfOversized(source: Bitmap, maxSide: Int): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= maxSide) return source
        val scale = maxSide.toFloat() / longest.toFloat()
        val newW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val newH = (source.height * scale).roundToInt().coerceAtLeast(1)
        val resized = Bitmap.createScaledBitmap(source, newW, newH, true)
        if (resized !== source) source.recycle()
        return resized
    }

    private fun applyExifTransform(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun encodeCompactBase64(
        source: Bitmap,
        maxSide: Int,
        maxPayloadBytes: Int,
        preferPng: Boolean
    ): String {
        val longest = max(source.width, source.height)
        val working = if (longest > maxSide) {
            val scale = maxSide.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else {
            source
        }

        val buffer = ByteArrayOutputStream()
        if (preferPng) {
            working.compress(Bitmap.CompressFormat.PNG, 100, buffer)
            if (buffer.size() > maxPayloadBytes) {
                compressJpegWithinLimit(working, buffer, maxPayloadBytes)
            }
        } else {
            compressJpegWithinLimit(working, buffer, maxPayloadBytes)
        }

        val encoded = Base64.encodeToString(buffer.toByteArray(), Base64.NO_WRAP)
        if (working !== source) working.recycle()
        return encoded
    }

    private fun compressJpegWithinLimit(bitmap: Bitmap, buffer: ByteArrayOutputStream, limitBytes: Int) {
        var quality = 76
        while (quality >= 28) {
            buffer.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, buffer)
            if (buffer.size() <= limitBytes) break
            quality -= 12
        }
    }
}
