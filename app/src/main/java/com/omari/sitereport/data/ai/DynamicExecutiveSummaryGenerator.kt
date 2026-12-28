package com.omari.sitereport.data.ai

import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.pdf.ReportLocalizedStrings
import kotlin.math.roundToInt

/**
 * 100% offline, zero-cost Executive Summary generator.
 *
 * Dynamically computes an accurate, up-to-date Executive Summary from the current
 * list of observations (severity counts, VSO/VO/RF/NC visa breakdown, impacted zones,
 * categories/lots including GENERAL, and assigned contractors) so the report never
 * displays stale or missing executive summary text.
 */
object DynamicExecutiveSummaryGenerator {

    fun generate(
        project: SiteProject,
        observations: List<SiteObservation>,
        language: ReportLanguage
    ): String {
        val normalized = ReportLocalizedStrings.normalizeForReport(language)
        return when (normalized) {
            ReportLanguage.FRENCH -> generateFrench(project, observations)
            ReportLanguage.ARABIC -> generateArabic(project, observations)
            ReportLanguage.ENGLISH -> generateEnglish(project, observations)
        }
    }

    private fun generateFrench(
        project: SiteProject,
        observations: List<SiteObservation>
    ): String {
        val visitLabel = ReportLocalizedStrings.formatVisitTitle(
            project.visitTitle,
            project.visitNumber,
            ReportLanguage.FRENCH
        )
        val formattedDate = ReportLocalizedStrings.formatDate(project.visitDate, ReportLanguage.FRENCH)
        val total = observations.size

        if (total == 0) {
            return "La visite de chantier ($visitLabel) pour le projet « ${project.projectName} » " +
                "s'est tenue le $formattedDate. Aucune observation n'a encore été enregistrée pour cette visite."
        }

        val criticalCount = observations.count { it.parsedSeverity == ObservationSeverity.CRITICAL }
        val highCount = observations.count { it.parsedSeverity == ObservationSeverity.HIGH }
        val mediumCount = observations.count { it.parsedSeverity == ObservationSeverity.MEDIUM }
        val lowCount = observations.count { it.parsedSeverity == ObservationSeverity.LOW }
        val infoCount = observations.count { it.parsedSeverity == ObservationSeverity.INFO }

        val vsoCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VSO }
        val voCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VO }
        val rfCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.RF }
        val ncCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.NC }

        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val inProgressCount = observations.count { it.parsedResolution == ResolutionStatus.IN_PROGRESS }
        val openCount = total - resolvedCount - inProgressCount

        val vsoPct = ((vsoCount * 100f) / total).roundToInt()
        val voPct = ((voCount * 100f) / total).roundToInt()
        val rfPct = ((rfCount * 100f) / total).roundToInt()
        val ncPct = ((ncCount * 100f) / total).roundToInt()

        val zones = observations.mapNotNull { it.locationZone.trim().takeIf { z -> z.isNotBlank() } }
            .distinct()
            .take(6)

        val subjects = observations
            .flatMap { ReportLocalizedStrings.resolveEffectiveSubjectTokens(it, ReportLanguage.FRENCH) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { "${it.key} (${it.value})" }

        val assignees = observations.mapNotNull { it.assignedTo.trim().takeIf { a -> a.isNotBlank() } }
            .distinct()
            .take(6)

        val sb = StringBuilder()

        // Paragraph 1: Visit overview, severity breakdown, and visa status breakdown
        sb.append(
            "Lors de la visite de chantier ($visitLabel) du projet « ${project.projectName} » " +
                "réalisée le $formattedDate, $total observation${if (total > 1) "s ont été relevées" else " a été relevée"} " +
                "($openCount ouverte${if (openCount > 1) "s" else ""}, $inProgressCount en cours, $resolvedCount levée${if (resolvedCount > 1) "s" else ""}). "
        )
        sb.append(
            "La répartition par gravité fait état de $criticalCount critique${if (criticalCount > 1) "s" else ""}, " +
                "$highCount élevée${if (highCount > 1) "s" else ""}, $mediumCount moyenne${if (mediumCount > 1) "s" else ""}, " +
                "$lowCount faible${if (lowCount > 1) "s" else ""}" +
                (if (infoCount > 0) " et $infoCount informative${if (infoCount > 1) "s" else ""}" else "") + ". "
        )
        sb.append(
            "Concernant les visas techniques : VSO $vsoCount ($vsoPct%), VO $voCount ($voPct%), " +
                "RF $rfCount ($rfPct%) et NC $ncCount ($ncPct%)."
        )

        // Paragraph 2: Zones, lots/categories, and assigned contractors
        sb.append("\n\n")
        val scopeParts = mutableListOf<String>()
        if (zones.isNotEmpty()) {
            scopeParts.add("Zones concernées : ${zones.joinToString(", ")}")
        }
        if (subjects.isNotEmpty()) {
            scopeParts.add("Lots / sujets couverts : ${subjects.joinToString(", ")}")
        }
        if (assignees.isNotEmpty()) {
            scopeParts.add("Intervenants / entreprises assignés : ${assignees.joinToString(", ")}")
        }
        if (scopeParts.isNotEmpty()) {
            sb.append(scopeParts.joinToString(". ")).append(". ")
        }

        // Action focus sentence
        val urgentCount = criticalCount + highCount
        when {
            rfCount > 0 || urgentCount > 0 -> {
                val topTitles = observations
                    .filter {
                        it.parsedVisaStatus == ObservationVisaStatus.RF ||
                            it.parsedSeverity == ObservationSeverity.CRITICAL ||
                            it.parsedSeverity == ObservationSeverity.HIGH
                    }
                    .take(3)
                    .map { it.title.trim() }
                    .filter { it.isNotBlank() }
                sb.append(
                    "Une attention prioritaire est requise sur $urgentCount point${if (urgentCount > 1) "s" else ""} " +
                        "de gravité critique/élevée et $rfCount élément${if (rfCount > 1) "s" else ""} refusé${if (rfCount > 1) "s" else ""} (RF)" +
                        if (topTitles.isNotEmpty()) " — notamment : ${topTitles.joinToString(" ; ")}." else "."
                )
            }
            resolvedCount == total -> {
                sb.append("L'ensemble des observations relevées lors de cette visite est soldé et conforme aux exigences du chantier.")
            }
            else -> {
                sb.append("Les actions correctives recensées dans le registre ci-dessous doivent être suivies jusqu'à leur levée complète lors de la prochaine visite.")
            }
        }

        return sb.toString().trim()
    }

    private fun generateEnglish(
        project: SiteProject,
        observations: List<SiteObservation>
    ): String {
        val visitLabel = ReportLocalizedStrings.formatVisitTitle(
            project.visitTitle,
            project.visitNumber,
            ReportLanguage.ENGLISH
        )
        val formattedDate = ReportLocalizedStrings.formatDate(project.visitDate, ReportLanguage.ENGLISH)
        val total = observations.size

        if (total == 0) {
            return "The site inspection ($visitLabel) for \"${project.projectName}\" took place on $formattedDate. " +
                "No observations have been logged for this visit yet."
        }

        val criticalCount = observations.count { it.parsedSeverity == ObservationSeverity.CRITICAL }
        val highCount = observations.count { it.parsedSeverity == ObservationSeverity.HIGH }
        val mediumCount = observations.count { it.parsedSeverity == ObservationSeverity.MEDIUM }
        val lowCount = observations.count { it.parsedSeverity == ObservationSeverity.LOW }
        val infoCount = observations.count { it.parsedSeverity == ObservationSeverity.INFO }

        val vsoCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VSO }
        val voCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VO }
        val rfCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.RF }
        val ncCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.NC }

        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val inProgressCount = observations.count { it.parsedResolution == ResolutionStatus.IN_PROGRESS }
        val openCount = total - resolvedCount - inProgressCount

        val vsoPct = ((vsoCount * 100f) / total).roundToInt()
        val voPct = ((voCount * 100f) / total).roundToInt()
        val rfPct = ((rfCount * 100f) / total).roundToInt()
        val ncPct = ((ncCount * 100f) / total).roundToInt()

        val zones = observations.mapNotNull { it.locationZone.trim().takeIf { z -> z.isNotBlank() } }
            .distinct()
            .take(6)

        val subjects = observations
            .flatMap { ReportLocalizedStrings.resolveEffectiveSubjectTokens(it, ReportLanguage.ENGLISH) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { "${it.key} (${it.value})" }

        val assignees = observations.mapNotNull { it.assignedTo.trim().takeIf { a -> a.isNotBlank() } }
            .distinct()
            .take(6)

        val sb = StringBuilder()

        // Paragraph 1: Visit overview, severity breakdown, and visa distribution
        sb.append(
            "During the $visitLabel inspection for \"${project.projectName}\" on $formattedDate, " +
                "$total observation${if (total == 1) " was" else "s were"} recorded " +
                "($openCount open, $inProgressCount in progress, $resolvedCount resolved). "
        )
        sb.append(
            "Severity breakdown: $criticalCount Critical, $highCount High, $mediumCount Medium, $lowCount Low" +
                (if (infoCount > 0) ", and $infoCount Info" else "") + ". "
        )
        sb.append(
            "Visa status distribution: VSO $vsoCount ($vsoPct%), VO $voCount ($voPct%), " +
                "RF $rfCount ($rfPct%), and NC $ncCount ($ncPct%)."
        )

        // Paragraph 2: Zones, trades/categories, and assigned contractors
        sb.append("\n\n")
        val scopeParts = mutableListOf<String>()
        if (zones.isNotEmpty()) {
            scopeParts.add("Inspected zones: ${zones.joinToString(", ")}")
        }
        if (subjects.isNotEmpty()) {
            scopeParts.add("Covered trades / categories: ${subjects.joinToString(", ")}")
        }
        if (assignees.isNotEmpty()) {
            scopeParts.add("Assigned contractors / stakeholders: ${assignees.joinToString(", ")}")
        }
        if (scopeParts.isNotEmpty()) {
            sb.append(scopeParts.joinToString(". ")).append(". ")
        }

        val urgentCount = criticalCount + highCount
        when {
            rfCount > 0 || urgentCount > 0 -> {
                val topTitles = observations
                    .filter {
                        it.parsedVisaStatus == ObservationVisaStatus.RF ||
                            it.parsedSeverity == ObservationSeverity.CRITICAL ||
                            it.parsedSeverity == ObservationSeverity.HIGH
                    }
                    .take(3)
                    .map { it.title.trim() }
                    .filter { it.isNotBlank() }
                sb.append(
                    "Immediate follow-up is recommended for $urgentCount Critical/High item${if (urgentCount == 1) "" else "s"} " +
                        "and $rfCount rejected (RF) item${if (rfCount == 1) "" else "s"}" +
                        if (topTitles.isNotEmpty()) " — including: ${topTitles.joinToString("; ")}." else "."
                )
            }
            resolvedCount == total -> {
                sb.append("All logged observations for this site visit have been resolved and verified.")
            }
            else -> {
                sb.append("Corrective actions listed in the Action Register below should be tracked and verified at the next site visit.")
            }
        }

        return sb.toString().trim()
    }

    private fun generateArabic(
        project: SiteProject,
        observations: List<SiteObservation>
    ): String {
        val visitLabel = ReportLocalizedStrings.formatVisitTitle(
            project.visitTitle,
            project.visitNumber,
            ReportLanguage.ARABIC
        )
        val formattedDate = ReportLocalizedStrings.formatDate(project.visitDate, ReportLanguage.ARABIC)
        val total = observations.size

        if (total == 0) {
            return "تم إجراء الزيارة الميدانية ($visitLabel) لمشروع «${project.projectName}» بتاريخ $formattedDate. " +
                "لم يتم تسجيل أي ملاحظات لهذه الزيارة حتى الآن."
        }

        val criticalCount = observations.count { it.parsedSeverity == ObservationSeverity.CRITICAL }
        val highCount = observations.count { it.parsedSeverity == ObservationSeverity.HIGH }
        val mediumCount = observations.count { it.parsedSeverity == ObservationSeverity.MEDIUM }
        val lowCount = observations.count { it.parsedSeverity == ObservationSeverity.LOW }
        val infoCount = observations.count { it.parsedSeverity == ObservationSeverity.INFO }

        val vsoCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VSO }
        val voCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.VO }
        val rfCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.RF }
        val ncCount = observations.count { it.parsedVisaStatus == ObservationVisaStatus.NC }

        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val inProgressCount = observations.count { it.parsedResolution == ResolutionStatus.IN_PROGRESS }
        val openCount = total - resolvedCount - inProgressCount

        val vsoPct = ((vsoCount * 100f) / total).roundToInt()
        val voPct = ((voCount * 100f) / total).roundToInt()
        val rfPct = ((rfCount * 100f) / total).roundToInt()
        val ncPct = ((ncCount * 100f) / total).roundToInt()

        val zones = observations.mapNotNull { it.locationZone.trim().takeIf { z -> z.isNotBlank() } }
            .distinct()
            .take(6)

        val subjects = observations
            .flatMap { ReportLocalizedStrings.resolveEffectiveSubjectTokens(it, ReportLanguage.ARABIC) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { "${it.key} (${it.value})" }

        val assignees = observations.mapNotNull { it.assignedTo.trim().takeIf { a -> a.isNotBlank() } }
            .distinct()
            .take(6)

        val sb = StringBuilder()

        // Paragraph 1: Visit overview, severity breakdown, and visa status breakdown
        sb.append(
            "خلال الزيارة الميدانية ($visitLabel) لمشروع «${project.projectName}» بتاريخ $formattedDate، " +
                "تم تسجيل $total ملاحظة ($openCount مفتوحة، $inProgressCount قيد المعالجة، $resolvedCount تمت معالجتها). "
        )
        sb.append(
            "توزيع الملاحظات حسب درجة الأهمية: $criticalCount حرجة، $highCount مرتفعة، $mediumCount متوسطة، $lowCount منخفضة" +
                (if (infoCount > 0) "، و$infoCount إعلامية" else "") + ". "
        )
        sb.append(
            "توزيع التأشيرات التقنية: VSO $vsoCount ($vsoPct%)، VO $voCount ($voPct%)، " +
                "RF $rfCount ($rfPct%)، وNC $ncCount ($ncPct%)."
        )

        // Paragraph 2: Zones, technical lots/categories, and assigned contractors
        sb.append("\n\n")
        val scopeParts = mutableListOf<String>()
        if (zones.isNotEmpty()) {
            scopeParts.add("المناطق التي تمت معاينتها: ${zones.joinToString("، ")}")
        }
        if (subjects.isNotEmpty()) {
            scopeParts.add("التخصصات والأشغال التقنية المشمولة: ${subjects.joinToString("، ")}")
        }
        if (assignees.isNotEmpty()) {
            scopeParts.add("المقاولات والمتدخلون المكلفون: ${assignees.joinToString("، ")}")
        }
        if (scopeParts.isNotEmpty()) {
            sb.append(scopeParts.joinToString(". ")).append(". ")
        }

        val urgentCount = criticalCount + highCount
        when {
            rfCount > 0 || urgentCount > 0 -> {
                val topTitles = observations
                    .filter {
                        it.parsedVisaStatus == ObservationVisaStatus.RF ||
                            it.parsedSeverity == ObservationSeverity.CRITICAL ||
                            it.parsedSeverity == ObservationSeverity.HIGH
                    }
                    .take(3)
                    .map { it.title.trim() }
                    .filter { it.isNotBlank() }
                sb.append(
                    "تتطلب المعالجة العاجلة $urgentCount نقطة ذات أهمية حرجة أو مرتفعة و$rfCount بنداً مرفوضاً (RF)" +
                        if (topTitles.isNotEmpty()) " — ولا سيما: ${topTitles.joinToString("؛ ")}." else "."
                )
            }
            resolvedCount == total -> {
                sb.append("تمت معالجة جميع الملاحظات المسجلة خلال هذه الزيارة والتحقق من مطابقتها.")
            }
            else -> {
                sb.append("يرجى متابعة الإجراءات التصحيحية الواردة في سجل الإجراءات أدناه إلى حين رفع جميع التحفظات في الزيارة القادمة.")
            }
        }

        return sb.toString().trim()
    }
}
