package com.omari.sitereport.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.omari.sitereport.data.ai.DynamicExecutiveSummaryGenerator
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.ObservationSeverity
import com.omari.sitereport.data.model.PdfReportOptions
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.ResolutionStatus
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.media.PdfPlanHelper
import com.omari.sitereport.media.PhotoStorageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class GeneratedPdfReport(
    val file: File,
    val shareUri: Uri,
    val pageCount: Int
)

object SiteReportPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2f)
    private const val FOOTER_Y = PAGE_HEIGHT - 26f
    private const val MAX_BODY_Y = PAGE_HEIGHT - 46f

    suspend fun generateReportPdf(
        context: Context,
        project: SiteProject,
        observations: List<SiteObservation>,
        companyProfile: CompanyProfile?,
        intervenants: List<ProjectIntervenant> = emptyList(),
        plans: List<ProjectPlan> = emptyList(),
        options: PdfReportOptions = PdfReportOptions(),
        language: ReportLanguage = ReportLanguage.FRENCH
    ): GeneratedPdfReport = withContext(Dispatchers.IO) {
        val reportLang = ReportLocalizedStrings.normalizeForReport(language)
        val strings = ReportLocalizedStrings.of(reportLang)
        val isRtl = reportLang.isRtl
        val locale = ReportLocalizedStrings.localeFor(reportLang)

        val brandColor = parseColorSafely(companyProfile?.brandColorHex, Color.rgb(30, 58, 95))
        val accentColor = Color.rgb(217, 107, 39)
        val inkColor = Color.rgb(23, 29, 38)
        val mutedColor = Color.rgb(92, 102, 118)
        val surfaceTint = Color.rgb(247, 245, 240)
        val borderColor = Color.rgb(214, 210, 202)

        val logoBitmap = if (companyProfile != null) {
            PhotoStorageHelper.loadBitmapForProcessing(
                localPath = companyProfile.logoLocalPath,
                base64Fallback = companyProfile.logoBase64,
                maxSide = 360
            )
        } else {
            null
        }

        val signatureBitmap = if (options.includeSignatureBlock && !companyProfile?.signatureBase64.isNullOrBlank()) {
            PhotoStorageHelper.decodeBase64ToBitmap(companyProfile!!.signatureBase64)
        } else {
            null
        }

        val obsBitmaps = observations.associate { obs ->
            obs.id to PhotoStorageHelper.loadBitmapForProcessing(
                localPath = obs.photoLocalPath,
                base64Fallback = obs.photoBase64,
                maxSide = 900
            )
        }

        val pdf = PdfDocument()
        val generatedDate = ReportLocalizedStrings.formatTimestamp(System.currentTimeMillis(), reportLang)
        val visitTitleDisplay = ReportLocalizedStrings.formatVisitTitle(project.visitTitle, project.visitNumber, reportLang)
        val visitDateDisplay = ReportLocalizedStrings.formatDate(project.visitDate, reportLang)
        val companyTitle = companyProfile?.companyName?.ifBlank { strings.defaultCompanyName } ?: strings.defaultCompanyName

        // Track coordinates for clickable internal links between plan pins and observation cards
        val obsNumberById = observations.mapIndexed { idx, obs -> obs.id to (idx + 1) }.toMap()
        val planById = plans.associateBy { it.id }
        val obsLocationById = mutableMapOf<String, Pair<Int, Float>>()
        val planPageLocationByKey = mutableMapOf<Pair<String, Int>, Pair<Int, Float>>()
        val pendingPinLinks = mutableListOf<Triple<Int, RectF, String>>()
        val pendingReturnLinks = mutableListOf<Triple<Int, RectF, Pair<String, Int>>>()

        val pageCanvases = mutableListOf<PdfDocument.Page>()
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas
        var cursorY = MARGIN

        fun openNewPage(): Canvas {
            currentPage?.let { pdf.finishPage(it) }
            val pageNumber = pageCanvases.size + 1
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = pdf.startPage(info)
            pageCanvases.add(page)
            currentPage = page
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val barPaint = Paint().apply { color = brandColor; style = Paint.Style.FILL }
            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 8f, barPaint)
            cursorY = MARGIN
            return c
        }

        fun drawFooter(c: Canvas, pageIndex: Int) {
            val linePaint = Paint().apply {
                color = borderColor
                strokeWidth = 0.75f
            }
            c.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_WIDTH - MARGIN, FOOTER_Y - 12f, linePaint)
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedColor
                textSize = 8.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val leftText = buildString {
                append(strings.footerPreparedByFormat(companyTitle, visitTitleDisplay, generatedDate))
                if (project.projectCode.isNotBlank()) append("  •  ${project.projectCode}")
            }
            val pageLabel = strings.pageCounterFormat(pageIndex)
            val rightW = footerPaint.measureText(pageLabel)
            val maxLeftW = (CONTENT_WIDTH - rightW - 14f).coerceAtLeast(100f)
            c.drawText(truncateToWidth(leftText, footerPaint, maxLeftW), MARGIN, FOOTER_Y, footerPaint)
            c.drawText(pageLabel, PAGE_WIDTH - MARGIN - rightW, FOOTER_Y, footerPaint)
        }

        canvas = openNewPage()

        // --- PAGE 1 HEADER: COMPANY LOGO + BRAND IDENTITY ---
        val headerStartY = cursorY
        var textStartX = MARGIN
        if (logoBitmap != null) {
            val maxLogoW = 92f
            val maxLogoH = 54f
            val scale = minOf(maxLogoW / logoBitmap.width, maxLogoH / logoBitmap.height, 1f)
            val drawW = logoBitmap.width * scale
            val drawH = logoBitmap.height * scale
            val dst = RectF(MARGIN, headerStartY, MARGIN + drawW, headerStartY + drawH)
            canvas.drawBitmap(logoBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            textStartX = MARGIN + drawW + 14f
        }

        val companyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = brandColor
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(companyTitle, textStartX, headerStartY + 14f, companyPaint)
        var companyLineY = headerStartY + 27f
        companyProfile?.tagline?.takeIf { it.isNotBlank() }?.let {
            canvas.drawText(it, textStartX, companyLineY, subtlePaint)
            companyLineY += 12f
        }
        val contactRow = listOfNotNull(
            companyProfile?.contactEmail?.takeIf { it.isNotBlank() },
            companyProfile?.contactPhone?.takeIf { it.isNotBlank() }
        ).joinToString("  |  ")
        if (contactRow.isNotBlank()) {
            canvas.drawText(contactRow, textStartX, companyLineY, subtlePaint)
            companyLineY += 12f
        }
        companyProfile?.address?.takeIf { it.isNotBlank() }?.let {
            canvas.drawText(it, textStartX, companyLineY, subtlePaint)
            companyLineY += 12f
        }

        cursorY = maxOf(headerStartY + 58f, companyLineY + 6f)

        val dividerPaint = Paint().apply { color = brandColor; strokeWidth = 1.6f }
        canvas.drawLine(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY, dividerPaint)
        cursorY += 18f

        val kickerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        val kickerText = "${strings.reportHeaderPrefix}  •  ${visitTitleDisplay.uppercase(locale)}"
        canvas.drawText(truncateToWidth(kickerText, kickerPaint, CONTENT_WIDTH), MARGIN, cursorY, kickerPaint)
        cursorY += 18f

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        cursorY += drawWrappedText(canvas, project.projectName, titlePaint, MARGIN, cursorY, CONTENT_WIDTH.toInt(), isRtl = isRtl)
        cursorY += 12f

        // Project Metadata Card (all empty fields show "—")
        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val resolvedWord = ReportLocalizedStrings.localizedResolution(ResolutionStatus.RESOLVED, reportLang).lowercase(locale)
        val clientContactDisplay = listOfNotNull(
            project.clientContactName.takeIf { it.isNotBlank() },
            project.clientEmail.takeIf { it.isNotBlank() },
            project.clientPhone.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { ReportLocalizedStrings.EMPTY_VALUE }

        val inspectorMetadataDisplay = ReportLocalizedStrings.valueOrDash(
            project.inspectorName.ifBlank { companyProfile?.inspectorName }
        )

        val metaEntries = listOf(
            strings.visitLabel to visitTitleDisplay,
            strings.dateLabel to visitDateDisplay,
            strings.clientLabel to ReportLocalizedStrings.valueOrDash(project.clientName),
            strings.projectCodeLabel to ReportLocalizedStrings.valueOrDash(project.projectCode),
            strings.clientContactLabel to clientContactDisplay,
            strings.statusLabel to ReportLocalizedStrings.localizedProjectStatus(project.parsedStatus, reportLang),
            strings.inspectorLabel to inspectorMetadataDisplay,
            strings.weatherLabel to ReportLocalizedStrings.valueOrDash(project.weatherConditions),
            strings.siteAddressLabel to ReportLocalizedStrings.valueOrDash(project.siteAddress),
            strings.observationsLabel to "${strings.itemsLoggedFormat(observations.size)} ($resolvedCount $resolvedWord)"
        )

        val metaTop = cursorY
        val rowHeight = 28f
        val rowsCount = (metaEntries.size + 1) / 2
        val metaBoxHeight = rowsCount * rowHeight + 16f
        val metaBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceTint; style = Paint.Style.FILL }
        val metaStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val metaRect = RectF(MARGIN, metaTop, PAGE_WIDTH - MARGIN, metaTop + metaBoxHeight)
        canvas.drawRoundRect(metaRect, 8f, 8f, metaBgPaint)
        canvas.drawRoundRect(metaRect, 8f, 8f, metaStrokePaint)

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val colW = (CONTENT_WIDTH - 24f) / 2f
        metaEntries.forEachIndexed { idx, (label, value) ->
            val col = idx % 2
            val row = idx / 2
            val x = MARGIN + 12f + col * (colW + 8f)
            val y = metaTop + 16f + row * rowHeight
            canvas.drawText(label.uppercase(locale), x, y, labelPaint)
            val trimmed = truncateToWidth(value, valuePaint, colW - 4f)
            canvas.drawText(trimmed, x, y + 12f, valuePaint)
        }
        cursorY = metaTop + metaBoxHeight + 14f

        // Severity Summary Strip
        val sevCounts = ObservationSeverity.entries.map { sev ->
            sev to observations.count { it.parsedSeverity == sev }
        }
        val chipW = (CONTENT_WIDTH - (sevCounts.size - 1) * 6f) / sevCounts.size
        sevCounts.forEachIndexed { index, (sev, count) ->
            val left = MARGIN + index * (chipW + 6f)
            val chipRect = RectF(left, cursorY, left + chipW, cursorY + 34f)
            val sevColor = severityColorInt(sev)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = blendWithWhite(sevColor, 0.88f)
                style = Paint.Style.FILL
            }
            val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sevColor
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            canvas.drawRoundRect(chipRect, 6f, 6f, fillPaint)
            canvas.drawRoundRect(chipRect, 6f, 6f, edgePaint)

            val countPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = sevColor
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val sevLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 7.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(count.toString(), left + 8f, cursorY + 15f, countPaint)
            canvas.drawText(
                ReportLocalizedStrings.localizedSeverity(sev, reportLang).uppercase(locale),
                left + 8f,
                cursorY + 27f,
                sevLabelPaint
            )
        }
        cursorY += 48f

        // --- STATUS PERCENTAGE DIAGRAM (% ÉTAT / % VISA: VSO, VO, RF, NC) + ALL LOTS SUMMARY ---
        if (observations.isNotEmpty()) {
            val chartHeight = 148f
            val subjectLine = ReportStatusChartRenderer.formatSubjectSummaryLine(observations, reportLang)
            val subjPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedColor
                textSize = 8.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val subjectLayout = if (subjectLine.isNotBlank()) {
                buildStaticLayout("${strings.subjectsSummaryPrefix}$subjectLine", subjPaint, (CONTENT_WIDTH - 8f).toInt(), isRtl = isRtl)
            } else {
                null
            }
            val extraSubjectH = if (subjectLayout != null) subjectLayout.height + 6f else 0f
            if (cursorY + chartHeight + extraSubjectH + 8f > MAX_BODY_Y) {
                drawFooter(canvas, pageCanvases.size)
                canvas = openNewPage()
            }
            val chartRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + chartHeight)
            ReportStatusChartRenderer.drawStatusChart(
                canvas = canvas,
                bounds = chartRect,
                observations = observations,
                brandColor = brandColor,
                language = reportLang
            )
            cursorY += chartHeight + 6f
            if (subjectLayout != null) {
                canvas.save()
                canvas.translate(MARGIN + 4f, cursorY)
                subjectLayout.draw(canvas)
                canvas.restore()
                cursorY += extraSubjectH
            }
            cursorY += 10f
        }

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = brandColor
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // --- PROJECT INTERVENANTS / PARTICIPANTS TABLE ---
        if (intervenants.isNotEmpty()) {
            val attendeeSet = project.attendeeIntervenantIds.toSet()
            val ivHeaderH = 20f
            val ivRowH = 20f
            val ivColWidths = floatArrayOf(135f, 115f, 105f, 113f, 55f) // Sums to 523f == CONTENT_WIDTH
            val ivHeaders = listOf(
                strings.colName,
                strings.colRoleOrLot,
                strings.colCompany,
                strings.colContact,
                strings.colPresence
            )

            val ivHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColor; style = Paint.Style.FILL }
            val ivHeaderText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.4f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val ivCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val ivCellBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val ivAltRow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceTint; style = Paint.Style.FILL }
            val ivDivider = Paint().apply { color = borderColor; strokeWidth = 0.6f }

            fun drawIvHeader(c: Canvas, y: Float) {
                val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + ivHeaderH)
                c.drawRoundRect(rect, 4f, 4f, ivHeaderBg)
                var x = MARGIN
                ivHeaders.forEachIndexed { colIdx, label ->
                    c.drawText(label, x + 5f, y + 13f, ivHeaderText)
                    x += ivColWidths[colIdx]
                }
            }

            if (cursorY + 24f + ivHeaderH + ivRowH > MAX_BODY_Y) {
                drawFooter(canvas, pageCanvases.size)
                canvas = openNewPage()
            }
            canvas.drawText(strings.intervenantsHeaderFormat(intervenants.size), MARGIN, cursorY, sectionPaint)
            cursorY += 10f
            drawIvHeader(canvas, cursorY)
            cursorY += ivHeaderH

            intervenants.forEachIndexed { idx, iv ->
                if (cursorY + ivRowH > MAX_BODY_Y) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                    drawIvHeader(canvas, cursorY)
                    cursorY += ivHeaderH
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + ivRowH, ivAltRow)
                }
                val contact = listOfNotNull(
                    iv.phone.takeIf { it.isNotBlank() },
                    iv.email.takeIf { it.isNotBlank() }
                ).joinToString(" / ").ifBlank { ReportLocalizedStrings.EMPTY_VALUE }
                val isPresent = attendeeSet.isNotEmpty() && iv.id in attendeeSet
                val isAbsent = attendeeSet.isNotEmpty() && iv.id !in attendeeSet
                val presence = when {
                    attendeeSet.isEmpty() -> strings.presenceListed
                    isPresent -> strings.presencePresent
                    else -> strings.presenceAbsent
                }
                val presenceColor = when {
                    isPresent -> Color.rgb(15, 118, 110)
                    isAbsent -> mutedColor
                    else -> inkColor
                }

                var x = MARGIN
                val textY = cursorY + 13.5f
                canvas.drawText(truncateToWidth(ReportLocalizedStrings.valueOrDash(iv.name), ivCellBold, ivColWidths[0] - 8f), x + 4f, textY, ivCellBold)
                x += ivColWidths[0]
                canvas.drawText(truncateToWidth(ReportLocalizedStrings.valueOrDash(iv.roleOrLot), ivCellPaint, ivColWidths[1] - 8f), x + 4f, textY, ivCellPaint)
                x += ivColWidths[1]
                canvas.drawText(truncateToWidth(ReportLocalizedStrings.valueOrDash(iv.company), ivCellPaint, ivColWidths[2] - 8f), x + 4f, textY, ivCellPaint)
                x += ivColWidths[2]
                canvas.drawText(truncateToWidth(contact, ivCellPaint, ivColWidths[3] - 8f), x + 4f, textY, ivCellPaint)
                x += ivColWidths[3]
                val presPaint = TextPaint(ivCellBold).apply { color = presenceColor }
                canvas.drawText(presence, x + 4f, textY, presPaint)

                canvas.drawLine(MARGIN, cursorY + ivRowH, PAGE_WIDTH - MARGIN, cursorY + ivRowH, ivDivider)
                cursorY += ivRowH
            }
            cursorY += 16f
        }

        // --- EXECUTIVE SUMMARY SECTION ---
        if (options.includeExecutiveSummary) {
            val effectiveSummary = project.executiveSummary.trim().ifBlank {
                DynamicExecutiveSummaryGenerator.generate(project, observations, reportLang)
            }
            if (effectiveSummary.isNotBlank()) {
                val summaryBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkColor
                    textSize = 9.8f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val summaryLayout = buildStaticLayout(effectiveSummary, summaryBodyPaint, (CONTENT_WIDTH - 20f).toInt(), isRtl = isRtl)
                val summaryHeight = summaryLayout.height + 20f

                if (cursorY + 24f + summaryHeight > MAX_BODY_Y) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                }
                canvas.drawText(strings.executiveSummaryTitle, MARGIN, cursorY, sectionPaint)
                cursorY += 10f

                val boxRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + summaryHeight)
                canvas.drawRoundRect(boxRect, 8f, 8f, metaBgPaint)
                val accentStripe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColor }
                canvas.drawRect(MARGIN, cursorY, MARGIN + 3.5f, cursorY + summaryHeight, accentStripe)
                canvas.save()
                canvas.translate(MARGIN + 12f, cursorY + 10f)
                summaryLayout.draw(canvas)
                canvas.restore()
                cursorY += summaryHeight + 16f
            }
        }

        // --- ACTION REGISTER SUMMARY TABLE (Multi-line wrapped titles, zero "..." truncation) ---
        if (options.includeActionTable && observations.isNotEmpty()) {
            val tableHeaderH = 22f
            val colWidths = floatArrayOf(44f, 160f, 66f, 36f, 89f, 64f, 64f) // Sums to 523f == CONTENT_WIDTH
            val colHeaders = listOf(
                when (reportLang) {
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

            val tableHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandColor; style = Paint.Style.FILL }
            val tableHeaderText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 7.3f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val tableCellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val tableCellBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val altRowBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceTint; style = Paint.Style.FILL }
            val rowDivider = Paint().apply { color = borderColor; strokeWidth = 0.6f }

            fun drawTableHeaderRow(c: Canvas, y: Float) {
                val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + tableHeaderH)
                c.drawRoundRect(rect, 4f, 4f, tableHeaderBg)
                var x = MARGIN
                colHeaders.forEachIndexed { colIdx, label ->
                    c.drawText(label, x + 4f, y + 14f, tableHeaderText)
                    x += colWidths[colIdx]
                }
            }

            if (cursorY + 24f + tableHeaderH + 26f > MAX_BODY_Y) {
                drawFooter(canvas, pageCanvases.size)
                canvas = openNewPage()
            }

            canvas.drawText(strings.actionRegisterTitle, MARGIN, cursorY, sectionPaint)
            cursorY += 10f
            drawTableHeaderRow(canvas, cursorY)
            cursorY += tableHeaderH

            observations.forEachIndexed { idx, obs ->
                val refText = "OBS-%02d".format(Locale.US, idx + 1)
                val defaultObsTitle = when (reportLang) {
                    ReportLanguage.FRENCH -> "Observation de chantier"
                    ReportLanguage.ARABIC -> "ملاحظة ميدانية"
                    ReportLanguage.ENGLISH -> "Site Observation"
                }
                val summaryTitle = buildString {
                    append(obs.title.ifBlank { defaultObsTitle })
                    if (obs.locationZone.isNotBlank()) append("\n(${obs.locationZone})")
                }
                val subjectText = ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, reportLang)
                val assignedText = ReportLocalizedStrings.valueOrDash(obs.assignedTo)
                val dueText = ReportLocalizedStrings.formatDate(obs.dueDate, reportLang)
                val resolutionText = ReportLocalizedStrings.localizedResolution(obs.parsedResolution, reportLang)
                val visaPaint = TextPaint(tableCellBold).apply {
                    color = ReportStatusChartRenderer.visaColorInt(obs.parsedVisaStatus)
                }
                val resPaint = TextPaint(tableCellBold).apply {
                    color = resolutionColorInt(obs.parsedResolution)
                }

                val titleLayout = buildStaticLayout(summaryTitle, tableCellPaint, (colWidths[1] - 8f).toInt(), isRtl = isRtl)
                val subjectLayout = buildStaticLayout(subjectText, tableCellBold, (colWidths[2] - 6f).toInt(), isRtl = isRtl)
                val assignedLayout = buildStaticLayout(assignedText, tableCellPaint, (colWidths[4] - 8f).toInt(), isRtl = isRtl)
                val dueLayout = buildStaticLayout(dueText, tableCellPaint, (colWidths[5] - 6f).toInt(), isRtl = isRtl)
                val resLayout = buildStaticLayout(resolutionText, resPaint, (colWidths[6] - 6f).toInt(), isRtl = isRtl)

                val maxLayoutH = maxOf(
                    titleLayout.height,
                    subjectLayout.height,
                    assignedLayout.height,
                    dueLayout.height,
                    resLayout.height
                ).toFloat()
                val dynamicRowH = maxOf(22f, maxLayoutH + 10f)

                if (cursorY + dynamicRowH > MAX_BODY_Y) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                    drawTableHeaderRow(canvas, cursorY)
                    cursorY += tableHeaderH
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + dynamicRowH, altRowBg)
                }

                val cellTopY = cursorY + 5f
                var x = MARGIN

                // Col 0: ID
                canvas.drawText(refText, x + 4f, cellTopY + 9f, tableCellBold)
                x += colWidths[0]

                // Col 1: Observation Title / Zone (wrapped cleanly, never truncated)
                canvas.save()
                canvas.translate(x + 4f, cellTopY)
                titleLayout.draw(canvas)
                canvas.restore()
                x += colWidths[1]

                // Col 2: Effective Subject / Lot (includes GENERAL / GÉNÉRAL)
                canvas.save()
                canvas.translate(x + 3f, cellTopY)
                subjectLayout.draw(canvas)
                canvas.restore()
                x += colWidths[2]

                // Col 3: Visa Status (VSO / VO / RF / NC)
                canvas.drawText(obs.parsedVisaStatus.code, x + 4f, cellTopY + 9f, visaPaint)
                x += colWidths[3]

                // Col 4: Assigned To
                canvas.save()
                canvas.translate(x + 4f, cellTopY)
                assignedLayout.draw(canvas)
                canvas.restore()
                x += colWidths[4]

                // Col 5: Due Date
                canvas.save()
                canvas.translate(x + 3f, cellTopY)
                dueLayout.draw(canvas)
                canvas.restore()
                x += colWidths[5]

                // Col 6: Resolution Status
                canvas.save()
                canvas.translate(x + 3f, cellTopY)
                resLayout.draw(canvas)
                canvas.restore()

                canvas.drawLine(MARGIN, cursorY + dynamicRowH, PAGE_WIDTH - MARGIN, cursorY + dynamicRowH, rowDivider)
                cursorY += dynamicRowH
            }
            cursorY += 16f
        }

        // --- ANNOTATED SITE PLANS WITH NUMBERED PINS & LINKED LEGEND ---
        if (options.includeAnnotatedPlans && plans.isNotEmpty()) {
            val pinnedGroups = observations
                .filter { it.hasPlanPin && it.planId in planById }
                .groupBy { it.planId to it.planPageIndex }
                .entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<String, Int>, List<SiteObservation>>> { entry ->
                        plans.indexOfFirst { it.id == entry.key.first }.let { if (it < 0) Int.MAX_VALUE else it }
                    }.thenBy { it.key.second }
                )

            pinnedGroups.forEach { (planKey, groupObservations) ->
                val (planId, pageIdx) = planKey
                val plan = planById[planId] ?: return@forEach
                val planBmp = PdfPlanHelper.renderPdfPage(
                    pdfLocalPath = plan.pdfLocalPath,
                    pageIndex = pageIdx,
                    maxSidePx = 1800
                ) ?: return@forEach

                // Always place each annotated plan on a fresh page for clean blueprint legibility
                if (cursorY > MARGIN + 24f) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                }
                val planPageNumber = pageCanvases.size
                planPageLocationByKey[planKey] = planPageNumber to cursorY

                val planHeading = strings.annotatedPlanHeaderFormat(
                    plan.title.uppercase(locale),
                    pageIdx + 1,
                    plan.pageCount,
                    groupObservations.size
                )
                canvas.drawText(truncateToWidth(planHeading, sectionPaint, CONTENT_WIDTH), MARGIN, cursorY, sectionPaint)
                cursorY += 12f
                canvas.drawText(
                    truncateToWidth(strings.planLegendHint, subtlePaint, CONTENT_WIDTH),
                    MARGIN,
                    cursorY + 6f,
                    subtlePaint
                )
                cursorY += 16f

                val legendRows = (groupObservations.size + 1) / 2
                val reservedLegendH = (legendRows * 18f + 28f).coerceAtMost(240f)
                val maxPlanH = (MAX_BODY_Y - cursorY - reservedLegendH - 12f).coerceIn(220f, 520f)
                val bmpAspect = planBmp.width.toFloat() / planBmp.height.toFloat().coerceAtLeast(1f)
                var drawW = CONTENT_WIDTH
                var drawH = drawW / bmpAspect
                if (drawH > maxPlanH) {
                    drawH = maxPlanH
                    drawW = drawH * bmpAspect
                }
                val drawLeft = MARGIN + (CONTENT_WIDTH - drawW) / 2f
                val planDst = RectF(drawLeft, cursorY, drawLeft + drawW, cursorY + drawH)

                val planFrameBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                val planFrameStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = borderColor
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                canvas.drawRect(planDst, planFrameBg)
                canvas.drawBitmap(planBmp, null, planDst, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(planDst, planFrameStroke)

                // Draw numbered pins on the plan and register clickable link areas
                val pinRadius = 9.5f
                groupObservations.forEach { obs ->
                    val num = obsNumberById[obs.id] ?: 1
                    val cx = planDst.left + obs.planPinX.coerceIn(0f, 1f) * planDst.width()
                    val cy = planDst.top + obs.planPinY.coerceIn(0f, 1f) * planDst.height()
                    PdfPlanHelper.drawPinMarkerOnCanvas(
                        canvas = canvas,
                        cx = cx,
                        cy = cy,
                        number = num,
                        visaStatus = obs.parsedVisaStatus,
                        radius = pinRadius,
                        isSelected = false
                    )
                    val linkRect = RectF(cx - 14f, cy - 26f, cx + 14f, cy + 4f)
                    pendingPinLinks.add(Triple(planPageNumber, linkRect, obs.id))
                }

                cursorY = planDst.bottom + 14f

                // Draw clickable numbered legend below the plan
                val legendHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = brandColor
                    textSize = 8.6f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val legendTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = inkColor
                    textSize = 8.4f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val legendLinkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = brandColor
                    textSize = 8.4f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }

                if (cursorY + 28f > MAX_BODY_Y) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                }
                canvas.drawText(strings.planLegendTitle, MARGIN, cursorY, legendHeaderPaint)
                cursorY += 10f

                val legendColW = (CONTENT_WIDTH - 12f) / 2f
                val legendRowH = 17f
                groupObservations.forEachIndexed { idx, obs ->
                    val col = idx % 2
                    if (col == 0 && cursorY + legendRowH > MAX_BODY_Y) {
                        drawFooter(canvas, pageCanvases.size)
                        canvas = openNewPage()
                    }
                    val num = obsNumberById[obs.id] ?: 1
                    val cellX = MARGIN + col * (legendColW + 12f)
                    val cellY = cursorY
                    val pillColor = PdfPlanHelper.visaColorInt(obs.parsedVisaStatus)
                    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillColor; style = Paint.Style.FILL }
                    val pillRect = RectF(cellX, cellY, cellX + 20f, cellY + 13f)
                    canvas.drawRoundRect(pillRect, 6.5f, 6.5f, pillBg)

                    val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE
                        textSize = 7.6f
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    canvas.drawText("#$num", pillRect.centerX(), cellY + 9.5f, numPaint)

                    val refText = String.format(Locale.US, "OBS-%02d", num)
                    canvas.drawText(refText, cellX + 25f, cellY + 9.8f, legendLinkPaint)
                    val refW = legendLinkPaint.measureText(refText)
                    val titleAvailW = (legendColW - 30f - refW).coerceAtLeast(40f)
                    val legendSummary = buildString {
                        append(" — ")
                        append(obs.title)
                        if (obs.locationZone.isNotBlank()) append(" (${obs.locationZone})")
                    }
                    canvas.drawText(
                        truncateToWidth(legendSummary, legendTextPaint, titleAvailW),
                        cellX + 25f + refW,
                        cellY + 9.8f,
                        legendTextPaint
                    )
                    pendingPinLinks.add(
                        Triple(
                            pageCanvases.size,
                            RectF(cellX, cellY - 1f, cellX + legendColW, cellY + legendRowH - 2f),
                            obs.id
                        )
                    )
                    if (col == 1 || idx == groupObservations.lastIndex) {
                        cursorY += legendRowH
                    }
                }
                cursorY += 12f
            }
        }

        // --- DETAILED OBSERVATIONS SECTION ---
        if (cursorY + 28f > MAX_BODY_Y) {
            drawFooter(canvas, pageCanvases.size)
            canvas = openNewPage()
        }
        canvas.drawText("${strings.detailedObservationsTitle} (${observations.size})", MARGIN, cursorY, sectionPaint)
        cursorY += 14f

        val cardTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 9.6f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val trackingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 8.4f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val actionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        if (observations.isEmpty()) {
            canvas.drawText(strings.noObservationsMessage, MARGIN, cursorY + 12f, subtlePaint)
            cursorY += 24f
        } else {
            observations.forEachIndexed { idx, obs ->
                val bmp = obsBitmaps[obs.id]
                val hasPhoto = bmp != null
                val innerPad = 12f
                val photoBoxW = 160f
                val photoBoxH = 120f
                val textWidth = if (hasPhoto) (CONTENT_WIDTH - innerPad * 3f - photoBoxW).toInt() else (CONTENT_WIDTH - innerPad * 2f).toInt()

                val titleLayout = buildStaticLayout(obs.title, cardTitlePaint, textWidth, isRtl = isRtl)
                val emptyCommentFallback = when (reportLang) {
                    ReportLanguage.FRENCH -> "Aucun commentaire détaillé saisi."
                    ReportLanguage.ARABIC -> "لم يتم إدخال نص تفصيلي للملاحظة."
                    ReportLanguage.ENGLISH -> "No observation text provided."
                }
                val commentText = obs.effectiveReportText.ifBlank { emptyCommentFallback }
                val commentLayout = buildStaticLayout(commentText, bodyPaint, textWidth, isRtl = isRtl)
                val actionLayout = obs.recommendedAction.takeIf { it.isNotBlank() }?.let {
                    buildStaticLayout(it, bodyPaint, (CONTENT_WIDTH - innerPad * 2f - 12f).toInt(), isRtl = isRtl)
                }

                val trackingLine = buildList {
                    add("${strings.assignedLabel}: ${ReportLocalizedStrings.valueOrDash(obs.assignedTo)}")
                    add("${strings.dueLabel}: ${ReportLocalizedStrings.formatDate(obs.dueDate, reportLang)}")
                    add("${strings.resolutionLabel}: ${ReportLocalizedStrings.localizedResolution(obs.parsedResolution, reportLang)}")
                }.joinToString("   •   ")
                val trackingLayout = buildStaticLayout(trackingLine, trackingPaint, textWidth, isRtl = isRtl)
                val trackingH = trackingLayout.height + 5f

                val metaLineH = 18f
                val topBlockTextH = metaLineH + titleLayout.height + 5f + trackingH + commentLayout.height
                val topContentH = if (hasPhoto) maxOf(photoBoxH, topBlockTextH) else topBlockTextH
                val actionBlockH = if (actionLayout != null) actionLayout.height + 24f else 0f
                val cardHeight = innerPad + topContentH + (if (actionBlockH > 0f) 10f + actionBlockH else 0f) + innerPad

                if (cursorY + cardHeight > MAX_BODY_Y) {
                    drawFooter(canvas, pageCanvases.size)
                    canvas = openNewPage()
                }
                obsLocationById[obs.id] = pageCanvases.size to cursorY

                val cardRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + cardHeight)
                val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
                val cardBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = borderColor
                    style = Paint.Style.STROKE
                    strokeWidth = 0.9f
                }
                canvas.drawRoundRect(cardRect, 8f, 8f, cardBg)
                canvas.drawRoundRect(cardRect, 8f, 8f, cardBorder)

                val sevColor = severityColorInt(obs.parsedSeverity)
                val leftStrip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sevColor }
                canvas.drawRoundRect(
                    RectF(MARGIN, cursorY, MARGIN + 4f, cursorY + cardHeight),
                    4f,
                    4f,
                    leftStrip
                )

                val contentTop = cursorY + innerPad
                var textLeft = MARGIN + innerPad + 2f

                if (bmp != null) {
                    val photoDst = RectF(
                        MARGIN + innerPad + 2f,
                        contentTop,
                        MARGIN + innerPad + 2f + photoBoxW,
                        contentTop + photoBoxH
                    )
                    drawCenterCroppedBitmap(canvas, bmp, photoDst)
                    canvas.drawRect(photoDst, cardBorder)
                    textLeft = photoDst.right + innerPad
                }

                // Right-aligned Visa Status Pill (VSO / VO / RF / NC)
                val visaColor = ReportStatusChartRenderer.visaColorInt(obs.parsedVisaStatus)
                val visaLabel = obs.parsedVisaStatus.code
                val visaTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = visaColor
                    textSize = 7.8f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val visaW = visaTextPaint.measureText(visaLabel) + 14f
                val resRight = PAGE_WIDTH - MARGIN - innerPad
                val visaRect = RectF(resRight - visaW, contentTop - 1f, resRight, contentTop + 13f)
                val visaBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blendWithWhite(visaColor, 0.86f) }
                val visaStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = visaColor
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f
                }
                canvas.drawRoundRect(visaRect, 4f, 4f, visaBg)
                canvas.drawRoundRect(visaRect, 4f, 4f, visaStroke)
                canvas.drawText(visaLabel, visaRect.left + 7f, contentTop + 9.2f, visaTextPaint)

                // Optional clickable Plan return chip left of Visa pill when pinned
                var badgesRightLimit = visaRect.left - 8f
                if (obs.hasPlanPin && obs.planId in planById) {
                    val planChipLabel = "Plan #${idx + 1} (p.${obs.planPageIndex + 1})"
                    val planChipPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = brandColor
                        textSize = 7.6f
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    val chipW = planChipPaint.measureText(planChipLabel) + 12f
                    val chipRect = RectF(badgesRightLimit - chipW, contentTop - 1f, badgesRightLimit, contentTop + 13f)
                    val chipBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blendWithWhite(brandColor, 0.88f) }
                    val chipStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = brandColor
                        style = Paint.Style.STROKE
                        strokeWidth = 0.7f
                    }
                    canvas.drawRoundRect(chipRect, 4f, 4f, chipBg)
                    canvas.drawRoundRect(chipRect, 4f, 4f, chipStroke)
                    canvas.drawText(planChipLabel, chipRect.left + 6f, contentTop + 9.2f, planChipPaint)
                    pendingReturnLinks.add(Triple(pageCanvases.size, chipRect, obs.planId to obs.planPageIndex))
                    badgesRightLimit = chipRect.left - 8f
                }

                // Left Badges row: OBS-01 • Effective Subject/Lot • Severity • Location
                val effectiveSubject = ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, reportLang)
                val badgeText = buildString {
                    append("OBS-%02d".format(Locale.US, idx + 1))
                    append("  •  $effectiveSubject")
                    append("  •  ${ReportLocalizedStrings.localizedSeverity(obs.parsedSeverity, reportLang).uppercase(locale)}")
                    if (obs.locationZone.isNotBlank()) append("  •  ${obs.locationZone}")
                }
                val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = sevColor
                    textSize = 8f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val availableBadgeW = (badgesRightLimit - textLeft).coerceAtLeast(60f)
                canvas.drawText(
                    truncateToWidth(badgeText, badgePaint, availableBadgeW),
                    textLeft,
                    contentTop + 10f,
                    badgePaint
                )

                var textY = contentTop + metaLineH
                canvas.save()
                canvas.translate(textLeft, textY)
                titleLayout.draw(canvas)
                canvas.restore()
                textY += titleLayout.height + 5f

                canvas.save()
                canvas.translate(textLeft, textY)
                trackingLayout.draw(canvas)
                canvas.restore()
                textY += trackingH

                canvas.save()
                canvas.translate(textLeft, textY)
                commentLayout.draw(canvas)
                canvas.restore()

                if (actionLayout != null) {
                    val actionTop = contentTop + topContentH + 10f
                    val actionRect = RectF(
                        MARGIN + innerPad + 2f,
                        actionTop,
                        PAGE_WIDTH - MARGIN - innerPad,
                        actionTop + actionBlockH
                    )
                    val actionBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surfaceTint }
                    canvas.drawRoundRect(actionRect, 6f, 6f, actionBg)
                    canvas.drawText(strings.recommendedActionTitle, actionRect.left + 8f, actionTop + 12f, actionTitlePaint)
                    canvas.save()
                    canvas.translate(actionRect.left + 8f, actionTop + 17f)
                    actionLayout.draw(canvas)
                    canvas.restore()
                }

                cursorY += cardHeight + 12f
            }
        }

        // --- INSPECTOR SIGNATURE & SIGN-OFF BLOCK ---
        if (options.includeSignatureBlock) {
            val sigBlockH = 104f
            if (cursorY + sigBlockH > MAX_BODY_Y) {
                drawFooter(canvas, pageCanvases.size)
                canvas = openNewPage()
            } else {
                cursorY += 6f
            }

            val sigRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + sigBlockH)
            canvas.drawRoundRect(sigRect, 8f, 8f, metaBgPaint)
            canvas.drawRoundRect(sigRect, 8f, 8f, metaStrokePaint)

            canvas.drawText(strings.inspectorSignOffTitle, MARGIN + 14f, cursorY + 18f, sectionPaint)

            val sigLeft = MARGIN + 14f
            val sigLineY = cursorY + 78f
            val sigLineW = 210f

            if (signatureBitmap != null) {
                val maxSigW = 190f
                val maxSigH = 48f
                val scale = minOf(maxSigW / signatureBitmap.width, maxSigH / signatureBitmap.height, 1f)
                val drawW = signatureBitmap.width * scale
                val drawH = signatureBitmap.height * scale
                val dst = RectF(
                    sigLeft + 4f,
                    sigLineY - drawH - 4f,
                    sigLeft + 4f + drawW,
                    sigLineY - 4f
                )
                canvas.drawBitmap(signatureBitmap, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            }

            val rulePaint = Paint().apply { color = mutedColor; strokeWidth = 0.9f }
            canvas.drawLine(sigLeft, sigLineY, sigLeft + sigLineW, sigLineY, rulePaint)
            val sigCaption = when (reportLang) {
                ReportLanguage.FRENCH -> "Signature de l'inspecteur agréé"
                ReportLanguage.ARABIC -> "توقيع المهندس المشرف المعتمد"
                ReportLanguage.ENGLISH -> "Authorized Inspector Signature"
            }
            canvas.drawText(sigCaption, sigLeft, sigLineY + 12f, subtlePaint)

            val rightColX = sigLeft + sigLineW + 28f
            val fallbackInspector = when (reportLang) {
                ReportLanguage.FRENCH -> "Inspecteur de chantier"
                ReportLanguage.ARABIC -> "المهندس المشرف على الورش"
                ReportLanguage.ENGLISH -> "Site Inspector"
            }
            val inspectorDisplay = project.inspectorName.ifBlank {
                companyProfile?.inspectorName?.ifBlank { fallbackInspector } ?: fallbackInspector
            }
            val inspectorTitle = companyProfile?.inspectorTitle.orEmpty()
            val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val preparedByLabel = when (reportLang) {
                ReportLanguage.FRENCH -> "ÉTABLI PAR"
                ReportLanguage.ARABIC -> "أعدّه"
                ReportLanguage.ENGLISH -> "PREPARED BY"
            }
            canvas.drawText(preparedByLabel, rightColX, cursorY + 38f, labelPaint)
            canvas.drawText(
                truncateToWidth(inspectorDisplay, detailPaint, CONTENT_WIDTH - sigLineW - 56f),
                rightColX,
                cursorY + 51f,
                detailPaint
            )
            val subtitleLine = listOfNotNull(
                inspectorTitle.takeIf { it.isNotBlank() },
                companyTitle.takeIf { it.isNotBlank() }
            ).joinToString("  •  ")
            if (subtitleLine.isNotBlank()) {
                canvas.drawText(
                    truncateToWidth(subtitleLine, subtlePaint, CONTENT_WIDTH - sigLineW - 56f),
                    rightColX,
                    cursorY + 64f,
                    subtlePaint
                )
            }
            val issuedLabel = when (reportLang) {
                ReportLanguage.FRENCH -> "Rapport émis le $generatedDate"
                ReportLanguage.ARABIC -> "صدر التقرير بتاريخ $generatedDate"
                ReportLanguage.ENGLISH -> "Report Issued: $generatedDate"
            }
            canvas.drawText(issuedLabel, rightColX, cursorY + 80f, subtlePaint)
        }

        // Draw footer on final page and close it
        drawFooter(canvas, pageCanvases.size)
        currentPage?.let { pdf.finishPage(it) }

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = project.projectName
            .replace(Regex("[^a-zA-Z0-9_\\-]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "Site_Visit_Report" }
        val pdfFile = File(reportsDir, "${safeName}_Report.pdf")
        FileOutputStream(pdfFile).use { output ->
            pdf.writeTo(output)
        }
        pdf.close()

        // Inject clickable PDF internal link annotations (plan pins <-> detailed observations)
        val resolvedLinks = buildList {
            pendingPinLinks.forEach { (srcPage, rect, targetObsId) ->
                val target = obsLocationById[targetObsId] ?: return@forEach
                add(
                    PdfInternalLink(
                        sourcePageNumber = srcPage,
                        rectLeft = rect.left,
                        rectTop = rect.top,
                        rectRight = rect.right,
                        rectBottom = rect.bottom,
                        targetPageNumber = target.first,
                        targetTopY = (target.second - 10f).coerceAtLeast(0f)
                    )
                )
            }
            pendingReturnLinks.forEach { (srcPage, rect, targetPlanKey) ->
                val target = planPageLocationByKey[targetPlanKey] ?: return@forEach
                add(
                    PdfInternalLink(
                        sourcePageNumber = srcPage,
                        rectLeft = rect.left,
                        rectTop = rect.top,
                        rectRight = rect.right,
                        rectBottom = rect.bottom,
                        targetPageNumber = target.first,
                        targetTopY = (target.second - 10f).coerceAtLeast(0f)
                    )
                )
            }
        }
        if (resolvedLinks.isNotEmpty()) {
            PdfInternalLinkInjector.injectLinks(
                pdfFile = pdfFile,
                pageHeightPts = PAGE_HEIGHT.toFloat(),
                links = resolvedLinks
            )
        }

        logoBitmap?.recycle()
        signatureBitmap?.recycle()
        obsBitmaps.values.forEach { it?.recycle() }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        GeneratedPdfReport(
            file = pdfFile,
            shareUri = shareUri,
            pageCount = pageCanvases.size
        )
    }

    private fun buildStaticLayout(
        text: String,
        paint: TextPaint,
        widthPx: Int,
        isRtl: Boolean = false
    ): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(40)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setLineSpacing(2.5f, 1.0f)
            .setIncludePad(false)
            .build()
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        widthPx: Int,
        isRtl: Boolean = false
    ): Float {
        val layout = buildStaticLayout(text, paint, widthPx, isRtl = isRtl)
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
    }

    private fun truncateToWidth(text: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun drawCenterCroppedBitmap(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val srcAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        val dstAspect = dst.width() / dst.height()
        val srcRect = if (srcAspect > dstAspect) {
            val cropW = (bitmap.height * dstAspect).toInt()
            val left = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
            Rect(left, 0, (left + cropW).coerceAtMost(bitmap.width), bitmap.height)
        } else {
            val cropH = (bitmap.width / dstAspect).toInt()
            val top = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
            Rect(0, top, bitmap.width, (top + cropH).coerceAtMost(bitmap.height))
        }
        canvas.drawBitmap(bitmap, srcRect, dst, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun parseColorSafely(hex: String?, fallback: Int): Int {
        if (hex.isNullOrBlank()) return fallback
        return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    }

    private fun severityColorInt(severity: ObservationSeverity): Int = when (severity) {
        ObservationSeverity.CRITICAL -> Color.rgb(192, 57, 43)
        ObservationSeverity.HIGH -> Color.rgb(217, 107, 39)
        ObservationSeverity.MEDIUM -> Color.rgb(197, 137, 10)
        ObservationSeverity.LOW -> Color.rgb(42, 123, 86)
        ObservationSeverity.INFO -> Color.rgb(43, 108, 176)
    }

    private fun resolutionColorInt(status: ResolutionStatus): Int = when (status) {
        ResolutionStatus.OPEN -> Color.rgb(100, 116, 139)
        ResolutionStatus.IN_PROGRESS -> Color.rgb(217, 107, 39)
        ResolutionStatus.RESOLVED -> Color.rgb(15, 118, 110)
    }

    private fun blendWithWhite(color: Int, whiteRatio: Float): Int {
        val r = (Color.red(color) * (1f - whiteRatio) + 255f * whiteRatio).toInt()
        val g = (Color.green(color) * (1f - whiteRatio) + 255f * whiteRatio).toInt()
        val b = (Color.blue(color) * (1f - whiteRatio) + 255f * whiteRatio).toInt()
        return Color.rgb(r, g, b)
    }
}
