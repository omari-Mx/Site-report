package com.omari.sitereport.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.io.Closeable

private const val TAG = "GeminiNanoClient"

enum class OnDeviceAiAvailability {
    AVAILABLE,
    DOWNLOADABLE,
    DOWNLOADING,
    UNAVAILABLE
}

sealed interface OnDeviceDownloadProgress {
    data class Started(val bytesToDownload: Long) : OnDeviceDownloadProgress
    data class Progress(val bytesDownloaded: Long) : OnDeviceDownloadProgress
    data object Completed : OnDeviceDownloadProgress
    data class Failed(val message: String) : OnDeviceDownloadProgress
}

interface OnDeviceAiEngine : Closeable {
    suspend fun checkAvailability(): OnDeviceAiAvailability
    fun downloadModel(): Flow<OnDeviceDownloadProgress>
    suspend fun generateText(
        prompt: String,
        temperature: Float = 0.2f,
        maxOutputTokens: Int = 1024
    ): String

    suspend fun generateWithOptionalImage(
        prompt: String,
        bitmap: Bitmap?,
        temperature: Float = 0.2f,
        maxOutputTokens: Int = 1024
    ): String
}

/**
 * On-device ML Kit GenAI Prompt API (Gemini Nano) wrapper.
 *
 * Uses `Generation.getClient()` and `checkStatus()` (`FeatureStatus.AVAILABLE`,
 * `DOWNLOADABLE`, `DOWNLOADING`, `UNAVAILABLE`) with zero API keys and $0 cost.
 * Always call [close] when the owning ViewModel/Activity is cleared.
 */
class MlKitGeminiNanoClient : OnDeviceAiEngine {

    private val lock = Any()

    @Volatile
    private var model: GenerativeModel? = null

    @Volatile
    private var isClosed: Boolean = false

    private fun getOrCreateModel(): GenerativeModel? {
        if (isClosed) return null
        model?.let { return it }
        synchronized(lock) {
            if (isClosed) return null
            model?.let { return it }
            return runCatching {
                Generation.getClient()
            }.onFailure { err ->
                Log.w(TAG, "ML Kit GenAI Prompt client unavailable on this runtime", err)
            }.getOrNull()?.also { created ->
                model = created
            }
        }
    }

    override suspend fun checkAvailability(): OnDeviceAiAvailability {
        val client = getOrCreateModel() ?: return OnDeviceAiAvailability.UNAVAILABLE
        return try {
            when (client.checkStatus()) {
                FeatureStatus.AVAILABLE -> OnDeviceAiAvailability.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> OnDeviceAiAvailability.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> OnDeviceAiAvailability.DOWNLOADING
                else -> OnDeviceAiAvailability.UNAVAILABLE
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "Gemini Nano checkStatus failed; treating as UNAVAILABLE", t)
            OnDeviceAiAvailability.UNAVAILABLE
        }
    }

    override fun downloadModel(): Flow<OnDeviceDownloadProgress> {
        val client = getOrCreateModel() ?: return flow {
            emit(OnDeviceDownloadProgress.Failed("On-device Gemini Nano is not supported on this device."))
        }
        return client.download()
            .map { status ->
                when (status) {
                    is DownloadStatus.DownloadStarted ->
                        OnDeviceDownloadProgress.Started(status.bytesToDownload)
                    is DownloadStatus.DownloadProgress ->
                        OnDeviceDownloadProgress.Progress(status.totalBytesDownloaded)
                    DownloadStatus.DownloadCompleted ->
                        OnDeviceDownloadProgress.Completed
                    is DownloadStatus.DownloadFailed ->
                        OnDeviceDownloadProgress.Failed(
                            status.e.localizedMessage ?: "Gemini Nano download failed."
                        )
                }
            }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Gemini Nano download flow failed", error)
                emit(
                    OnDeviceDownloadProgress.Failed(
                        error.localizedMessage ?: "Gemini Nano download failed."
                    )
                )
            }
    }

    override suspend fun generateText(
        prompt: String,
        temperature: Float,
        maxOutputTokens: Int
    ): String {
        val client = getOrCreateModel()
            ?: throw IllegalStateException("Gemini Nano client is unavailable.")
        val request = generateContentRequest(TextPart(prompt)) {
            this.temperature = temperature
            this.maxOutputTokens = maxOutputTokens
        }
        val response = client.generateContent(request)
        return response.candidates.firstOrNull()?.text?.trim().orEmpty()
    }

    override suspend fun generateWithOptionalImage(
        prompt: String,
        bitmap: Bitmap?,
        temperature: Float,
        maxOutputTokens: Int
    ): String {
        val client = getOrCreateModel()
            ?: throw IllegalStateException("Gemini Nano client is unavailable.")
        if (bitmap != null) {
            val multimodalResult = runCatching {
                val request = generateContentRequest(ImagePart(bitmap), TextPart(prompt)) {
                    this.temperature = temperature
                    this.maxOutputTokens = maxOutputTokens
                }
                client.generateContent(request).candidates.firstOrNull()?.text?.trim().orEmpty()
            }.getOrNull()
            if (!multimodalResult.isNullOrBlank()) {
                return multimodalResult
            }
        }
        return generateText(
            prompt = prompt,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens
        )
    }

    override fun close() {
        synchronized(lock) {
            isClosed = true
            runCatching { model?.close() }
                .onFailure { Log.w(TAG, "Error closing ML Kit GenAI Prompt client", it) }
            model = null
        }
    }
}
