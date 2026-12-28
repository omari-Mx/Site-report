package com.omari.sitereport.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import kotlin.math.roundToInt

/**
 * Shared Android Canvas renderer for the Status Percentage Diagram (VSO, VO, RF, NC).
 * Used directly as crisp vector drawing in PDF reports and rendered to a high-DPI bitmap
 * for embedding into Microsoft Word (.docx) reports.
 */
object ReportStatusChartRenderer {

    fun visaColorInt(status: ObservationVisaStatus): Int = when (status) {
        ObservationVisaStatus.VSO -> Color.rgb(21, 128, 61)
        ObservationVisaStatus.VO -> Color.rgb(217, 119, 6)
        ObservationVisaStatus.RF -> Color.rgb(220, 38, 38)
        ObservationVisaStatus.NC -> Color.rgb(100, 116, 139)
    }

    fun visaColorHex(status: ObservationVisaStatus): String = when (status) {
        ObservationVisaStatus.VSO -> "15803D"
        ObservationVisaStatus.VO -> "D97706"
        ObservationVisaStatus.RF -> "DC2626"
        ObservationVisaStatus.NC -> "64748B"
    }

    fun drawStatusChart(
        canvas: Canvas,
        bounds: RectF,
        observations: List<SiteObservation>,
        brandColor: Int,
        language: ReportLanguage = ReportLanguage.FRENCH
    ) {
        val strings = ReportLocalizedStrings.of(language)
        val total = observations.size
        val surfaceTint = Color.rgb(247, 245, 240)
        val borderColor = Color.rgb(214, 210, 202)
        val inkColor = Color.rgb(23, 29, 38)
        val mutedColor = Color.rgb(92, 102, 118)
        val trackColor = Color.rgb(226, 222, 214)

        val scale = bounds.width() / 523f

        // Outer card container
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceTint
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * scale
        }
        val radius = 8f * scale
        canvas.drawRoundRect(bounds, radius, radius, bgPaint)
        canvas.drawRoundRect(bounds, radius, radius, borderPaint)

        val pad = 12f * scale
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = brandColor
            textSize = 9.5f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 8f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            strings.visaChartTitle,
            bounds.left + pad,
            bounds.top + pad + 8f * scale,
            headerPaint
        )
        val totalLabel = strings.visaChartCountFormat(total)
        val totalW = metaPaint.measureText(totalLabel)
        canvas.drawText(
            totalLabel,
            bounds.right - pad - totalW,
            bounds.top + pad + 8f * scale,
            metaPaint
        )

        val contentTop = bounds.top + pad + 18f * scale
        val contentH = (bounds.bottom - pad - contentTop).coerceAtLeast(70f * scale)
        val donutDiameter = minOf(contentH, 92f * scale)
        val donutStroke = donutDiameter * 0.21f
        val donutLeft = bounds.left + pad + 12f * scale
        val donutTop = contentTop + (contentH - donutDiameter) / 2f
        val donutRect = RectF(
            donutLeft + donutStroke / 2f,
            donutTop + donutStroke / 2f,
            donutLeft + donutDiameter - donutStroke / 2f,
            donutTop + donutDiameter - donutStroke / 2f
        )

        // Track ring
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = trackColor
            style = Paint.Style.STROKE
            strokeWidth = donutStroke
        }
        canvas.drawArc(donutRect, 0f, 360f, false, ringPaint)

        val counts = ObservationVisaStatus.entries.map { status ->
            status to observations.count { it.parsedVisaStatus == status }
        }
        val nonZero = counts.filter { it.second > 0 }
        if (total > 0 && nonZero.isNotEmpty()) {
            val gapDeg = if (nonZero.size > 1) 2.5f else 0f
            var startDeg = -90f
            nonZero.forEach { (status, count) ->
                val rawSweep = (count.toFloat() / total.toFloat()) * 360f
                val sweep = (rawSweep - gapDeg).coerceAtLeast(2f)
                val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = visaColorInt(status)
                    style = Paint.Style.STROKE
                    strokeWidth = donutStroke
                    strokeCap = Paint.Cap.BUTT
                }
                canvas.drawArc(donutRect, startDeg + gapDeg / 2f, sweep, false, slicePaint)
                startDeg += rawSweep
            }
        }

        // Center KPI
        val validatedCount = observations.count {
            it.parsedVisaStatus == ObservationVisaStatus.VSO || it.parsedVisaStatus == ObservationVisaStatus.VO
        }
        val validatedPct = if (total > 0) ((validatedCount * 100f) / total).roundToInt() else 0
        val centerX = donutLeft + donutDiameter / 2f
        val centerY = donutTop + donutDiameter / 2f

        val kpiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 14f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val kpiSubPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 6.8f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("$validatedPct%", centerX, centerY + 3f * scale, kpiPaint)
        canvas.drawText("VSO + VO", centerX, centerY + 13f * scale, kpiSubPaint)

        // Right-side Percentage Bars
        val barsLeft = donutLeft + donutDiameter + 22f * scale
        val barsRight = bounds.right - pad
        val barsW = (barsRight - barsLeft).coerceAtLeast(100f * scale)
        val rowStep = contentH / ObservationVisaStatus.entries.size.toFloat()

        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.4f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 7.6f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val pctPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 8.2f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        counts.forEachIndexed { idx, (status, count) ->
            val pct = if (total > 0) (count.toFloat() / total.toFloat()) * 100f else 0f
            val pctRounded = pct.roundToInt()
            val statusColor = visaColorInt(status)
            val rowTop = contentTop + idx * rowStep
            val baselineY = rowTop + 9.5f * scale

            // Dot
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = statusColor
                style = Paint.Style.FILL
            }
            val dotR = 3.2f * scale
            canvas.drawCircle(barsLeft + dotR, baselineY - 2.8f * scale, dotR, dotPaint)

            // Code + Localized Meaning
            codePaint.color = statusColor
            val codeX = barsLeft + dotR * 2f + 5f * scale
            canvas.drawText(status.code, codeX, baselineY, codePaint)
            val descX = codeX + 24f * scale
            canvas.drawText(
                ReportLocalizedStrings.localizedVisaFull(status, language),
                descX,
                baselineY,
                descPaint
            )

            // Right % + count
            canvas.drawText("$pctRounded% ($count)", barsRight, baselineY, pctPaint)

            // Progress track + fill
            val barTop = baselineY + 3.5f * scale
            val barH = 4.6f * scale
            val barRadius = 2.3f * scale
            val trackRect = RectF(barsLeft, barTop, barsRight, barTop + barH)
            val trackFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = trackColor }
            canvas.drawRoundRect(trackRect, barRadius, barRadius, trackFill)

            val fraction = (pct / 100f).coerceIn(0f, 1f)
            if (fraction > 0f) {
                val fillW = (barsW * fraction).coerceAtLeast(barH)
                val fillRect = RectF(barsLeft, barTop, (barsLeft + fillW).coerceAtMost(barsRight), barTop + barH)
                val barFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColor }
                canvas.drawRoundRect(fillRect, barRadius, barRadius, barFill)
            }
        }
    }

    fun renderStatusChartBitmap(
        observations: List<SiteObservation>,
        brandColorHex: String?,
        language: ReportLanguage = ReportLanguage.FRENCH
    ): Bitmap {
        val width = 1046
        val height = 310
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val brandColor = runCatching {
            if (!brandColorHex.isNullOrBlank()) Color.parseColor(brandColorHex) else Color.rgb(30, 58, 95)
        }.getOrDefault(Color.rgb(30, 58, 95))

        val rect = RectF(4f, 4f, width - 4f, height - 4f)
        drawStatusChart(canvas, rect, observations, brandColor, language)
        return bitmap
    }

    /**
     * Counts ALL observations across subjects and categories — including GENERAL / GÉNÉRAL
     * when no custom technical subject was entered.
     */
    fun formatSubjectSummaryLine(
        observations: List<SiteObservation>,
        language: ReportLanguage = ReportLanguage.FRENCH
    ): String {
        val counts = observations
            .flatMap { obs -> ReportLocalizedStrings.resolveEffectiveSubjectTokens(obs, language) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
        if (counts.isEmpty()) return ""
        return counts.joinToString("  •  ") { "${it.key}: ${it.value}" }
    }
}
