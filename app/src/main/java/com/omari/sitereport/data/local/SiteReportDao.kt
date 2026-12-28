package com.omari.sitereport.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SiteReportDao {

    // Global Company Profile
    @Query("SELECT * FROM company_profile WHERE id = :id LIMIT 1")
    fun observeCompanyProfile(id: String = LOCAL_COMPANY_PROFILE_ID): Flow<CompanyProfileEntity?>

    @Query("SELECT * FROM company_profile WHERE id = :id LIMIT 1")
    suspend fun getCompanyProfileOnce(id: String = LOCAL_COMPANY_PROFILE_ID): CompanyProfileEntity?

    @Upsert
    suspend fun upsertCompanyProfile(entity: CompanyProfileEntity)

    // Master Projects (Parent containers holding shared data, intervenants, and company profile override)
    @Query("SELECT * FROM master_projects ORDER BY updatedAt DESC, createdAt DESC")
    fun observeMasterProjects(): Flow<List<MasterProjectEntity>>

    @Query("SELECT * FROM master_projects ORDER BY updatedAt DESC, createdAt DESC")
    suspend fun getAllMasterProjectsOnce(): List<MasterProjectEntity>

    @Query("SELECT * FROM master_projects WHERE id = :masterProjectId LIMIT 1")
    suspend fun getMasterProjectById(masterProjectId: String): MasterProjectEntity?

    @Upsert
    suspend fun upsertMasterProject(entity: MasterProjectEntity)

    @Query("UPDATE master_projects SET updatedAt = :updatedAt WHERE id = :masterProjectId")
    suspend fun touchMasterProjectUpdatedAt(masterProjectId: String, updatedAt: Long)

    @Query("DELETE FROM master_projects WHERE id = :masterProjectId")
    suspend fun deleteMasterProjectById(masterProjectId: String)

    @Query("DELETE FROM site_projects WHERE masterProjectId = :masterProjectId")
    suspend fun deleteVisitsByMasterProjectId(masterProjectId: String)

    @Query(
        """
        UPDATE site_projects
        SET projectName = :projectName,
            projectCode = :projectCode,
            clientName = :clientName,
            clientContactName = :clientContactName,
            clientEmail = :clientEmail,
            clientPhone = :clientPhone,
            siteAddress = :siteAddress
        WHERE masterProjectId = :masterProjectId
        """
    )
    suspend fun syncSharedDataToChildVisits(
        masterProjectId: String,
        projectName: String,
        projectCode: String,
        clientName: String,
        clientContactName: String,
        clientEmail: String,
        clientPhone: String,
        siteAddress: String
    )

    @Transaction
    suspend fun deleteMasterProjectAndVisits(masterProjectId: String) {
        deleteVisitsByMasterProjectId(masterProjectId)
        deleteMasterProjectById(masterProjectId)
    }

    // Project Intervenants
    @Query("SELECT * FROM project_intervenants ORDER BY masterProjectId ASC, sortOrder ASC, name ASC")
    fun observeAllIntervenants(): Flow<List<ProjectIntervenantEntity>>

    @Query("SELECT * FROM project_intervenants WHERE masterProjectId = :masterProjectId ORDER BY sortOrder ASC, name ASC")
    fun observeIntervenantsForProject(masterProjectId: String): Flow<List<ProjectIntervenantEntity>>

    @Query("SELECT * FROM project_intervenants ORDER BY masterProjectId ASC, sortOrder ASC, name ASC")
    suspend fun getAllIntervenantsOnce(): List<ProjectIntervenantEntity>

    @Upsert
    suspend fun upsertIntervenants(entities: List<ProjectIntervenantEntity>)

    @Query("DELETE FROM project_intervenants WHERE masterProjectId = :masterProjectId")
    suspend fun deleteIntervenantsByMasterProjectId(masterProjectId: String)

    @Transaction
    suspend fun saveMasterProjectWithIntervenants(
        project: MasterProjectEntity,
        intervenants: List<ProjectIntervenantEntity>,
        syncSharedFields: Boolean
    ) {
        upsertMasterProject(project)
        deleteIntervenantsByMasterProjectId(project.id)
        if (intervenants.isNotEmpty()) {
            upsertIntervenants(intervenants)
        }
        if (syncSharedFields) {
            syncSharedDataToChildVisits(
                masterProjectId = project.id,
                projectName = project.name,
                projectCode = project.projectCode,
                clientName = project.clientName,
                clientContactName = project.clientContactName,
                clientEmail = project.clientEmail,
                clientPhone = project.clientPhone,
                siteAddress = project.siteAddress
            )
        }
    }

    // Project PDF Plans
    @Query("SELECT * FROM project_plans ORDER BY masterProjectId ASC, createdAt ASC")
    fun observeAllPlans(): Flow<List<ProjectPlanEntity>>

    @Query("SELECT * FROM project_plans WHERE masterProjectId = :masterProjectId ORDER BY createdAt ASC")
    fun observePlansForProject(masterProjectId: String): Flow<List<ProjectPlanEntity>>

    @Query("SELECT * FROM project_plans ORDER BY masterProjectId ASC, createdAt ASC")
    suspend fun getAllPlansOnce(): List<ProjectPlanEntity>

    @Query("SELECT * FROM project_plans WHERE id = :planId LIMIT 1")
    suspend fun getPlanById(planId: String): ProjectPlanEntity?

    @Upsert
    suspend fun upsertPlan(entity: ProjectPlanEntity)

    @Query("DELETE FROM project_plans WHERE id = :planId")
    suspend fun deletePlanById(planId: String)

    @Query(
        """
        UPDATE site_observations
        SET planId = '', planPageIndex = 0, planPinX = -1.0, planPinY = -1.0, updatedAt = :updatedAt
        WHERE planId = :planId
        """
    )
    suspend fun clearPlanPinsForPlan(planId: String, updatedAt: Long)

    @Transaction
    suspend fun deletePlanAndClearPins(planId: String, nowMillis: Long) {
        clearPlanPinsForPlan(planId, nowMillis)
        deletePlanById(planId)
    }

    // Site Visits (site_projects)
    @Query("SELECT * FROM site_projects ORDER BY masterProjectId ASC, visitNumber DESC, updatedAt DESC")
    fun observeProjects(): Flow<List<SiteProjectEntity>>

    @Query("SELECT * FROM site_projects ORDER BY masterProjectId ASC, visitNumber DESC, updatedAt DESC")
    suspend fun getAllProjectsOnce(): List<SiteProjectEntity>

    @Query("SELECT * FROM site_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): SiteProjectEntity?

    @Query("SELECT MAX(visitNumber) FROM site_projects WHERE masterProjectId = :masterProjectId")
    suspend fun getMaxVisitNumberForMasterProject(masterProjectId: String): Int?

    @Upsert
    suspend fun upsertProject(entity: SiteProjectEntity)

    @Query("UPDATE site_projects SET executiveSummary = :summary, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectExecutiveSummary(projectId: String, summary: String, updatedAt: Long)

    @Query("UPDATE site_projects SET status = :status, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectStatus(projectId: String, status: String, updatedAt: Long)

    @Query("UPDATE site_projects SET observationCount = :count, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectObservationCount(projectId: String, count: Long, updatedAt: Long)

    @Query("DELETE FROM site_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    // Observations
    @Query("SELECT * FROM site_observations WHERE projectId = :projectId ORDER BY sortOrder ASC, createdAt ASC")
    fun observeObservations(projectId: String): Flow<List<SiteObservationEntity>>

    @Query("SELECT * FROM site_observations WHERE projectId = :projectId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getObservationsForProjectOnce(projectId: String): List<SiteObservationEntity>

    @Query("SELECT * FROM site_observations ORDER BY projectId ASC, sortOrder ASC")
    suspend fun getAllObservationsOnce(): List<SiteObservationEntity>

    @Query("SELECT * FROM site_observations WHERE id = :observationId LIMIT 1")
    suspend fun getObservationById(observationId: String): SiteObservationEntity?

    @Upsert
    suspend fun upsertObservation(entity: SiteObservationEntity)

    @Query("UPDATE site_observations SET visaStatus = :visaStatus, updatedAt = :updatedAt WHERE id = :observationId")
    suspend fun updateObservationVisaStatus(observationId: String, visaStatus: String, updatedAt: Long)

    @Query("UPDATE site_observations SET resolutionStatus = :resolutionStatus, updatedAt = :updatedAt WHERE id = :observationId")
    suspend fun updateObservationResolution(observationId: String, resolutionStatus: String, updatedAt: Long)

    @Query("UPDATE site_observations SET sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :observationId")
    suspend fun updateObservationSortOrder(observationId: String, sortOrder: Long, updatedAt: Long)

    @Query(
        """
        UPDATE site_observations
        SET planId = :planId, planPageIndex = :planPageIndex, planPinX = :planPinX, planPinY = :planPinY, updatedAt = :updatedAt
        WHERE id = :observationId
        """
    )
    suspend fun updateObservationPlanPin(
        observationId: String,
        planId: String,
        planPageIndex: Int,
        planPinX: Float,
        planPinY: Float,
        updatedAt: Long
    )

    @Query("DELETE FROM site_observations WHERE id = :observationId")
    suspend fun deleteObservationById(observationId: String)

    @Query("SELECT COUNT(*) FROM site_observations WHERE projectId = :projectId")
    suspend fun countObservationsForProject(projectId: String): Long

    @Transaction
    suspend fun swapObservationOrders(
        firstId: String,
        firstNewOrder: Long,
        secondId: String,
        secondNewOrder: Long,
        nowMillis: Long
    ) {
        updateObservationSortOrder(firstId, firstNewOrder, nowMillis)
        updateObservationSortOrder(secondId, secondNewOrder, nowMillis)
    }

    @Transaction
    suspend fun restoreBackup(
        profile: CompanyProfileEntity?,
        masterProjects: List<MasterProjectEntity>,
        intervenants: List<ProjectIntervenantEntity>,
        plans: List<ProjectPlanEntity>,
        projects: List<SiteProjectEntity>,
        observations: List<SiteObservationEntity>
    ) {
        if (profile != null) {
            upsertCompanyProfile(profile)
        }
        masterProjects.forEach { upsertMasterProject(it) }
        if (intervenants.isNotEmpty()) {
            upsertIntervenants(intervenants)
        }
        plans.forEach { upsertPlan(it) }
        projects.forEach { upsertProject(it) }
        observations.forEach { upsertObservation(it) }
        projects.forEach { visit ->
            val count = countObservationsForProject(visit.id)
            updateProjectObservationCount(visit.id, count, System.currentTimeMillis())
        }
    }
}
