package com.omari.sitereport.pdf

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.omari.sitereport.data.ai.DynamicExecutiveSummaryGenerator
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.PdfReportOptions
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.media.PdfPlanHelper
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.media.PlanPinMarker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class GeneratedWordReport(
    val file: File,
    val shareUri: Uri,
    val observationCount: Int,
    val embeddedImageCount: Int
)

private data class EmbeddedDocxImage(
    val relId: String,
    val mediaPath: String,
    val bytes: ByteArray,
    val widthEmu: Long,
    val heightEmu: Long,
    val docPrId: Int,
    val name: String
)

private data class EmbeddedPlanSection(
    val planId: String,
    val pageIndex: Int,
    val planTitle: String,
    val pageCount: Int,
    val bookmarkName: String,
    val image: EmbeddedDocxImage,
    val pinnedEntries: List<Pair<Int, SiteObservation>>
)

/**
 * Generates a standards-compliant Microsoft Word (.docx / OOXML) inspection report
 * with consistent French or English localization, company branding, embedded logo,
 * metadata tables, dynamic executive summary, wrapped action register, high-resolution
 * site photos, annotated plans, and inspector sign-off block — using zero third-party
 * native dependencies.
 */
object SiteReportDocxExporter {

    private const val EMU_PER_INCH = 914_400L
    private const val CONTENT_WIDTH_TWIPS = 9_638 // A4 (11906) - left/right margins (1134 * 2)

    suspend fun generateReportDocx(
        context: Context,
        project: SiteProject,
        observations: List<SiteObservation>,
        companyProfile: CompanyProfile?,
        intervenants: List<ProjectIntervenant> = emptyList(),
        plans: List<ProjectPlan> = emptyList(),
        options: PdfReportOptions = PdfReportOptions(),
        language: ReportLanguage = ReportLanguage.FRENCH
    ): GeneratedWordReport = withContext(Dispatchers.IO) {
        val reportLang = ReportLocalizedStrings.normalizeForReport(language)
        val strings = ReportLocalizedStrings.of(reportLang)

        val brandHex = sanitizeHexColor(companyProfile?.brandColorHex, "1E3A5F")
        val accentHex = "D96B27"
        val inkHex = "171D26"
        val mutedHex = "525D6E"
        val surfaceTintHex = "F7F5F0"
        val borderHex = "D6D2CA"

        val generatedDate = ReportLocalizedStrings.formatTimestamp(System.currentTimeMillis(), reportLang)
        val companyTitle = companyProfile?.companyName?.ifBlank { strings.defaultCompanyName } ?: strings.defaultCompanyName

        val embeddedImages = mutableListOf<EmbeddedDocxImage>()
        var nextDocPrId = 1

        fun prepareImage(
            bitmap: Bitmap?,
            relId: String,
            fileName: String,
            maxWidthInches: Double,
            maxHeightInches: Double,
            jpegQuality: Int = 84
        ): EmbeddedDocxImage? {
            if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return null
            val baos = ByteArrayOutputStream()
            val ok = bitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)
            if (!ok) return null
            val bytes = baos.toByteArray()
            if (bytes.isEmpty()) return null

            val aspect = bitmap.width.toDouble() / bitmap.height.toDouble()
            var targetW = maxWidthInches
            var targetH = targetW / aspect
            if (targetH > maxHeightInches) {
                targetH = maxHeightInches
                targetW = targetH * aspect
            }
            val img = EmbeddedDocxImage(
                relId = relId,
                mediaPath = "word/media/$fileName",
                bytes = bytes,
                widthEmu = (targetW * EMU_PER_INCH).toLong().coerceAtLeast(100_000L),
                heightEmu = (targetH * EMU_PER_INCH).toLong().coerceAtLeast(100_000L),
                docPrId = nextDocPrId++,
                name = fileName
            )
            embeddedImages.add(img)
            return img
        }

        // Load & embed company logo
        val logoBitmap = companyProfile?.let {
            PhotoStorageHelper.loadBitmapForProcessing(
                localPath = it.logoLocalPath,
                base64Fallback = it.logoBase64,
                maxSide = 360
            )
        }
        val logoImage = prepareImage(
            bitmap = logoBitmap,
            relId = "rIdLogo",
            fileName = "company_logo.jpg",
            maxWidthInches = 1.35,
            maxHeightInches = 0.80,
            jpegQuality = 90
        )
        logoBitmap?.recycle()

        // Load & embed observation photos
        val obsImages = mutableMapOf<String, EmbeddedDocxImage>()
        observations.forEachIndexed { idx, obs ->
            if (obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank()) {
                val bmp = PhotoStorageHelper.loadBitmapForProcessing(
                    localPath = obs.photoLocalPath,
                    base64Fallback = obs.photoBase64,
                    maxSide = 960
                )
                prepareImage(
                    bitmap = bmp,
                    relId = "rIdObs${idx + 1}",
                    fileName = "obs_${idx + 1}.jpg",
                    maxWidthInches = 5.8,
                    maxHeightInches = 3.8,
                    jpegQuality = 82
                )?.let { obsImages[obs.id] = it }
                bmp?.recycle()
            }
        }

        // Load & embed inspector signature
        val signatureImage = if (options.includeSignatureBlock && !companyProfile?.signatureBase64.isNullOrBlank()) {
            val sigBmp = PhotoStorageHelper.decodeBase64ToBitmap(companyProfile!!.signatureBase64)
            val embedded = prepareImage(
                bitmap = sigBmp,
                relId = "rIdSig",
                fileName = "inspector_signature.jpg",
                maxWidthInches = 2.4,
                maxHeightInches = 0.9,
                jpegQuality = 90
            )
            sigBmp?.recycle()
            embedded
        } else {
            null
        }

        // Render & embed Status % Diagram chart image when observations exist
        val statusChartImage = if (observations.isNotEmpty()) {
            val chartBmp = ReportStatusChartRenderer.renderStatusChartBitmap(
                observations = observations,
                brandColorHex = companyProfile?.brandColorHex,
                language = reportLang
            )
            val embedded = prepareImage(
                bitmap = chartBmp,
                relId = "rIdStatusChart",
                fileName = "status_diagram.jpg",
                maxWidthInches = 6.45,
                maxHeightInches = 2.05,
                jpegQuality = 92
            )
            chartBmp.recycle()
            embedded
        } else {
            null
        }

        // Render & embed Annotated PDF Plans with numbered pins
        val embeddedPlans = mutableListOf<EmbeddedPlanSection>()
        if (options.includeAnnotatedPlans && plans.isNotEmpty()) {
            val planById = plans.associateBy { it.id }
            val obsNumberById = observations.mapIndexed { idx, obs -> obs.id to (idx + 1) }.toMap()
            val groups = observations
                .filter { it.hasPlanPin && it.planId in planById }
                .groupBy { it.planId to it.planPageIndex }
                .entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<String, Int>, List<SiteObservation>>> { entry ->
                        plans.indexOfFirst { it.id == entry.key.first }.let { if (it < 0) Int.MAX_VALUE else it }
                    }.thenBy { it.key.second }
                )

            groups.forEachIndexed { idx, (key, groupObs) ->
                val (planId, pageIdx) = key
                val plan = planById[planId] ?: return@forEachIndexed
                val markers = groupObs.map { obs ->
                    val num = obsNumberById[obs.id] ?: 1
                    PlanPinMarker(
                        observationId = obs.id,
                        number = num,
                        label = obs.title,
                        x = obs.planPinX,
                        y = obs.planPinY,
                        visaStatus = obs.parsedVisaStatus
                    )
                }
                val annotatedBmp = PdfPlanHelper.renderAnnotatedPlanBitmap(
                    pdfLocalPath = plan.pdfLocalPath,
                    pageIndex = pageIdx,
                    pins = markers,
                    maxSidePx = 1700
                )
                val img = prepareImage(
                    bitmap = annotatedBmp,
                    relId = "rIdPlan${idx + 1}",
                    fileName = "annotated_plan_${idx + 1}.jpg",
                    maxWidthInches = 6.45,
                    maxHeightInches = 5.6,
                    jpegQuality = 88
                )
                annotatedBmp?.recycle()
                if (img != null) {
                    embeddedPlans.add(
                        EmbeddedPlanSection(
                            planId = planId,
                            pageIndex = pageIdx,
                            planTitle = plan.title,
                            pageCount = plan.pageCount,
                            bookmarkName = "plan_${idx + 1}",
                            image = img,
                            pinnedEntries = groupObs.map { (obsNumberById[it.id] ?: 1) to it }
                        )
                    )
                }
            }
        }

        val documentXml = buildDocumentXml(
            project = project,
            observations = observations,
            companyProfile = companyProfile,
            intervenants = intervenants,
            companyTitle = companyTitle,
            generatedDate = generatedDate,
            options = options,
            language = reportLang,
            brandHex = brandHex,
            accentHex = accentHex,
            inkHex = inkHex,
            mutedHex = mutedHex,
            surfaceTintHex = surfaceTintHex,
            borderHex = borderHex,
            logoImage = logoImage,
            statusChartImage = statusChartImage,
            embeddedPlans = embeddedPlans,
            obsImages = obsImages,
            signatureImage = signatureImage
        )

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = project.projectName
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "SiteVisit" }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(reportsDir, "${safeName}_Report_${timestamp}.docx")

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipText(zip, "[Content_Types].xml", buildContentTypesXml())
            writeZipText(zip, "_rels/.rels", buildRootRelsXml())
            writeZipText(zip, "word/styles.xml", buildStylesXml(brandHex, inkHex))
            writeZipText(zip, "word/_rels/document.xml.rels", buildDocumentRelsXml(embeddedImages))
            writeZipText(zip, "word/document.xml", documentXml)
            embeddedImages.forEach { img ->
                zip.putNextEntry(ZipEntry(img.mediaPath))
                zip.write(img.bytes)
                zip.closeEntry()
            }
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        GeneratedWordReport(
            file = outFile,
            shareUri = shareUri,
            observationCount = observations.size,
            embeddedImageCount = embeddedImages.size
        )
    }

    private fun buildDocumentXml(
        project: SiteProject,
        observations: List<SiteObservation>,
        companyProfile: CompanyProfile?,
        intervenants: List<ProjectIntervenant>,
        companyTitle: String,
        generatedDate: String,
        options: PdfReportOptions,
        language: ReportLanguage,
        brandHex: String,
        accentHex: String,
        inkHex: String,
        mutedHex: String,
        surfaceTintHex: String,
        borderHex: String,
        logoImage: EmbeddedDocxImage?,
        statusChartImage: EmbeddedDocxImage?,
        embeddedPlans: List<EmbeddedPlanSection>,
        obsImages: Map<String, EmbeddedDocxImage>,
        signatureImage: EmbeddedDocxImage?
    ): String = buildString {
        val strings = ReportLocalizedStrings.of(language)
        val isRtl = language.isRtl
        val locale = ReportLocalizedStrings.localeFor(language)
        val visitTitleDisplay = ReportLocalizedStrings.formatVisitTitle(project.visitTitle, project.visitNumber, language)
        val visitDateDisplay = ReportLocalizedStrings.formatDate(project.visitDate, language)
        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val resolvedWord = ReportLocalizedStrings.localizedResolution(ResolutionStatus.RESOLVED, language).lowercase(locale)

        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append(
            """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """ +
                """xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """ +
                """xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """ +
                """xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """ +
                """xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">"""
        )
        append("<w:body>")

        // 1. Company Letterhead Header Table
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (isRtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="24" w:space="0" w:color="$brandHex"/>""" +
                """<w:bottom w:val="single" w:sz="12" w:space="0" w:color="$brandHex"/>""" +
                """<w:left w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="140" w:type="dxa"/><w:bottom w:w="140" w:type="dxa"/><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr><w:tr>")

        if (logoImage != null) {
            append("""<w:tc><w:tcPr><w:tcW w:w="2200" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr>")
            append(buildInlineImageRun(logoImage))
            append("</w:p></w:tc>")
        }

        val infoColWidth = if (logoImage != null) CONTENT_WIDTH_TWIPS - 2200 else CONTENT_WIDTH_TWIPS
        append("""<w:tc><w:tcPr><w:tcW w:w="$infoColWidth" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
        append(paragraphXml(companyTitle, sizeHalfPts = 32, bold = true, colorHex = brandHex, spaceAfter = 40, rtl = isRtl))
        companyProfile?.tagline?.takeIf { it.isNotBlank() }?.let {
            append(paragraphXml(it, sizeHalfPts = 18, colorHex = mutedHex, spaceAfter = 30, rtl = isRtl))
        }
        val contactLine = listOfNotNull(
            companyProfile?.contactEmail?.takeIf { it.isNotBlank() },
            companyProfile?.contactPhone?.takeIf { it.isNotBlank() },
            companyProfile?.address?.takeIf { it.isNotBlank() }
        ).joinToString("  •  ")
        if (contactLine.isNotBlank()) {
            append(paragraphXml(contactLine, sizeHalfPts = 17, colorHex = mutedHex, spaceAfter = 0, rtl = isRtl))
        }
        append("</w:tc></w:tr></w:tbl>")

        // 2. Document Title Banner
        append(
            paragraphXml(
                "${strings.reportHeaderPrefix}  •  ${visitTitleDisplay.uppercase(locale)}",
                sizeHalfPts = 18,
                bold = true,
                colorHex = accentHex,
                spaceBefore = 220,
                spaceAfter = 40,
                rtl = isRtl
            )
        )
        append(paragraphXml(project.projectName, sizeHalfPts = 38, bold = true, colorHex = inkHex, spaceBefore = 0, spaceAfter = 160, rtl = isRtl))

        // 3. Project Metadata Grid Table (all empty fields show "—")
        val inspectorDisplay = ReportLocalizedStrings.valueOrDash(
            project.inspectorName.ifBlank { companyProfile?.inspectorName }
        )
        val clientContactLine = listOfNotNull(
            project.clientContactName.takeIf { it.isNotBlank() },
            project.clientEmail.takeIf { it.isNotBlank() },
            project.clientPhone.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { ReportLocalizedStrings.EMPTY_VALUE }

        append(
            buildKeyValueGridTable(
                rows = listOf(
                    Triple(strings.visitLabel, visitTitleDisplay, strings.dateLabel to visitDateDisplay),
                    Triple(strings.clientLabel, ReportLocalizedStrings.valueOrDash(project.clientName), strings.projectCodeLabel to ReportLocalizedStrings.valueOrDash(project.projectCode)),
                    Triple(strings.clientContactLabel, clientContactLine, strings.weatherLabel to ReportLocalizedStrings.valueOrDash(project.weatherConditions)),
                    Triple(strings.inspectorLabel, inspectorDisplay, strings.observationsLabel to "${strings.itemsLoggedFormat(observations.size)} ($resolvedCount $resolvedWord)"),
                    Triple(strings.siteAddressLabel, ReportLocalizedStrings.valueOrDash(project.siteAddress), strings.statusLabel to ReportLocalizedStrings.localizedProjectStatus(project.parsedStatus, language))
                ),
                fillHex = surfaceTintHex,
                borderHex = borderHex,
                labelHex = mutedHex,
                valueHex = inkHex,
                rtl = isRtl
            )
        )

        // 3b. Project Intervenants Table
        if (intervenants.isNotEmpty()) {
            append(sectionHeadingXml(strings.intervenantsHeaderFormat(intervenants.size), brandHex, rtl = isRtl))
            append(
                buildIntervenantsTable(
                    intervenants = intervenants,
                    attendeeIds = project.attendeeIntervenantIds.toSet(),
                    strings = strings,
                    brandHex = brandHex,
                    surfaceTintHex = surfaceTintHex,
                    borderHex = borderHex,
                    inkHex = inkHex,
                    rtl = isRtl
                )
            )
        }

        // 4. Severity Summary Strip Table
        append(paragraphXml("", sizeHalfPts = 10, spaceBefore = 80, spaceAfter = 40))
        append(buildSeveritySummaryTable(observations, language, surfaceTintHex, borderHex, inkHex, mutedHex))

        // 4b. Status Percentage Diagram (% État / % Visa: VSO, VO, RF, NC) + All Lots Summary
        if (observations.isNotEmpty()) {
            append(sectionHeadingXml(strings.visaChartTitle, brandHex, rtl = isRtl))
            statusChartImage?.let { chartImg ->
                append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"60\" w:after=\"100\"/></w:pPr>")
                append(buildInlineImageRun(chartImg))
                append("</w:p>")
            }
            append(buildVisaStatusSummaryTable(observations, language, brandHex, surfaceTintHex, borderHex, inkHex))
            val subjectLine = ReportStatusChartRenderer.formatSubjectSummaryLine(observations, language)
            if (subjectLine.isNotBlank()) {
                append(
                    paragraphXml(
                        "${strings.subjectsSummaryPrefix}$subjectLine",
                        sizeHalfPts = 18,
                        bold = true,
                        colorHex = mutedHex,
                        spaceBefore = 80,
                        spaceAfter = 60,
                        rtl = isRtl
                    )
                )
            }
        }

        // 5. Executive Summary (auto-populated dynamically if blank)
        if (options.includeExecutiveSummary) {
            val effectiveSummary = project.executiveSummary.trim().ifBlank {
                DynamicExecutiveSummaryGenerator.generate(project, observations, language)
            }
            if (effectiveSummary.isNotBlank()) {
                append(sectionHeadingXml(strings.executiveSummaryTitle, brandHex, rtl = isRtl))
                effectiveSummary.split(Regex("\\n+")).forEach { para ->
                    val clean = para.trim()
                    if (clean.isNotBlank()) {
                        append(paragraphXml(clean, sizeHalfPts = 21, colorHex = inkHex, spaceAfter = 100, rtl = isRtl))
                    }
                }
            }
        }

        // 6. Action Register Table (clean wrapping, effective subject including GENERAL/GÉNÉRAL/عام, "—" for blanks)
        if (options.includeActionTable && observations.isNotEmpty()) {
            append(sectionHeadingXml(strings.actionRegisterTitle, brandHex, rtl = isRtl))
            append(buildActionRegisterTable(observations, language, strings, brandHex, surfaceTintHex, borderHex, inkHex))
        }

        // 6b. Annotated PDF Plans with Numbered Pins & Hyperlinked Legend
        val planBookmarkByKey = embeddedPlans.associate { (it.planId to it.pageIndex) to it.bookmarkName }
        val planTitleByKey = embeddedPlans.associate { (it.planId to it.pageIndex) to it.planTitle }
        if (embeddedPlans.isNotEmpty()) {
            append(sectionHeadingXml("${strings.annotatedPlansSectionTitle} (${embeddedPlans.size})", brandHex, rtl = isRtl))
            embeddedPlans.forEachIndexed { idx, planSection ->
                val bookmarkId = 500 + idx
                append(
                    bookmarkedParagraphXml(
                        bookmarkId = bookmarkId,
                        bookmarkName = planSection.bookmarkName,
                        text = strings.annotatedPlanHeaderFormat(
                            planSection.planTitle,
                            planSection.pageIndex + 1,
                            planSection.pageCount,
                            planSection.pinnedEntries.size
                        ),
                        sizeHalfPts = 21,
                        bold = true,
                        colorHex = brandHex,
                        spaceBefore = 120,
                        spaceAfter = 60,
                        rtl = isRtl
                    )
                )
                append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"40\" w:after=\"100\"/></w:pPr>")
                append(buildInlineImageRun(planSection.image))
                append("</w:p>")
                append(
                    buildPlanLegendTable(
                        entries = planSection.pinnedEntries,
                        language = language,
                        brandHex = brandHex,
                        surfaceTintHex = surfaceTintHex,
                        borderHex = borderHex,
                        inkHex = inkHex
                    )
                )
                append(paragraphXml("", sizeHalfPts = 10, spaceBefore = 40, spaceAfter = 80))
            }
        }

        // 7. Detailed Site Observations & Photos
        append(sectionHeadingXml("${strings.detailedObservationsTitle} (${observations.size})", brandHex, rtl = isRtl))
        if (observations.isEmpty()) {
            append(paragraphXml(strings.noObservationsMessage, sizeHalfPts = 20, italic = true, colorHex = mutedHex, spaceAfter = 140, rtl = isRtl))
        } else {
            observations.forEachIndexed { idx, obs ->
                val obsNum = idx + 1
                val refCode = String.format(Locale.US, "OBS-%02d", obsNum)
                val defaultObsTitle = when (language) {
                    ReportLanguage.FRENCH -> "Observation de chantier"
                    ReportLanguage.ARABIC -> "ملاحظة ميدانية"
                    ReportLanguage.ENGLISH -> "Site Observation"
                }
                val obsTitle = obs.title.ifBlank { defaultObsTitle }

                // Observation Header Band with internal OOXML bookmark anchor `obs_N`
                append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
                if (isRtl) append("<w:bidiVisual/>")
                append("""<w:tblBorders><w:top w:val="single" w:sz="12" w:space="0" w:color="$brandHex"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/><w:left w:val="none"/><w:right w:val="none"/></w:tblBorders>""")
                append("""<w:tblCellMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="110" w:type="dxa"/><w:right w:w="110" w:type="dxa"/></w:tblCellMar>""")
                append("""</w:tblPr><w:tr><w:tc><w:tcPr><w:tcW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$surfaceTintHex"/></w:tcPr>""")
                append(
                    bookmarkedParagraphXml(
                        bookmarkId = 100 + obsNum,
                        bookmarkName = "obs_$obsNum",
                        text = "$refCode  —  $obsTitle",
                        sizeHalfPts = 24,
                        bold = true,
                        colorHex = brandHex,
                        spaceBefore = 0,
                        spaceAfter = 40,
                        rtl = isRtl
                    )
                )

                val effectiveSubject = ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, language)
                val sevLabelText = when (language) {
                    ReportLanguage.FRENCH -> "Gravité"
                    ReportLanguage.ARABIC -> "الأهمية"
                    ReportLanguage.ENGLISH -> "Severity"
                }
                val metaLine = buildList {
                    add("${strings.visaStatusLabel}: ${obs.parsedVisaStatus.code} (${ReportLocalizedStrings.localizedVisaShort(obs.parsedVisaStatus, language)})")
                    add("${strings.subjectLotLabel}: $effectiveSubject")
                    add("$sevLabelText: ${ReportLocalizedStrings.localizedSeverity(obs.parsedSeverity, language)}")
                    add("${strings.resolutionLabel}: ${ReportLocalizedStrings.localizedResolution(obs.parsedResolution, language)}")
                    if (obs.locationZone.isNotBlank()) add("${strings.zoneLabel}: ${obs.locationZone}")
                    add("${strings.assignedLabel}: ${ReportLocalizedStrings.valueOrDash(obs.assignedTo)}")
                    add("${strings.dueLabel}: ${ReportLocalizedStrings.formatDate(obs.dueDate, language)}")
                }.joinToString("  •  ")
                append(paragraphXml(metaLine, sizeHalfPts = 17, colorHex = mutedHex, spaceBefore = 0, spaceAfter = 20, rtl = isRtl))
                if (obs.hasPlanPin) {
                    val backBookmark = planBookmarkByKey[obs.planId to obs.planPageIndex]
                    val planName = planTitleByKey[obs.planId to obs.planPageIndex] ?: "Plan PDF"
                    if (backBookmark != null) {
                        append(
                            hyperlinkParagraphXml(
                                anchor = backBookmark,
                                text = strings.planLocationFormat(obsNum, planName, obs.planPageIndex + 1),
                                sizeHalfPts = 17,
                                colorHex = brandHex,
                                spaceAfter = 0,
                                rtl = isRtl
                            )
                        )
                    }
                }
                append("</w:tc></w:tr></w:tbl>")

                // Embedded Site Photo
                obsImages[obs.id]?.let { img ->
                    append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"120\" w:after=\"120\"/></w:pPr>")
                    append(buildInlineImageRun(img))
                    append("</w:p>")
                }

                // Formal Observation Paragraph(s)
                val emptyBodyFallback = when (language) {
                    ReportLanguage.FRENCH -> "Aucun commentaire détaillé enregistré."
                    ReportLanguage.ARABIC -> "لم يتم تسجيل أي تعليق تفصيلي."
                    ReportLanguage.ENGLISH -> "No narrative observation recorded."
                }
                val bodyText = obs.effectiveReportText.ifBlank { emptyBodyFallback }
                bodyText.split(Regex("\\n+")).forEach { line ->
                    val clean = line.trim()
                    if (clean.isNotBlank()) {
                        append(paragraphXml(clean, sizeHalfPts = 21, colorHex = inkHex, spaceBefore = 80, spaceAfter = 80, rtl = isRtl))
                    }
                }

                // Recommended Corrective Action Box
                if (obs.recommendedAction.isNotBlank()) {
                    append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
                    if (isRtl) append("<w:bidiVisual/>")
                    append("""<w:tblBorders><w:left w:val="single" w:sz="18" w:space="0" w:color="$accentHex"/><w:top w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/><w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/><w:bottom w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/></w:tblBorders>""")
                    append("""<w:tblCellMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="140" w:type="dxa"/><w:right w:w="120" w:type="dxa"/></w:tblCellMar>""")
                    append("""</w:tblPr><w:tr><w:tc><w:tcPr><w:tcW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$surfaceTintHex"/></w:tcPr>""")
                    append(paragraphXml(strings.recommendedActionTitle, sizeHalfPts = 16, bold = true, colorHex = accentHex, spaceBefore = 0, spaceAfter = 40, rtl = isRtl))
                    append(paragraphXml(obs.recommendedAction, sizeHalfPts = 20, colorHex = inkHex, spaceBefore = 0, spaceAfter = 0, rtl = isRtl))
                    append("</w:tc></w:tr></w:tbl>")
                }

                append(paragraphXml("", sizeHalfPts = 12, spaceBefore = 40, spaceAfter = 120))
            }
        }

        // 8. Inspector Sign-Off Block
        if (options.includeSignatureBlock) {
            append(sectionHeadingXml(strings.inspectorSignOffTitle, brandHex, rtl = isRtl))
            if (signatureImage != null) {
                append("<w:p><w:pPr>${if (isRtl) "<w:bidi/><w:jc w:val=\"right\"/>" else ""}<w:spacing w:before=\"80\" w:after=\"60\"/></w:pPr>")
                append(buildInlineImageRun(signatureImage))
                append("</w:p>")
            } else {
                append(paragraphXml("________________________________________", sizeHalfPts = 20, colorHex = mutedHex, spaceBefore = 180, spaceAfter = 60, rtl = isRtl))
            }
            append(paragraphXml(inspectorDisplay, sizeHalfPts = 22, bold = true, colorHex = inkHex, spaceBefore = 0, spaceAfter = 30, rtl = isRtl))
            companyProfile?.inspectorTitle?.takeIf { it.isNotBlank() }?.let {
                append(paragraphXml(it, sizeHalfPts = 19, colorHex = mutedHex, spaceBefore = 0, spaceAfter = 30, rtl = isRtl))
            }
            append(
                paragraphXml(
                    strings.footerPreparedByFormat(companyTitle, visitTitleDisplay, generatedDate),
                    sizeHalfPts = 17,
                    colorHex = mutedHex,
                    spaceBefore = 20,
                    spaceAfter = 0,
                    rtl = isRtl
                )
            )
        }

        // Page Setup (A4 Portrait)
        append(
            """<w:sectPr>""" +
                """<w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1080" w:right="1134" w:bottom="1080" w:left="1134" w:header="720" w:footer="720" w:gutter="0"/>""" +
                """</w:sectPr>"""
        )
        append("</w:body></w:document>")
    }

    private fun buildKeyValueGridTable(
        rows: List<Triple<String, String, Pair<String, String>>>,
        fillHex: String,
        borderHex: String,
        labelHex: String,
        valueHex: String,
        rtl: Boolean = false
    ): String = buildString {
        val halfW = CONTENT_WIDTH_TWIPS / 2
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (rtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:bottom w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="80" w:type="dxa"/><w:bottom w:w="80" w:type="dxa"/><w:left w:w="110" w:type="dxa"/><w:right w:w="110" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr>")
        rows.forEach { (leftLabel, leftVal, rightPair) ->
            append("<w:tr>")
            append("""<w:tc><w:tcPr><w:tcW w:w="$halfW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/></w:tcPr>""")
            append(paragraphXml(leftLabel, sizeHalfPts = 15, bold = true, colorHex = labelHex, spaceAfter = 20, rtl = rtl))
            append(paragraphXml(leftVal, sizeHalfPts = 20, colorHex = valueHex, spaceAfter = 0, rtl = rtl))
            append("</w:tc>")

            append("""<w:tc><w:tcPr><w:tcW w:w="$halfW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/></w:tcPr>""")
            append(paragraphXml(rightPair.first, sizeHalfPts = 15, bold = true, colorHex = labelHex, spaceAfter = 20, rtl = rtl))
            append(paragraphXml(rightPair.second, sizeHalfPts = 20, colorHex = valueHex, spaceAfter = 0, rtl = rtl))
            append("</w:tc>")
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun buildSeveritySummaryTable(
        observations: List<SiteObservation>,
        language: ReportLanguage,
        fillHex: String,
        borderHex: String,
        inkHex: String,
        mutedHex: String
    ): String = buildString {
        val isRtl = language.isRtl
        val locale = ReportLocalizedStrings.localeFor(language)
        val colW = CONTENT_WIDTH_TWIPS / ObservationSeverity.entries.size
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (isRtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:bottom w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="80" w:type="dxa"/><w:bottom w:w="80" w:type="dxa"/><w:left w:w="60" w:type="dxa"/><w:right w:w="60" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr><w:tr>")
        ObservationSeverity.entries.forEach { sev ->
            val count = observations.count { it.parsedSeverity == sev }
            val sevLabel = ReportLocalizedStrings.localizedSeverity(sev, language).uppercase(locale)
            append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$fillHex"/></w:tcPr>""")
            append(paragraphXml(count.toString(), sizeHalfPts = 26, bold = true, colorHex = inkHex, center = true, spaceAfter = 20, rtl = isRtl))
            append(paragraphXml(sevLabel, sizeHalfPts = 14, bold = true, colorHex = mutedHex, center = true, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")
        }
        append("</w:tr></w:tbl>")
    }

    private fun buildVisaStatusSummaryTable(
        observations: List<SiteObservation>,
        language: ReportLanguage,
        brandHex: String,
        surfaceTintHex: String,
        borderHex: String,
        inkHex: String
    ): String = buildString {
        val isRtl = language.isRtl
        val widths = listOf(1200, 5638, 1300, 1500)
        val headers = when (language) {
            ReportLanguage.FRENCH -> listOf("CODE", "STATUT / SIGNIFICATION", "NOMBRE", "% ÉTAT")
            ReportLanguage.ARABIC -> listOf("الرمز", "الحالة / الدلالة", "العدد", "النسبة %")
            ReportLanguage.ENGLISH -> listOf("CODE", "STATUS / MEANING", "COUNT", "% SHARE")
        }
        val total = observations.size.coerceAtLeast(1)

        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (isRtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:bottom w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="65" w:type="dxa"/><w:bottom w:w="65" w:type="dxa"/><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr>")

        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        headers.forEachIndexed { colIdx, label ->
            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$brandHex"/></w:tcPr>""")
            append(paragraphXml(label, sizeHalfPts = 15, bold = true, colorHex = "FFFFFF", center = colIdx >= 2, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")
        }
        append("</w:tr>")

        ObservationVisaStatus.entries.forEachIndexed { idx, status ->
            val count = observations.count { it.parsedVisaStatus == status }
            val pct = ((count * 100f) / total).roundToInt()
            val rowFill = if (idx % 2 == 1) surfaceTintHex else "FFFFFF"
            val visaHex = ReportStatusChartRenderer.visaColorHex(status)
            val meaning = ReportLocalizedStrings.localizedVisaFull(status, language)
            val cells = listOf(status.code, meaning, count.toString(), "$pct%")
            append("<w:tr>")
            cells.forEachIndexed { colIdx, value ->
                append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
                append(
                    paragraphXml(
                        text = value,
                        sizeHalfPts = 18,
                        bold = colIdx == 0 || colIdx == 3,
                        colorHex = if (colIdx == 0) visaHex else inkHex,
                        center = colIdx >= 2,
                        spaceAfter = 0,
                        rtl = isRtl
                    )
                )
                append("</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun buildActionRegisterTable(
        observations: List<SiteObservation>,
        language: ReportLanguage,
        strings: ReportStrings,
        brandHex: String,
        surfaceTintHex: String,
        borderHex: String,
        inkHex: String
    ): String = buildString {
        val isRtl = language.isRtl
        val widths = listOf(960, 2978, 1260, 740, 1400, 1150, 1150) // Sums to 9638
        val headers = listOf(
            when (language) {
                ReportLanguage.FRENCH -> "RÉF."
                ReportLanguage.ARABIC -> "المرجع"
                ReportLanguage.ENGLISH -> "REF"
            },
            strings.colObservationZone,
            strings.colSubject,
            strings.colVisaState,
            strings.colAssignedTo,
            strings.colDueDate,
            strings.colResolution
        )
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (isRtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:bottom w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="70" w:type="dxa"/><w:bottom w:w="70" w:type="dxa"/><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr>")

        // Header row
        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        headers.forEachIndexed { colIdx, label ->
            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$brandHex"/></w:tcPr>""")
            append(paragraphXml(label, sizeHalfPts = 15, bold = true, colorHex = "FFFFFF", spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")
        }
        append("</w:tr>")

        observations.forEachIndexed { idx, obs ->
            val rowFill = if (idx % 2 == 1) surfaceTintHex else "FFFFFF"
            val defaultObsTitle = when (language) {
                ReportLanguage.FRENCH -> "Observation de chantier"
                ReportLanguage.ARABIC -> "ملاحظة ميدانية"
                ReportLanguage.ENGLISH -> "Site Observation"
            }
            val titleAndZone = buildString {
                append(obs.title.ifBlank { defaultObsTitle })
                if (obs.locationZone.isNotBlank()) append(" (${obs.locationZone})")
            }

            val cells = listOf(
                String.format(Locale.US, "OBS-%02d", idx + 1),
                titleAndZone,
                ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, language),
                obs.parsedVisaStatus.code,
                ReportLocalizedStrings.valueOrDash(obs.assignedTo),
                ReportLocalizedStrings.formatDate(obs.dueDate, language),
                ReportLocalizedStrings.localizedResolution(obs.parsedResolution, language)
            )
            append("<w:tr>")
            cells.forEachIndexed { colIdx, value ->
                append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
                val cellColor = when (colIdx) {
                    0 -> brandHex
                    3 -> ReportStatusChartRenderer.visaColorHex(obs.parsedVisaStatus)
                    else -> inkHex
                }
                append(
                    paragraphXml(
                        text = value,
                        sizeHalfPts = 17,
                        bold = colIdx == 0 || colIdx == 2 || colIdx == 3,
                        colorHex = cellColor,
                        spaceAfter = 0,
                        rtl = isRtl
                    )
                )
                append("</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun buildIntervenantsTable(
        intervenants: List<ProjectIntervenant>,
        attendeeIds: Set<String>,
        strings: ReportStrings,
        brandHex: String,
        surfaceTintHex: String,
        borderHex: String,
        inkHex: String,
        rtl: Boolean = false
    ): String = buildString {
        val widths = listOf(2300, 2000, 1900, 2238, 1200)
        val headers = listOf(
            strings.colName,
            strings.colRoleOrLot,
            strings.colCompany,
            strings.colContact,
            strings.colPresence
        )
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (rtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:bottom w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="65" w:type="dxa"/><w:bottom w:w="65" w:type="dxa"/><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr>")

        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        headers.forEachIndexed { colIdx, label ->
            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$brandHex"/></w:tcPr>""")
            append(paragraphXml(label, sizeHalfPts = 15, bold = true, colorHex = "FFFFFF", spaceAfter = 0, rtl = rtl))
            append("</w:tc>")
        }
        append("</w:tr>")

        intervenants.forEachIndexed { idx, iv ->
            val rowFill = if (idx % 2 == 1) surfaceTintHex else "FFFFFF"
            val contact = listOfNotNull(
                iv.phone.takeIf { it.isNotBlank() },
                iv.email.takeIf { it.isNotBlank() }
            ).joinToString(" / ").ifBlank { ReportLocalizedStrings.EMPTY_VALUE }
            val isPresent = attendeeIds.isNotEmpty() && iv.id in attendeeIds
            val presence = when {
                attendeeIds.isEmpty() -> strings.presenceListed
                isPresent -> strings.presencePresent
                else -> strings.presenceAbsent
            }
            val presenceHex = if (isPresent) "0F766E" else inkHex
            val cells = listOf(
                ReportLocalizedStrings.valueOrDash(iv.name),
                ReportLocalizedStrings.valueOrDash(iv.roleOrLot),
                ReportLocalizedStrings.valueOrDash(iv.company),
                contact,
                presence
            )
            append("<w:tr>")
            cells.forEachIndexed { colIdx, value ->
                append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
                append(
                    paragraphXml(
                        text = value,
                        sizeHalfPts = 17,
                        bold = colIdx == 0 || colIdx == 4,
                        colorHex = if (colIdx == 4) presenceHex else inkHex,
                        spaceAfter = 0,
                        rtl = rtl
                    )
                )
                append("</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun sectionHeadingXml(title: String, brandHex: String, rtl: Boolean = false): String =
        paragraphXml(
            text = title,
            sizeHalfPts = 22,
            bold = true,
            colorHex = brandHex,
            spaceBefore = 240,
            spaceAfter = 100,
            rtl = rtl
        )

    private fun buildPlanLegendTable(
        entries: List<Pair<Int, SiteObservation>>,
        language: ReportLanguage,
        brandHex: String,
        surfaceTintHex: String,
        borderHex: String,
        inkHex: String
    ): String = buildString {
        val isRtl = language.isRtl
        val widths = listOf(1000, 1200, 6238, 1200)
        val headers = when (language) {
            ReportLanguage.FRENCH -> listOf("N°", "RÉF.", "REMARQUE LIÉE (CLIC)", "ÉTAT")
            ReportLanguage.ARABIC -> listOf("الرقم", "المرجع", "الملاحظة المرتبطة (انقر)", "التأشيرة")
            ReportLanguage.ENGLISH -> listOf("NO.", "REF", "LINKED OBSERVATION (CLICK)", "VISA")
        }
        append("""<w:tbl><w:tblPr><w:tblW w:w="$CONTENT_WIDTH_TWIPS" w:type="dxa"/>""")
        if (isRtl) append("<w:bidiVisual/>")
        append(
            """<w:tblBorders>""" +
                """<w:top w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:bottom w:val="single" w:sz="6" w:space="0" w:color="$brandHex"/>""" +
                """<w:left w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:right w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideH w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """<w:insideV w:val="single" w:sz="4" w:space="0" w:color="$borderHex"/>""" +
                """</w:tblBorders>"""
        )
        append("""<w:tblCellMar><w:top w:w="60" w:type="dxa"/><w:bottom w:w="60" w:type="dxa"/><w:left w:w="80" w:type="dxa"/><w:right w:w="80" w:type="dxa"/></w:tblCellMar>""")
        append("</w:tblPr>")

        append("<w:tr><w:trPr><w:tblHeader/></w:trPr>")
        headers.forEachIndexed { colIdx, label ->
            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[colIdx]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$brandHex"/></w:tcPr>""")
            append(paragraphXml(label, sizeHalfPts = 15, bold = true, colorHex = "FFFFFF", center = colIdx == 0 || colIdx == 3, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")
        }
        append("</w:tr>")

        entries.forEachIndexed { rowIdx, (num, obs) ->
            val rowFill = if (rowIdx % 2 == 1) surfaceTintHex else "FFFFFF"
            val anchor = "obs_$num"
            val refLabel = String.format(Locale.US, "OBS-%02d", num)
            val visaHex = ReportStatusChartRenderer.visaColorHex(obs.parsedVisaStatus)
            val fallbackLabel = when (language) {
                ReportLanguage.FRENCH -> "Remarque"
                ReportLanguage.ARABIC -> "ملاحظة"
                ReportLanguage.ENGLISH -> "Observation"
            }
            val titleLabel = buildString {
                append(obs.title.ifBlank { fallbackLabel })
                if (obs.locationZone.isNotBlank()) append(" (${obs.locationZone})")
            }

            append("<w:tr>")
            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[0]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
            append(paragraphXml("#$num", sizeHalfPts = 18, bold = true, colorHex = visaHex, center = true, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")

            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[1]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
            append(hyperlinkParagraphXml(anchor = anchor, text = refLabel, sizeHalfPts = 17, colorHex = brandHex, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")

            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[2]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
            append(hyperlinkParagraphXml(anchor = anchor, text = titleLabel, sizeHalfPts = 17, colorHex = inkHex, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")

            append("""<w:tc><w:tcPr><w:tcW w:w="${widths[3]}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="$rowFill"/></w:tcPr>""")
            append(paragraphXml(obs.parsedVisaStatus.code, sizeHalfPts = 17, bold = true, colorHex = visaHex, center = true, spaceAfter = 0, rtl = isRtl))
            append("</w:tc>")
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun bookmarkedParagraphXml(
        bookmarkId: Int,
        bookmarkName: String,
        text: String,
        sizeHalfPts: Int = 20,
        bold: Boolean = false,
        colorHex: String = "171D26",
        spaceBefore: Int = 0,
        spaceAfter: Int = 60,
        rtl: Boolean = false
    ): String = buildString {
        append("<w:p><w:pPr>")
        if (rtl) append("""<w:bidi/><w:jc w:val="right"/>""")
        append("""<w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="264" w:lineRule="auto"/>""")
        append("</w:pPr>")
        append("""<w:bookmarkStart w:id="$bookmarkId" w:name="${escapeXml(bookmarkName)}"/>""")
        append("<w:r><w:rPr>")
        append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Arial"/>""")
        if (bold) append("<w:b/><w:bCs/>")
        append("""<w:color w:val="$colorHex"/>""")
        append("""<w:sz w:val="$sizeHalfPts"/><w:szCs w:val="$sizeHalfPts"/>""")
        if (rtl) append("""<w:rtl/><w:lang w:bidi="ar-MA"/>""")
        append("</w:rPr>")
        append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
        append("</w:r>")
        append("""<w:bookmarkEnd w:id="$bookmarkId"/>""")
        append("</w:p>")
    }

    private fun hyperlinkParagraphXml(
        anchor: String,
        text: String,
        sizeHalfPts: Int = 18,
        colorHex: String = "1E3A5F",
        spaceAfter: Int = 0,
        rtl: Boolean = false
    ): String = buildString {
        append("<w:p><w:pPr>")
        if (rtl) append("""<w:bidi/><w:jc w:val="right"/>""")
        append("""<w:spacing w:before="0" w:after="$spaceAfter" w:line="264" w:lineRule="auto"/>""")
        append("</w:pPr>")
        append("""<w:hyperlink w:anchor="${escapeXml(anchor)}" w:history="1">""")
        append("<w:r><w:rPr>")
        append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Arial"/>""")
        append("<w:b/><w:bCs/><w:u w:val=\"single\"/>")
        append("""<w:color w:val="$colorHex"/>""")
        append("""<w:sz w:val="$sizeHalfPts"/><w:szCs w:val="$sizeHalfPts"/>""")
        if (rtl) append("""<w:rtl/><w:lang w:bidi="ar-MA"/>""")
        append("</w:rPr>")
        append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
        append("</w:r>")
        append("</w:hyperlink></w:p>")
    }

    private fun paragraphXml(
        text: String,
        sizeHalfPts: Int = 20,
        bold: Boolean = false,
        italic: Boolean = false,
        colorHex: String = "171D26",
        center: Boolean = false,
        spaceBefore: Int = 0,
        spaceAfter: Int = 60,
        rtl: Boolean = false
    ): String = buildString {
        append("<w:p><w:pPr>")
        if (rtl) append("<w:bidi/>")
        if (center) {
            append("""<w:jc w:val="center"/>""")
        } else if (rtl) {
            append("""<w:jc w:val="right"/>""")
        }
        append("""<w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="264" w:lineRule="auto"/>""")
        append("</w:pPr>")
        if (text.isNotEmpty()) {
            append("<w:r><w:rPr>")
            append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Arial"/>""")
            if (bold) append("<w:b/><w:bCs/>")
            if (italic) append("<w:i/><w:iCs/>")
            append("""<w:color w:val="$colorHex"/>""")
            append("""<w:sz w:val="$sizeHalfPts"/><w:szCs w:val="$sizeHalfPts"/>""")
            if (rtl) append("""<w:rtl/><w:lang w:bidi="ar-MA"/>""")
            append("</w:rPr>")
            append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
            append("</w:r>")
        }
        append("</w:p>")
    }

    private fun buildInlineImageRun(img: EmbeddedDocxImage): String =
        """<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">""" +
            """<wp:extent cx="${img.widthEmu}" cy="${img.heightEmu}"/>""" +
            """<wp:effectExtent l="0" t="0" r="0" b="0"/>""" +
            """<wp:docPr id="${img.docPrId}" name="${escapeXml(img.name)}"/>""" +
            """<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr>""" +
            """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""" +
            """<pic:pic><pic:nvPicPr><pic:cNvPr id="${img.docPrId}" name="${escapeXml(img.name)}"/><pic:cNvPicPr/></pic:nvPicPr>""" +
            """<pic:blipFill><a:blip r:embed="${img.relId}"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>""" +
            """<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="${img.widthEmu}" cy="${img.heightEmu}"/></a:xfrm>""" +
            """<a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic>""" +
            """</a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"""

    private fun buildContentTypesXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Default Extension="jpg" ContentType="image/jpeg"/>""" +
            """<Default Extension="jpeg" ContentType="image/jpeg"/>""" +
            """<Default Extension="png" ContentType="image/png"/>""" +
            """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
            """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
            """</Types>"""

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""" +
            """</Relationships>"""

    private fun buildDocumentRelsXml(images: List<EmbeddedDocxImage>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        images.forEach { img ->
            val target = img.mediaPath.removePrefix("word/")
            append(
                """<Relationship Id="${img.relId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="${escapeXml(target)}"/>"""
            )
        }
        append("</Relationships>")
    }

    private fun buildStylesXml(brandHex: String, inkHex: String): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
            """<w:docDefaults><w:rPrDefault><w:rPr>""" +
            """<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>""" +
            """<w:color w:val="$inkHex"/><w:sz w:val="21"/><w:szCs w:val="21"/>""" +
            """</w:rPr></w:rPrDefault></w:docDefaults>""" +
            """<w:style w:type="paragraph" w:default="1" w:styleId="Normal">""" +
            """<w:name w:val="Normal"/></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Heading1">""" +
            """<w:name w:val="heading 1"/><w:basedOn w:val="Normal"/>""" +
            """<w:rPr><w:b/><w:color w:val="$brandHex"/><w:sz w:val="28"/></w:rPr></w:style>""" +
            """</w:styles>"""

    private fun writeZipText(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    // Filter invalid XML 1.0 control characters while preserving tabs/newlines
                    if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) {
                        append(ch)
                    }
                }
            }
        }
    }

    private fun sanitizeHexColor(rawHex: String?, fallbackHex: String): String {
        val cleaned = rawHex?.trim()?.removePrefix("#")?.uppercase(Locale.US).orEmpty()
        return if (cleaned.matches(Regex("^[0-9A-F]{6}$"))) cleaned else fallbackHex
    }
}
