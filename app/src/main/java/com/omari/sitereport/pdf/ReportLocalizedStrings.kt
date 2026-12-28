package com.omari.sitereport.pdf

import com.omari.sitereport.data.model.ObservationCategory
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReportStrings(
    val language: ReportLanguage,
    val reportHeaderPrefix: String,
    val visitLabel: String,
    val dateLabel: String,
    val clientLabel: String,
    val projectCodeLabel: String,
    val clientContactLabel: String,
    val weatherLabel: String,
    val inspectorLabel: String,
    val observationsLabel: String,
    val siteAddressLabel: String,
    val statusLabel: String,
    val itemsLoggedFormat: (Int) -> String,
    val intervenantsHeaderFormat: (Int) -> String,
    val colName: String,
    val colRoleOrLot: String,
    val colCompany: String,
    val colContact: String,
    val colPresence: String,
    val presenceListed: String,
    val presencePresent: String,
    val presenceAbsent: String,
    val executiveSummaryTitle: String,
    val visaChartTitle: String,
    val visaChartCountFormat: (Int) -> String,
    val subjectsSummaryPrefix: String,
    val actionRegisterTitle: String,
    val colNumber: String,
    val colObservationZone: String,
    val colSubject: String,
    val colVisaState: String,
    val colSeverity: String,
    val colAssignedTo: String,
    val colDueDate: String,
    val colResolution: String,
    val annotatedPlansSectionTitle: String,
    val annotatedPlanHeaderFormat: (planTitle: String, pageNum: Int, totalPages: Int, pinCount: Int) -> String,
    val planLegendTitle: String,
    val planLegendContinuationTitle: String,
    val planLegendHint: String,
    val planLegendRowFormat: (num: Int, title: String, zone: String, visaCode: String, linkTag: String) -> String,
    val detailedObservationsTitle: String,
    val noObservationsMessage: String,
    val zoneLabel: String,
    val subjectLotLabel: String,
    val visaStatusLabel: String,
    val assignedLabel: String,
    val dueLabel: String,
    val resolutionLabel: String,
    val planLocationFormat: (num: Int, planTitle: String, pageNum: Int) -> String,
    val viewPlanPinLabel: String,
    val recommendedActionTitle: String,
    val inspectorSignOffTitle: String,
    val preparedByFormat: (name: String, date: String) -> String,
    val footerPreparedByFormat: (company: String, visitTitle: String, date: String) -> String,
    val pageCounterFormat: (pageNum: Int) -> String,
    val defaultCompanyName: String,
    val defaultVisitTitleFormat: (Int) -> String,
    val emailSubjectFormat: (String) -> String,
    val emailBodyFormat: (formatLabel: String, projectTitle: String) -> String
)

object ReportLocalizedStrings {

    const val EMPTY_VALUE = "—"

    /**
     * Resolves a report language to French, English, or Arabic for report export consistency.
     */
    fun normalizeForReport(language: ReportLanguage): ReportLanguage = when (language) {
        ReportLanguage.FRENCH -> ReportLanguage.FRENCH
        ReportLanguage.ARABIC -> ReportLanguage.ARABIC
        ReportLanguage.ENGLISH -> ReportLanguage.ENGLISH
    }

    fun localeFor(language: ReportLanguage): Locale = when (normalizeForReport(language)) {
        ReportLanguage.FRENCH -> Locale.FRENCH
        ReportLanguage.ARABIC -> Locale.forLanguageTag("ar-MA")
        ReportLanguage.ENGLISH -> Locale.US
    }

    fun of(language: ReportLanguage): ReportStrings = when (normalizeForReport(language)) {
        ReportLanguage.FRENCH -> frenchStrings()
        ReportLanguage.ARABIC -> arabicStrings()
        ReportLanguage.ENGLISH -> englishStrings()
    }

    fun localizedSeverity(severity: ObservationSeverity, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (severity) {
                ObservationSeverity.INFO -> "Info"
                ObservationSeverity.LOW -> "Faible"
                ObservationSeverity.MEDIUM -> "Moyenne"
                ObservationSeverity.HIGH -> "Élevée"
                ObservationSeverity.CRITICAL -> "Critique"
            }
            ReportLanguage.ARABIC -> when (severity) {
                ObservationSeverity.INFO -> "معلومة"
                ObservationSeverity.LOW -> "منخفضة"
                ObservationSeverity.MEDIUM -> "متوسطة"
                ObservationSeverity.HIGH -> "مرتفعة"
                ObservationSeverity.CRITICAL -> "حرجة"
            }
            ReportLanguage.ENGLISH -> severity.label
        }

    fun localizedSeverityShort(severity: ObservationSeverity, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (severity) {
                ObservationSeverity.INFO -> "INFO"
                ObservationSeverity.LOW -> "FAIBLE"
                ObservationSeverity.MEDIUM -> "MOY."
                ObservationSeverity.HIGH -> "ÉLEVÉE"
                ObservationSeverity.CRITICAL -> "CRIT."
            }
            ReportLanguage.ARABIC -> when (severity) {
                ObservationSeverity.INFO -> "معلومة"
                ObservationSeverity.LOW -> "منخفض"
                ObservationSeverity.MEDIUM -> "متوسط"
                ObservationSeverity.HIGH -> "مرتفع"
                ObservationSeverity.CRITICAL -> "حرج"
            }
            ReportLanguage.ENGLISH -> when (severity) {
                ObservationSeverity.INFO -> "INFO"
                ObservationSeverity.LOW -> "LOW"
                ObservationSeverity.MEDIUM -> "MED"
                ObservationSeverity.HIGH -> "HIGH"
                ObservationSeverity.CRITICAL -> "CRIT"
            }
        }

    fun localizedCategory(category: ObservationCategory, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (category) {
                ObservationCategory.STRUCTURAL -> "Structure"
                ObservationCategory.MEP -> "CVC / Fluides"
                ObservationCategory.SAFETY -> "Sécurité"
                ObservationCategory.FINISHING -> "Finitions"
                ObservationCategory.EXTERIOR -> "Extérieur"
                ObservationCategory.GENERAL -> "Général"
            }
            ReportLanguage.ARABIC -> when (category) {
                ObservationCategory.STRUCTURAL -> "الهيكل الإنشائي"
                ObservationCategory.MEP -> "التقنيات والسباكة"
                ObservationCategory.SAFETY -> "السلامة"
                ObservationCategory.FINISHING -> "التشطيبات"
                ObservationCategory.EXTERIOR -> "الأعمال الخارجية"
                ObservationCategory.GENERAL -> "عام"
            }
            ReportLanguage.ENGLISH -> category.label
        }

    fun localizedCategoryCode(category: ObservationCategory, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (category) {
                ObservationCategory.STRUCTURAL -> "STRUCTURE"
                ObservationCategory.MEP -> "CVC / LOTS TECH."
                ObservationCategory.SAFETY -> "SÉCURITÉ"
                ObservationCategory.FINISHING -> "FINITIONS"
                ObservationCategory.EXTERIOR -> "EXTÉRIEUR"
                ObservationCategory.GENERAL -> "GÉNÉRAL"
            }
            ReportLanguage.ARABIC -> when (category) {
                ObservationCategory.STRUCTURAL -> "الهيكل"
                ObservationCategory.MEP -> "الأعمال التقنية"
                ObservationCategory.SAFETY -> "السلامة"
                ObservationCategory.FINISHING -> "التشطيبات"
                ObservationCategory.EXTERIOR -> "الخارجي"
                ObservationCategory.GENERAL -> "عام"
            }
            ReportLanguage.ENGLISH -> when (category) {
                ObservationCategory.STRUCTURAL -> "STRUCTURAL"
                ObservationCategory.MEP -> "MEP & SYSTEMS"
                ObservationCategory.SAFETY -> "SAFETY"
                ObservationCategory.FINISHING -> "FINISHING"
                ObservationCategory.EXTERIOR -> "EXTERIOR"
                ObservationCategory.GENERAL -> "GENERAL"
            }
        }

    fun localizedResolution(status: ResolutionStatus, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (status) {
                ResolutionStatus.OPEN -> "Ouvert"
                ResolutionStatus.IN_PROGRESS -> "En cours"
                ResolutionStatus.RESOLVED -> "Levée"
            }
            ReportLanguage.ARABIC -> when (status) {
                ResolutionStatus.OPEN -> "مفتوحة"
                ResolutionStatus.IN_PROGRESS -> "قيد المعالجة"
                ResolutionStatus.RESOLVED -> "تمت المعالجة"
            }
            ReportLanguage.ENGLISH -> status.label
        }

    fun localizedProjectStatus(status: ProjectStatus, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> when (status) {
                ProjectStatus.DRAFT -> "Brouillon"
                ProjectStatus.IN_PROGRESS -> "En cours"
                ProjectStatus.READY -> "Prêt pour le client"
                ProjectStatus.ARCHIVED -> "Archivé"
            }
            ReportLanguage.ARABIC -> when (status) {
                ProjectStatus.DRAFT -> "مسودة"
                ProjectStatus.IN_PROGRESS -> "قيد التنفيذ"
                ProjectStatus.READY -> "جاهز للعميل"
                ProjectStatus.ARCHIVED -> "مؤرشف"
            }
            ReportLanguage.ENGLISH -> status.label
        }

    fun localizedVisaShort(status: ObservationVisaStatus, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> status.shortLabel
            ReportLanguage.ARABIC -> when (status) {
                ObservationVisaStatus.VSO -> "معتمد دون ملاحظات"
                ObservationVisaStatus.VO -> "معتمد مع ملاحظات"
                ObservationVisaStatus.RF -> "مرفوض"
                ObservationVisaStatus.NC -> "غير معني"
            }
            ReportLanguage.ENGLISH -> when (status) {
                ObservationVisaStatus.VSO -> "Approved (no comment)"
                ObservationVisaStatus.VO -> "Approved w/ comment"
                ObservationVisaStatus.RF -> "Rejected"
                ObservationVisaStatus.NC -> "Not applicable"
            }
        }

    fun localizedVisaFull(status: ObservationVisaStatus, language: ReportLanguage): String =
        when (normalizeForReport(language)) {
            ReportLanguage.FRENCH -> status.label
            ReportLanguage.ARABIC -> when (status) {
                ObservationVisaStatus.VSO -> "معتمد بدون ملاحظات"
                ObservationVisaStatus.VO -> "معتمد مع ملاحظات (تعليق بسيط)"
                ObservationVisaStatus.RF -> "مرفوض"
                ObservationVisaStatus.NC -> "غير معني"
            }
            ReportLanguage.ENGLISH -> when (status) {
                ObservationVisaStatus.VSO -> "Approved without observations"
                ObservationVisaStatus.VO -> "Approved with observations"
                ObservationVisaStatus.RF -> "Rejected"
                ObservationVisaStatus.NC -> "Not applicable"
            }
        }

    /**
     * Resolves all technical subjects / lots for an observation.
     * Always falls back to the observation's category (including GENERAL / GÉNÉRAL)
     * when no custom technical subject was entered so every observation is accounted for.
     */
    fun resolveEffectiveSubjectTokens(
        observation: SiteObservation,
        language: ReportLanguage
    ): List<String> {
        val explicit = observation.subject
            .split("/", ",", ";")
            .map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
        return if (explicit.isNotEmpty()) {
            explicit
        } else {
            listOf(localizedCategoryCode(observation.parsedCategory, language))
        }
    }

    /**
     * Display value for the Action Register SUJET / SUBJECT column and detail metadata.
     * Never returns blank or "—" — falls back to the localized category (e.g. GENERAL / GÉNÉRAL).
     */
    fun resolveEffectiveSubjectDisplay(
        observation: SiteObservation,
        language: ReportLanguage
    ): String = resolveEffectiveSubjectTokens(observation, language).joinToString(" / ")

    /**
     * Parses common stored visit/due date strings and formats them cleanly according to
     * the selected report language (FR: "26 déc. 2026", EN: "Dec 26, 2026").
     * Returns "—" when blank.
     */
    fun formatDate(rawDate: String, language: ReportLanguage): String {
        val trimmed = rawDate.trim()
        if (trimmed.isBlank()) return EMPTY_VALUE
        val parsed = parseKnownDate(trimmed) ?: return trimmed
        return formatTimestamp(parsed.time, language)
    }

    fun formatTimestamp(timestampMillis: Long, language: ReportLanguage): String {
        val normalized = normalizeForReport(language)
        val pattern = when (normalized) {
            ReportLanguage.FRENCH -> "dd MMM yyyy"
            ReportLanguage.ARABIC -> "dd MMM yyyy"
            ReportLanguage.ENGLISH -> "MMM dd, yyyy"
        }
        val locale = localeFor(normalized)
        return SimpleDateFormat(pattern, locale).format(Date(timestampMillis))
    }

    fun formatVisitTitle(visitTitle: String, visitNumber: Int, language: ReportLanguage): String {
        val trimmed = visitTitle.trim()
        if (trimmed.isBlank()) {
            return of(language).defaultVisitTitleFormat(visitNumber.coerceAtLeast(1))
        }
        val normalized = normalizeForReport(language)
        val autoMatch = Regex("""^(?:Visit\s*#|Visite\s*n°\s*)(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (autoMatch != null) {
            val num = autoMatch.groupValues[1]
            return when (normalized) {
                ReportLanguage.FRENCH -> "Visite n°$num"
                ReportLanguage.ARABIC -> "الزيارة رقم $num"
                ReportLanguage.ENGLISH -> "Visit #$num"
            }
        }
        return trimmed
    }

    fun valueOrDash(raw: String?): String = raw?.trim()?.takeIf { it.isNotBlank() } ?: EMPTY_VALUE

    private fun parseKnownDate(raw: String): Date? {
        val patterns = listOf(
            "MMM dd, yyyy" to Locale.US,
            "MMMM dd, yyyy" to Locale.US,
            "dd MMM yyyy" to Locale.FRENCH,
            "dd MMMM yyyy" to Locale.FRENCH,
            "dd MMM yyyy" to Locale.US,
            "yyyy-MM-dd" to Locale.US,
            "dd/MM/yyyy" to Locale.FRENCH,
            "MM/dd/yyyy" to Locale.US
        )
        for ((pattern, locale) in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, locale).apply { isLenient = false }.parse(raw)
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun frenchStrings(): ReportStrings = ReportStrings(
        language = ReportLanguage.FRENCH,
        reportHeaderPrefix = "COMPTE RENDU DE VISITE DE CHANTIER",
        visitLabel = "VISITE",
        dateLabel = "DATE",
        clientLabel = "CLIENT",
        projectCodeLabel = "CODE PROJET",
        clientContactLabel = "CONTACT CLIENT",
        weatherLabel = "MÉTÉO",
        inspectorLabel = "INSPECTEUR",
        observationsLabel = "OBSERVATIONS",
        siteAddressLabel = "ADRESSE DU SITE",
        statusLabel = "STATUT",
        itemsLoggedFormat = { count -> "$count relevée${if (count > 1) "s" else ""}" },
        intervenantsHeaderFormat = { count -> "INTERVENANTS DU PROJET ($count)" },
        colName = "NOM",
        colRoleOrLot = "RÔLE / LOT",
        colCompany = "ENTREPRISE",
        colContact = "CONTACT",
        colPresence = "PRÉSENCE",
        presenceListed = "Inscrit",
        presencePresent = "Présent",
        presenceAbsent = "Absent",
        executiveSummaryTitle = "SYNTHÈSE DE LA VISITE",
        visaChartTitle = "DIAGRAMME DES STATUTS (% ÉTAT)",
        visaChartCountFormat = { count -> "$count observation${if (count > 1) "s" else ""}" },
        subjectsSummaryPrefix = "Sujets / Lots : ",
        actionRegisterTitle = "REGISTRE DES ACTIONS ET SYNTHÈSE DES STATUTS",
        colNumber = "#",
        colObservationZone = "OBSERVATION / ZONE",
        colSubject = "SUJET / LOT",
        colVisaState = "ÉTAT",
        colSeverity = "GRAVITÉ",
        colAssignedTo = "ATTRIBUÉ À",
        colDueDate = "ÉCHÉANCE",
        colResolution = "STATUT",
        annotatedPlansSectionTitle = "PLANS ANNOTÉS & LOCALISATION DES REMARQUES",
        annotatedPlanHeaderFormat = { title, pageNum, totalPages, pinCount ->
            "PLAN ANNOTÉ : $title  (Page $pageNum/$totalPages) • $pinCount repère${if (pinCount > 1) "s" else ""}"
        },
        planLegendTitle = "LÉGENDE DES REPÈRES (CLIQUER POUR ALLER AU COMMENTAIRE)",
        planLegendContinuationTitle = "LÉGENDE DES REPÈRES (SUITE)",
        planLegendHint = "Les pastilles numérotées sur le plan correspondent aux observations détaillées ci-après.",
        planLegendRowFormat = { num, title, zone, visaCode, linkTag ->
            "#$num — $title" +
                (if (zone.isNotBlank()) " ($zone)" else "") +
                "  [$visaCode]$linkTag"
        },
        detailedObservationsTitle = "OBSERVATIONS DÉTAILLÉES DE LA VISITE",
        noObservationsMessage = "Aucune observation enregistrée pour cette visite.",
        zoneLabel = "Zone",
        subjectLotLabel = "Sujet / Lot",
        visaStatusLabel = "État",
        assignedLabel = "Attribué à",
        dueLabel = "Échéance",
        resolutionLabel = "Statut",
        planLocationFormat = { num, planTitle, pageNum ->
            "Repère #$num sur le plan « $planTitle » (Page $pageNum)"
        },
        viewPlanPinLabel = "[Voir le repère]",
        recommendedActionTitle = "ACTION RECOMMANDÉE",
        inspectorSignOffTitle = "VALIDATION DE L'INSPECTEUR",
        preparedByFormat = { name, date -> "Établi par : $name   •   Date : $date" },
        footerPreparedByFormat = { company, visitTitle, date ->
            "Établi par $company • $visitTitle • $date"
        },
        pageCounterFormat = { pageNum -> "Page $pageNum" },
        defaultCompanyName = "Votre Entreprise",
        defaultVisitTitleFormat = { num -> "Visite n°$num" },
        emailSubjectFormat = { title -> "Compte rendu de visite – $title" },
        emailBodyFormat = { formatLabel, title ->
            "Veuillez trouver ci-joint le compte rendu de visite de chantier ($formatLabel) pour le projet $title."
        }
    )

    private fun englishStrings(): ReportStrings = ReportStrings(
        language = ReportLanguage.ENGLISH,
        reportHeaderPrefix = "SITE VISIT INSPECTION REPORT",
        visitLabel = "VISIT",
        dateLabel = "DATE",
        clientLabel = "CLIENT",
        projectCodeLabel = "PROJECT CODE",
        clientContactLabel = "CLIENT CONTACT",
        weatherLabel = "WEATHER",
        inspectorLabel = "INSPECTOR",
        observationsLabel = "OBSERVATIONS",
        siteAddressLabel = "SITE ADDRESS",
        statusLabel = "STATUS",
        itemsLoggedFormat = { count -> "$count item${if (count == 1) "" else "s"} logged" },
        intervenantsHeaderFormat = { count -> "PROJECT STAKEHOLDERS ($count)" },
        colName = "NAME",
        colRoleOrLot = "ROLE / TRADE",
        colCompany = "COMPANY",
        colContact = "CONTACT",
        colPresence = "ATTENDANCE",
        presenceListed = "Listed",
        presencePresent = "Present",
        presenceAbsent = "Absent",
        executiveSummaryTitle = "EXECUTIVE SUMMARY",
        visaChartTitle = "STATUS DISTRIBUTION (% VISA)",
        visaChartCountFormat = { count -> "$count observation${if (count == 1) "" else "s"}" },
        subjectsSummaryPrefix = "Subjects / Trades: ",
        actionRegisterTitle = "ACTION REGISTER & STATUS SUMMARY",
        colNumber = "#",
        colObservationZone = "OBSERVATION / ZONE",
        colSubject = "SUBJECT / LOT",
        colVisaState = "VISA",
        colSeverity = "SEVERITY",
        colAssignedTo = "ASSIGNED TO",
        colDueDate = "DUE DATE",
        colResolution = "STATUS",
        annotatedPlansSectionTitle = "ANNOTATED PLANS & OBSERVATION LOCATIONS",
        annotatedPlanHeaderFormat = { title, pageNum, totalPages, pinCount ->
            "ANNOTATED PLAN: $title  (Page $pageNum/$totalPages) • $pinCount pin${if (pinCount == 1) "" else "s"}"
        },
        planLegendTitle = "PIN LEGEND (CLICK TO JUMP TO OBSERVATION)",
        planLegendContinuationTitle = "PIN LEGEND (CONTINUED)",
        planLegendHint = "Numbered markers on the plan correspond directly to the detailed observations below.",
        planLegendRowFormat = { num, title, zone, visaCode, linkTag ->
            "#$num — $title" +
                (if (zone.isNotBlank()) " ($zone)" else "") +
                "  [$visaCode]$linkTag"
        },
        detailedObservationsTitle = "DETAILED SITE OBSERVATIONS",
        noObservationsMessage = "No observations logged for this site visit.",
        zoneLabel = "Zone",
        subjectLotLabel = "Subject / Lot",
        visaStatusLabel = "Visa",
        assignedLabel = "Assigned to",
        dueLabel = "Due",
        resolutionLabel = "Status",
        planLocationFormat = { num, planTitle, pageNum ->
            "Pin #$num on plan \"$planTitle\" (Page $pageNum)"
        },
        viewPlanPinLabel = "[View pin]",
        recommendedActionTitle = "RECOMMENDED ACTION",
        inspectorSignOffTitle = "INSPECTOR SIGN-OFF",
        preparedByFormat = { name, date -> "Prepared by: $name   •   Date: $date" },
        footerPreparedByFormat = { company, visitTitle, date ->
            "Prepared by $company • $visitTitle • $date"
        },
        pageCounterFormat = { pageNum -> "Page $pageNum" },
        defaultCompanyName = "Your Company",
        defaultVisitTitleFormat = { num -> "Visit #$num" },
        emailSubjectFormat = { title -> "Site Visit Report – $title" },
        emailBodyFormat = { formatLabel, title ->
            "Please find attached the site visit inspection report ($formatLabel) for $title."
        }
    )

    private fun arabicStrings(): ReportStrings = ReportStrings(
        language = ReportLanguage.ARABIC,
        reportHeaderPrefix = "تقرير زيارة ميدانية للمشروع",
        visitLabel = "الزيارة",
        dateLabel = "التاريخ",
        clientLabel = "صاحب المشروع / العميل",
        projectCodeLabel = "رمز المشروع",
        clientContactLabel = "جهة اتصال العميل",
        weatherLabel = "حالة الطقس",
        inspectorLabel = "المهندس المشرف",
        observationsLabel = "الملاحظات",
        siteAddressLabel = "عنوان الورش",
        statusLabel = "الحالة",
        itemsLoggedFormat = { count -> "$count ملاحظة مسجلة" },
        intervenantsHeaderFormat = { count -> "المتدخلون في المشروع ($count)" },
        colName = "الاسم",
        colRoleOrLot = "الدور / التخصص",
        colCompany = "الشركة / المقاولة",
        colContact = "التواصل",
        colPresence = "الحضور",
        presenceListed = "مدرج",
        presencePresent = "حاضر",
        presenceAbsent = "غائب",
        executiveSummaryTitle = "الملخص التنفيذي للزيارة",
        visaChartTitle = "مخطط توزيع الحالات (% التأشيرات)",
        visaChartCountFormat = { count -> "$count ملاحظة" },
        subjectsSummaryPrefix = "التخصصات / الأشغال التقنية: ",
        actionRegisterTitle = "سجل الإجراءات وملخص الحالات",
        colNumber = "#",
        colObservationZone = "الملاحظة / المنطقة",
        colSubject = "التخصص / اللوط",
        colVisaState = "التأشيرة",
        colSeverity = "الأهمية",
        colAssignedTo = "المكلف بالتنفيذ",
        colDueDate = "الأجل المحدد",
        colResolution = "الحالة",
        annotatedPlansSectionTitle = "المخططات المؤشرة ومواقع الملاحظات",
        annotatedPlanHeaderFormat = { title, pageNum, totalPages, pinCount ->
            "مخطط مؤشر: $title (صفحة $pageNum/$totalPages) • $pinCount علامة"
        },
        planLegendTitle = "دليل العلامات (انقر للانتقال إلى الملاحظة)",
        planLegendContinuationTitle = "دليل العلامات (تابع)",
        planLegendHint = "الأرقام الظاهرة على المخطط تطابق الملاحظات التفصيلية الواردة أدناه.",
        planLegendRowFormat = { num, title, zone, visaCode, linkTag ->
            "#$num — $title" +
                (if (zone.isNotBlank()) " ($zone)" else "") +
                "  [$visaCode]$linkTag"
        },
        detailedObservationsTitle = "الملاحظات الميدانية التفصيلية",
        noObservationsMessage = "لم يتم تسجيل أي ملاحظات لهذه الزيارة الميدانية.",
        zoneLabel = "المنطقة",
        subjectLotLabel = "التخصص / اللوط",
        visaStatusLabel = "التأشيرة",
        assignedLabel = "المكلف",
        dueLabel = "الأجل",
        resolutionLabel = "الحالة",
        planLocationFormat = { num, planTitle, pageNum ->
            "العلامة #$num على المخطط «$planTitle» (صفحة $pageNum)"
        },
        viewPlanPinLabel = "[عرض الموقع]",
        recommendedActionTitle = "الإجراء التصحيحي الموصى به",
        inspectorSignOffTitle = "اعتماد وتوقيع المهندس المشرف",
        preparedByFormat = { name, date -> "أعدّه: $name   •   التاريخ: $date" },
        footerPreparedByFormat = { company, visitTitle, date ->
            "إعداد $company • $visitTitle • $date"
        },
        pageCounterFormat = { pageNum -> "صفحة $pageNum" },
        defaultCompanyName = "شركتكم الهندسية",
        defaultVisitTitleFormat = { num -> "الزيارة رقم $num" },
        emailSubjectFormat = { title -> "تقرير زيارة ميدانية – $title" },
        emailBodyFormat = { formatLabel, title ->
            "يرجى الاطلاع على تقرير الزيارة الميدانية المرفق ($formatLabel) الخاص بمشروع $title."
        }
    )
}
