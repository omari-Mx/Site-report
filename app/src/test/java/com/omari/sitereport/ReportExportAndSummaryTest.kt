package com.omari.sitereport

import android.content.Context
import android.graphics.Bitmap
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.omari.sitereport.data.ai.AiAccountConfig
import com.omari.sitereport.data.ai.AiAccountStore
import com.omari.sitereport.data.ai.DynamicExecutiveSummaryGenerator
import com.omari.sitereport.data.ai.OnDeviceAiAvailability
import com.omari.sitereport.data.ai.OnDeviceAiEngine
import com.omari.sitereport.data.ai.OnDeviceDownloadProgress
import com.omari.sitereport.data.ai.SiteAiService
import com.omari.sitereport.data.local.ReportPreferencesStore
import com.omari.sitereport.data.local.SiteReportDatabase
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.data.repository.SiteReportRepository
import com.omari.sitereport.pdf.ReportStatusChartRenderer
import com.omari.sitereport.pdf.SiteReportDocxExporter
import com.omari.sitereport.pdf.SiteReportPdfExporter
import com.omari.sitereport.ui.viewmodel.SiteReportViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.os.Looper
import com.omari.sitereport.pdf.ReportLocalizedStrings
import org.robolectric.Shadows
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReportExportAndSummaryTest {

    private lateinit var context: Context
    private lateinit var db: SiteReportDatabase
    private lateinit var repository: SiteReportRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SiteReportDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SiteReportRepository(db.siteReportDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `dynamic executive summary accurately counts severities, visa statuses, zones, general lot, and contractors in FR and EN`() {
        val project = SiteProject(
            projectName = "Résidence Les Oliviers",
            clientName = "SCI Horizon",
            visitDate = "2026-12-26",
            visitNumber = 3,
            visitTitle = "Visit #3"
        )
        val observations = listOf(
            SiteObservation(
                id = "o1",
                title = "Absence de garde-corps sur passerelle technique",
                locationZone = "R+3 Nord",
                category = ObservationCategory.GENERAL.name,
                subject = "", // Must count as GENERAL / GÉNÉRAL
                severity = ObservationSeverity.CRITICAL.name,
                visaStatus = ObservationVisaStatus.RF.name,
                resolutionStatus = ResolutionStatus.OPEN.name,
                assignedTo = "Entreprise Alpha"
            ),
            SiteObservation(
                id = "o2",
                title = "Reprise d'étanchéité acrotère",
                locationZone = "Toiture Terrasse",
                category = ObservationCategory.MEP.name,
                subject = "PLOMBERIE",
                severity = ObservationSeverity.HIGH.name,
                visaStatus = ObservationVisaStatus.VO.name,
                resolutionStatus = ResolutionStatus.IN_PROGRESS.name,
                assignedTo = "Fluides Beta"
            ),
            SiteObservation(
                id = "o3",
                title = "Réception peinture hall",
                locationZone = "RDC Hall",
                category = ObservationCategory.FINISHING.name,
                subject = "",
                severity = ObservationSeverity.LOW.name,
                visaStatus = ObservationVisaStatus.VSO.name,
                resolutionStatus = ResolutionStatus.RESOLVED.name,
                assignedTo = ""
            )
        )

        val frSummary = DynamicExecutiveSummaryGenerator.generate(project, observations, ReportLanguage.FRENCH)
        assertTrue(frSummary.contains("Visite n°3"))
        assertTrue(frSummary.contains("3 observations"))
        assertTrue(frSummary.contains("1 critique"))
        assertTrue(frSummary.contains("1 élevée"))
        assertTrue(frSummary.contains("VSO 1"))
        assertTrue(frSummary.contains("VO 1"))
        assertTrue(frSummary.contains("RF 1"))
        assertTrue(frSummary.contains("GÉNÉRAL"))
        assertTrue(frSummary.contains("PLOMBERIE"))
        assertTrue(frSummary.contains("R+3 Nord"))
        assertTrue(frSummary.contains("Entreprise Alpha"))

        val enSummary = DynamicExecutiveSummaryGenerator.generate(project, observations, ReportLanguage.ENGLISH)
        assertTrue(enSummary.contains("Visit #3"))
        assertTrue(enSummary.contains("3 observations"))
        assertTrue(enSummary.contains("1 Critical"))
        assertTrue(enSummary.contains("1 High"))
        assertTrue(enSummary.contains("VSO 1"))
        assertTrue(enSummary.contains("VO 1"))
        assertTrue(enSummary.contains("RF 1"))
        assertTrue(enSummary.contains("GENERAL"))
        assertTrue(enSummary.contains("PLOMBERIE"))
        assertTrue(enSummary.contains("Entreprise Alpha"))
    }

    @Test
    fun `subject summary line always counts GENERAL category observations`() {
        val observations = listOf(
            SiteObservation(id = "1", title = "Obs 1", category = ObservationCategory.GENERAL.name, subject = ""),
            SiteObservation(id = "2", title = "Obs 2", category = ObservationCategory.GENERAL.name, subject = ""),
            SiteObservation(id = "3", title = "Obs 3", category = ObservationCategory.MEP.name, subject = "CVC")
        )

        val frLine = ReportStatusChartRenderer.formatSubjectSummaryLine(observations, ReportLanguage.FRENCH)
        assertTrue("Expected French summary line to count GÉNÉRAL: $frLine", frLine.contains("GÉNÉRAL: 2"))
        assertTrue("Expected French summary line to count CVC: $frLine", frLine.contains("CVC: 1"))

        val enLine = ReportStatusChartRenderer.formatSubjectSummaryLine(observations, ReportLanguage.ENGLISH)
        assertTrue("Expected English summary line to count GENERAL: $enLine", enLine.contains("GENERAL: 2"))
        assertTrue("Expected English summary line to count CVC: $enLine", enLine.contains("CVC: 1"))
    }

    @Test
    fun `docx export is strictly French or strictly English, includes GENERAL subject, wraps long titles, and shows em-dash for empty metadata`(): Unit = runBlocking {
        val longTitle = "Fissuration longitudinale importante sur la poutre de reprise en béton armé au droit de la file B4 nécessitant un sondage complémentaire"
        val project = SiteProject(
            id = "p_lang",
            projectName = "Centre Culturel",
            projectCode = "", // Empty -> must render "—"
            clientName = "Ville de Lyon",
            visitDate = "2026-12-26",
            visitNumber = 2,
            visitTitle = "Visit #2",
            executiveSummary = "" // Blank -> must auto-populate dynamically
        )
        val observations = listOf(
            SiteObservation(
                id = "o1",
                projectId = "p_lang",
                title = longTitle,
                locationZone = "Zone B4",
                category = ObservationCategory.GENERAL.name,
                subject = "", // Must populate GENERAL / GÉNÉRAL in Action Register
                severity = ObservationSeverity.HIGH.name,
                visaStatus = ObservationVisaStatus.VO.name,
                assignedTo = "", // Empty -> must render "—"
                dueDate = "" // Empty -> must render "—"
            )
        )
        val company = CompanyProfile(companyName = "Omari Ingénierie", inspectorName = "Y. Omari")

        // 1. French DOCX export
        val frReport = SiteReportDocxExporter.generateReportDocx(
            context = context,
            project = project,
            observations = observations,
            companyProfile = company,
            language = ReportLanguage.FRENCH
        )
        val frXml = ZipFile(frReport.file).use { zip ->
            zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().use { it.readText() }
        }
        assertTrue(frXml.contains("COMPTE RENDU DE VISITE DE CHANTIER"))
        assertTrue(frXml.contains("REGISTRE DES ACTIONS ET SYNTHÈSE DES STATUTS"))
        assertTrue(frXml.contains("SYNTHÈSE DE LA VISITE"))
        assertTrue(frXml.contains("GÉNÉRAL"))
        assertTrue("Long observation title must not be truncated", frXml.contains(longTitle))
        assertTrue("Empty metadata must display em-dash", frXml.contains("—"))
        assertFalse("French report must not contain English section headers", frXml.contains("ACTION REGISTER &amp; STATUS SUMMARY"))
        assertFalse("French report must not contain English executive summary header", frXml.contains("EXECUTIVE SUMMARY"))
        frReport.file.delete()

        // 2. English DOCX export
        val enReport = SiteReportDocxExporter.generateReportDocx(
            context = context,
            project = project,
            observations = observations,
            companyProfile = company,
            language = ReportLanguage.ENGLISH
        )
        val enXml = ZipFile(enReport.file).use { zip ->
            zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().use { it.readText() }
        }
        assertTrue(enXml.contains("SITE VISIT INSPECTION REPORT"))
        assertTrue(enXml.contains("ACTION REGISTER &amp; STATUS SUMMARY"))
        assertTrue(enXml.contains("EXECUTIVE SUMMARY"))
        assertTrue(enXml.contains("GENERAL"))
        assertTrue("Long observation title must not be truncated", enXml.contains(longTitle))
        assertFalse("English report must not contain French chart header", enXml.contains("DIAGRAMME DES STATUTS"))
        assertFalse("English report must not contain French subjects prefix", enXml.contains("Sujets / Lots :"))
        enReport.file.delete()

        // 3. Arabic DOCX export (RTL OOXML + CFO/CFA/SSI + عام)
        val arProject = SiteProject(
            id = "p_ar",
            projectName = "إقامة الياسمين",
            projectCode = "",
            clientName = "شركة العمران",
            visitDate = "2026-12-26",
            visitNumber = 4,
            visitTitle = "Visit #4",
            executiveSummary = ""
        )
        val arObservations = listOf(
            SiteObservation(
                id = "ar_1",
                projectId = "p_ar",
                title = "عدم مطابقة لوحة التوزيع الكهربائية الرئيسية",
                locationZone = "الطابق السفلي",
                category = ObservationCategory.MEP.name,
                subject = "CFO, CFA, SSI",
                severity = ObservationSeverity.CRITICAL.name,
                visaStatus = ObservationVisaStatus.RF.name,
                assignedTo = "مقاولة الكهرباء والأمن"
            ),
            SiteObservation(
                id = "ar_2",
                projectId = "p_ar",
                title = "ملاحظة عامة حول نظافة الورش",
                locationZone = "الطابق الأرضي",
                category = ObservationCategory.GENERAL.name,
                subject = "",
                severity = ObservationSeverity.LOW.name,
                visaStatus = ObservationVisaStatus.VSO.name,
                assignedTo = ""
            )
        )
        val arCompany = CompanyProfile(companyName = "مكتب عمري للهندسة", inspectorName = "ي. عمري")
        val arReport = SiteReportDocxExporter.generateReportDocx(
            context = context,
            project = arProject,
            observations = arObservations,
            companyProfile = arCompany,
            language = ReportLanguage.ARABIC
        )
        val arXml = ZipFile(arReport.file).use { zip ->
            zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().use { it.readText() }
        }
        assertTrue("Expected Arabic report title", arXml.contains("تقرير زيارة ميدانية للمشروع"))
        assertTrue("Expected Arabic action table heading", arXml.contains("سجل الإجراءات وملخص الحالات"))
        assertTrue("Expected Arabic executive summary heading", arXml.contains("الملخص التنفيذي للزيارة"))
        assertTrue("Expected OOXML RTL paragraph directive", arXml.contains("<w:bidi/>"))
        assertTrue("Expected OOXML RTL run directive", arXml.contains("<w:rtl/>"))
        assertTrue("Expected OOXML RTL table directive", arXml.contains("<w:bidiVisual/>"))
        assertTrue("Expected CFO/CFA/SSI in Action Register", arXml.contains("CFO") && arXml.contains("CFA") && arXml.contains("SSI"))
        assertTrue("Expected em-dash for empty metadata", arXml.contains("—"))
        assertFalse("Arabic report must not contain English header", arXml.contains("SITE VISIT INSPECTION REPORT"))
        assertFalse("Arabic report must not contain French header", arXml.contains("COMPTE RENDU DE VISITE DE CHANTIER"))
        arReport.file.delete()

        // 4. Verify PDF localized strings & subject/metadata helpers shared with SiteReportPdfExporter
        val frStrings = ReportLocalizedStrings.of(ReportLanguage.FRENCH)
        val enStrings = ReportLocalizedStrings.of(ReportLanguage.ENGLISH)
        val arStrings = ReportLocalizedStrings.of(ReportLanguage.ARABIC)
        assertEquals("COMPTE RENDU DE VISITE DE CHANTIER", frStrings.reportHeaderPrefix)
        assertEquals("SITE VISIT INSPECTION REPORT", enStrings.reportHeaderPrefix)
        assertEquals("تقرير زيارة ميدانية للمشروع", arStrings.reportHeaderPrefix)
        assertEquals("GÉNÉRAL", ReportLocalizedStrings.resolveEffectiveSubjectDisplay(observations.first(), ReportLanguage.FRENCH))
        assertEquals("GENERAL", ReportLocalizedStrings.resolveEffectiveSubjectDisplay(observations.first(), ReportLanguage.ENGLISH))
        assertEquals("عام", ReportLocalizedStrings.resolveEffectiveSubjectDisplay(observations.first(), ReportLanguage.ARABIC))
        assertEquals("—", ReportLocalizedStrings.valueOrDash(""))
        assertEquals("—", ReportLocalizedStrings.valueOrDash("   "))
        assertEquals("Zone B4", ReportLocalizedStrings.valueOrDash("Zone B4"))
    }

    @Test
    fun `viewmodel auto-refreshes executive summary on observation add edit delete and closes ai service on clear`(): Unit = runBlocking {
        var engineClosed = false
        val fakeEngine = object : OnDeviceAiEngine {
            override suspend fun checkAvailability() = OnDeviceAiAvailability.UNAVAILABLE
            override fun downloadModel(): Flow<OnDeviceDownloadProgress> =
                flowOf(OnDeviceDownloadProgress.Failed("Unavailable"))
            override suspend fun generateText(prompt: String, temperature: Float, maxOutputTokens: Int): String = ""
            override suspend fun generateWithOptionalImage(
                prompt: String,
                bitmap: Bitmap?,
                temperature: Float,
                maxOutputTokens: Int
            ): String = ""
            override fun close() {
                engineClosed = true
            }
        }
        val aiStore = AiAccountStore(context).apply { clearConfig() }
        val prefs = ReportPreferencesStore(context).apply { saveReportLanguage(ReportLanguage.ENGLISH) }
        val aiService = SiteAiService(configProvider = { aiStore.currentConfig() }, onDeviceEngine = fakeEngine)
        val viewModel = SiteReportViewModel(
            repository = repository,
            aiAccountStore = aiStore,
            aiService = aiService,
            reportPreferencesStore = prefs
        )

        val projectId = repository.createProject(
            SiteProject(
                projectName = "Office Tower",
                clientName = "Client X",
                visitDate = "Dec 26, 2026"
            )
        ).getOrThrow()

        suspend fun awaitSummaryMatching(predicate: (String) -> Boolean): String {
            var latest = ""
            repeat(40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                delay(25)
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                latest = repository.getProjectAndObservationsOnce(projectId)?.first?.executiveSummary.orEmpty()
                if (predicate(latest)) return latest
            }
            return latest
        }

        // Add observation -> executive summary must auto-populate with 1 observation
        viewModel.saveObservation(
            projectId = projectId,
            observation = SiteObservation(
                id = "obs_auto_1",
                title = "Broken glazing",
                severity = ObservationSeverity.CRITICAL.name,
                visaStatus = ObservationVisaStatus.RF.name
            ),
            currentCount = 0L
        )
        val afterAdd = awaitSummaryMatching { it.contains("1 observation") && it.contains("1 Critical") }
        assertTrue("Summary should reflect 1 observation and 1 Critical: $afterAdd", afterAdd.contains("1 observation") && afterAdd.contains("1 Critical"))

        // Edit observation to LOW / VSO -> executive summary must refresh immediately (never stale)
        viewModel.saveObservation(
            projectId = projectId,
            observation = SiteObservation(
                id = "obs_auto_1",
                title = "Glazing replaced",
                severity = ObservationSeverity.LOW.name,
                visaStatus = ObservationVisaStatus.VSO.name
            ),
            currentCount = 1L
        )
        val afterEdit = awaitSummaryMatching { !it.contains("1 Critical") && it.contains("VSO 1") }
        assertFalse("Summary must not contain stale Critical count after edit: $afterEdit", afterEdit.contains("1 Critical"))
        assertTrue("Summary must contain updated VSO 1: $afterEdit", afterEdit.contains("VSO 1"))

        // Delete observation -> executive summary must reflect 0 observations
        viewModel.deleteObservation(projectId = projectId, observationId = "obs_auto_1", currentCount = 1L)
        val afterDelete = awaitSummaryMatching { it.contains("No observations") }
        assertTrue("Summary must reflect zero observations after delete: $afterDelete", afterDelete.contains("No observations"))

        // Invoke protected onCleared via reflection to verify aiService.close() is called
        val onClearedMethod = androidx.lifecycle.ViewModel::class.java.getDeclaredMethod("onCleared")
        onClearedMethod.isAccessible = true
        onClearedMethod.invoke(viewModel)
        assertNotNull(onClearedMethod)
        assertTrue("Expected ViewModel.onCleared() to call aiService.close()", engineClosed)
    }

    @Test
    fun `technical lot presets include CFO CFA SSI and Arabic report generates RTL docx and summary`(): Unit = runBlocking {
        // 1. Verify CFO, CFA, SSI technical lot presets & Darija/Arabic dictation options
        assertTrue(com.omari.sitereport.data.model.TECHNICAL_SUBJECT_PRESETS.any { it.code == "CFO" })
        assertTrue(com.omari.sitereport.data.model.TECHNICAL_SUBJECT_PRESETS.any { it.code == "CFA" })
        assertTrue(com.omari.sitereport.data.model.TECHNICAL_SUBJECT_PRESETS.any { it.code == "SSI" })
        assertEquals("ar-MA", com.omari.sitereport.data.model.DictationLanguage.DARIJA.languageTag)
        assertEquals("ar-SA", com.omari.sitereport.data.model.DictationLanguage.ARABIC.languageTag)
        assertEquals(
            com.omari.sitereport.data.model.DictationLanguage.DARIJA,
            com.omari.sitereport.data.model.DictationLanguage.defaultForReportLanguage(ReportLanguage.ARABIC)
        )
        assertTrue(ReportLanguage.ARABIC.isRtl)
        assertFalse(ReportLanguage.FRENCH.isRtl)
        assertFalse(ReportLanguage.ENGLISH.isRtl)

        val project = SiteProject(
            id = "p_ar",
            projectName = "إقامة الياسمين",
            projectCode = "",
            clientName = "شركة العمران",
            visitDate = "2026-12-26",
            visitNumber = 4,
            visitTitle = "Visit #4",
            executiveSummary = ""
        )
        val observations = listOf(
            SiteObservation(
                id = "ar_1",
                projectId = "p_ar",
                title = "عدم مطابقة لوحة التوزيع الكهربائية الرئيسية",
                locationZone = "الطابق السفلي",
                category = ObservationCategory.MEP.name,
                subject = "CFO, CFA, SSI",
                severity = ObservationSeverity.CRITICAL.name,
                visaStatus = ObservationVisaStatus.RF.name,
                assignedTo = "مقاولة الكهرباء والأمن"
            ),
            SiteObservation(
                id = "ar_2",
                projectId = "p_ar",
                title = "ملاحظة عامة حول نظافة الورش",
                locationZone = "الطابق الأرضي",
                category = ObservationCategory.GENERAL.name,
                subject = "",
                severity = ObservationSeverity.LOW.name,
                visaStatus = ObservationVisaStatus.VSO.name,
                assignedTo = ""
            )
        )

        // 2. Verify Arabic dynamic executive summary
        val arSummary = DynamicExecutiveSummaryGenerator.generate(project, observations, ReportLanguage.ARABIC)
        assertTrue("Expected Arabic visit label in summary: $arSummary", arSummary.contains("الزيارة رقم 4"))
        assertTrue("Expected CFO lot in summary: $arSummary", arSummary.contains("CFO"))
        assertTrue("Expected CFA lot in summary: $arSummary", arSummary.contains("CFA"))
        assertTrue("Expected SSI lot in summary: $arSummary", arSummary.contains("SSI"))
        assertTrue("Expected general Arabic lot in summary: $arSummary", arSummary.contains("عام"))
        assertTrue("Expected contractor name in summary: $arSummary", arSummary.contains("مقاولة الكهرباء والأمن"))

        // 3. Verify subject summary line counts CFO, CFA, SSI, and عام
        val arSubjectLine = ReportStatusChartRenderer.formatSubjectSummaryLine(observations, ReportLanguage.ARABIC)
        assertTrue(arSubjectLine.contains("CFO: 1"))
        assertTrue(arSubjectLine.contains("CFA: 1"))
        assertTrue(arSubjectLine.contains("SSI: 1"))
        assertTrue(arSubjectLine.contains("عام: 1"))
    }
}
