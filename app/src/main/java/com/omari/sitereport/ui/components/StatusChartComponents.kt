package com.omari.sitereport.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.TECHNICAL_SUBJECT_PRESETS
import com.omari.sitereport.pdf.ReportLocalizedStrings
import java.util.Locale
import kotlin.math.roundToInt

data class VisaStatusPalette(
    val accent: Color,
    val container: Color,
    val icon: ImageVector
)

fun visaStatusPalette(status: ObservationVisaStatus): VisaStatusPalette = when (status) {
    ObservationVisaStatus.VSO -> VisaStatusPalette(
        accent = Color(0xFF15803D),
        container = Color(0xFFDCFCE7),
        icon = Icons.Filled.CheckCircle
    )
    ObservationVisaStatus.VO -> VisaStatusPalette(
        accent = Color(0xFFD97706),
        container = Color(0xFFFEF3C7),
        icon = Icons.Filled.Info
    )
    ObservationVisaStatus.RF -> VisaStatusPalette(
        accent = Color(0xFFDC2626),
        container = Color(0xFFFEE2E2),
        icon = Icons.Filled.Cancel
    )
    ObservationVisaStatus.NC -> VisaStatusPalette(
        accent = Color(0xFF64748B),
        container = Color(0xFFF1F5F9),
        icon = Icons.Filled.DoNotDisturbOn
    )
}

fun visaStatusColorInt(status: ObservationVisaStatus): Int = when (status) {
    ObservationVisaStatus.VSO -> android.graphics.Color.rgb(21, 128, 61)
    ObservationVisaStatus.VO -> android.graphics.Color.rgb(217, 119, 6)
    ObservationVisaStatus.RF -> android.graphics.Color.rgb(220, 38, 38)
    ObservationVisaStatus.NC -> android.graphics.Color.rgb(100, 116, 139)
}

@Composable
fun VisaStatusBadge(
    status: ObservationVisaStatus,
    modifier: Modifier = Modifier,
    showFullLabel: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val palette = visaStatusPalette(status)
    val interactiveModifier = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        modifier
    }

    Surface(
        modifier = interactiveModifier,
        shape = RoundedCornerShape(6.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = palette.icon,
                contentDescription = status.label,
                tint = palette.accent,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = if (showFullLabel) "${status.code} • ${status.shortLabel}" else status.code,
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SubjectBadge(
    subject: String,
    modifier: Modifier = Modifier
) {
    val clean = subject.trim()
    if (clean.isBlank()) return

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Engineering,
                contentDescription = "Sujet technique",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = clean.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VisaStatusSelector(
    selectedStatus: ObservationVisaStatus,
    onSelect: (ObservationVisaStatus) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "État / Statut d'observation (VSO, VO, RF, NC)"
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ObservationVisaStatus.entries.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { status ->
                        val isSelected = selectedStatus == status
                        val palette = visaStatusPalette(status)
                        Surface(
                            onClick = { onSelect(status) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) palette.container else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isSelected) 1.8.dp else 1.dp,
                                color = if (isSelected) palette.accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("visa_status_option_${status.name}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = palette.icon,
                                    contentDescription = status.label,
                                    tint = if (isSelected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = status.code,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (isSelected) palette.accent else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) {
                                            palette.accent.copy(alpha = 0.9f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectLotSelector(
    subject: String,
    onSubjectChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Sujet / Lot technique (optionnel)"
) {
    val activeTokens = remember(subject) {
        subject.split("/", ",", ";")
            .map { it.trim().uppercase(Locale.US) }
            .filter { it.isNotBlank() }
            .toSet()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            if (subject.isNotBlank()) {
                Text(
                    text = subject.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TECHNICAL_SUBJECT_PRESETS.forEach { preset ->
                val isSelected = activeTokens.contains(preset.code)
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        val updatedTokens = activeTokens.toMutableList()
                        if (isSelected) {
                            updatedTokens.removeAll { it.equals(preset.code, ignoreCase = true) }
                        } else {
                            updatedTokens.add(preset.code)
                        }
                        onSubjectChange(updatedTokens.joinToString(" / ").take(80))
                    },
                    label = {
                        Text(
                            text = preset.code,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.testTag("subject_chip_${preset.code}")
                )
            }
        }

        OutlinedTextField(
            value = subject,
            onValueChange = { onSubjectChange(it.take(80)) },
            label = { Text("Sujet personnalisé (optionnel)") },
            placeholder = { Text("Ex : CFO, CFA, SSI, ELEC, STR, FLD, CVC, PLB, PCI, SPK…") },
            singleLine = true,
            trailingIcon = if (subject.isNotBlank()) {
                {
                    IconButton(
                        onClick = { onSubjectChange("") },
                        modifier = Modifier.testTag("subject_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Effacer le sujet"
                        )
                    }
                }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("subject_custom_input")
        )
    }
}

data class VisaStatusSlice(
    val status: ObservationVisaStatus,
    val count: Int,
    val percentage: Float
)

fun computeVisaStatusBreakdown(observations: List<SiteObservation>): List<VisaStatusSlice> {
    val total = observations.size
    return ObservationVisaStatus.entries.map { status ->
        val count = observations.count { it.parsedVisaStatus == status }
        val pct = if (total > 0) (count.toFloat() / total.toFloat()) * 100f else 0f
        VisaStatusSlice(status = status, count = count, percentage = pct)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VisaStatusDistributionCard(
    observations: List<SiteObservation>,
    modifier: Modifier = Modifier,
    language: ReportLanguage = ReportLanguage.FRENCH,
    title: String? = null,
    onPaperSurface: Boolean = false
) {
    val reportStrings = remember(language) { ReportLocalizedStrings.of(language) }
    val resolvedTitle = title ?: reportStrings.visaChartTitle
    val total = observations.size
    val slices = remember(observations) { computeVisaStatusBreakdown(observations) }
    val validatedCount = remember(observations) {
        observations.count {
            it.parsedVisaStatus == ObservationVisaStatus.VSO || it.parsedVisaStatus == ObservationVisaStatus.VO
        }
    }
    val validatedPct = if (total > 0) ((validatedCount * 100f) / total).roundToInt() else 0

    val subjectSummary = remember(observations, language) {
        observations
            .flatMap { obs -> ReportLocalizedStrings.resolveEffectiveSubjectTokens(obs, language) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
    }

    val cardBg = if (onPaperSurface) Color(0xFFF7F5F0) else MaterialTheme.colorScheme.surface
    val titleColor = if (onPaperSurface) Color(0xFF171D26) else MaterialTheme.colorScheme.onSurface
    val mutedText = if (onPaperSurface) Color(0xFF525D6E) else MaterialTheme.colorScheme.onSurfaceVariant
    val trackColor = if (onPaperSurface) Color(0xFFE3DFD6) else MaterialTheme.colorScheme.surfaceVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("visa_status_distribution_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PieChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = resolvedTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    )
                }
                Text(
                    text = reportStrings.visaChartCountFormat(total),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = mutedText
                )
            }

            if (total == 0) {
                Text(
                    text = when (ReportLocalizedStrings.normalizeForReport(language)) {
                        ReportLanguage.FRENCH ->
                            "Ajoutez des observations pour visualiser la répartition en % (VSO, VO, RF, NC)."
                        ReportLanguage.ARABIC ->
                            "أضف ملاحظات لعرض نسب توزيع الحالات (VSO، VO، RF، NC)."
                        ReportLanguage.ENGLISH ->
                            "Add observations to view the percentage status breakdown (VSO, VO, RF, NC)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = mutedText
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Donut Chart drawn via DrawScope.size
                    Box(
                        modifier = Modifier.size(118.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val diameter = minOf(size.width, size.height)
                            val strokeWidth = diameter * 0.19f
                            val arcSize = Size(diameter - strokeWidth, diameter - strokeWidth)
                            val topLeft = Offset(
                                (size.width - arcSize.width) / 2f,
                                (size.height - arcSize.height) / 2f
                            )

                            // Background ring
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )

                            val nonZeroSlices = slices.filter { it.count > 0 }
                            val gapDegrees = if (nonZeroSlices.size > 1) 2.5f else 0f
                            var currentStart = -90f

                            nonZeroSlices.forEach { slice ->
                                val rawSweep = (slice.count.toFloat() / total.toFloat()) * 360f
                                val adjustedSweep = (rawSweep - gapDegrees).coerceAtLeast(2f)
                                drawArc(
                                    color = visaStatusPalette(slice.status).accent,
                                    startAngle = currentStart + gapDegrees / 2f,
                                    sweepAngle = adjustedSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                currentStart += rawSweep
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$validatedPct%",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = titleColor
                            )
                            Text(
                                text = "VSO + VO",
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedText
                            )
                        }
                    }

                    // Status Percentage Legend & Bars
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        slices.forEach { slice ->
                            val palette = visaStatusPalette(slice.status)
                            val pctInt = slice.percentage.roundToInt()
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                        Text(
                                            text = slice.status.code,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = palette.accent
                                        )
                                        Text(
                                            text = ReportLocalizedStrings.localizedVisaShort(slice.status, language),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$pctInt% (${slice.count})",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = titleColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(trackColor)
                                ) {
                                    val fraction = (slice.percentage / 100f).coerceIn(0f, 1f)
                                    if (fraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(palette.accent)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Technical Subject / Lot & Category Breakdown Strip (includes GENERAL/GÉNÉRAL)
                if (subjectSummary.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = reportStrings.subjectsSummaryPrefix.trimEnd(' ', ':').uppercase(Locale.ROOT),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = mutedText
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            subjectSummary.forEach { (code, count) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = "$code • $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
