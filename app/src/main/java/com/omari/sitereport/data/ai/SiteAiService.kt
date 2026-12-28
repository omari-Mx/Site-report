package com.omari.sitereport.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ReformulatedObservation
import com.omari.sitereport.data.model.ReformulationRefinement
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "SiteAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val CONNECT_TIMEOUT_MS = 12_000
private const val READ_TIMEOUT_MS = 35_000

data class AiHttpResponse(
    val code: Int,
    val body: String
)

interface AiHttpTransport {
    suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse
    suspend fun postJson(url: String, headers: Map<String, String>, jsonBody: String): AiHttpResponse
    suspend fun postJsonStreamSse(
        url: String,
        headers: Map<String, String>,
        jsonBody: String,
        onDataLine: (String) -> Unit
    ): AiHttpResponse
}

class HttpsAiTransport : AiHttpTransport {
    override suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse =
        withContext(Dispatchers.IO) {
            val conn = openConnection(url, "GET", headers)
            try {
                val code = conn.responseCode
                val body = readStreamSafely(if (code in 200..299) conn.inputStream else conn.errorStream)
                AiHttpResponse(code, body)
            } finally {
                conn.disconnect()
            }
        }

    override suspend fun postJson(
        url: String,
        headers: Map<String, String>,
        jsonBody: String
    ): AiHttpResponse = withContext(Dispatchers.IO) {
        val conn = openConnection(url, "POST", headers)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val bytes = jsonBody.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }

            val code = conn.responseCode
            val body = readStreamSafely(if (code in 200..299) conn.inputStream else conn.errorStream)
            AiHttpResponse(code, body)
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun postJsonStreamSse(
        url: String,
        headers: Map<String, String>,
        jsonBody: String,
        onDataLine: (String) -> Unit
    ): AiHttpResponse = withContext(Dispatchers.IO) {
        val conn = openConnection(url, "POST", headers)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.setRequestProperty("Accept", "text/event-stream")
            val bytes = jsonBody.toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readStreamSafely(conn.errorStream)
                return@withContext AiHttpResponse(code, errBody)
            }

            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.startsWith("data:")) {
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload.isNotEmpty() && payload != "[DONE]") {
                            onDataLine(payload)
                        }
                    }
                }
            }
            AiHttpResponse(code, "")
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(
        url: String,
        method: String,
        headers: Map<String, String>
    ): HttpURLConnection {
        val parsed = URL(url)
        require(parsed.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS AI endpoints are permitted."
        }
        return (parsed.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
    }

    private fun readStreamSafely(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}

/**
 * Zero-Key Progressive Fallback AI service:
 *
 * 1. Base (100% offline, $0, zero API key): Dynamic template Executive Summary + Android Live Dictation.
 * 2. Automatic On-Device AI (ML Kit GenAI Prompt API / Gemini Nano): Automatically polishes
 *    observations and executive summaries on supported devices with zero API key required.
 * 3. Optional Bring-Your-Own-Key (BYOK): Calls the user's own personal Google Gemini API key
 *    or OpenAI-compatible provider directly from the device using the user's own quota.
 *
 * Zero developer Firebase project or shared developer billing is ever used.
 */
class SiteAiService(
    private val configProvider: () -> AiAccountConfig,
    private val transport: AiHttpTransport = HttpsAiTransport(),
    private val onDeviceEngine: OnDeviceAiEngine? = null,
    private val onModelAutoResolved: ((String) -> Unit)? = null,
    private val firebaseAiEngine: FirebaseAiEngine? = null
) : Closeable {

    companion object {
        internal const val OBSERVATION_SYSTEM_INSTRUCTION =
            "You are a senior architectural and construction site engineer preparing formal client site visit reports. " +
                "The inspector's raw spoken dictation, audio memo, or typed field notes may be in Moroccan Darija (الدارجة المغربية — written in Arabic script or Latin/Arabizi script), " +
                "Modern Standard Arabic (العربية الفصحى), French, English, or natural code-switching mixing Darija/Arabic with French construction and technical trade terms " +
                "(such as CFO / Courants Forts, CFA / Courants Faibles, SSI / Système de Sécurité Incendie, CVC, plomberie, gros œuvre, étanchéité). " +
                "Accurately understand the exact technical meaning of the Darija/Arabic/French/English input (and optional site inspection photo) and transform it into polished, " +
                "well-structured construction and inspection observation prose strictly in the requested Output Language. " +
                "When Output Language is Arabic (العربية), write in clear, formal Modern Standard Arabic engineering terminology (العربية الفصحى الهندسية) rather than dialectal Darija. " +
                "Preserve every real detail (location, defect, material, technical lot like CFO/CFA/SSI, condition) and never invent measurements, codes, or facts not supported by the note or photo."

        internal const val SUMMARY_SYSTEM_INSTRUCTION =
            "You are a principal engineering consultant writing the Executive Summary of a client Site Visit Report. " +
                "Write concise, authoritative prose (2 to 3 short paragraphs, plain text without markdown headings or bullet asterisks) " +
                "strictly in the requested Output Language (French, English, or formal Modern Standard Arabic) " +
                "highlighting overall site status, critical or high-priority findings, technical lots (CFO, CFA, SSI, CVC, etc.), and immediate recommended next steps."

        fun createWithFirebaseAi(
            configProvider: () -> AiAccountConfig = { AiAccountConfig() },
            onDeviceEngine: OnDeviceAiEngine? = null
        ): SiteAiService = SiteAiService(
            configProvider = configProvider,
            onDeviceEngine = onDeviceEngine,
            firebaseAiEngine = FirebaseAiLogicEngine(
                observationSystemInstruction = OBSERVATION_SYSTEM_INSTRUCTION,
                summarySystemInstruction = SUMMARY_SYSTEM_INSTRUCTION
            )
        )
    }

    private val observationSystemInstruction = OBSERVATION_SYSTEM_INSTRUCTION
    private val summarySystemInstruction = SUMMARY_SYSTEM_INSTRUCTION

    fun isConfigured(): Boolean = firebaseAiEngine != null || configProvider().isConfigured

    suspend fun checkOnDeviceAiAvailability(): OnDeviceAiAvailability =
        onDeviceEngine?.checkAvailability() ?: OnDeviceAiAvailability.UNAVAILABLE

    fun downloadOnDeviceModel(): Flow<OnDeviceDownloadProgress> =
        onDeviceEngine?.downloadModel()
            ?: flowOf(OnDeviceDownloadProgress.Failed("On-device Gemini Nano is not available on this device."))

    override fun close() {
        onDeviceEngine?.close()
    }

    suspend fun testConnection(config: AiAccountConfig): AiConnectionTestResult {
        val cleanKey = AiEndpointValidator.sanitizeApiKey(config.apiKey)
        if (cleanKey.isEmpty()) {
            return AiConnectionTestResult(
                success = false,
                message = "Enter your personal API key before testing."
            )
        }
        return try {
            when (config.provider) {
                AiProvider.GEMINI -> testGeminiConnection(
                    apiKey = cleanKey,
                    selectedModel = runCatching {
                        AiEndpointValidator.sanitizeModelId(config.effectiveModelName, AiProvider.GEMINI.defaultModel)
                    }.getOrDefault(AiProvider.GEMINI.defaultModel)
                )
                AiProvider.OPENAI_COMPATIBLE -> testOpenAiConnection(config.copy(apiKey = cleanKey))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AiConnectionTestResult(
                success = false,
                message = e.localizedMessage ?: "Connection test failed."
            )
        }
    }

    private suspend fun discoverGeminiModels(apiKey: String): List<String> {
        val url = "${AiProvider.GEMINI.defaultBaseUrl}/models?pageSize=200"
        val response = withTimeout(PRIMARY_TIMEOUT_MS) {
            transport.get(
                url = url,
                headers = mapOf("x-goog-api-key" to apiKey)
            )
        }
        if (response.code !in 200..299) {
            throw mapHttpError(response.code, response.body, AiProvider.GEMINI)
        }
        return parseGeminiAvailableModels(response.body)
    }

    private suspend fun testGeminiConnection(
        apiKey: String,
        selectedModel: String
    ): AiConnectionTestResult {
        val models = discoverGeminiModels(apiKey)
        val exactSelected = models.firstOrNull { it.equals(selectedModel, ignoreCase = true) }
        val recommended = exactSelected
            ?: models.firstOrNull()
            ?: selectedModel
        val switchedNote = if (exactSelected == null && models.isNotEmpty() && !recommended.equals(selectedModel, ignoreCase = true)) {
            " Auto-selected $recommended (your account does not list $selectedModel)."
        } else {
            ""
        }
        val msg = if (models.isNotEmpty()) {
            "Connected to your Google Gemini account (${models.size} models available). Active model: $recommended.$switchedNote"
        } else {
            "Connected to your Google Gemini account. Active model: $recommended."
        }
        return AiConnectionTestResult(
            success = true,
            message = msg,
            availableModels = models.take(12),
            recommendedModel = recommended
        )
    }

    private suspend fun testOpenAiConnection(config: AiAccountConfig): AiConnectionTestResult {
        val baseUrl = AiEndpointValidator.validateHttpsEndpoint(config.effectiveBaseUrl)
        val response = withTimeout(PRIMARY_TIMEOUT_MS) {
            transport.get(
                url = "$baseUrl/models",
                headers = mapOf("Authorization" to "Bearer ${config.apiKey.trim()}")
            )
        }
        if (response.code !in 200..299) {
            throw mapHttpError(response.code, response.body, AiProvider.OPENAI_COMPATIBLE)
        }
        val models = parseOpenAiAvailableModels(response.body)
        return AiConnectionTestResult(
            success = true,
            message = if (models.isNotEmpty()) {
                "Connected to your AI provider (${models.size} models available)."
            } else {
                "Connected to your AI provider."
            },
            availableModels = models.take(12),
            recommendedModel = config.effectiveModelName
        )
    }

    suspend fun reformulateObservation(
        rawComment: String,
        locationZone: String,
        projectName: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoBitmap: Bitmap?,
        refinement: ReformulationRefinement? = null,
        previousDraft: String = ""
    ): ReformulatedObservation {
        val promptText = buildObservationPromptText(
            rawComment = rawComment,
            locationZone = locationZone,
            projectName = projectName,
            tone = tone,
            language = language,
            hasPhoto = photoBitmap != null,
            refinement = refinement,
            previousDraft = previousDraft
        )

        // Primary: Built-in Firebase AI Logic (Gemini via App Check, no API key required)
        if (firebaseAiEngine != null) {
            val rawFirebaseJson = firebaseAiEngine.generateObservationJson(
                systemInstructionText = observationSystemInstruction,
                promptText = promptText,
                photoBitmap = photoBitmap
            )
            return parseObservationJson(rawFirebaseJson, defaultTitle = defaultObservationTitle(language))
        }

        // Tier 1: Automatic free on-device Gemini Nano (ML Kit GenAI Prompt API) when available
        val nanoEngine = onDeviceEngine
        if (nanoEngine != null && nanoEngine.checkAvailability() == OnDeviceAiAvailability.AVAILABLE) {
            val nanoResult = tryReformulateWithGeminiNano(
                engine = nanoEngine,
                promptText = promptText,
                rawComment = rawComment,
                language = language,
                photoBitmap = photoBitmap
            )
            if (nanoResult != null) {
                return nanoResult
            }
        }

        // Tier 2: Optional Bring-Your-Own-Key (BYOK) cloud AI
        val config = requireConfiguredConfig()
        val photoBase64 = photoBitmap?.let { encodeBitmapAsJpegBase64(it) }

        val rawJson = when (config.provider) {
            AiProvider.GEMINI -> callGeminiWithFallback(
                config = config,
                buildRequest = {
                    buildGeminiRequestBody(
                        systemInstruction = observationSystemInstruction,
                        promptText = promptText,
                        imageBase64 = photoBase64,
                        audioBase64 = null,
                        audioMimeType = null,
                        responseSchema = buildObservationGeminiSchema(),
                        maxOutputTokens = 4096
                    )
                }
            )
            AiProvider.OPENAI_COMPATIBLE -> callOpenAiJson(
                config = config,
                systemInstruction = observationSystemInstruction +
                    " Return ONLY valid JSON with keys: suggestedTitle (string), professionalComment (string), " +
                    "recommendedAction (string), suggestedCategory (one of ${ObservationCategory.entries.joinToString { it.name }}), " +
                    "suggestedSeverity (one of ${ObservationSeverity.entries.joinToString { it.name }}), keyFindings (array of 2-3 strings).",
                promptText = promptText,
                imageBase64 = photoBase64,
                maxTokens = 2048
            )
        }

        return parseObservationJson(rawJson, defaultTitle = defaultObservationTitle(language))
    }

    private suspend fun tryReformulateWithGeminiNano(
        engine: OnDeviceAiEngine,
        promptText: String,
        rawComment: String,
        language: ReportLanguage,
        photoBitmap: Bitmap?
    ): ReformulatedObservation? {
        return try {
            val nanoPrompt = buildString {
                appendLine(observationSystemInstruction)
                appendLine()
                appendLine(promptText)
                appendLine()
                appendLine(
                    "Reply ONLY with valid JSON containing keys: " +
                        "suggestedTitle (string), professionalComment (string), recommendedAction (string), " +
                        "suggestedCategory (one of ${ObservationCategory.entries.joinToString { it.name }}), " +
                        "suggestedSeverity (one of ${ObservationSeverity.entries.joinToString { it.name }})."
                )
            }
            val rawOutput = withTimeout(PRIMARY_TIMEOUT_MS) {
                engine.generateWithOptionalImage(
                    prompt = nanoPrompt,
                    bitmap = photoBitmap,
                    temperature = 0.2f,
                    maxOutputTokens = 1024
                )
            }.trim()

            if (rawOutput.isBlank()) return null

            // Prefer structured JSON parse, but gracefully accept plain-text polished prose from Nano
            runCatching {
                parseObservationJson(rawOutput, defaultTitle = defaultObservationTitle(language))
            }.getOrElse {
                val cleanedProse = rawOutput.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                if (cleanedProse.length < 12) return null
                val fallbackTitle = rawComment.trim().lineSequence().firstOrNull()?.take(70)?.trim()
                    .orEmpty()
                    .ifBlank { defaultObservationTitle(language) }
                ReformulatedObservation(
                    suggestedTitle = fallbackTitle,
                    professionalComment = cleanedProse.take(5000),
                    recommendedAction = "",
                    suggestedCategory = ObservationCategory.GENERAL,
                    suggestedSeverity = ObservationSeverity.MEDIUM
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "On-device Gemini Nano reformulation failed; checking BYOK fallback", e)
            null
        }
    }

    private fun defaultObservationTitle(language: ReportLanguage): String = when (language) {
        ReportLanguage.FRENCH -> "Observation de visite de chantier"
        ReportLanguage.ARABIC -> "ملاحظة زيارة ميدانية"
        ReportLanguage.ENGLISH -> "Site Inspection Observation"
    }

    suspend fun transcribeAndReformulateVoiceMemo(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        existingNotes: String,
        locationZone: String,
        projectName: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoBitmap: Bitmap?
    ): ReformulatedObservation {
        require(audioBytes.isNotEmpty()) { "Audio recording is empty." }
        require(audioBytes.size <= 15 * 1024 * 1024) { "Audio recording exceeds 15 MB limit." }

        val promptText = buildString {
            appendLine("Listen carefully to the inspector's spoken audio recording from the site visit.")
            appendLine("The speaker may use Moroccan Darija (الدارجة المغربية), Modern Standard Arabic (العربية), French, English, or mixed Darija-French technical terminology (CFO, CFA, SSI, CVC, etc.).")
            appendLine("1. Transcribe the spoken audio accurately in 'transcribedSpeech' (preserving what was actually spoken).")
            appendLine("2. Understand the engineering meaning and reformulate the observation (combining any existing notes and attached site photo) into a formal client-ready site report entry strictly in the Output Language below.")
            appendLine("Output Language for report fields: ${language.label} — ${language.promptInstruction}")
            if (projectName.isNotBlank()) appendLine("Project: $projectName")
            if (locationZone.isNotBlank()) appendLine("Location / Zone: $locationZone")
            appendLine("Tone: ${tone.label} — ${tone.instruction}")
            if (existingNotes.isNotBlank()) {
                appendLine("Additional written notes:")
                appendLine(existingNotes)
            }
        }

        // Primary: Built-in Firebase AI Logic (direct audio + photo multimodal Gemini)
        if (firebaseAiEngine != null) {
            val rawFirebaseJson = firebaseAiEngine.generateVoiceMemoJson(
                systemInstructionText = observationSystemInstruction,
                promptText = promptText,
                audioBytes = audioBytes,
                mimeType = mimeType,
                photoBitmap = photoBitmap
            )
            return parseObservationJson(rawFirebaseJson, defaultTitle = defaultObservationTitle(language))
        }

        val config = requireConfiguredConfig()
        if (config.provider != AiProvider.GEMINI) {
            throw AiNetworkException(
                "Direct audio memo transcription requires a personal Google Gemini key. " +
                    "Switch your provider to Google Gemini in Settings, or use on-device Live Dictation (free & offline) and tap Reformulate."
            )
        }

        val audioBase64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val photoBase64 = photoBitmap?.let { encodeBitmapAsJpegBase64(it) }

        val rawJson = callGeminiWithFallback(
            config = config,
            buildRequest = {
                buildGeminiRequestBody(
                    systemInstruction = observationSystemInstruction,
                    promptText = promptText,
                    imageBase64 = photoBase64,
                    audioBase64 = audioBase64,
                    audioMimeType = mimeType,
                    responseSchema = buildVoiceMemoGeminiSchema(),
                    maxOutputTokens = 4096
                )
            }
        )

        return parseObservationJson(rawJson, defaultTitle = defaultObservationTitle(language))
    }

    suspend fun generateExecutiveSummary(
        project: SiteProject,
        observations: List<SiteObservation>,
        language: ReportLanguage,
        onStreamingChunk: (String) -> Unit
    ): String {
        val dynamicBaseSummary = DynamicExecutiveSummaryGenerator.generate(
            project = project,
            observations = observations,
            language = language
        )
        if (observations.isEmpty()) {
            return dynamicBaseSummary
        }

        val promptText = buildString {
            appendLine("Write an Executive Summary for this Site Visit Report:")
            appendLine("Output Language: ${language.label} — ${language.promptInstruction}")
            appendLine("Project: ${project.projectName}")
            appendLine("Client: ${project.clientName}")
            if (project.siteAddress.isNotBlank()) appendLine("Site Address: ${project.siteAddress}")
            appendLine("Visit Date: ${project.visitDate}")
            if (project.weatherConditions.isNotBlank()) appendLine("Weather: ${project.weatherConditions}")
            appendLine("Verified Baseline Metrics Summary:")
            appendLine(dynamicBaseSummary)
            appendLine()
            observations.take(25).forEachIndexed { index, obs ->
                appendLine("Item ${index + 1}: ${obs.title} [${obs.parsedSeverity.label} / ${obs.parsedVisaStatus.code} / ${obs.parsedCategory.label} / ${obs.parsedResolution.label}]")
                if (obs.locationZone.isNotBlank()) appendLine("  Location: ${obs.locationZone}")
                if (obs.assignedTo.isNotBlank()) appendLine("  Assigned To: ${obs.assignedTo}")
                appendLine("  Observation: ${obs.effectiveReportText.take(260)}")
                if (obs.recommendedAction.isNotBlank()) appendLine("  Action: ${obs.recommendedAction.take(180)}")
            }
        }

        // Primary: Built-in Firebase AI Logic streaming executive summary (transparent errors, no API key needed)
        if (firebaseAiEngine != null) {
            val firebaseSummary = firebaseAiEngine.streamExecutiveSummary(
                systemInstructionText = summarySystemInstruction,
                promptText = promptText,
                onStreamingChunk = onStreamingChunk
            )
            if (firebaseSummary.isBlank()) {
                throw AiNetworkException("Gemini returned an empty executive summary. Please try again.")
            }
            return firebaseSummary.take(4000)
        }

        // Tier 1: Automatic free on-device Gemini Nano (ML Kit GenAI Prompt API)
        val nanoEngine = onDeviceEngine
        if (nanoEngine != null && nanoEngine.checkAvailability() == OnDeviceAiAvailability.AVAILABLE) {
            val nanoSummary = runCatching {
                val nanoPrompt = "$summarySystemInstruction\n\n$promptText\n\n" +
                    "Polish the Verified Baseline Metrics Summary above into 2 concise, authoritative executive paragraphs without changing any numbers or counts."
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    nanoEngine.generateText(
                        prompt = nanoPrompt,
                        temperature = 0.2f,
                        maxOutputTokens = 768
                    )
                }.trim()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "On-device Gemini Nano executive summary failed; falling back", err)
            }.getOrNull()

            if (!nanoSummary.isNullOrBlank()) {
                val bounded = nanoSummary.take(4000)
                onStreamingChunk(bounded)
                return bounded
            }
        }

        // Tier 2: Optional Bring-Your-Own-Key (BYOK) cloud AI
        val config = configProvider()
        if (config.isConfigured) {
            val cloudResult = runCatching {
                when (config.provider) {
                    AiProvider.GEMINI -> streamGeminiSummaryWithFallback(
                        config = config,
                        promptText = promptText,
                        onStreamingChunk = onStreamingChunk
                    )
                    AiProvider.OPENAI_COMPATIBLE -> streamOpenAiSummary(
                        config = config,
                        promptText = promptText,
                        onStreamingChunk = onStreamingChunk
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException || err is AiAuthenticationException) throw err
                Log.w(TAG, "BYOK cloud executive summary failed; falling back to offline dynamic template", err)
            }.getOrNull()

            if (!cloudResult.isNullOrBlank()) {
                return cloudResult.take(4000)
            }
        }

        // Tier 3 (Base): Always succeeds offline at $0 with dynamic template
        onStreamingChunk(dynamicBaseSummary)
        return dynamicBaseSummary
    }

    // --- Gemini REST Helpers ---

    private fun buildGeminiCandidateModels(primaryModel: String): List<String> = listOfNotNull(
        primaryModel,
        AiProvider.GEMINI.fallbackModel,
        AiProvider.GEMINI.defaultModel,
        "gemini-2.0-flash",
        "gemini-flash-latest"
    ).distinctBy { it.lowercase() }

    private suspend fun callGeminiWithFallback(
        config: AiAccountConfig,
        buildRequest: () -> String
    ): String {
        val cleanKey = AiEndpointValidator.sanitizeApiKey(config.apiKey)
        val primaryModel = runCatching {
            AiEndpointValidator.sanitizeModelId(config.effectiveModelName, AiProvider.GEMINI.defaultModel)
        }.getOrDefault(AiProvider.GEMINI.defaultModel)
        val requestBody = buildRequest()

        return runGeminiWithSmartFallback(
            apiKey = cleanKey,
            primaryModel = primaryModel
        ) { modelName ->
            val url = "${AiProvider.GEMINI.defaultBaseUrl}/models/$modelName:generateContent"
            val response = transport.postJson(
                url = url,
                headers = mapOf("x-goog-api-key" to cleanKey),
                jsonBody = requestBody
            )
            if (response.code !in 200..299) {
                throw mapHttpError(response.code, response.body, AiProvider.GEMINI)
            }
            extractGeminiResponseText(response.body)
        }
    }

    private suspend fun streamGeminiSummaryWithFallback(
        config: AiAccountConfig,
        promptText: String,
        onStreamingChunk: (String) -> Unit
    ): String {
        val cleanKey = AiEndpointValidator.sanitizeApiKey(config.apiKey)
        val primaryModel = runCatching {
            AiEndpointValidator.sanitizeModelId(config.effectiveModelName, AiProvider.GEMINI.defaultModel)
        }.getOrDefault(AiProvider.GEMINI.defaultModel)
        val requestBody = buildGeminiRequestBody(
            systemInstruction = summarySystemInstruction,
            promptText = promptText,
            imageBase64 = null,
            audioBase64 = null,
            audioMimeType = null,
            responseSchema = null,
            maxOutputTokens = 2048
        )

        return runGeminiWithSmartFallback(
            apiKey = cleanKey,
            primaryModel = primaryModel
        ) { modelName ->
            val buffer = StringBuilder()
            val url = "${AiProvider.GEMINI.defaultBaseUrl}/models/$modelName:streamGenerateContent?alt=sse"
            val response = transport.postJsonStreamSse(
                url = url,
                headers = mapOf("x-goog-api-key" to cleanKey),
                jsonBody = requestBody
            ) { dataLine ->
                val delta = extractGeminiResponseText(dataLine)
                if (delta.isNotEmpty()) {
                    buffer.append(delta)
                    onStreamingChunk(buffer.toString())
                }
            }
            if (response.code !in 200..299) {
                throw mapHttpError(response.code, response.body, AiProvider.GEMINI)
            }
            buffer.toString().trim()
        }
    }

    private suspend fun <T> runGeminiWithSmartFallback(
        apiKey: String,
        primaryModel: String,
        block: suspend (String) -> T
    ): T {
        val candidates = buildGeminiCandidateModels(primaryModel)
        val attempted = mutableSetOf<String>()
        var lastError: Exception? = null
        var primaryHadModelError = false

        for ((index, model) in candidates.withIndex()) {
            attempted.add(model.lowercase())
            val timeoutMs = if (index == 0) PRIMARY_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
            try {
                val result = withTimeout(timeoutMs) { block(model) }
                if (primaryHadModelError && !model.equals(primaryModel, ignoreCase = true)) {
                    onModelAutoResolved?.invoke(model)
                }
                return result
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                Log.w(TAG, "Gemini model $model timed out; trying next candidate")
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiAuthenticationException) {
                throw e
            } catch (e: AiModelNotFoundException) {
                if (index == 0) primaryHadModelError = true
                lastError = e
                Log.w(TAG, "Gemini model $model not available on account; trying fallback", e)
            } catch (e: Exception) {
                lastError = e
                if (!isTransientFailure(e)) {
                    throw e
                }
                Log.w(TAG, "Gemini model $model hit transient/quota error; trying next candidate")
            }
        }

        // If static candidates failed due to model availability (or quota), dynamically discover models enabled on this user's Google AI Studio account
        if (lastError is AiModelNotFoundException || lastError is AiQuotaExceededException) {
            val discovered = runCatching { discoverGeminiModels(apiKey) }
                .getOrDefault(emptyList())
                .filter { it.lowercase() !in attempted }
                .take(2)
            for (discoveredModel in discovered) {
                try {
                    val result = withTimeout(FALLBACK_TIMEOUT_MS) { block(discoveredModel) }
                    onModelAutoResolved?.invoke(discoveredModel)
                    return result
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AiAuthenticationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Auto-discovered Gemini model $discoveredModel failed", e)
                }
            }
        }

        throw lastError ?: AiNetworkException("Unable to complete Gemini request.")
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is AiQuotaExceededException) return true
        if (e is AiNetworkException) {
            val msg = e.message.orEmpty().lowercase()
            return "503" in msg || "504" in msg || "overloaded" in msg || "unavailable" in msg
        }
        return false
    }

    // --- OpenAI-Compatible REST Helpers ---

    private suspend fun callOpenAiJson(
        config: AiAccountConfig,
        systemInstruction: String,
        promptText: String,
        imageBase64: String?,
        maxTokens: Int
    ): String {
        val baseUrl = AiEndpointValidator.validateHttpsEndpoint(config.effectiveBaseUrl)
        val modelName = AiEndpointValidator.sanitizeModelId(
            config.effectiveModelName,
            AiProvider.OPENAI_COMPATIBLE.defaultModel
        )
        val body = JSONObject().apply {
            put("model", modelName)
            put("max_tokens", maxTokens)
            put("response_format", JSONObject().put("type", "json_object"))
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                    if (imageBase64 != null) {
                        put(
                            JSONObject().put("role", "user").put(
                                "content",
                                JSONArray().apply {
                                    put(JSONObject().put("type", "text").put("text", promptText))
                                    put(
                                        JSONObject().put("type", "image_url").put(
                                            "image_url",
                                            JSONObject().put("url", "data:image/jpeg;base64,$imageBase64")
                                        )
                                    )
                                }
                            )
                        )
                    } else {
                        put(JSONObject().put("role", "user").put("content", promptText))
                    }
                }
            )
        }

        val response = withTimeout(FALLBACK_TIMEOUT_MS) {
            transport.postJson(
                url = "$baseUrl/chat/completions",
                headers = mapOf("Authorization" to "Bearer ${config.apiKey.trim()}"),
                jsonBody = body.toString()
            )
        }
        if (response.code !in 200..299) {
            throw mapHttpError(response.code, response.body, AiProvider.OPENAI_COMPATIBLE)
        }
        return extractOpenAiMessageText(response.body)
    }

    private suspend fun streamOpenAiSummary(
        config: AiAccountConfig,
        promptText: String,
        onStreamingChunk: (String) -> Unit
    ): String {
        val baseUrl = AiEndpointValidator.validateHttpsEndpoint(config.effectiveBaseUrl)
        val modelName = AiEndpointValidator.sanitizeModelId(
            config.effectiveModelName,
            AiProvider.OPENAI_COMPATIBLE.defaultModel
        )
        val body = JSONObject().apply {
            put("model", modelName)
            put("max_tokens", 1600)
            put("stream", true)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", summarySystemInstruction))
                    put(JSONObject().put("role", "user").put("content", promptText))
                }
            )
        }

        val buffer = StringBuilder()
        val response = withTimeout(FALLBACK_TIMEOUT_MS) {
            transport.postJsonStreamSse(
                url = "$baseUrl/chat/completions",
                headers = mapOf("Authorization" to "Bearer ${config.apiKey.trim()}"),
                jsonBody = body.toString()
            ) { dataLine ->
                val delta = extractOpenAiStreamDelta(dataLine)
                if (delta.isNotEmpty()) {
                    buffer.append(delta)
                    onStreamingChunk(buffer.toString())
                }
            }
        }
        if (response.code !in 200..299) {
            throw mapHttpError(response.code, response.body, AiProvider.OPENAI_COMPATIBLE)
        }
        return buffer.toString().trim()
    }

    // --- Payload & Response Builders / Parsers ---

    private fun requireConfiguredConfig(): AiAccountConfig {
        val config = configProvider()
        if (!config.isConfigured) {
            throw AiNotConfiguredException()
        }
        return config
    }

    private fun buildObservationPromptText(
        rawComment: String,
        locationZone: String,
        projectName: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        hasPhoto: Boolean,
        refinement: ReformulationRefinement?,
        previousDraft: String
    ): String = buildString {
        appendLine("Convert the following rough site visit field note into a formal construction and inspection observation paragraph for a client report.")
        appendLine("Note: The input may be spoken or typed in Moroccan Darija (Arabic or Latin/Arabizi script), Modern Standard Arabic, French, English, or mixed Darija-French site jargon (including CFO, CFA, SSI, CVC). Accurately interpret the meaning and translate/reformulate strictly into the requested Output Language.")
        appendLine("Output Language: ${language.label} — ${language.promptInstruction}")
        if (projectName.isNotBlank()) appendLine("Project: $projectName")
        if (locationZone.isNotBlank()) appendLine("Location / Zone: $locationZone")
        appendLine("Writing Style: ${tone.label} — ${tone.instruction}")
        if (refinement != null) {
            appendLine("Refinement Directive (${refinement.label}): ${refinement.directive}")
        }
        if (rawComment.isNotBlank()) {
            appendLine("Inspector's rough dictated/typed note:")
            appendLine(rawComment)
        } else if (hasPhoto) {
            appendLine("No spoken note provided; analyze the attached site photo and draft a clear formal construction inspection paragraph.")
        }
        if (previousDraft.isNotBlank() && refinement != null) {
            appendLine("Current draft to refine (keep all verified facts intact):")
            appendLine(previousDraft)
        }
    }

    internal fun buildGeminiRequestBody(
        systemInstruction: String,
        promptText: String,
        imageBase64: String?,
        audioBase64: String?,
        audioMimeType: String?,
        responseSchema: JSONObject?,
        maxOutputTokens: Int
    ): String {
        val parts = JSONArray()
        if (!audioBase64.isNullOrBlank() && !audioMimeType.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", audioMimeType)
                        .put("data", audioBase64)
                )
            )
        }
        if (!imageBase64.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", imageBase64)
                )
            )
        }
        parts.put(JSONObject().put("text", promptText))

        val genConfig = JSONObject().apply {
            put("maxOutputTokens", maxOutputTokens)
            if (responseSchema != null) {
                put("responseMimeType", "application/json")
                put("responseSchema", responseSchema)
            }
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", parts)
                )
            )
            put("generationConfig", genConfig)
        }.toString()
    }

    private fun buildObservationGeminiSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put(
                    "suggestedTitle",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "A concise, professional 4 to 9 word headline summarizing the site observation.")
                )
                put(
                    "professionalComment",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Polished, objective, client-ready professional site inspection observation reformulated from the field note and photo.")
                )
                put(
                    "recommendedAction",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Clear, practical recommended corrective action or next step for the contractor or project team.")
                )
                put(
                    "suggestedCategory",
                    JSONObject()
                        .put("type", "STRING")
                        .put("enum", JSONArray(ObservationCategory.entries.map { it.name }))
                )
                put(
                    "suggestedSeverity",
                    JSONObject()
                        .put("type", "STRING")
                        .put("enum", JSONArray(ObservationSeverity.entries.map { it.name }))
                )
                put(
                    "keyFindings",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", JSONObject().put("type", "STRING"))
                )
            }
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "suggestedTitle",
                    "professionalComment",
                    "recommendedAction",
                    "suggestedCategory",
                    "suggestedSeverity"
                )
            )
        )
    }

    private fun buildVoiceMemoGeminiSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put(
                    "transcribedSpeech",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Accurate verbatim transcription of what the site inspector spoke in the audio recording.")
                )
                put("suggestedTitle", JSONObject().put("type", "STRING"))
                put("professionalComment", JSONObject().put("type", "STRING"))
                put("recommendedAction", JSONObject().put("type", "STRING"))
                put(
                    "suggestedCategory",
                    JSONObject()
                        .put("type", "STRING")
                        .put("enum", JSONArray(ObservationCategory.entries.map { it.name }))
                )
                put(
                    "suggestedSeverity",
                    JSONObject()
                        .put("type", "STRING")
                        .put("enum", JSONArray(ObservationSeverity.entries.map { it.name }))
                )
            }
        )
        put(
            "required",
            JSONArray(
                listOf(
                    "transcribedSpeech",
                    "suggestedTitle",
                    "professionalComment",
                    "recommendedAction",
                    "suggestedCategory",
                    "suggestedSeverity"
                )
            )
        )
    }

    internal fun parseObservationJson(raw: String, defaultTitle: String): ReformulatedObservation {
        val cleaned = extractJsonObjectText(raw)
        check(cleaned.isNotBlank()) { "AI returned an empty response." }

        val json = JSONObject(cleaned)
        val findingsArray = json.optJSONArray("keyFindings")
        val findings = if (findingsArray != null) {
            (0 until findingsArray.length())
                .mapNotNull { idx -> findingsArray.optString(idx)?.trim()?.take(160) }
                .filter { it.isNotBlank() }
                .take(4)
        } else {
            emptyList()
        }

        return ReformulatedObservation(
            suggestedTitle = json.optString("suggestedTitle").trim().take(150).ifBlank { defaultTitle },
            professionalComment = json.optString("professionalComment").trim().take(5000),
            recommendedAction = json.optString("recommendedAction").trim().take(2000),
            suggestedCategory = ObservationCategory.fromRaw(json.optString("suggestedCategory")),
            suggestedSeverity = ObservationSeverity.fromRaw(json.optString("suggestedSeverity")),
            transcribedSpeech = json.optString("transcribedSpeech").trim().take(3000),
            keyFindings = findings
        )
    }

    internal fun extractGeminiResponseText(responseJson: String): String {
        if (responseJson.isBlank()) return ""
        val root = JSONObject(responseJson)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val text = part.optString("text", "")
            if (text.isNotEmpty()) sb.append(text)
        }
        return sb.toString()
    }

    internal fun extractOpenAiMessageText(responseJson: String): String {
        if (responseJson.isBlank()) return ""
        val root = JSONObject(responseJson)
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        return choices.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content", "")
            .orEmpty()
    }

    internal fun extractOpenAiStreamDelta(chunkJson: String): String {
        if (chunkJson.isBlank()) return ""
        val root = runCatching { JSONObject(chunkJson) }.getOrNull() ?: return ""
        val choices = root.optJSONArray("choices") ?: return ""
        if (choices.length() == 0) return ""
        return choices.optJSONObject(0)
            ?.optJSONObject("delta")
            ?.optString("content", "")
            .orEmpty()
    }

    private fun extractJsonObjectText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) return trimmed
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            trimmed.substring(firstBrace, lastBrace + 1)
        } else {
            trimmed
        }
    }

    private fun isEligibleGeminiTextModel(name: String): Boolean {
        val lower = name.lowercase()
        if (!lower.startsWith("gemini-")) return false
        val excludedTokens = listOf(
            "embedding",
            "aqa",
            "imagen",
            "veo",
            "-tts",
            "tts-",
            "-image",
            "image-generation",
            "native-audio",
            "-audio",
            "dialog",
            "live",
            "robotics",
            "computer-use",
            "deep-research",
            "learnlm",
            "gemma"
        )
        return excludedTokens.none { token -> lower.contains(token) }
    }

    private fun geminiModelRank(name: String): Int {
        val lower = name.lowercase()
        return when {
            lower == "gemini-2.5-flash" -> 0
            lower == "gemini-2.5-flash-lite" -> 1
            lower == "gemini-2.0-flash" -> 2
            lower == "gemini-flash-latest" -> 3
            lower == "gemini-2.5-pro" -> 4
            lower == "gemini-2.0-flash-lite" -> 5
            lower.contains("2.5-flash") && !lower.contains("preview") && !lower.contains("exp") -> 6
            lower.contains("flash") && !lower.contains("preview") && !lower.contains("exp") -> 7
            lower.contains("flash") -> 8
            lower.contains("pro") && !lower.contains("preview") && !lower.contains("exp") -> 9
            else -> 10
        }
    }

    private fun parseGeminiAvailableModels(responseJson: String): List<String> {
        val root = runCatching { JSONObject(responseJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("models") ?: return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val methods = item.optJSONArray("supportedGenerationMethods")
            var supportsGenerate = false
            if (methods != null) {
                for (m in 0 until methods.length()) {
                    if (methods.optString(m) == "generateContent") {
                        supportsGenerate = true
                        break
                    }
                }
            }
            if (!supportsGenerate) continue
            val name = item.optString("name").removePrefix("models/").trim()
            if (isEligibleGeminiTextModel(name)) {
                result.add(name)
            }
        }
        return result.distinct().sortedWith(
            compareBy<String>(
                { geminiModelRank(it) },
                { it }
            )
        )
    }

    private fun parseOpenAiAvailableModels(responseJson: String): List<String> {
        val root = runCatching { JSONObject(responseJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length())
            .mapNotNull { arr.optJSONObject(it)?.optString("id")?.trim() }
            .filter { it.isNotBlank() }
            .sorted()
    }

    private fun mapHttpError(code: Int, body: String, provider: AiProvider): Exception {
        val apiMessage = runCatching {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message")?.trim()
                ?: root.optString("message").trim()
        }.getOrDefault("").take(260)
        val lowerMsg = apiMessage.lowercase()

        if (code == 400 && (
                "api key" in lowerMsg ||
                    "api_key" in lowerMsg ||
                    "invalid_argument" in lowerMsg && "key" in lowerMsg
                )
        ) {
            return AiAuthenticationException(
                "Invalid ${provider.shortName} API key (HTTP 400). " +
                    "Copy a fresh key from Google AI Studio (aistudio.google.com/apikey) without extra spaces."
            )
        }

        if (code == 400 && "model" in lowerMsg && (
                "not found" in lowerMsg ||
                    "not supported" in lowerMsg ||
                    "invalid" in lowerMsg ||
                    "does not exist" in lowerMsg ||
                    "unknown" in lowerMsg
                )
        ) {
            return AiModelNotFoundException(
                "Selected model is not supported on your ${provider.shortName} account (HTTP 400): $apiMessage"
            )
        }

        return when (code) {
            401, 403 -> AiAuthenticationException(
                "Invalid or unauthorized ${provider.shortName} API key (HTTP $code). " +
                    if (apiMessage.isNotBlank()) apiMessage
                    else "Check your personal API key in Company & Storage → Personal AI Account."
            )
            429 -> AiQuotaExceededException(
                "Your personal ${provider.shortName} quota/rate limit was reached (HTTP 429). " +
                    "Wait a moment, switch to a lighter model (e.g. gemini-2.5-flash-lite), or check your Google AI Studio quota."
            )
            404 -> AiModelNotFoundException(
                if (apiMessage.isNotBlank()) {
                    "Selected model was not found on your ${provider.shortName} account (HTTP 404): $apiMessage"
                } else {
                    "Selected model was not found on your ${provider.shortName} account (HTTP 404). " +
                        "Tap 'Test Key' in Personal AI Account to auto-select an available model."
                }
            )
            in 500..599 -> AiNetworkException(
                "${provider.shortName} service is temporarily unavailable (HTTP $code). Please retry shortly."
            )
            else -> AiNetworkException(
                if (apiMessage.isNotBlank()) {
                    "${provider.shortName} request error (HTTP $code): $apiMessage"
                } else {
                    "${provider.shortName} request failed with HTTP $code."
                }
            )
        }
    }

    private fun encodeBitmapAsJpegBase64(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
