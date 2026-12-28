package com.omari.sitereport

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.omari.sitereport.data.backup.LocalBackupManager
import com.omari.sitereport.data.local.SiteReportDatabase
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.data.repository.SiteReportRepository
import com.omari.sitereport.pdf.PdfInternalLink
import com.omari.sitereport.pdf.PdfInternalLinkInjector
import kotlinx.coroutines.flow.first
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalStorageAndBackupTest {

    private lateinit var context: Context
    private lateinit var database: SiteReportDatabase
    private lateinit var repository: SiteReportRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SiteReportDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SiteReportRepository(database.siteReportDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `local repository persists projects observations and company profile without login`() = runBlocking {
        val profileResult = repository.saveCompanyProfile(
            CompanyProfile(
                companyName = "Atlas Engineering",
                inspectorName = "Samir K.",
                brandColorHex = "#1E3A5F"
            )
        )
        assertTrue(profileResult.isSuccess)
        val savedProfile = repository.observeCompanyProfile().first()
        assertEquals("Atlas Engineering", savedProfile?.companyName)

        val projectId = repository.createProject(
            SiteProject(
                projectName = "North Wing Inspection",
                clientName = "Metro Holdings",
                visitDate = "Dec 22, 2026"
            )
        ).getOrThrow()

        val obsId = repository.saveObservation(
            projectId = projectId,
            observation = SiteObservation(
                title = "Exposed conduit in corridor",
                locationZone = "Level 2",
                rawComment = "Conduit needs proper strapping."
            ),
            currentObservationCount = 0L
        ).getOrThrow()

        repository.updateObservationVisaStatus(projectId, obsId, ObservationVisaStatus.RF).getOrThrow()

        val projects = repository.observeProjects().first()
        assertEquals(1, projects.size)
        assertEquals(1L, projects.first().observationCount)

        val observations = repository.observeObservations(projectId).first()
        assertEquals(1, observations.size)
        assertEquals(ObservationVisaStatus.RF, observations.first().parsedVisaStatus)
    }

    @Test
    fun `visits inherit shared data from master project and sync on master update`() = runBlocking {
        val masterId = repository.saveMasterProject(
            project = MasterProject(
                name = "Tour Horizon",
                projectCode = "PRJ-402",
                clientName = "Groupe Immobilier Nord",
                siteAddress = "14 Avenue Victor Hugo",
                defaultInspectorName = "Claire Moreau"
            ),
            intervenants = listOf(
                ProjectIntervenant(name = "Marc Dupont", roleOrLot = "Électricité", company = "VoltPro"),
                ProjectIntervenant(name = "Sonia Benali", roleOrLot = "Bureau de Contrôle", company = "Veritas")
            )
        ).getOrThrow()

        val savedIntervenants = repository.observeIntervenantsForProject(masterId).first()
        assertEquals(2, savedIntervenants.size)

        val visit1Id = repository.createProject(
            SiteProject(
                masterProjectId = masterId,
                visitDate = "Dec 10, 2026",
                attendeeIntervenantIds = listOf(savedIntervenants.first().id)
            )
        ).getOrThrow()

        val visit2Id = repository.createProject(
            SiteProject(
                masterProjectId = masterId,
                visitDate = "Dec 17, 2026",
                attendeeIntervenantIds = savedIntervenants.map { it.id }
            )
        ).getOrThrow()

        val initialVisits = repository.observeProjects().first().associateBy { it.id }
        assertEquals(1, initialVisits[visit1Id]?.visitNumber)
        assertEquals(2, initialVisits[visit2Id]?.visitNumber)
        assertEquals("Tour Horizon", initialVisits[visit1Id]?.projectName)
        assertEquals("Groupe Immobilier Nord", initialVisits[visit2Id]?.clientName)
        assertEquals("Claire Moreau", initialVisits[visit1Id]?.inspectorName)

        // Update MasterProject shared client & site address and verify sync to child visits
        val existingMaster = repository.observeMasterProjects().first().first { it.id == masterId }
        repository.saveMasterProject(
            project = existingMaster.copy(
                name = "Tour Horizon Phase 2",
                clientName = "Horizon Capital",
                siteAddress = "16 Avenue Victor Hugo"
            ),
            intervenants = savedIntervenants
        ).getOrThrow()

        val syncedVisits = repository.observeProjects().first().filter { it.masterProjectId == masterId }
        assertEquals(2, syncedVisits.size)
        assertTrue(syncedVisits.all { it.projectName == "Tour Horizon Phase 2" })
        assertTrue(syncedVisits.all { it.clientName == "Horizon Capital" })
        assertTrue(syncedVisits.all { it.siteAddress == "16 Avenue Victor Hugo" })
    }

    @Test
    fun `master project resolves global company profile or project-specific override`() {
        val globalProfile = CompanyProfile(
            companyName = "Global Engineering SAS",
            tagline = "All-Projects Standard",
            inspectorName = "Alex Global",
            brandColorHex = "#1E3A5F"
        )

        val projectUsingGlobal = MasterProject(
            name = "Site A",
            useGlobalCompanyProfile = true,
            customCompanyName = "Ignored Override"
        )
        val resolvedGlobal = projectUsingGlobal.resolveEffectiveCompanyProfile(globalProfile)
        assertEquals("Global Engineering SAS", resolvedGlobal?.companyName)
        assertEquals("#1E3A5F", resolvedGlobal?.brandColorHex)

        val projectUsingCustom = MasterProject(
            name = "Site B",
            useGlobalCompanyProfile = false,
            customCompanyName = "Joint Venture Beta",
            customCompanyTagline = "Dedicated Project Consortium",
            customInspectorName = "Nadia Custom",
            customBrandColorHex = "#0F766E"
        )
        val resolvedCustom = projectUsingCustom.resolveEffectiveCompanyProfile(globalProfile)
        assertEquals("Joint Venture Beta", resolvedCustom?.companyName)
        assertEquals("Dedicated Project Consortium", resolvedCustom?.tagline)
        assertEquals("Nadia Custom", resolvedCustom?.inspectorName)
        assertEquals("#0F766E", resolvedCustom?.brandColorHex)
    }

    @Test
    fun `backup export and restore preserves master projects intervenants custom company and visits`() = runBlocking {
        val photosDir = File(context.filesDir, "site_photos").apply { mkdirs() }
        val dummyPhoto = File(photosDir, "test_photo.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        repository.saveCompanyProfile(
            CompanyProfile(companyName = "Meridian Studio", tagline = "Civil Inspections")
        ).getOrThrow()

        val masterId = repository.saveMasterProject(
            project = MasterProject(
                name = "Harbor Bridge",
                projectCode = "HB-01",
                clientName = "Port Authority",
                useGlobalCompanyProfile = false,
                customCompanyName = "Harbor JV Partners",
                customBrandColorHex = "#B91C1C"
            ),
            intervenants = listOf(
                ProjectIntervenant(name = "Jean Martin", roleOrLot = "Structure", company = "SteelWorks")
            )
        ).getOrThrow()

        val intervenantId = repository.observeIntervenantsForProject(masterId).first().first().id

        val projectId = repository.createProject(
            SiteProject(
                masterProjectId = masterId,
                visitDate = "Dec 22, 2026",
                attendeeIntervenantIds = listOf(intervenantId)
            )
        ).getOrThrow()

        repository.saveObservation(
            projectId = projectId,
            observation = SiteObservation(
                title = "Expansion joint wear",
                photoLocalPath = dummyPhoto.absolutePath
            ),
            currentObservationCount = 0L
        ).getOrThrow()

        val backupFile = File(context.cacheDir, "test_backup.zip")
        val exportResult = LocalBackupManager.exportBackupToUri(
            context = context,
            destinationUri = Uri.fromFile(backupFile),
            repository = repository,
            destinationLabel = "Unit Test"
        )
        assertEquals(1, exportResult.masterProjectCount)
        assertEquals(1, exportResult.projectCount)
        assertEquals(1, exportResult.observationCount)
        assertEquals(1, exportResult.mediaFileCount)
        assertTrue(backupFile.exists() && backupFile.length() > 0L)

        // Restore into a brand new clean in-memory database
        val freshDb = Room.inMemoryDatabaseBuilder(context, SiteReportDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = SiteReportRepository(freshDb.siteReportDao())
            val restoreResult = LocalBackupManager.restoreBackupFromUri(
                context = context,
                sourceUri = Uri.fromFile(backupFile),
                repository = freshRepo
            )
            assertEquals(1, restoreResult.restoredMasterProjects)
            assertEquals(1, restoreResult.restoredProjects)
            assertEquals(1, restoreResult.restoredObservations)
            assertTrue(restoreResult.restoredCompanyProfile)

            val restoredProfile = freshRepo.observeCompanyProfile().first()
            assertNotNull(restoredProfile)
            assertEquals("Meridian Studio", restoredProfile?.companyName)

            val restoredMasters = freshRepo.observeMasterProjects().first()
            assertEquals(1, restoredMasters.size)
            assertFalse(restoredMasters.first().useGlobalCompanyProfile)
            assertEquals("Harbor JV Partners", restoredMasters.first().customCompanyName)

            val restoredIvs = freshRepo.observeAllIntervenants().first()
            assertEquals(1, restoredIvs.size)
            assertEquals("Jean Martin", restoredIvs.first().name)

            val restoredProjects = freshRepo.observeProjects().first()
            assertEquals(1, restoredProjects.size)
            assertEquals("Harbor Bridge", restoredProjects.first().projectName)
            assertEquals(masterId, restoredProjects.first().masterProjectId)
            assertEquals(listOf(intervenantId), restoredProjects.first().attendeeIntervenantIds)
        } finally {
            freshDb.close()
            backupFile.delete()
            dummyPhoto.delete()
        }
    }

    @Test
    fun `project plans persist pins linked to observations and deleting plan clears pins cleanly`(): Unit = runBlocking {
        val masterId = repository.saveMasterProject(
            project = MasterProject(name = "Résidence Étoile", clientName = "Nexity"),
            intervenants = emptyList()
        ).getOrThrow()

        val planId = repository.savePlan(
            ProjectPlan(
                masterProjectId = masterId,
                title = "Plan RDC Architecture",
                pdfLocalPath = "/tmp/plan_rdc.pdf",
                pageCount = 2
            )
        ).getOrThrow()

        val plans = repository.observePlansForProject(masterId).first()
        assertEquals(1, plans.size)
        assertEquals("Plan RDC Architecture", plans.first().title)
        assertEquals(2, plans.first().pageCount)

        val visitId = repository.createProject(
            SiteProject(masterProjectId = masterId, visitDate = "Dec 24, 2026")
        ).getOrThrow()

        val obs1Id = repository.saveObservation(
            projectId = visitId,
            observation = SiteObservation(
                title = "Fissure voile béton",
                locationZone = "Hall RDC",
                planId = planId,
                planPageIndex = 0,
                planPinX = 0.42f,
                planPinY = 0.68f
            ),
            currentObservationCount = 0L
        ).getOrThrow()

        val obs2Id = repository.saveObservation(
            projectId = visitId,
            observation = SiteObservation(
                title = "Prise non raccordée",
                locationZone = "Local TGBT"
            ),
            currentObservationCount = 1L
        ).getOrThrow()

        repository.updateObservationPlanPin(
            observationId = obs2Id,
            planId = planId,
            pageIndex = 1,
            pinX = 0.75f,
            pinY = 0.25f
        ).getOrThrow()

        val pinnedObservations = repository.observeObservations(visitId).first().associateBy { it.id }
        assertTrue(pinnedObservations[obs1Id]!!.hasPlanPin)
        assertEquals(0.42f, pinnedObservations[obs1Id]!!.planPinX, 0.001f)
        assertEquals(0.68f, pinnedObservations[obs1Id]!!.planPinY, 0.001f)
        assertTrue(pinnedObservations[obs2Id]!!.hasPlanPin)
        assertEquals(1, pinnedObservations[obs2Id]!!.planPageIndex)

        repository.clearObservationPlanPin(obs2Id).getOrThrow()
        val afterClear = repository.observeObservations(visitId).first().first { it.id == obs2Id }
        assertFalse(afterClear.hasPlanPin)
        assertEquals(-1f, afterClear.planPinX, 0.001f)

        // Deleting the plan must clear remaining pins without deleting the observation itself
        repository.deletePlan(planId).getOrThrow()
        assertTrue(repository.observePlansForProject(masterId).first().isEmpty())
        val remainingObs = repository.observeObservations(visitId).first()
        assertEquals(2, remainingObs.size)
        assertTrue(remainingObs.none { it.hasPlanPin })
        assertTrue(remainingObs.all { it.planId.isEmpty() && it.planPinX < 0f && it.planPinY < 0f })
    }

    @Test
    fun `v3 backup export and restore preserves pdf plans files and observation pin coordinates`(): Unit = runBlocking {
        val plansDir = File(context.filesDir, "project_plans").apply { mkdirs() }
        val dummyPdfBytes = "%PDF-1.4\n%dummy plan bytes\n%%EOF\n".toByteArray(Charsets.ISO_8859_1)
        val dummyPlanPdf = File(plansDir, "plan_rdc_test.pdf").apply { writeBytes(dummyPdfBytes) }

        val masterId = repository.saveMasterProject(
            project = MasterProject(name = "Campus Lumière", clientName = "Université"),
            intervenants = emptyList()
        ).getOrThrow()

        val planId = repository.savePlan(
            ProjectPlan(
                masterProjectId = masterId,
                title = "Plan Niveau 1",
                pdfLocalPath = dummyPlanPdf.absolutePath,
                pageCount = 3
            )
        ).getOrThrow()

        val visitId = repository.createProject(
            SiteProject(masterProjectId = masterId, visitDate = "Dec 24, 2026")
        ).getOrThrow()

        repository.saveObservation(
            projectId = visitId,
            observation = SiteObservation(
                title = "Garde-corps à reprendre",
                locationZone = "Escalier B",
                planId = planId,
                planPageIndex = 2,
                planPinX = 0.31f,
                planPinY = 0.77f
            ),
            currentObservationCount = 0L
        ).getOrThrow()

        val backupFile = File(context.cacheDir, "test_v3_plans_backup.zip")
        val exportResult = LocalBackupManager.exportBackupToUri(
            context = context,
            destinationUri = Uri.fromFile(backupFile),
            repository = repository,
            destinationLabel = "Plan Backup Test"
        )
        assertEquals(1, exportResult.masterProjectCount)
        assertEquals(1, exportResult.observationCount)
        assertEquals(1, exportResult.mediaFileCount)

        // Delete original PDF file to prove restore recreates it from the ZIP archive
        dummyPlanPdf.delete()
        assertFalse(dummyPlanPdf.exists())

        val freshDb = Room.inMemoryDatabaseBuilder(context, SiteReportDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val freshRepo = SiteReportRepository(freshDb.siteReportDao())
            val restoreResult = LocalBackupManager.restoreBackupFromUri(
                context = context,
                sourceUri = Uri.fromFile(backupFile),
                repository = freshRepo
            )
            assertEquals(1, restoreResult.restoredObservations)
            assertEquals(1, restoreResult.restoredMediaFiles)

            val restoredPlans = freshRepo.observePlansForProject(masterId).first()
            assertEquals(1, restoredPlans.size)
            val restoredPlan = restoredPlans.first()
            assertEquals("Plan Niveau 1", restoredPlan.title)
            assertEquals(3, restoredPlan.pageCount)
            val restoredFile = File(restoredPlan.pdfLocalPath)
            assertTrue(restoredFile.exists())
            assertEquals(dummyPdfBytes.size, restoredFile.readBytes().size)

            val restoredObs = freshRepo.observeObservations(visitId).first().first()
            assertTrue(restoredObs.hasPlanPin)
            assertEquals(planId, restoredObs.planId)
            assertEquals(2, restoredObs.planPageIndex)
            assertEquals(0.31f, restoredObs.planPinX, 0.001f)
            assertEquals(0.77f, restoredObs.planPinY, 0.001f)

            restoredFile.delete()
        } finally {
            freshDb.close()
            backupFile.delete()
        }
    }

    @Test
    fun `pdf internal link injector appends valid bidirectional link annotations`() {
        val pdfFile = File(context.cacheDir, "test_links.pdf")
        try {
            // Build a minimal valid 2-page PDF 1.4 with classic uncompressed xref table
            val objects = listOf(
                1 to "<< /Type /Catalog /Pages 2 0 R >>",
                2 to "<< /Type /Pages /Kids [3 0 R 4 0 R] /Count 2 >>",
                3 to "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >>",
                4 to "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] >>"
            )
            val sb = StringBuilder()
            sb.append("%PDF-1.4\n")
            val offsets = mutableMapOf<Int, Int>()
            objects.forEach { (num, body) ->
                offsets[num] = sb.length
                sb.append("$num 0 obj\n$body\nendobj\n")
            }
            val xrefOffset = sb.length
            sb.append("xref\n0 5\n")
            sb.append("0000000000 65535 f \n")
            for (num in 1..4) {
                sb.append(String.format(java.util.Locale.US, "%010d 00000 n \n", offsets[num]))
            }
            sb.append("trailer\n<< /Size 5 /Root 1 0 R >>\n")
            sb.append("startxref\n$xrefOffset\n%%EOF\n")
            pdfFile.writeBytes(sb.toString().toByteArray(Charsets.ISO_8859_1))

            val injected = PdfInternalLinkInjector.injectLinks(
                pdfFile = pdfFile,
                pageHeightPts = 842f,
                links = listOf(
                    PdfInternalLink(
                        sourcePageNumber = 1,
                        rectLeft = 100f,
                        rectTop = 200f,
                        rectRight = 132f,
                        rectBottom = 232f,
                        targetPageNumber = 2,
                        targetTopY = 80f
                    ),
                    PdfInternalLink(
                        sourcePageNumber = 2,
                        rectLeft = 36f,
                        rectTop = 120f,
                        rectRight = 220f,
                        rectBottom = 142f,
                        targetPageNumber = 1,
                        targetTopY = 40f
                    )
                )
            )
            assertTrue(injected)

            val updatedText = String(pdfFile.readBytes(), Charsets.ISO_8859_1)
            assertTrue(updatedText.contains("/Subtype /Link"))
            assertTrue(updatedText.contains("/Dest [4 0 R /XYZ 0 762.00 null]"))
            assertTrue(updatedText.contains("/Dest [3 0 R /XYZ 0 802.00 null]"))
            assertTrue(updatedText.contains("/Annots [5 0 R]"))
            assertTrue(updatedText.contains("/Annots [6 0 R]"))
            assertTrue(updatedText.contains("/Prev $xrefOffset"))
            assertTrue(updatedText.trimEnd().endsWith("%%EOF"))
        } finally {
            pdfFile.delete()
        }
    }
}

