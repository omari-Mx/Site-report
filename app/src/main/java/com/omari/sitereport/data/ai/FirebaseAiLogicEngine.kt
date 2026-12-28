package com.omari.sitereport.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiLogicEngine"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

interface FirebaseAiEngine {
    suspend fun generateObservationJson(
        systemInstructionText: String,
        promptText: String,
        photoBitmap: Bitmap?
    ): String

    suspend fun generateVoiceMemoJson(
        systemInstructionText: String,
        promptText: String,
        audioBytes: ByteArray,
        mimeType: String,
        photoBitmap: Bitmap?
    ): String

    suspend fun streamExecutiveSummary(
        systemInstructionText: String,
        promptText: String,
        onStreamingChunk: (String) -> Unit
    ): String
}

/**
 * Built-in Gemini AI engine backed by Firebase AI Logic (`Firebase.ai`) and App Check.
 *
 * - Primary model: `gemini-4-hydrogen` with `ThinkingLevel.LOW`.
 * - Automatic fallback on timeout / 429 / 503 / 504: `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`.
 * - Uses lazy model initialization, `Schema.obj(...)` structured JSON, and `generateContentStream(...)`.
 * - Requires zero client-side API keys.
 */
class FirebaseAiLogicEngine(
    private val observationSystemInstruction: String,
    private val summarySystemInstruction: String
) : FirebaseAiEngine {

    private val observationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "suggestedTitle" to Schema.string(
                    description = "A concise, professional 4 to 9 word headline summarizing the site observation."
                ),
                "professionalComment" to Schema.string(
                    description = "Polished, objective, client-ready professional site inspection observation reformulated from the field note and photo."
                ),
                "recommendedAction" to Schema.string(
                    description = "Clear, practical recommended corrective action or next step for the contractor or project team."
                ),
                "suggestedCategory" to Schema.enumeration(
                    values = ObservationCategory.entries.map { it.name },
                    description = "Best matching engineering category."
                ),
                "suggestedSeverity" to Schema.enumeration(
                    values = ObservationSeverity.entries.map { it.name },
                    description = "Severity level of the site finding."
                ),
                "keyFindings" to Schema.array(
                    items = Schema.string(),
                    description = "2 to 3 short key findings."
                )
            ),
            optionalProperties = listOf("keyFindings")
        )
    }

    private val voiceMemoSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "transcribedSpeech" to Schema.string(
                    description = "Accurate verbatim transcription of what the site inspector spoke in the audio recording."
                ),
                "suggestedTitle" to Schema.string(
                    description = "A concise, professional 4 to 9 word headline summarizing the site observation."
                ),
                "professionalComment" to Schema.string(
                    description = "Polished, objective, client-ready site inspection observation in the requested output language."
                ),
                "recommendedAction" to Schema.string(
                    description = "Clear, practical recommended corrective action for the contractor."
                ),
                "suggestedCategory" to Schema.enumeration(
                    values = ObservationCategory.entries.map { it.name }
                ),
                "suggestedSeverity" to Schema.enumeration(
                    values = ObservationSeverity.entries.map { it.name }
                )
            )
        )
    }

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        instruction: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(instruction) }
    )

    private fun createSummaryModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(summarySystemInstruction) }
    )

    // Lazy initialization ensures Firebase.ai is never evaluated eagerly at construction time.
    private val primaryObservationModel by lazy {
        createStructuredModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            schema = observationSchema,
            instruction = observationSystemInstruction
        )
    }

    private val fallbackObservationModel by lazy {
        createStructuredModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            schema = observationSchema,
            instruction = observationSystemInstruction
        )
    }

    private val primaryVoiceMemoModel by lazy {
        createStructuredModel(
            modelName = PRIMARY_MODEL_NAME,
            level = ThinkingLevel.LOW,
            schema = voiceMemoSchema,
            instruction = observationSystemInstruction
        )
    }

    private val fallbackVoiceMemoModel by lazy {
        createStructuredModel(
            modelName = FALLBACK_MODEL_NAME,
            level = ThinkingLevel.MINIMAL,
            schema = voiceMemoSchema,
            instruction = observationSystemInstruction
        )
    }

    private val primarySummaryModel by lazy {
        createSummaryModel(modelName = PRIMARY_MODEL_NAME, level = ThinkingLevel.LOW)
    }

    private val fallbackSummaryModel by lazy {
        createSummaryModel(modelName = FALLBACK_MODEL_NAME, level = ThinkingLevel.MINIMAL)
    }

    override suspend fun generateObservationJson(
        systemInstructionText: String,
        promptText: String,
        photoBitmap: Bitmap?
    ): String {
        val inputContent = content {
            if (photoBitmap != null) {
                image(photoBitmap)
            }
            text(promptText)
        }
        return runWithFallback(primaryObservationModel, fallbackObservationModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    override suspend fun generateVoiceMemoJson(
        systemInstructionText: String,
        promptText: String,
        audioBytes: ByteArray,
        mimeType: String,
        photoBitmap: Bitmap?
    ): String {
        val inputContent = content {
            inlineData(audioBytes, mimeType)
            if (photoBitmap != null) {
                image(photoBitmap)
            }
            text(promptText)
        }
        return runWithFallback(primaryVoiceMemoModel, fallbackVoiceMemoModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    override suspend fun streamExecutiveSummary(
        systemInstructionText: String,
        promptText: String,
        onStreamingChunk: (String) -> Unit
    ): String {
        return runWithFallback(primarySummaryModel, fallbackSummaryModel) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamingChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Non-transient Firebase AI Logic error", e)
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
