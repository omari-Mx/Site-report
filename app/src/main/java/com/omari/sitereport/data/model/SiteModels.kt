package com.omari.sitereport.data.model

import androidx.annotation.Keep

enum class ProjectStatus(val label: String) {
    DRAFT("Draft"),
    IN_PROGRESS("In Progress"),
    READY("Ready for Client"),
    ARCHIVED("Archived");

    companion object {
        fun fromRaw(raw: String?): ProjectStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAFT
    }
}

enum class ObservationCategory(val label: String) {
    STRUCTURAL("Structural"),
    MEP("MEP & Systems"),
    SAFETY("Safety"),
    FINISHING("Finishing"),
    EXTERIOR("Exterior"),
    GENERAL("General");

    companion object {
        fun fromRaw(raw: String?): ObservationCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

enum class ObservationSeverity(val label: String) {
    INFO("Info"),
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String?): ObservationSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INFO
    }
}

enum class ResolutionStatus(val label: String) {
    OPEN("Open"),
    IN_PROGRESS("In Progress"),
    RESOLVED("Resolved");

    fun next(): ResolutionStatus = when (this) {
        OPEN -> IN_PROGRESS
        IN_PROGRESS -> RESOLVED
        RESOLVED -> OPEN
    }

    companion object {
        fun fromRaw(raw: String?): ResolutionStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

enum class ReportLanguage(
    val label: String,
    val languageTag: String,
    val isRtl: Boolean,
    val promptInstruction: String
) {
    FRENCH(
        label = "Français",
        languageTag = "fr-FR",
        isRtl = false,
        promptInstruction = "Write all output fields in polished, professional French (français technique/professionnel)."
    ),
    ENGLISH(
        label = "English",
        languageTag = "en-US",
        isRtl = false,
        promptInstruction = "Write all output fields in clear, professional English."
    ),
    ARABIC(
        label = "العربية",
        languageTag = "ar-MA",
        isRtl = true,
        promptInstruction = "Write all output fields in formal, professional Modern Standard Arabic (العربية الفصحى الهندسية) suitable for architectural and construction site inspection reports."
    )
}

enum class DictationLanguage(
    val label: String,
    val shortLabel: String,
    val languageTag: String
) {
    DARIJA("الدارجة (Darija)", "Darija", "ar-MA"),
    ARABIC("العربية", "العربية", "ar-SA"),
    FRENCH("Français", "FR", "fr-FR"),
    ENGLISH("English", "EN", "en-US");

    companion object {
        fun defaultForReportLanguage(reportLanguage: ReportLanguage): DictationLanguage = when (reportLanguage) {
            ReportLanguage.ARABIC -> DARIJA
            ReportLanguage.FRENCH -> FRENCH
            ReportLanguage.ENGLISH -> ENGLISH
        }
    }
}

enum class ReformulationTone(val label: String, val instruction: String) {
    FORMAL_ENGINEERING(
        label = "Formal Technical",
        instruction = "Write a formal construction and architectural site inspection paragraph using precise engineering terminology, objective third-person voice, clear location reference, and technical accuracy."
    ),
    CLIENT_FRIENDLY(
        label = "Client-Friendly",
        instruction = "Write a clear, reassuring, executive-ready observation paragraph that a non-technical client or property owner can easily understand while maintaining professional authority."
    ),
    CONCISE_PUNCHLIST(
        label = "Punch-List",
        instruction = "Write a crisp, action-oriented contractor punch-list paragraph stating the factual defect or condition followed by clear remediation criteria."
    ),
    CONTRACTUAL_AUDIT(
        label = "Contractual / Audit",
        instruction = "Write a rigorous, audit-ready site observation paragraph suitable for formal contract administration, emphasizing factual conditions, workmanship standards, and compliance verification."
    )
}

enum class ReformulationRefinement(val label: String, val directive: String) {
    MORE_FORMAL(
        label = "More Formal",
        directive = "Elevate the phrasing to highly formal architectural and structural engineering report language while keeping every factual detail accurate."
    ),
    MORE_CONCISE(
        label = "More Concise",
        directive = "Tighten the observation paragraph to 2 to 3 crisp, high-impact sentences without losing any technical facts or location details."
    ),
    SAFETY_EMPHASIS(
        label = "Safety Focus",
        directive = "Foreground site health, safety, and hazard mitigation implications clearly in both the observation paragraph and recommended action."
    ),
    CODE_COMPLIANCE(
        label = "Spec & QA Focus",
        directive = "Frame the observation around workmanship tolerances, project specifications, and quality assurance verification prior to sign-off."
    ),
    CLIENT_PLAIN(
        label = "Simpler for Client",
        directive = "Rewrite using accessible, jargon-free executive language that a property owner or client stakeholder can grasp immediately."
    )
}

data class PdfReportOptions(
    val includeExecutiveSummary: Boolean = true,
    val includeActionTable: Boolean = true,
    val includeAnnotatedPlans: Boolean = true,
    val includeSignatureBlock: Boolean = true
)

@Keep
data class CompanyProfile(
    val id: String = "",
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

val INTERVENANT_ROLE_PRESETS = listOf(
    "Maître d'Ouvrage (MOA)",
    "Maître d'Œuvre (MOE)",
    "Architecte",
    "Bureau de Contrôle",
    "BET Structure",
    "BET Fluides / CVC",
    "Gros Œuvre",
    "CFO – Courants Forts",
    "CFA – Courants Faibles",
    "SSI – Sécurité Incendie",
    "Électricité",
    "Plomberie / Sanitaire",
    "Second Œuvre",
    "Coordinateur SPS",
    "Entreprise Générale"
)

@Keep
data class ProjectIntervenant(
    val id: String = "",
    val masterProjectId: String = "",
    val name: String = "",
    val roleOrLot: String = "",
    val company: String = "",
    val email: String = "",
    val phone: String = "",
    val sortOrder: Long = 0L
) {
    val displayLabel: String
        get() = buildString {
            append(name.ifBlank { company })
            if (roleOrLot.isNotBlank()) {
                if (isNotEmpty()) append(" – ")
                append(roleOrLot)
            }
        }
}

@Keep
data class ProjectPlan(
    val id: String = "",
    val masterProjectId: String = "",
    val title: String = "",
    val pdfLocalPath: String = "",
    val pageCount: Int = 1,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Keep
data class MasterProject(
    val id: String = "",
    val name: String = "",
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
) {
    fun resolveEffectiveCompanyProfile(globalProfile: CompanyProfile?): CompanyProfile? {
        if (useGlobalCompanyProfile) return globalProfile
        return CompanyProfile(
            id = "project_company_$id",
            companyName = customCompanyName.ifBlank { globalProfile?.companyName.orEmpty() },
            tagline = customCompanyTagline.ifBlank { globalProfile?.tagline.orEmpty() },
            inspectorName = customInspectorName.ifBlank {
                defaultInspectorName.ifBlank { globalProfile?.inspectorName.orEmpty() }
            },
            inspectorTitle = customInspectorTitle.ifBlank { globalProfile?.inspectorTitle.orEmpty() },
            contactEmail = customContactEmail.ifBlank { globalProfile?.contactEmail.orEmpty() },
            contactPhone = customContactPhone.ifBlank { globalProfile?.contactPhone.orEmpty() },
            address = customCompanyAddress.ifBlank { globalProfile?.address.orEmpty() },
            logoLocalPath = customLogoLocalPath,
            logoBase64 = customLogoBase64,
            signatureBase64 = customSignatureBase64.ifBlank { globalProfile?.signatureBase64.orEmpty() },
            brandColorHex = customBrandColorHex.ifBlank { globalProfile?.brandColorHex ?: "#1E3A5F" },
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}

@Keep
data class SiteProject(
    val id: String = "",
    val masterProjectId: String = "",
    val visitNumber: Int = 1,
    val visitTitle: String = "",
    val projectName: String = "",
    val projectCode: String = "",
    val clientName: String = "",
    val clientContactName: String = "",
    val clientEmail: String = "",
    val clientPhone: String = "",
    val siteAddress: String = "",
    val visitDate: String = "",
    val inspectorName: String = "",
    val weatherConditions: String = "",
    val status: String = ProjectStatus.IN_PROGRESS.name,
    val executiveSummary: String = "",
    val observationCount: Long = 0L,
    val attendeeIntervenantIds: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val parsedStatus: ProjectStatus
        get() = ProjectStatus.fromRaw(status)

    val displayVisitTitle: String
        get() = visitTitle.ifBlank { "Visit #$visitNumber" }
}

enum class ObservationVisaStatus(
    val code: String,
    val label: String,
    val shortLabel: String
) {
    VSO(
        code = "VSO",
        label = "Validé sans observation",
        shortLabel = "Validé sans obs."
    ),
    VO(
        code = "VO",
        label = "Validé avec observation (commentaire mineur)",
        shortLabel = "Validé avec obs."
    ),
    RF(
        code = "RF",
        label = "Refusé",
        shortLabel = "Refusé"
    ),
    NC(
        code = "NC",
        label = "Non concerné",
        shortLabel = "Non concerné"
    );

    fun next(): ObservationVisaStatus = when (this) {
        VSO -> VO
        VO -> RF
        RF -> NC
        NC -> VSO
    }

    companion object {
        fun fromRaw(raw: String?): ObservationVisaStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VO
    }
}

data class TechnicalSubjectPreset(
    val code: String,
    val label: String
)

val TECHNICAL_SUBJECT_PRESETS = listOf(
    TechnicalSubjectPreset("CFO", "Courants Forts"),
    TechnicalSubjectPreset("CFA", "Courants Faibles"),
    TechnicalSubjectPreset("SSI", "Sécurité Incendie (SSI)"),
    TechnicalSubjectPreset("ELEC", "Électricité"),
    TechnicalSubjectPreset("STR", "Structure"),
    TechnicalSubjectPreset("FLD", "Fluides"),
    TechnicalSubjectPreset("CVC", "CVC"),
    TechnicalSubjectPreset("PLB", "Plomberie"),
    TechnicalSubjectPreset("EVAC", "Évacuation"),
    TechnicalSubjectPreset("PCI", "Protection Incendie"),
    TechnicalSubjectPreset("SPK", "Sprinklage")
)

@Keep
data class SiteObservation(
    val id: String = "",
    val projectId: String = "",
    val title: String = "",
    val locationZone: String = "",
    val category: String = ObservationCategory.GENERAL.name,
    val severity: String = ObservationSeverity.MEDIUM.name,
    val visaStatus: String = ObservationVisaStatus.VO.name,
    val subject: String = "",
    val resolutionStatus: String = ResolutionStatus.OPEN.name,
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
) {
    val parsedCategory: ObservationCategory
        get() = ObservationCategory.fromRaw(category)

    val parsedSeverity: ObservationSeverity
        get() = ObservationSeverity.fromRaw(severity)

    val parsedVisaStatus: ObservationVisaStatus
        get() = ObservationVisaStatus.fromRaw(visaStatus)

    val parsedResolution: ResolutionStatus
        get() = ResolutionStatus.fromRaw(resolutionStatus)

    val effectiveReportText: String
        get() = professionalComment.ifBlank { rawComment }

    val hasPlanPin: Boolean
        get() = planId.isNotBlank() && planPinX in 0f..1f && planPinY in 0f..1f
}

data class ReformulatedObservation(
    val suggestedTitle: String,
    val professionalComment: String,
    val recommendedAction: String,
    val suggestedCategory: ObservationCategory,
    val suggestedSeverity: ObservationSeverity,
    val transcribedSpeech: String = "",
    val keyFindings: List<String> = emptyList()
)
