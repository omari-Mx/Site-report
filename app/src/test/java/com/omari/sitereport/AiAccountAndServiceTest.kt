package com.omari.sitereport

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.omari.sitereport.data.ai.AiAccountConfig
import com.omari.sitereport.data.ai.AiAccountStore
import com.omari.sitereport.data.ai.AiAuthenticationException
import com.omari.sitereport.data.ai.AiEndpointValidator
import com.omari.sitereport.data.ai.AiHttpResponse
import com.omari.sitereport.data.ai.AiHttpTransport
import com.omari.sitereport.data.ai.AiNotConfiguredException
import com.omari.sitereport.data.ai.AiProvider
import com.omari.sitereport.data.ai.SiteAiService
import com.omari.sitereport.data.backup.LocalBackupManager
import com.omari.sitereport.data.local.SiteReportDatabase
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.data.repository.SiteReportRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiAccountAndServiceTest {

    private lateinit var context: Context
    private lateinit var store: AiAccountStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = AiAccountStore(context)
        store.clearConfig()
    }

    @After
    fun tearDown() {
        store.clearConfig()
    }

    @Test
    fun `ai account store persists personal config locally and backup zip never leaks api key`(): Unit = runBlocking {
        val secretKey = "USER_PERSONAL_TEST_TOKEN_99887766"
        val saved = store.saveConfig(
            AiAccountConfig(
                provider = AiProvider.GEMINI,
                apiKey = secretKey,
                modelName = "gemini-2.5-flash",
                accountLabel = "user@gmail.com"
            )
        )
        assertTrue(saved.isConfigured)
        assertEquals(AiProvider.GEMINI, saved.provider)
        assertEquals("gemini-2.5-flash", saved.effectiveModelName)

        // Reload from disk with a fresh store instance
        val reloaded = AiAccountStore(context).currentConfig()
        assertEquals(secretKey, reloaded.apiKey)
        assertEquals("user@gmail.com", reloaded.accountLabel)

        // Verify ZIP backup export NEVER includes the user's personal AI API key
        val db = Room.inMemoryDatabaseBuilder(context, SiteReportDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val backupFile = File(context.cacheDir, "ai_key_isolation_test.zip")
        try {
            val repo = SiteReportRepository(db.siteReportDao())
            repo.createProject(SiteProject(projectName = "Villa Soleil", clientName = "Client A", visitDate = "Dec 26, 2026"))
            LocalBackupManager.exportBackupToUri(
                context = context,
                destinationUri = Uri.fromFile(backupFile),
                repository = repo,
                destinationLabel = "Test"
            )
            ZipFile(backupFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                    assertFalse(
                        "Backup ZIP must never contain user's personal AI key",
                        text.contains(secretKey)
                    )
                }
            }
        } finally {
            db.close()
            backupFile.delete()
        }

        store.clearConfig()
        assertFalse(store.currentConfig().isConfigured)
    }

    @Test
    fun `endpoint validator enforces https and blocks private or loopback hosts`() {
        assertEquals(
            "https://api.openai.com/v1",
            AiEndpointValidator.validateHttpsEndpoint("https://api.openai.com/v1/")
        )

        val blockedUrls = listOf(
            "http://api.openai.com/v1",
            "https://localhost/v1",
            "https://127.0.0.1/v1",
            "https://169.254.169.254/latest/meta-data",
            "https://10.0.0.5/v1",
            "https://192.168.1.10/v1",
            "https://user:pass@api.openai.com/v1"
        )
        blockedUrls.forEach { bad ->
            val failed = runCatching { AiEndpointValidator.validateHttpsEndpoint(bad) }.isFailure
            assertTrue("Expected endpoint validator to reject: $bad", failed)
        }
    }

    @Test
    fun `site ai service rejects requests when no personal account is configured`(): Unit = runBlocking {
        val service = SiteAiService(configProvider = { AiAccountConfig() })
        assertFalse(service.isConfigured())

        val result = runCatching {
            service.reformulateObservation(
                rawComment = "Water stain near beam",
                locationZone = "Level 1",
                projectName = "Tower A",
                tone = ReformulationTone.FORMAL_ENGINEERING,
                language = ReportLanguage.ENGLISH,
                photoBitmap = null
            )
        }
        assertTrue(result.exceptionOrNull() is AiNotConfiguredException)
    }

    @Test
    fun `gemini service sends api key in header only, parses json, streams sse, and fails over on 429`(): Unit = runBlocking {
        val capturedUrls = mutableListOf<String>()
        val capturedHeaders = mutableListOf<Map<String, String>>()
        var postCalls = 0

        val fakeTransport = object : AiHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse {
                capturedUrls.add(url)
                capturedHeaders.add(headers)
                return AiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "models": [
                            {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-2.5-flash-lite", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]}
                          ]
                        }
                    """.trimIndent()
                )
            }

            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                capturedUrls.add(url)
                capturedHeaders.add(headers)
                postCalls++
                // Simulate 429 on first model call to verify automatic fallback to gemini-2.5-flash-lite
                if (postCalls == 1) {
                    return AiHttpResponse(code = 429, body = """{"error":{"message":"Quota exceeded"}}""")
                }
                return AiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "candidates": [{
                            "content": {
                              "parts": [
                                {"thought": true, "text": "internal reasoning to ignore"},
                                {"text": "{\"suggestedTitle\":\"Hairline Crack on Slab\",\"professionalComment\":\"A hairline shrinkage crack was observed on the Level 2 concrete slab.\",\"recommendedAction\":\"Monitor width and inject epoxy if >0.3mm.\",\"suggestedCategory\":\"STRUCTURAL\",\"suggestedSeverity\":\"HIGH\",\"keyFindings\":[\"Concrete slab hairline crack\"]}"}
                              ]
                            }
                          }]
                        }
                    """.trimIndent()
                )
            }

            override suspend fun postJsonStreamSse(
                url: String,
                headers: Map<String, String>,
                jsonBody: String,
                onDataLine: (String) -> Unit
            ): AiHttpResponse {
                capturedUrls.add(url)
                capturedHeaders.add(headers)
                onDataLine("""{"candidates":[{"content":{"parts":[{"text":"Site inspection completed. "}]}}]}""")
                onDataLine("""{"candidates":[{"content":{"parts":[{"text":"One structural issue requires follow-up."}]}}]}""")
                return AiHttpResponse(code = 200, body = "")
            }
        }

        val personalConfig = AiAccountConfig(
            provider = AiProvider.GEMINI,
            apiKey = "PERSONAL_GEMINI_TEST_KEY",
            modelName = "gemini-2.5-flash"
        )
        val service = SiteAiService(
            configProvider = { personalConfig },
            transport = fakeTransport
        )

        // 1. Test connection discovers only generateContent Gemini models
        val testRes = service.testConnection(personalConfig)
        assertTrue(testRes.success)
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-flash-lite"), testRes.availableModels)

        // 2. Reformulate triggers fallback from gemini-2.5-flash (429) -> gemini-2.5-flash-lite (200)
        val obsResult = service.reformulateObservation(
            rawComment = "crack in slab level 2",
            locationZone = "Level 2",
            projectName = "Tower A",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.ENGLISH,
            photoBitmap = null
        )
        assertEquals("Hairline Crack on Slab", obsResult.suggestedTitle)
        assertEquals(ObservationCategory.STRUCTURAL, obsResult.suggestedCategory)
        assertEquals(ObservationSeverity.HIGH, obsResult.suggestedSeverity)
        assertEquals(1, obsResult.keyFindings.size)
        assertTrue(capturedUrls.any { it.contains("gemini-2.5-flash-lite:generateContent") })

        // 3. Streaming executive summary accumulates SSE chunks
        val chunks = mutableListOf<String>()
        val summary = service.generateExecutiveSummary(
            project = SiteProject(projectName = "Tower A", clientName = "Client", visitDate = "Dec 26, 2026"),
            observations = listOf(SiteObservation(title = "Hairline Crack", rawComment = "crack")),
            language = ReportLanguage.ENGLISH,
            onStreamingChunk = { chunks.add(it) }
        )
        assertEquals("Site inspection completed. One structural issue requires follow-up.", summary)
        assertEquals(2, chunks.size)

        // 4. Verify API key was NEVER placed in any URL and always sent via header
        assertTrue(capturedUrls.none { it.contains("PERSONAL_GEMINI_TEST_KEY") })
        assertTrue(capturedHeaders.all { it["x-goog-api-key"] == "PERSONAL_GEMINI_TEST_KEY" })
    }

    @Test
    fun `openai compatible provider handles auth errors and json reformulation cleanly`(): Unit = runBlocking {
        val fakeTransport = object : AiHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse =
                AiHttpResponse(code = 401, body = """{"error":{"message":"Invalid key"}}""")

            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                assertEquals("Bearer USER_OPENAI_KEY", headers["Authorization"])
                return AiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "choices": [{
                            "message": {
                              "content": "{\"suggestedTitle\":\"Unsecured Conduit\",\"professionalComment\":\"Electrical conduit requires mechanical strapping.\",\"recommendedAction\":\"Install galvanized clamps.\",\"suggestedCategory\":\"MEP\",\"suggestedSeverity\":\"MEDIUM\",\"keyFindings\":[\"Missing clamps\"]}"
                            }
                          }]
                        }
                    """.trimIndent()
                )
            }

            override suspend fun postJsonStreamSse(
                url: String,
                headers: Map<String, String>,
                jsonBody: String,
                onDataLine: (String) -> Unit
            ): AiHttpResponse = AiHttpResponse(code = 401, body = """{"error":{"message":"Unauthorized"}}""")
        }

        val config = AiAccountConfig(
            provider = AiProvider.OPENAI_COMPATIBLE,
            apiKey = "USER_OPENAI_KEY",
            modelName = "gpt-4o-mini",
            customBaseUrl = "https://api.openai.com/v1"
        )
        val service = SiteAiService(configProvider = { config }, transport = fakeTransport)

        val testRes = service.testConnection(config)
        assertFalse(testRes.success)
        assertTrue(testRes.message.contains("401"))

        val obs = service.reformulateObservation(
            rawComment = "loose conduit",
            locationZone = "Corridor",
            projectName = "Office B",
            tone = ReformulationTone.CONCISE_PUNCHLIST,
            language = ReportLanguage.ENGLISH,
            photoBitmap = null
        )
        assertEquals("Unsecured Conduit", obs.suggestedTitle)
        assertEquals(ObservationCategory.MEP, obs.suggestedCategory)

        val summaryErr = runCatching {
            service.generateExecutiveSummary(
                project = SiteProject(projectName = "Office B", clientName = "C", visitDate = "Dec 26, 2026"),
                observations = listOf(SiteObservation(title = "Conduit")),
                language = ReportLanguage.ENGLISH,
                onStreamingChunk = {}
            )
        }.exceptionOrNull()
        assertTrue(summaryErr is AiAuthenticationException)
    }

    @Test
    fun `on-device gemini nano works with zero api key and closes cleanly`(): Unit = runBlocking {
        var closedCalled = false
        val fakeNano = object : com.omari.sitereport.data.ai.OnDeviceAiEngine {
            override suspend fun checkAvailability(): com.omari.sitereport.data.ai.OnDeviceAiAvailability =
                com.omari.sitereport.data.ai.OnDeviceAiAvailability.AVAILABLE

            override fun downloadModel(): kotlinx.coroutines.flow.Flow<com.omari.sitereport.data.ai.OnDeviceDownloadProgress> =
                kotlinx.coroutines.flow.flowOf(com.omari.sitereport.data.ai.OnDeviceDownloadProgress.Completed)

            override suspend fun generateText(
                prompt: String,
                temperature: Float,
                maxOutputTokens: Int
            ): String = "Synthèse générée localement par Gemini Nano sans clé API."

            override suspend fun generateWithOptionalImage(
                prompt: String,
                bitmap: android.graphics.Bitmap?,
                temperature: Float,
                maxOutputTokens: Int
            ): String =
                """{"suggestedTitle":"Fissure sur poutre","professionalComment":"Une microfissure a été constatée sur la poutre principale en zone Nord.","recommendedAction":"Assurer le suivi et reboucher selon préconisation structure.","suggestedCategory":"STRUCTURAL","suggestedSeverity":"HIGH","keyFindings":["Microfissure poutre"]}"""

            override fun close() {
                closedCalled = true
            }
        }

        val service = SiteAiService(
            configProvider = { AiAccountConfig() }, // Zero API key configured
            onDeviceEngine = fakeNano
        )
        assertEquals(
            com.omari.sitereport.data.ai.OnDeviceAiAvailability.AVAILABLE,
            service.checkOnDeviceAiAvailability()
        )

        val reformulated = service.reformulateObservation(
            rawComment = "petite fissure poutre nord",
            locationZone = "Zone Nord",
            projectName = "Résidence Atlas",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.FRENCH,
            photoBitmap = null
        )
        assertEquals("Fissure sur poutre", reformulated.suggestedTitle)
        assertEquals(ObservationCategory.STRUCTURAL, reformulated.suggestedCategory)
        assertEquals(ObservationSeverity.HIGH, reformulated.suggestedSeverity)

        val summary = service.generateExecutiveSummary(
            project = SiteProject(projectName = "Résidence Atlas", clientName = "Client", visitDate = "2026-12-26"),
            observations = listOf(SiteObservation(title = "Fissure")),
            language = ReportLanguage.FRENCH,
            onStreamingChunk = {}
        )
        assertTrue(summary.contains("Gemini Nano"))

        service.close()
        assertTrue("Expected SiteAiService.close() to release OnDeviceAiEngine", closedCalled)
    }

    @Test
    fun `executive summary falls back to offline dynamic template when neither nano nor api key is configured`(): Unit = runBlocking {
        val unavailableNano = object : com.omari.sitereport.data.ai.OnDeviceAiEngine {
            override suspend fun checkAvailability() = com.omari.sitereport.data.ai.OnDeviceAiAvailability.UNAVAILABLE
            override fun downloadModel() = kotlinx.coroutines.flow.flowOf(
                com.omari.sitereport.data.ai.OnDeviceDownloadProgress.Failed("Unavailable")
            )
            override suspend fun generateText(prompt: String, temperature: Float, maxOutputTokens: Int): String = ""
            override suspend fun generateWithOptionalImage(
                prompt: String,
                bitmap: android.graphics.Bitmap?,
                temperature: Float,
                maxOutputTokens: Int
            ): String = ""
            override fun close() = Unit
        }
        val service = SiteAiService(
            configProvider = { AiAccountConfig() },
            onDeviceEngine = unavailableNano
        )

        val summaryFr = service.generateExecutiveSummary(
            project = SiteProject(projectName = "Chantier Nord", clientName = "Maître d'Ouvrage", visitDate = "2026-12-26"),
            observations = listOf(
                SiteObservation(
                    title = "Garde-corps manquant",
                    severity = ObservationSeverity.CRITICAL.name,
                    visaStatus = com.omari.sitereport.data.model.ObservationVisaStatus.RF.name,
                    locationZone = "R+2",
                    assignedTo = "Entreprise Métal"
                )
            ),
            language = ReportLanguage.FRENCH,
            onStreamingChunk = {}
        )
        assertTrue(summaryFr.contains("Chantier Nord"))
        assertTrue(summaryFr.contains("RF"))
        assertTrue(summaryFr.contains("Entreprise Métal"))
    }

    @Test
    fun `site ai service supports Moroccan Darija and Arabic speech input reformulated into French or Arabic`(): Unit = runBlocking {
        val capturedBodies = mutableListOf<String>()
        val fakeTransport = object : AiHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse =
                AiHttpResponse(code = 200, body = "{}")

            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                capturedBodies.add(jsonBody)
                return AiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "candidates": [{
                            "content": {
                              "parts": [{
                                "text": "{\"suggestedTitle\":\"تثبيت غير مطابق لكابلات التيار القوي CFO\",\"professionalComment\":\"لوحظ عدم تثبيت مسارات كابلات التيار القوي (CFO) بشكل مطابق للمعايير التقنية في الطابق تحت الأرضي.\",\"recommendedAction\":\"إعادة تثبيت حوامل الكابلات ومراجعة مطابقة نظام الكشف عن الحريق SSI.\",\"suggestedCategory\":\"MEP\",\"suggestedSeverity\":\"HIGH\",\"keyFindings\":[\"مسار كابلات CFO غير مثبت\"]}"
                              }]
                            }
                          }]
                        }
                    """.trimIndent()
                )
            }

            override suspend fun postJsonStreamSse(
                url: String,
                headers: Map<String, String>,
                jsonBody: String,
                onDataLine: (String) -> Unit
            ): AiHttpResponse = AiHttpResponse(code = 200, body = "")
        }

        val config = AiAccountConfig(
            provider = AiProvider.GEMINI,
            apiKey = "TEST_DARIJA_KEY",
            modelName = "gemini-2.5-flash"
        )
        val service = SiteAiService(configProvider = { config }, transport = fakeTransport)

        val result = service.reformulateObservation(
            rawComment = "كاين مشكل ف الكابلاج ديال CFO و SSI ف sous-sol ما مفيكسيش مزيان",
            locationZone = "Sous-sol",
            projectName = "Tour Casablanca",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.ARABIC,
            photoBitmap = null
        )

        assertTrue(result.suggestedTitle.contains("CFO"))
        assertEquals(ObservationCategory.MEP, result.suggestedCategory)
        assertEquals(ObservationSeverity.HIGH, result.suggestedSeverity)
        assertTrue(
            "Prompt must instruct model to understand Moroccan Darija",
            capturedBodies.first().contains("Moroccan Darija")
        )
        assertTrue(
            "Prompt must instruct model to write formal Modern Standard Arabic",
            capturedBodies.first().contains("Modern Standard Arabic")
        )
    }

    @Test
    fun `gemini service auto-recovers on 404 model not found, filters non-text models, and detects HTTP 400 invalid key`(): Unit = runBlocking {
        // 1. Verify API key whitespace stripping and forgiving model ID normalization
        assertEquals("AIzaSyTestKey123", AiEndpointValidator.sanitizeApiKey("  AIzaSyTest\nKey123  "))
        assertEquals("gemini-2.5-flash", AiEndpointValidator.sanitizeModelId("Gemini 2.5 Flash", "gemini-2.5-flash"))
        assertEquals("gemini-2.0-flash", AiEndpointValidator.sanitizeModelId("models/gemini-2.0-flash", "gemini-2.5-flash"))

        // 2. Simulate an account where older/default models return 404 and only gemini-3-flash-preview works
        var autoResolvedModel: String? = null
        val fakeTransport = object : AiHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>): AiHttpResponse {
                return AiHttpResponse(
                    code = 200,
                    body = """
                        {
                          "models": [
                            {"name": "models/gemini-2.5-flash-image-preview", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-2.5-flash-preview-tts", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-2.5-flash-native-audio-dialog", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/gemini-3-flash-preview", "supportedGenerationMethods": ["generateContent"]},
                            {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]}
                          ]
                        }
                    """.trimIndent()
                )
            }

            override suspend fun postJson(
                url: String,
                headers: Map<String, String>,
                jsonBody: String
            ): AiHttpResponse {
                return if (url.contains("gemini-3-flash-preview:generateContent")) {
                    AiHttpResponse(
                        code = 200,
                        body = """
                            {
                              "candidates": [{
                                "content": {
                                  "parts": [{
                                    "text": "{\"suggestedTitle\":\"Câblage CFO non conforme\",\"professionalComment\":\"Le cheminement CFO doit être repris.\",\"recommendedAction\":\"Fixer le chemin de câbles CFO.\",\"suggestedCategory\":\"MEP\",\"suggestedSeverity\":\"MEDIUM\",\"keyFindings\":[\"CFO\"]}"
                                  }]
                                }
                              }]
                            }
                        """.trimIndent()
                    )
                } else {
                    AiHttpResponse(
                        code = 404,
                        body = """{"error":{"message":"models/unknown is not found for API version v1beta"}}"""
                    )
                }
            }

            override suspend fun postJsonStreamSse(
                url: String,
                headers: Map<String, String>,
                jsonBody: String,
                onDataLine: (String) -> Unit
            ): AiHttpResponse = AiHttpResponse(code = 200, body = "")
        }

        val config = AiAccountConfig(
            provider = AiProvider.GEMINI,
            apiKey = "  AIzaSyMyKey\n",
            modelName = "gemini-deprecated-model"
        )
        val service = SiteAiService(
            configProvider = { config },
            transport = fakeTransport,
            onModelAutoResolved = { autoResolvedModel = it }
        )

        // Connection test must filter out image/tts/native-audio models and pick gemini-3-flash-preview
        val testRes = service.testConnection(config)
        assertTrue(testRes.success)
        assertEquals(listOf("gemini-3-flash-preview"), testRes.availableModels)
        assertEquals("gemini-3-flash-preview", testRes.recommendedModel)

        // Reformulation must recover from 404 by auto-discovering gemini-3-flash-preview and invoking onModelAutoResolved
        val obs = service.reformulateObservation(
            rawComment = "probleme cfo",
            locationZone = "RDC",
            projectName = "Projet X",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.FRENCH,
            photoBitmap = null
        )
        assertEquals("Câblage CFO non conforme", obs.suggestedTitle)
        assertEquals("gemini-3-flash-preview", autoResolvedModel)

        // 3. Verify HTTP 400 "API key not valid" maps to AiAuthenticationException
        val badKeyTransport = object : AiHttpTransport {
            override suspend fun get(url: String, headers: Map<String, String>) =
                AiHttpResponse(400, """{"error":{"message":"API key not valid. Please pass a valid API key."}}""")
            override suspend fun postJson(url: String, headers: Map<String, String>, jsonBody: String) =
                AiHttpResponse(400, """{"error":{"message":"API key not valid. Please pass a valid API key."}}""")
            override suspend fun postJsonStreamSse(
                url: String,
                headers: Map<String, String>,
                jsonBody: String,
                onDataLine: (String) -> Unit
            ) = AiHttpResponse(400, """{"error":{"message":"API key not valid. Please pass a valid API key."}}""")
        }
        val badKeyService = SiteAiService(configProvider = { config }, transport = badKeyTransport)
        val badKeyErr = runCatching {
            badKeyService.reformulateObservation(
                rawComment = "test",
                locationZone = "RDC",
                projectName = "P",
                tone = ReformulationTone.FORMAL_ENGINEERING,
                language = ReportLanguage.ENGLISH,
                photoBitmap = null
            )
        }.exceptionOrNull()
        assertTrue("Expected HTTP 400 invalid API key to map to AiAuthenticationException, got $badKeyErr", badKeyErr is AiAuthenticationException)
    }

    @Test
    fun `firebase ai logic engine powers observation, voice memo, and executive summary without any API key`(): Unit = runBlocking {
        val fakeFirebaseEngine = object : com.omari.sitereport.data.ai.FirebaseAiEngine {
            override suspend fun generateObservationJson(
                systemInstructionText: String,
                promptText: String,
                photoBitmap: android.graphics.Bitmap?
            ): String =
                """{"suggestedTitle":"Non-conformité câblage CFO","professionalComment":"Les chemins de câbles CFO en sous-sol ne sont pas fixés conformément aux règles de l'art.","recommendedAction":"Reprendre le supportage CFO et vérifier la continuité de masse.","suggestedCategory":"MEP","suggestedSeverity":"HIGH","keyFindings":["Supportage CFO incomplet"]}"""

            override suspend fun generateVoiceMemoJson(
                systemInstructionText: String,
                promptText: String,
                audioBytes: ByteArray,
                mimeType: String,
                photoBitmap: android.graphics.Bitmap?
            ): String =
                """{"transcribedSpeech":"كاين مشكل ف الكابلاج ديال SSI","suggestedTitle":"Défaut raccordement SSI","professionalComment":"Anomalie relevée sur le câblage du Système de Sécurité Incendie (SSI).","recommendedAction":"Contrôler le câblage SSI et procéder aux essais fonctionnels.","suggestedCategory":"SAFETY","suggestedSeverity":"CRITICAL"}"""

            override suspend fun streamExecutiveSummary(
                systemInstructionText: String,
                promptText: String,
                onStreamingChunk: (String) -> Unit
            ): String {
                val summary = "Visite de chantier effectuée avec un point prioritaire sur le lot CFO/SSI."
                onStreamingChunk(summary)
                return summary
            }
        }

        // Zero API key configured — Firebase AI Logic handles everything via App Check
        val service = SiteAiService(
            configProvider = { AiAccountConfig() },
            firebaseAiEngine = fakeFirebaseEngine
        )
        assertTrue(service.isConfigured())

        val obs = service.reformulateObservation(
            rawComment = "cablage cfo ma mfixich f sous sol",
            locationZone = "Sous-sol",
            projectName = "Tour Atlas",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.FRENCH,
            photoBitmap = null
        )
        assertEquals("Non-conformité câblage CFO", obs.suggestedTitle)
        assertEquals(ObservationCategory.MEP, obs.suggestedCategory)
        assertEquals(ObservationSeverity.HIGH, obs.suggestedSeverity)

        val memo = service.transcribeAndReformulateVoiceMemo(
            audioBytes = byteArrayOf(1, 2, 3, 4),
            mimeType = "audio/mp4",
            existingNotes = "",
            locationZone = "RDC",
            projectName = "Tour Atlas",
            tone = ReformulationTone.FORMAL_ENGINEERING,
            language = ReportLanguage.FRENCH,
            photoBitmap = null
        )
        assertTrue(memo.transcribedSpeech.contains("SSI"))
        assertEquals("Défaut raccordement SSI", memo.suggestedTitle)
        assertEquals(ObservationSeverity.CRITICAL, memo.suggestedSeverity)

        val chunks = mutableListOf<String>()
        val summary = service.generateExecutiveSummary(
            project = SiteProject(projectName = "Tour Atlas", clientName = "Client", visitDate = "2026-12-26"),
            observations = listOf(SiteObservation(title = "Défaut SSI")),
            language = ReportLanguage.FRENCH,
            onStreamingChunk = { chunks.add(it) }
        )
        assertTrue(summary.contains("CFO/SSI"))
        assertEquals(1, chunks.size)
    }
}
