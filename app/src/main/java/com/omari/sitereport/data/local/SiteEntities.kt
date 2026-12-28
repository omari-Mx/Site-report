package com.omari.sitereport.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject

const val LOCAL_COMPANY_PROFILE_ID = "company_local"

@Entity(tableName = "company_profile")
data class CompanyProfileEntity(
    @PrimaryKey val id: String = LOCAL_COMPANY_PROFILE_ID,
    val companyName: String = "",
    val tagline: String = "",
    val inspectorName: String = "",
    val inspectorTitle: String = "",
    val contactEmail: String = "",
    val contactPhone: String = "",
    val address: String = "",
    val logoLocalPath: String = "",
    val logoBase64: String = "",
    val signatureBase64: String = "",
    val brandColorHex: String = "#1E3A5F",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Entity(tableName = "master_projects")
data class MasterProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val projectCode: String = "",
    val clientName: String = "",
    val clientContactName: String = "",
    val clientEmail: String = "",
    val clientPhone: String = "",
    val siteAddress: String = "",
    val defaultInspectorName: String = "",
    val description: String = "",
    val useGlobalCompanyProfile: Boolean = true,
    val customCompanyName: String = "",
    val customCompanyTagline: String = "",
    val customInspectorName: String = "",
    val customInspectorTitle: String = "",
    val customContactEmail: String = "",
    val customContactPhone: String = "",
    val customCompanyAddress: String = "",
    val customLogoLocalPath: String = "",
    val customLogoBase64: String = "",
    val customSignatureBase64: String = "",
    val customBrandColorHex: String = "#1E3A5F",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Entity(
    tableName = "project_intervenants",
    foreignKeys = [
        ForeignKey(
            entity = MasterProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["masterProjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["masterProjectId"]),
        Index(value = ["masterProjectId", "sortOrder"])
    ]
)
data class ProjectIntervenantEntity(
    @PrimaryKey val id: String,
    val masterProjectId: String,
    val name: String,
    val roleOrLot: String = "",
    val company: String = "",
    val email: String = "",
    val phone: String = "",
    val sortOrder: Long = 0L
)

@Entity(
    tableName = "project_plans",
    foreignKeys = [
        ForeignKey(
            entity = MasterProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["masterProjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["masterProjectId"])
    ]
)
data class ProjectPlanEntity(
    @PrimaryKey val id: String,
    val masterProjectId: String,
    val title: String,
    val pdfLocalPath: String,
    val pageCount: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Entity(
    tableName = "site_projects",
    indices = [
        Index(value = ["masterProjectId"])
    ]
)
data class SiteProjectEntity(
    @PrimaryKey val id: String,
    val masterProjectId: String = "",
    val visitNumber: Int = 1,
    val visitTitle: String = "",
    val projectName: String,
    val projectCode: String = "",
    val clientName: String,
    val clientContactName: String = "",
    val clientEmail: String = "",
    val clientPhone: String = "",
    val siteAddress: String = "",
    val visitDate: String,
    val inspectorName: String = "",
    val weatherConditions: String = "",
    val status: String,
    val executiveSummary: String = "",
    val observationCount: Long = 0L,
    val attendeeIntervenantIdsCsv: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Entity(
    tableName = "site_observations",
    foreignKeys = [
        ForeignKey(
            entity = SiteProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["projectId", "sortOrder"])
    ]
)
data class SiteObservationEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val locationZone: String = "",
    val category: String,
    val severity: String,
    val visaStatus: String,
    val subject: String = "",
    val resolutionStatus: String,
    val assignedTo: String = "",
    val dueDate: String = "",
    val rawComment: String = "",
    val professionalComment: String = "",
    val recommendedAction: String = "",
    val photoLocalPath: String = "",
    val photoBase64: String = "",
    val planId: String = "",
    val planPageIndex: Int = 0,
    val planPinX: Float = -1f,
    val planPinY: Float = -1f,
    val sortOrder: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

fun CompanyProfileEntity.toDomain(): CompanyProfile = CompanyProfile(
    id = id,
    companyName = companyName,
    tagline = tagline,
    inspectorName = inspectorName,
    inspectorTitle = inspectorTitle,
    contactEmail = contactEmail,
    contactPhone = contactPhone,
    address = address,
    logoLocalPath = logoLocalPath,
    logoBase64 = logoBase64,
    signatureBase64 = signatureBase64,
    brandColorHex = brandColorHex,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CompanyProfile.toEntity(nowMillis: Long, existingCreatedAt: Long? = null): CompanyProfileEntity =
    CompanyProfileEntity(
        id = LOCAL_COMPANY_PROFILE_ID,
        companyName = companyName,
        tagline = tagline,
        inspectorName = inspectorName,
        inspectorTitle = inspectorTitle,
        contactEmail = contactEmail,
        contactPhone = contactPhone,
        address = address,
        logoLocalPath = logoLocalPath,
        logoBase64 = logoBase64,
        signatureBase64 = signatureBase64,
        brandColorHex = brandColorHex,
        createdAt = existingCreatedAt ?: createdAt.takeIf { it > 0L } ?: nowMillis,
        updatedAt = nowMillis
    )

fun MasterProjectEntity.toDomain(): MasterProject = MasterProject(
    id = id,
    name = name,
    projectCode = projectCode,
    clientName = clientName,
    clientContactName = clientContactName,
    clientEmail = clientEmail,
    clientPhone = clientPhone,
    siteAddress = siteAddress,
    defaultInspectorName = defaultInspectorName,
    description = description,
    useGlobalCompanyProfile = useGlobalCompanyProfile,
    customCompanyName = customCompanyName,
    customCompanyTagline = customCompanyTagline,
    customInspectorName = customInspectorName,
    customInspectorTitle = customInspectorTitle,
    customContactEmail = customContactEmail,
    customContactPhone = customContactPhone,
    customCompanyAddress = customCompanyAddress,
    customLogoLocalPath = customLogoLocalPath,
    customLogoBase64 = customLogoBase64,
    customSignatureBase64 = customSignatureBase64,
    customBrandColorHex = customBrandColorHex,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun MasterProject.toEntity(
    resolvedId: String = id,
    nowMillis: Long = System.currentTimeMillis(),
    existingCreatedAt: Long? = null
): MasterProjectEntity = MasterProjectEntity(
    id = resolvedId,
    name = name,
    projectCode = projectCode,
    clientName = clientName,
    clientContactName = clientContactName,
    clientEmail = clientEmail,
    clientPhone = clientPhone,
    siteAddress = siteAddress,
    defaultInspectorName = defaultInspectorName,
    description = description,
    useGlobalCompanyProfile = useGlobalCompanyProfile,
    customCompanyName = customCompanyName,
    customCompanyTagline = customCompanyTagline,
    customInspectorName = customInspectorName,
    customInspectorTitle = customInspectorTitle,
    customContactEmail = customContactEmail,
    customContactPhone = customContactPhone,
    customCompanyAddress = customCompanyAddress,
    customLogoLocalPath = customLogoLocalPath,
    customLogoBase64 = customLogoBase64,
    customSignatureBase64 = customSignatureBase64,
    customBrandColorHex = customBrandColorHex,
    createdAt = existingCreatedAt ?: createdAt.takeIf { it > 0L } ?: nowMillis,
    updatedAt = nowMillis
)

fun ProjectIntervenantEntity.toDomain(): ProjectIntervenant = ProjectIntervenant(
    id = id,
    masterProjectId = masterProjectId,
    name = name,
    roleOrLot = roleOrLot,
    company = company,
    email = email,
    phone = phone,
    sortOrder = sortOrder
)

fun ProjectIntervenant.toEntity(
    resolvedId: String = id,
    resolvedMasterProjectId: String = masterProjectId,
    resolvedSortOrder: Long = sortOrder
): ProjectIntervenantEntity = ProjectIntervenantEntity(
    id = resolvedId,
    masterProjectId = resolvedMasterProjectId,
    name = name,
    roleOrLot = roleOrLot,
    company = company,
    email = email,
    phone = phone,
    sortOrder = resolvedSortOrder
)

fun ProjectPlanEntity.toDomain(): ProjectPlan = ProjectPlan(
    id = id,
    masterProjectId = masterProjectId,
    title = title,
    pdfLocalPath = pdfLocalPath,
    pageCount = pageCount.coerceAtLeast(1),
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ProjectPlan.toEntity(
    resolvedId: String = id,
    resolvedMasterProjectId: String = masterProjectId,
    nowMillis: Long = System.currentTimeMillis(),
    existingCreatedAt: Long? = null
): ProjectPlanEntity = ProjectPlanEntity(
    id = resolvedId,
    masterProjectId = resolvedMasterProjectId,
    title = title,
    pdfLocalPath = pdfLocalPath,
    pageCount = pageCount.coerceAtLeast(1),
    createdAt = existingCreatedAt ?: createdAt.takeIf { it > 0L } ?: nowMillis,
    updatedAt = nowMillis
)

fun SiteProjectEntity.toDomain(): SiteProject = SiteProject(
    id = id,
    masterProjectId = masterProjectId,
    visitNumber = visitNumber,
    visitTitle = visitTitle,
    projectName = projectName,
    projectCode = projectCode,
    clientName = clientName,
    clientContactName = clientContactName,
    clientEmail = clientEmail,
    clientPhone = clientPhone,
    siteAddress = siteAddress,
    visitDate = visitDate,
    inspectorName = inspectorName,
    weatherConditions = weatherConditions,
    status = status,
    executiveSummary = executiveSummary,
    observationCount = observationCount,
    attendeeIntervenantIds = attendeeIntervenantIdsCsv
        .split(',')
        .map { it.trim() }
        .filter { it.isNotBlank() },
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SiteProject.toEntity(
    resolvedId: String = id,
    resolvedMasterProjectId: String = masterProjectId,
    nowMillis: Long = System.currentTimeMillis(),
    existingCreatedAt: Long? = null,
    resolvedCount: Long = observationCount
): SiteProjectEntity = SiteProjectEntity(
    id = resolvedId,
    masterProjectId = resolvedMasterProjectId,
    visitNumber = visitNumber.coerceAtLeast(1),
    visitTitle = visitTitle,
    projectName = projectName,
    projectCode = projectCode,
    clientName = clientName,
    clientContactName = clientContactName,
    clientEmail = clientEmail,
    clientPhone = clientPhone,
    siteAddress = siteAddress,
    visitDate = visitDate,
    inspectorName = inspectorName,
    weatherConditions = weatherConditions,
    status = parsedStatus.name,
    executiveSummary = executiveSummary,
    observationCount = resolvedCount,
    attendeeIntervenantIdsCsv = attendeeIntervenantIds
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(","),
    createdAt = existingCreatedAt ?: createdAt.takeIf { it > 0L } ?: nowMillis,
    updatedAt = nowMillis
)

fun SiteObservationEntity.toDomain(): SiteObservation = SiteObservation(
    id = id,
    projectId = projectId,
    title = title,
    locationZone = locationZone,
    category = category,
    severity = severity,
    visaStatus = visaStatus,
    subject = subject,
    resolutionStatus = resolutionStatus,
    assignedTo = assignedTo,
    dueDate = dueDate,
    rawComment = rawComment,
    professionalComment = professionalComment,
    recommendedAction = recommendedAction,
    photoLocalPath = photoLocalPath,
    photoBase64 = photoBase64,
    planId = planId,
    planPageIndex = planPageIndex,
    planPinX = planPinX,
    planPinY = planPinY,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SiteObservation.toEntity(
    resolvedId: String = id,
    resolvedProjectId: String = projectId,
    resolvedSortOrder: Long = sortOrder,
    nowMillis: Long = System.currentTimeMillis(),
    existingCreatedAt: Long? = null
): SiteObservationEntity = SiteObservationEntity(
    id = resolvedId,
    projectId = resolvedProjectId,
    title = title,
    locationZone = locationZone,
    category = parsedCategory.name,
    severity = parsedSeverity.name,
    visaStatus = parsedVisaStatus.name,
    subject = subject,
    resolutionStatus = parsedResolution.name,
    assignedTo = assignedTo,
    dueDate = dueDate,
    rawComment = rawComment,
    professionalComment = professionalComment,
    recommendedAction = recommendedAction,
    photoLocalPath = photoLocalPath,
    photoBase64 = photoBase64,
    planId = planId,
    planPageIndex = planPageIndex.coerceAtLeast(0),
    planPinX = planPinX,
    planPinY = planPinY,
    sortOrder = resolvedSortOrder,
    createdAt = existingCreatedAt ?: createdAt.takeIf { it > 0L } ?: nowMillis,
    updatedAt = nowMillis
)
