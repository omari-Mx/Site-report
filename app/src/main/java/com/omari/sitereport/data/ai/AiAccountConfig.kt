package com.omari.sitereport.data.ai

import java.net.URI
import java.util.Locale

enum class AiProvider(
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val defaultModel: String,
    val fallbackModel: String?,
    val defaultBaseUrl: String,
    val presetModels: List<String>
) {
    GEMINI(
        displayName = "Google Gemini (Your Google Account)",
        shortName = "Google Gemini",
        subtitle = "Connect your personal Google AI Studio key. All AI usage uses your own Google account quota (free tier or paid) — never linked to the developer.",
        defaultModel = "gemini-2.5-flash",
        fallbackModel = "gemini-2.5-flash-lite",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        presetModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite",
            "gemini-2.0-flash",
            "gemini-2.5-pro"
        )
    ),
    OPENAI_COMPATIBLE(
        displayName = "Other AI (OpenAI / OpenRouter / Mistral)",
        shortName = "Custom AI",
        subtitle = "Use any OpenAI-compatible HTTPS provider with your own API key and quota (OpenAI, OpenRouter, Mistral, Groq, etc.).",
        defaultModel = "gpt-4o-mini",
        fallbackModel = null,
        defaultBaseUrl = "https://api.openai.com/v1",
        presetModels = listOf(
            "gpt-4o-mini",
            "gpt-4o",
            "mistral-small-latest",
            "openai/gpt-4o-mini"
        )
    );

    companion object {
        fun fromRaw(raw: String?): AiProvider =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GEMINI
    }
}

data class OpenAiEndpointPreset(
    val label: String,
    val baseUrl: String,
    val suggestedModel: String
)

val OPENAI_COMPATIBLE_PRESETS = listOf(
    OpenAiEndpointPreset("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    OpenAiEndpointPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    OpenAiEndpointPreset("Mistral", "https://api.mistral.ai/v1", "mistral-small-latest"),
    OpenAiEndpointPreset("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile")
)

const val GOOGLE_AI_STUDIO_API_KEY_URL = "https://aistudio.google.com/apikey"

data class AiAccountConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val modelName: String = AiProvider.GEMINI.defaultModel,
    val customBaseUrl: String = AiProvider.OPENAI_COMPATIBLE.defaultBaseUrl,
    val accountLabel: String = "",
    val verifiedAt: Long = 0L
) {
    val isConfigured: Boolean
        get() = AiEndpointValidator.sanitizeApiKey(apiKey).isNotEmpty()

    val effectiveModelName: String
        get() = modelName.trim().ifBlank { provider.defaultModel }

    val effectiveBaseUrl: String
        get() = when (provider) {
            AiProvider.GEMINI -> AiProvider.GEMINI.defaultBaseUrl
            AiProvider.OPENAI_COMPATIBLE -> customBaseUrl.trim().trimEnd('/').ifBlank {
                AiProvider.OPENAI_COMPATIBLE.defaultBaseUrl
            }
        }

    val maskedApiKey: String
        get() {
            val trimmed = AiEndpointValidator.sanitizeApiKey(apiKey)
            if (trimmed.isEmpty()) return ""
            return if (trimmed.length <= 8) {
                "••••"
            } else {
                "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
            }
        }
}

data class AiConnectionTestResult(
    val success: Boolean,
    val message: String,
    val availableModels: List<String> = emptyList(),
    val recommendedModel: String? = null
)

class AiNotConfiguredException(
    message: String = "No personal AI account configured yet. Open Company & Storage → Personal AI Account to connect your own Gemini or AI API key."
) : Exception(message)

class AiAuthenticationException(message: String) : Exception(message)

class AiModelNotFoundException(message: String) : Exception(message)

class AiQuotaExceededException(message: String) : Exception(message)

class AiNetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)

object AiEndpointValidator {
    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun sanitizeApiKey(rawKey: String): String =
        rawKey.replace(WHITESPACE_REGEX, "").trim()

    /**
     * Enforces HTTPS-only public endpoints and blocks loopback, link-local metadata,
     * and RFC1918 private network addresses so user-entered URLs cannot leak API keys
     * over cleartext or target internal/metadata addresses.
     */
    fun validateHttpsEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        require(trimmed.isNotEmpty()) { "API endpoint URL is required." }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid API endpoint URL format.")
        }

        require(uri.scheme.equals("https", ignoreCase = true)) {
            "API endpoint must use HTTPS for security."
        }
        require(uri.userInfo.isNullOrBlank()) {
            "API endpoint URL must not include embedded credentials."
        }

        val host = uri.host?.lowercase(Locale.US)?.trim()
            ?: throw IllegalArgumentException("API endpoint URL must contain a valid hostname.")

        require(host != "localhost" && !host.endsWith(".localhost") && !host.endsWith(".local") && !host.endsWith(".internal")) {
            "Local or internal hostnames are not allowed for AI endpoints."
        }
        require(!host.contains(":")) {
            "IPv6 literal hosts are not supported; use a public HTTPS domain."
        }

        val ipMatch = IPV4_REGEX.matchEntire(host)
        if (ipMatch != null) {
            val a = ipMatch.groupValues[1].toIntOrNull() ?: 999
            val b = ipMatch.groupValues[2].toIntOrNull() ?: 999
            val c = ipMatch.groupValues[3].toIntOrNull() ?: 999
            val d = ipMatch.groupValues[4].toIntOrNull() ?: 999
            require(a in 0..255 && b in 0..255 && c in 0..255 && d in 0..255) {
                "Invalid IP address in API endpoint."
            }
            val isPrivateOrSpecial = a == 0 ||
                a == 10 ||
                a == 127 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 100 && b in 64..127)
            require(!isPrivateOrSpecial) {
                "Private, loopback, or metadata IP addresses are not allowed."
            }
        }

        require(host.contains('.')) {
            "API endpoint must use a valid public domain name."
        }

        return trimmed
    }

    fun sanitizeModelId(rawModel: String, fallback: String): String {
        val trimmed = rawModel.trim()
        if (trimmed.isEmpty()) return fallback
        val withoutPrefix = if (trimmed.startsWith("models/", ignoreCase = true)) {
            trimmed.substring("models/".length)
        } else {
            trimmed
        }
        val collapsed = withoutPrefix
            .replace(WHITESPACE_REGEX, "-")
            .take(120)
        val clean = if (collapsed.startsWith("gemini", ignoreCase = true)) {
            collapsed.lowercase(Locale.US)
        } else {
            collapsed
        }
        if (clean.isEmpty()) return fallback
        require(clean.matches(Regex("""^[A-Za-z0-9._:/-]+$"""))) {
            "Model ID contains unsupported characters."
        }
        require(!clean.contains("..")) {
            "Invalid model ID."
        }
        return clean
    }
}
