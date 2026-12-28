package com.omari.sitereport.data.repository

import android.content.Context
import com.omari.sitereport.data.local.SiteReportDao
import com.omari.sitereport.data.local.SiteReportDatabase
import com.omari.sitereport.data.local.toDomain
import com.omari.sitereport.data.local.toEntity
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID

data class LocalDataSnapshot(
    val companyProfile: CompanyProfile?,
    val masterProjects: List<MasterProject> = emptyList(),
    val intervenants: List<ProjectIntervenant> = emptyList(),
    val plans: List<ProjectPlan> = emptyList(),
    val projects: List<SiteProject>,
    val observations: List<SiteObservation>
)

class SiteReportRepository(
    private val dao: SiteReportDao
) {
    constructor(context: Context) : this(
        SiteReportDatabase.getInstance(context.applicationContext).siteReportDao()
    )

    // --- Global Company Profile ---

    fun observeCompanyProfile(): Flow<CompanyProfile?> =
        dao.observeCompanyProfile().map { it?.toDomain() }

    suspend fun saveCompanyProfile(profile: CompanyProfile): Result<Unit> {
        return try {
            val cleanName = profile.companyName.trim().take(120)
            require(cleanName.isNotBlank()) { "Company name is required." }

            val cleanColor = sanitizeHexColor(profile.brandColorHex)
            val now = System.currentTimeMillis()
            val existing = dao.getCompanyProfileOnce()

            val sanitized = profile.copy(
                companyName = cleanName,
                tagline = profile.tagline.trim().take(160),
                inspectorName = profile.inspectorName.trim().take(100),
                inspectorTitle = profile.inspectorTitle.trim().take(100),
                contactEmail = profile.contactEmail.trim().take(160),
                contactPhone = profile.contactPhone.trim().take(60),
                address = profile.address.trim().take(240),
                logoLocalPath = profile.logoLocalPath.trim().take(500),
                logoBase64 = profile.logoBase64.take(200_000),
                signatureBase64 = profile.signatureBase64.take(80_000),
                brandColorHex = cleanColor
            )

            dao.upsertCompanyProfile(
                sanitized.toEntity(
                    nowMillis = now,
                    existingCreatedAt = existing?.createdAt
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Master Projects (Shared Data, Intervenants, Global vs Custom Company Details) ---

    fun observeMasterProjects(): Flow<List<MasterProject>> =
        dao.observeMasterProjects().map { list -> list.map { it.toDomain() } }

    fun observeAllIntervenants(): Flow<List<ProjectIntervenant>> =
        dao.observeAllIntervenants().map { list -> list.map { it.toDomain() } }

    fun observeIntervenantsForProject(masterProjectId: String): Flow<List<ProjectIntervenant>> =
        dao.observeIntervenantsForProject(masterProjectId).map { list -> list.map { it.toDomain() } }

    suspend fun saveMasterProject(
        project: MasterProject,
        intervenants: List<ProjectIntervenant>
    ): Result<String> {
        return try {
            val cleanName = project.name.trim().take(150)
            val cleanClient = project.clientName.trim().take(150)
            require(cleanName.isNotBlank()) { "Project name is required." }
            require(cleanClient.isNotBlank()) { "Client name is required." }
            if (!project.useGlobalCompanyProfile) {
                require(project.customCompanyName.trim().isNotBlank()) {
                    "Enter a company name for this project, or switch to Global Company."
                }
            }

            val resolvedId = project.id.ifBlank { UUID.randomUUID().toString() }
            val existing = dao.getMasterProjectById(resolvedId)
            val now = System.currentTimeMillis()

            val sanitizedProject = project.copy(
                id = resolvedId,
                name = cleanName,
                projectCode = project.projectCode.trim().take(50),
                clientName = cleanClient,
                clientContactName = project.clientContactName.trim().take(120),
                clientEmail = project.clientEmail.trim().take(160),
                clientPhone = project.clientPhone.trim().take(60),
                siteAddress = project.siteAddress.trim().take(250),
                defaultInspectorName = project.defaultInspectorName.trim().take(100),
                description = project.description.trim().take(1000),
                customCompanyName = project.customCompanyName.trim().take(120),
                customCompanyTagline = project.customCompanyTagline.trim().take(160),
                customInspectorName = project.customInspectorName.trim().take(100),
                customInspectorTitle = project.customInspectorTitle.trim().take(100),
                customContactEmail = project.customContactEmail.trim().take(160),
                customContactPhone = project.customContactPhone.trim().take(60),
                customCompanyAddress = project.customCompanyAddress.trim().take(240),
                customLogoLocalPath = project.customLogoLocalPath.trim().take(500),
                customLogoBase64 = project.customLogoBase64.take(200_000),
                customSignatureBase64 = project.customSignatureBase64.take(80_000),
                customBrandColorHex = sanitizeHexColor(project.customBrandColorHex)
            )

            val sanitizedIntervenants = intervenants
                .filter { it.name.isNotBlank() || it.company.isNotBlank() }
                .mapIndexed { idx, item ->
                    item.copy(
                        id = item.id.ifBlank { UUID.randomUUID().toString() },
                        masterProjectId = resolvedId,
                        name = item.name.trim().take(120),
                        roleOrLot = item.roleOrLot.trim().take(100),
                        company = item.company.trim().take(120),
                        email = item.email.trim().take(160),
                        phone = item.phone.trim().take(60),
                        sortOrder = idx.toLong()
                    ).toEntity(
                        resolvedId = item.id.ifBlank { UUID.randomUUID().toString() },
                        resolvedMasterProjectId = resolvedId,
                        resolvedSortOrder = idx.toLong()
                    )
                }

            dao.saveMasterProjectWithIntervenants(
                project = sanitizedProject.toEntity(
                    resolvedId = resolvedId,
                    nowMillis = now,
                    existingCreatedAt = existing?.createdAt
                ),
                intervenants = sanitizedIntervenants,
                syncSharedFields = existing != null
            )

            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMasterProject(masterProjectId: String): Result<Unit> {
        return try {
            require(masterProjectId.isNotBlank()) { "Project ID is required." }
            dao.deleteMasterProjectAndVisits(masterProjectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Project PDF Plans ---

    fun observeAllPlans(): Flow<List<ProjectPlan>> =
        dao.observeAllPlans().map { list -> list.map { it.toDomain() } }

    fun observePlansForProject(masterProjectId: String): Flow<List<ProjectPlan>> =
        dao.observePlansForProject(masterProjectId).map { list -> list.map { it.toDomain() } }

    suspend fun savePlan(plan: ProjectPlan): Result<String> {
        return try {
            require(plan.masterProjectId.isNotBlank()) { "Master project ID is required for a plan." }
            val cleanTitle = plan.title.trim().take(160).ifBlank { "Plan PDF" }
            val cleanPath = plan.pdfLocalPath.trim().take(600)
            require(cleanPath.isNotBlank()) { "PDF plan file path is required." }

            val resolvedId = plan.id.ifBlank { UUID.randomUUID().toString() }
            val existing = dao.getPlanById(resolvedId)
            val now = System.currentTimeMillis()
            val sanitized = plan.copy(
                id = resolvedId,
                title = cleanTitle,
                pdfLocalPath = cleanPath,
                pageCount = plan.pageCount.coerceAtLeast(1)
            )
            dao.upsertPlan(
                sanitized.toEntity(
                    resolvedId = resolvedId,
                    nowMillis = now,
                    existingCreatedAt = existing?.createdAt
                )
            )
            dao.touchMasterProjectUpdatedAt(plan.masterProjectId, now)
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePlan(planId: String): Result<Unit> {
        return try {
            require(planId.isNotBlank()) { "Plan ID is required." }
            val existing = dao.getPlanById(planId)
            val now = System.currentTimeMillis()
            dao.deletePlanAndClearPins(planId, now)
            if (existing != null && existing.pdfLocalPath.isNotBlank()) {
                runCatching {
                    val file = File(existing.pdfLocalPath)
                    if (file.exists()) file.delete()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Site Visits (Belonging to a Master Project) ---

    fun observeProjects(): Flow<List<SiteProject>> =
        dao.observeProjects().map { list -> list.map { it.toDomain() } }

    suspend fun createProject(project: SiteProject): Result<String> {
        return try {
            val cleanDate = project.visitDate.trim().take(40)
            require(cleanDate.isNotBlank()) { "Visit date is required." }

            val now = System.currentTimeMillis()
            val parentEntity = if (project.masterProjectId.isNotBlank()) {
                dao.getMasterProjectById(project.masterProjectId)
            } else {
                null
            }

            val resolvedMasterProjectId: String
            val resolvedName: String
            val resolvedCode: String
            val resolvedClient: String
            val resolvedContact: String
            val resolvedClientEmail: String
            val resolvedClientPhone: String
            val resolvedAddress: String
            val resolvedInspector: String

            if (parentEntity != null) {
                resolvedMasterProjectId = parentEntity.id
                resolvedName = parentEntity.name
                resolvedCode = parentEntity.projectCode
                resolvedClient = parentEntity.clientName
                resolvedContact = parentEntity.clientContactName
                resolvedClientEmail = parentEntity.clientEmail
                resolvedClientPhone = parentEntity.clientPhone
                resolvedAddress = parentEntity.siteAddress
                resolvedInspector = project.inspectorName.trim()
                    .ifBlank { parentEntity.defaultInspectorName }
                    .take(100)
                // Touch parent project updatedAt without replacing row
                dao.touchMasterProjectUpdatedAt(parentEntity.id, now)
            } else {
                resolvedName = project.projectName.trim().take(150)
                resolvedClient = project.clientName.trim().take(150)
                require(resolvedName.isNotBlank()) { "Project name is required." }
                require(resolvedClient.isNotBlank()) { "Client name is required." }
                resolvedCode = project.projectCode.trim().take(50)
                resolvedContact = project.clientContactName.trim().take(120)
                resolvedClientEmail = project.clientEmail.trim().take(160)
                resolvedClientPhone = project.clientPhone.trim().take(60)
                resolvedAddress = project.siteAddress.trim().take(250)
                resolvedInspector = project.inspectorName.trim().take(100)

                resolvedMasterProjectId = project.masterProjectId.ifBlank { UUID.randomUUID().toString() }
                val autoMaster = MasterProject(
                    id = resolvedMasterProjectId,
                    name = resolvedName,
                    projectCode = resolvedCode,
                    clientName = resolvedClient,
                    clientContactName = resolvedContact,
                    clientEmail = resolvedClientEmail,
                    clientPhone = resolvedClientPhone,
                    siteAddress = resolvedAddress,
                    defaultInspectorName = resolvedInspector,
                    useGlobalCompanyProfile = true
                )
                dao.upsertMasterProject(autoMaster.toEntity(resolvedId = resolvedMasterProjectId, nowMillis = now))
            }

            val nextVisitNum = ((dao.getMaxVisitNumberForMasterProject(resolvedMasterProjectId) ?: 0) + 1)
                .coerceAtLeast(1)
            val resolvedVisitTitle = project.visitTitle.trim().take(120).ifBlank { "Visit #$nextVisitNum" }
            val newId = project.id.ifBlank { UUID.randomUUID().toString() }

            val sanitized = project.copy(
                id = newId,
                masterProjectId = resolvedMasterProjectId,
                visitNumber = nextVisitNum,
                visitTitle = resolvedVisitTitle,
                projectName = resolvedName,
                projectCode = resolvedCode,
                clientName = resolvedClient,
                clientContactName = resolvedContact,
                clientEmail = resolvedClientEmail,
                clientPhone = resolvedClientPhone,
                siteAddress = resolvedAddress,
                visitDate = cleanDate,
                inspectorName = resolvedInspector,
                weatherConditions = project.weatherConditions.trim().take(80),
                status = project.parsedStatus.name,
                executiveSummary = project.executiveSummary.trim().take(4000),
                observationCount = 0L
            )

            dao.upsertProject(
                sanitized.toEntity(
                    resolvedId = newId,
                    resolvedMasterProjectId = resolvedMasterProjectId,
                    nowMillis = now,
                    resolvedCount = 0L
                )
            )
            Result.success(newId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: SiteProject): Result<Unit> {
        return try {
            require(project.id.isNotBlank()) { "Visit ID is required for update." }
            val cleanDate = project.visitDate.trim().take(40)
            require(cleanDate.isNotBlank()) { "Visit date is required." }

            val existing = dao.getProjectById(project.id)
            val actualCount = dao.countObservationsForProject(project.id)
            val now = System.currentTimeMillis()
            val resolvedMasterId = project.masterProjectId.ifBlank { existing?.masterProjectId.orEmpty() }
            val parent = resolvedMasterId.takeIf { it.isNotBlank() }?.let { dao.getMasterProjectById(it) }

            val cleanName = (parent?.name ?: project.projectName).trim().take(150)
            val cleanClient = (parent?.clientName ?: project.clientName).trim().take(150)
            require(cleanName.isNotBlank()) { "Project name is required." }
            require(cleanClient.isNotBlank()) { "Client name is required." }

            val resolvedVisitNumber = (existing?.visitNumber ?: project.visitNumber).coerceAtLeast(1)
            val resolvedVisitTitle = project.visitTitle.trim().take(120)
                .ifBlank { existing?.visitTitle?.ifBlank { "Visit #$resolvedVisitNumber" } ?: "Visit #$resolvedVisitNumber" }

            val sanitized = project.copy(
                masterProjectId = resolvedMasterId,
                visitNumber = resolvedVisitNumber,
                visitTitle = resolvedVisitTitle,
                projectName = cleanName,
                projectCode = (parent?.projectCode ?: project.projectCode).trim().take(50),
                clientName = cleanClient,
                clientContactName = (parent?.clientContactName ?: project.clientContactName).trim().take(120),
                clientEmail = (parent?.clientEmail ?: project.clientEmail).trim().take(160),
                clientPhone = (parent?.clientPhone ?: project.clientPhone).trim().take(60),
                siteAddress = (parent?.siteAddress ?: project.siteAddress).trim().take(250),
                visitDate = cleanDate,
                inspectorName = project.inspectorName.trim().take(100),
                weatherConditions = project.weatherConditions.trim().take(80),
                status = project.parsedStatus.name,
                executiveSummary = project.executiveSummary.trim().take(4000),
                observationCount = actualCount
            )

            dao.upsertProject(
                sanitized.toEntity(
                    resolvedId = project.id,
                    resolvedMasterProjectId = resolvedMasterId,
                    nowMillis = now,
                    existingCreatedAt = existing?.createdAt,
                    resolvedCount = actualCount
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProjectExecutiveSummary(projectId: String, summary: String): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Visit ID is required." }
            dao.updateProjectExecutiveSummary(
                projectId = projectId,
                summary = summary.trim().take(4000),
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProjectStatus(projectId: String, status: ProjectStatus): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Visit ID is required." }
            dao.updateProjectStatus(
                projectId = projectId,
                status = status.name,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Visit ID is required." }
            dao.deleteProjectById(projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Observations ---

    fun observeObservations(projectId: String): Flow<List<SiteObservation>> =
        dao.observeObservations(projectId).map { list -> list.map { it.toDomain() } }

    suspend fun getProjectAndObservationsOnce(
        projectId: String
    ): Pair<SiteProject, List<SiteObservation>>? {
        val project = dao.getProjectById(projectId)?.toDomain() ?: return null
        val observations = dao.getObservationsForProjectOnce(projectId).map { it.toDomain() }
        return project to observations
    }

    suspend fun saveObservation(
        projectId: String,
        observation: SiteObservation,
        currentObservationCount: Long
    ): Result<String> {
        return try {
            require(projectId.isNotBlank()) { "Visit ID is required." }
            val cleanTitle = observation.title.trim().take(150)
            require(cleanTitle.isNotBlank()) { "Observation title is required." }

            val now = System.currentTimeMillis()
            val isNew = observation.id.isBlank()
            val resolvedId = if (isNew) UUID.randomUUID().toString() else observation.id
            val existing = if (isNew) null else dao.getObservationById(resolvedId)

            val resolvedSortOrder = if (isNew) {
                currentObservationCount.coerceIn(0L, 10_000L)
            } else {
                observation.sortOrder.coerceIn(0L, 10_000L)
            }

            val hasValidPin = observation.planId.isNotBlank() &&
                observation.planPinX in 0f..1f &&
                observation.planPinY in 0f..1f
            val sanitized = observation.copy(
                id = resolvedId,
                projectId = projectId,
                title = cleanTitle,
                locationZone = observation.locationZone.trim().take(120),
                category = observation.parsedCategory.name,
                severity = observation.parsedSeverity.name,
                visaStatus = observation.parsedVisaStatus.name,
                subject = observation.subject.trim().take(80),
                resolutionStatus = observation.parsedResolution.name,
                assignedTo = observation.assignedTo.trim().take(120),
                dueDate = observation.dueDate.trim().take(40),
                rawComment = observation.rawComment.trim().take(3000),
                professionalComment = observation.professionalComment.trim().take(5000),
                recommendedAction = observation.recommendedAction.trim().take(2000),
                photoLocalPath = observation.photoLocalPath.trim().take(500),
                photoBase64 = observation.photoBase64.take(250_000),
                planId = if (hasValidPin) observation.planId.trim().take(120) else "",
                planPageIndex = if (hasValidPin) observation.planPageIndex.coerceAtLeast(0) else 0,
                planPinX = if (hasValidPin) observation.planPinX.coerceIn(0f, 1f) else -1f,
                planPinY = if (hasValidPin) observation.planPinY.coerceIn(0f, 1f) else -1f,
                sortOrder = resolvedSortOrder
            )

            dao.upsertObservation(
                sanitized.toEntity(
                    resolvedId = resolvedId,
                    resolvedProjectId = projectId,
                    resolvedSortOrder = resolvedSortOrder,
                    nowMillis = now,
                    existingCreatedAt = existing?.createdAt
                )
            )

            val updatedCount = dao.countObservationsForProject(projectId)
            dao.updateProjectObservationCount(projectId, updatedCount, now)
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateObservationVisaStatus(
        projectId: String,
        observationId: String,
        visaStatus: ObservationVisaStatus
    ): Result<Unit> {
        return try {
            require(projectId.isNotBlank() && observationId.isNotBlank()) { "IDs must not be blank." }
            dao.updateObservationVisaStatus(
                observationId = observationId,
                visaStatus = visaStatus.name,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateObservationResolution(
        projectId: String,
        observationId: String,
        resolutionStatus: ResolutionStatus
    ): Result<Unit> {
        return try {
            require(projectId.isNotBlank() && observationId.isNotBlank()) { "IDs must not be blank." }
            dao.updateObservationResolution(
                observationId = observationId,
                resolutionStatus = resolutionStatus.name,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateObservationPlanPin(
        observationId: String,
        planId: String,
        pageIndex: Int,
        pinX: Float,
        pinY: Float
    ): Result<Unit> {
        return try {
            require(observationId.isNotBlank() && planId.isNotBlank()) { "Observation and plan IDs are required." }
            dao.updateObservationPlanPin(
                observationId = observationId,
                planId = planId.trim().take(120),
                planPageIndex = pageIndex.coerceAtLeast(0),
                planPinX = pinX.coerceIn(0f, 1f),
                planPinY = pinY.coerceIn(0f, 1f),
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearObservationPlanPin(observationId: String): Result<Unit> {
        return try {
            require(observationId.isNotBlank()) { "Observation ID is required." }
            dao.updateObservationPlanPin(
                observationId = observationId,
                planId = "",
                planPageIndex = 0,
                planPinX = -1f,
                planPinY = -1f,
                updatedAt = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun swapObservationOrder(
        projectId: String,
        first: SiteObservation,
        second: SiteObservation
    ): Result<Unit> {
        return try {
            require(projectId.isNotBlank() && first.id.isNotBlank() && second.id.isNotBlank()) {
                "IDs must not be blank."
            }
            val firstOrder = second.sortOrder.coerceIn(0L, 10_000L)
            val secondOrder = if (first.sortOrder == second.sortOrder) {
                (firstOrder + 1L).coerceAtMost(10_000L)
            } else {
                first.sortOrder.coerceIn(0L, 10_000L)
            }
            dao.swapObservationOrders(
                firstId = first.id,
                firstNewOrder = firstOrder,
                secondId = second.id,
                secondNewOrder = secondOrder,
                nowMillis = System.currentTimeMillis()
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteObservation(
        projectId: String,
        observationId: String,
        currentObservationCount: Long
    ): Result<Unit> {
        return try {
            require(projectId.isNotBlank() && observationId.isNotBlank()) { "IDs must not be blank." }
            dao.deleteObservationById(observationId)
            val updatedCount = dao.countObservationsForProject(projectId)
            dao.updateProjectObservationCount(projectId, updatedCount, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Backup & Restore Snapshots ---

    suspend fun loadFullSnapshot(): LocalDataSnapshot {
        val profile = dao.getCompanyProfileOnce()?.toDomain()
        val masterProjects = dao.getAllMasterProjectsOnce().map { it.toDomain() }
        val intervenants = dao.getAllIntervenantsOnce().map { it.toDomain() }
        val plans = dao.getAllPlansOnce().map { it.toDomain() }
        val projects = dao.getAllProjectsOnce().map { it.toDomain() }
        val observations = dao.getAllObservationsOnce().map { it.toDomain() }
        return LocalDataSnapshot(
            companyProfile = profile,
            masterProjects = masterProjects,
            intervenants = intervenants,
            plans = plans,
            projects = projects,
            observations = observations
        )
    }

    suspend fun restoreSnapshot(snapshot: LocalDataSnapshot): Result<Unit> {
        return try {
            val now = System.currentTimeMillis()
            val profileEntity = snapshot.companyProfile?.let { profile ->
                profile.toEntity(nowMillis = profile.updatedAt.takeIf { it > 0L } ?: now)
            }

            val masterMap = linkedMapOf<String, MasterProject>()
            snapshot.masterProjects.forEach { mp ->
                val resolvedId = mp.id.ifBlank { UUID.randomUUID().toString() }
                masterMap[resolvedId] = mp.copy(id = resolvedId)
            }

            // Ensure backward compatibility with v1 backups that have visits without MasterProjects
            val normalizedVisits = snapshot.projects.map { visit ->
                val resolvedVisitId = visit.id.ifBlank { UUID.randomUUID().toString() }
                val mpId = visit.masterProjectId.ifBlank { "mp_$resolvedVisitId" }
                if (mpId !in masterMap) {
                    masterMap[mpId] = MasterProject(
                        id = mpId,
                        name = visit.projectName,
                        projectCode = visit.projectCode,
                        clientName = visit.clientName,
                        clientContactName = visit.clientContactName,
                        clientEmail = visit.clientEmail,
                        clientPhone = visit.clientPhone,
                        siteAddress = visit.siteAddress,
                        defaultInspectorName = visit.inspectorName,
                        useGlobalCompanyProfile = true,
                        createdAt = visit.createdAt,
                        updatedAt = visit.updatedAt
                    )
                }
                visit.copy(
                    id = resolvedVisitId,
                    masterProjectId = mpId,
                    visitNumber = visit.visitNumber.coerceAtLeast(1),
                    visitTitle = visit.visitTitle.ifBlank { "Visit #${visit.visitNumber.coerceAtLeast(1)}" }
                )
            }

            val masterEntities = masterMap.values.map { mp ->
                mp.toEntity(
                    resolvedId = mp.id,
                    nowMillis = mp.updatedAt.takeIf { it > 0L } ?: now
                )
            }
            val validMasterIds = masterMap.keys
            val intervenantEntities = snapshot.intervenants
                .filter { it.masterProjectId in validMasterIds }
                .mapIndexed { idx, item ->
                    val resolvedId = item.id.ifBlank { UUID.randomUUID().toString() }
                    item.toEntity(
                        resolvedId = resolvedId,
                        resolvedMasterProjectId = item.masterProjectId,
                        resolvedSortOrder = item.sortOrder.takeIf { it >= 0L } ?: idx.toLong()
                    )
                }

            val planEntities = snapshot.plans
                .filter { it.masterProjectId in validMasterIds && it.pdfLocalPath.isNotBlank() }
                .map { plan ->
                    val resolvedId = plan.id.ifBlank { UUID.randomUUID().toString() }
                    plan.toEntity(
                        resolvedId = resolvedId,
                        nowMillis = plan.updatedAt.takeIf { it > 0L } ?: now
                    )
                }

            val visitEntities = normalizedVisits.map { visit ->
                visit.toEntity(
                    resolvedId = visit.id,
                    resolvedMasterProjectId = visit.masterProjectId,
                    nowMillis = visit.updatedAt.takeIf { it > 0L } ?: now
                )
            }
            val validVisitIds = visitEntities.map { it.id }.toSet()
            val observationEntities = snapshot.observations
                .filter { it.projectId in validVisitIds }
                .map { obs ->
                    obs.toEntity(
                        resolvedId = obs.id.ifBlank { UUID.randomUUID().toString() },
                        resolvedProjectId = obs.projectId,
                        resolvedSortOrder = obs.sortOrder,
                        nowMillis = obs.updatedAt.takeIf { it > 0L } ?: now
                    )
                }

            dao.restoreBackup(
                profile = profileEntity,
                masterProjects = masterEntities,
                intervenants = intervenantEntities,
                plans = planEntities,
                projects = visitEntities,
                observations = observationEntities
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun sanitizeHexColor(hex: String): String =
        hex.trim().let { raw ->
            if (Regex("^#[0-9A-Fa-f]{6}$").matches(raw)) raw else "#1E3A5F"
        }
}
