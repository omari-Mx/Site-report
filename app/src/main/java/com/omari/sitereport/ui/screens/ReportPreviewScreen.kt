package com.omari.sitereport.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omari.sitereport.R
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
import com.omari.sitereport.media.PlanPinMarker
import com.omari.sitereport.pdf.ReportLocalizedStrings
import com.omari.sitereport.ui.components.ResolutionBadge
import com.omari.sitereport.ui.components.SeverityBadge
import com.omari.sitereport.ui.components.SiteImageView
import com.omari.sitereport.ui.components.SubjectBadge
import com.omari.sitereport.ui.components.VisaStatusBadge
import com.omari.sitereport.ui.components.VisaStatusDistributionCard
import com.omari.sitereport.ui.components.parseHexColor
import com.omari.sitereport.ui.viewmodel.PdfExportState
import com.omari.sitereport.ui.viewmodel.WordExportState
import java.util.Locale

private enum class ReportExportFormat(val label: String) {
    PDF("PDF"),
    WORD("Word (.docx)")
}

private const val DOCX_MIME_TYPE =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportPreviewScreen(
    project: SiteProject?,
    observations: List<SiteObservation>,
    companyProfile: CompanyProfile?,
    intervenants: List<ProjectIntervenant> = emptyList(),
    plans: List<ProjectPlan> = emptyList(),
    reportLanguage: ReportLanguage = ReportLanguage.FRENCH,
    onChangeReportLanguage: (ReportLanguage) -> Unit = {},
    pdfExportState: PdfExportState,
    wordExportState: WordExportState,
    onExportPdf: (PdfReportOptions) -> Unit,
    onExportWord: (PdfReportOptions) -> Unit,
    onSaveReportToUri: (java.io.File, Uri, String) -> Unit,
    onOpenReviewList: () -> Unit,
    onOpenBranding: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val brandColor = parseHexColor(companyProfile?.brandColorHex ?: "#1E3A5F")
    val normalizedLang = ReportLocalizedStrings.normalizeForReport(reportLanguage)
    val strings = remember(normalizedLang) { ReportLocalizedStrings.of(normalizedLang) }
    val locale = ReportLocalizedStrings.localeFor(normalizedLang)

    var selectedFormat by remember { mutableStateOf(ReportExportFormat.PDF) }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var pendingSaveFile by remember { mutableStateOf<Pair<java.io.File, String>?>(null) }
    var reportOptions by remember { mutableStateOf(PdfReportOptions()) }

    val savePdfDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val pending = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && pending != null) {
            onSaveReportToUri(pending.first, destUri, pending.second)
        }
    }

    val saveWordDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(DOCX_MIME_TYPE)
    ) { destUri ->
        val pending = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && pending != null) {
            onSaveReportToUri(pending.first, destUri, pending.second)
        }
    }

    fun launchShareFile(
        uri: android.net.Uri,
        mimeType: String,
        formatLabel: String,
        projectTitle: String,
        recipientEmail: String
    ) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (recipientEmail.isNotBlank()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            }
            putExtra(Intent.EXTRA_SUBJECT, strings.emailSubjectFormat(projectTitle))
            putExtra(Intent.EXTRA_TEXT, strings.emailBodyFormat(formatLabel, projectTitle))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = when (normalizedLang) {
            ReportLanguage.FRENCH -> "Partager / Enregistrer sur Drive ($formatLabel)"
            ReportLanguage.ARABIC -> "مشاركة / حفظ في Google Drive ($formatLabel)"
            ReportLanguage.ENGLISH -> "Share / Save to Drive ($formatLabel)"
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        }.onFailure {
            Toast.makeText(context, "No app found to share $formatLabel.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchOpenFile(uri: android.net.Uri, mimeType: String, formatLabel: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(viewIntent)
        }.onFailure {
            Toast.makeText(context, "No $formatLabel viewer installed on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(pdfExportState, pendingAction) {
        if (pdfExportState is PdfExportState.Ready && pendingAction?.startsWith("pdf_") == true) {
            val report = pdfExportState.report
            val action = pendingAction
            pendingAction = null
            if (action == "pdf_share") {
                launchShareFile(
                    uri = report.shareUri,
                    mimeType = "application/pdf",
                    formatLabel = "PDF",
                    projectTitle = project?.projectName ?: "Site Visit",
                    recipientEmail = project?.clientEmail.orEmpty()
                )
            } else if (action == "pdf_open") {
                launchOpenFile(report.shareUri, "application/pdf", "PDF")
            } else if (action == "pdf_save") {
                pendingSaveFile = report.file to "PDF"
                runCatching {
                    savePdfDocumentLauncher.launch(report.file.name)
                }.onFailure {
                    pendingSaveFile = null
                    Toast.makeText(context, "Unable to open file picker.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(wordExportState, pendingAction) {
        if (wordExportState is WordExportState.Ready && pendingAction?.startsWith("word_") == true) {
            val report = wordExportState.report
            val action = pendingAction
            pendingAction = null
            if (action == "word_share") {
                launchShareFile(
                    uri = report.shareUri,
                    mimeType = DOCX_MIME_TYPE,
                    formatLabel = "Word (.docx)",
                    projectTitle = project?.projectName ?: "Site Visit",
                    recipientEmail = project?.clientEmail.orEmpty()
                )
            } else if (action == "word_open") {
                launchOpenFile(report.shareUri, DOCX_MIME_TYPE, "Word")
            } else if (action == "word_save") {
                pendingSaveFile = report.file to "Word (.docx)"
                runCatching {
                    saveWordDocumentLauncher.launch(report.file.name)
                }.onFailure {
                    pendingSaveFile = null
                    Toast.makeText(context, "Unable to open file picker.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.report_preview_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("report_preview_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenReviewList,
                        modifier = Modifier.testTag("report_edit_order_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Reorder,
                            contentDescription = "Review and reorder observations"
                        )
                    }
                    TextButton(
                        onClick = onOpenBranding,
                        modifier = Modifier.testTag("report_edit_branding_button")
                    ) {
                        Icon(Icons.Filled.Business, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Branding")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Format Switcher: PDF vs Word (.docx)
                    Row(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReportExportFormat.entries.forEach { format ->
                            val selected = selectedFormat == format
                            Surface(
                                onClick = { selectedFormat = format },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                shadowElevation = if (selected) 2.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("report_format_${format.name.lowercase(Locale.US)}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (format == ReportExportFormat.PDF) {
                                            Icons.Filled.PictureAsPdf
                                        } else {
                                            Icons.Filled.Description
                                        },
                                        contentDescription = null,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = format.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Status Line for Active Format
                    if (selectedFormat == ReportExportFormat.PDF) {
                        if (pdfExportState is PdfExportState.Error) {
                            Text(
                                text = pdfExportState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (pdfExportState is PdfExportState.Ready) {
                            Text(
                                text = "PDF ready (${pdfExportState.report.pageCount} page${if (pdfExportState.report.pageCount == 1) "" else "s"}): ${pdfExportState.report.file.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    } else {
                        if (wordExportState is WordExportState.Error) {
                            Text(
                                text = wordExportState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (wordExportState is WordExportState.Ready) {
                            Text(
                                text = "Word (.docx) ready (${wordExportState.report.embeddedImageCount} images): ${wordExportState.report.file.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    val isBusy = pdfExportState is PdfExportState.Generating ||
                        wordExportState is WordExportState.Generating
                    Row(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (selectedFormat == ReportExportFormat.PDF) {
                                    pendingAction = "pdf_open"
                                    onExportPdf(reportOptions)
                                } else {
                                    pendingAction = "word_open"
                                    onExportWord(reportOptions)
                                }
                            },
                            enabled = !isBusy && project != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag(
                                    if (selectedFormat == ReportExportFormat.PDF) "open_pdf_button"
                                    else "open_word_button"
                                )
                        ) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open")
                        }

                        OutlinedButton(
                            onClick = {
                                if (selectedFormat == ReportExportFormat.PDF) {
                                    pendingAction = "pdf_save"
                                    onExportPdf(reportOptions)
                                } else {
                                    pendingAction = "word_save"
                                    onExportWord(reportOptions)
                                }
                            },
                            enabled = !isBusy && project != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("save_report_drive_device_button")
                        ) {
                            Icon(Icons.Filled.AddToDrive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save")
                        }

                        Button(
                            onClick = {
                                if (selectedFormat == ReportExportFormat.PDF) {
                                    pendingAction = "pdf_share"
                                    onExportPdf(reportOptions)
                                } else {
                                    pendingAction = "word_share"
                                    onExportWord(reportOptions)
                                }
                            },
                            enabled = !isBusy && project != null,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedFormat == ReportExportFormat.PDF) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color(0xFF1F4E79)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag(
                                    if (selectedFormat == ReportExportFormat.PDF) "export_share_pdf_button"
                                    else "export_share_word_button"
                                )
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (selectedFormat == ReportExportFormat.PDF) "Building PDF…"
                                    else "Building Word…"
                                )
                            } else {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (selectedFormat == ReportExportFormat.PDF) {
                                        stringResource(R.string.report_export_share)
                                    } else {
                                        stringResource(R.string.report_export_word)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (project == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val visitTitleDisplay = ReportLocalizedStrings.formatVisitTitle(
            project.visitTitle,
            project.visitNumber,
            normalizedLang
        )
        val visitDateDisplay = ReportLocalizedStrings.formatDate(project.visitDate, normalizedLang)
        val effectiveExecutiveSummary = remember(project.executiveSummary, observations, normalizedLang) {
            project.executiveSummary.trim().ifBlank {
                DynamicExecutiveSummaryGenerator.generate(project, observations, normalizedLang)
            }
        }
        val resolvedCount = observations.count { it.parsedResolution == ResolutionStatus.RESOLVED }
        val resolvedWord = ReportLocalizedStrings.localizedResolution(ResolutionStatus.RESOLVED, normalizedLang)
            .lowercase(locale)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Report Language & Sections Configuration Bar
                item(key = "pdf_options") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.report_language_title).uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ReportLanguage.entries.forEach { lang ->
                                    val selected = normalizedLang == lang
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onChangeReportLanguage(lang) },
                                        label = { Text(lang.label) },
                                        leadingIcon = if (selected) {
                                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        } else null,
                                        modifier = Modifier.testTag("report_lang_${lang.name.lowercase(Locale.US)}")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = when (normalizedLang) {
                                    ReportLanguage.FRENCH -> "SECTIONS À INCLURE (PDF & WORD)"
                                    ReportLanguage.ARABIC -> "الأقسام المضمنة في التقرير (PDF و Word)"
                                    ReportLanguage.ENGLISH -> "REPORT SECTIONS TO INCLUDE (PDF & WORD)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = reportOptions.includeExecutiveSummary,
                                    onClick = {
                                        reportOptions = reportOptions.copy(
                                            includeExecutiveSummary = !reportOptions.includeExecutiveSummary
                                        )
                                    },
                                    label = {
                                        Text(
                                            when (normalizedLang) {
                                                ReportLanguage.FRENCH -> "Synthèse"
                                                ReportLanguage.ARABIC -> "الملخص التنفيذي"
                                                ReportLanguage.ENGLISH -> "Summary"
                                            }
                                        )
                                    },
                                    leadingIcon = if (reportOptions.includeExecutiveSummary) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("pdf_opt_summary")
                                )
                                FilterChip(
                                    selected = reportOptions.includeActionTable,
                                    onClick = {
                                        reportOptions = reportOptions.copy(
                                            includeActionTable = !reportOptions.includeActionTable
                                        )
                                    },
                                    label = {
                                        Text(
                                            when (normalizedLang) {
                                                ReportLanguage.FRENCH -> "Registre d'actions"
                                                ReportLanguage.ARABIC -> "سجل الإجراءات"
                                                ReportLanguage.ENGLISH -> "Action Table"
                                            }
                                        )
                                    },
                                    leadingIcon = if (reportOptions.includeActionTable) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("pdf_opt_action_table")
                                )
                                FilterChip(
                                    selected = reportOptions.includeAnnotatedPlans,
                                    onClick = {
                                        reportOptions = reportOptions.copy(
                                            includeAnnotatedPlans = !reportOptions.includeAnnotatedPlans
                                        )
                                    },
                                    label = {
                                        Text(
                                            when (normalizedLang) {
                                                ReportLanguage.ARABIC -> "المخططات"
                                                else -> "Plans"
                                            }
                                        )
                                    },
                                    leadingIcon = if (reportOptions.includeAnnotatedPlans) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("pdf_opt_plans")
                                )
                                FilterChip(
                                    selected = reportOptions.includeSignatureBlock,
                                    onClick = {
                                        reportOptions = reportOptions.copy(
                                            includeSignatureBlock = !reportOptions.includeSignatureBlock
                                        )
                                    },
                                    label = {
                                        Text(
                                            when (normalizedLang) {
                                                ReportLanguage.ARABIC -> "التوقيع"
                                                else -> "Signature"
                                            }
                                        )
                                    },
                                    leadingIcon = if (reportOptions.includeSignatureBlock) {
                                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    modifier = Modifier.testTag("pdf_opt_signature")
                                )
                            }
                        }
                    }
                }

                // Realistic Paper Document Cover Sheet Preview
                item(key = "paper_header") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White,
                        shadowElevation = 3.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .background(brandColor)
                            )
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Company Letterhead Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    val hasLogo = !companyProfile?.logoLocalPath.isNullOrBlank() ||
                                        !companyProfile?.logoBase64.isNullOrBlank()
                                    if (hasLogo && companyProfile != null) {
                                        SiteImageView(
                                            localPath = companyProfile.logoLocalPath,
                                            base64Fallback = companyProfile.logoBase64,
                                            contentDescription = stringResource(R.string.cd_company_logo),
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Fit
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = brandColor.copy(alpha = 0.12f),
                                            modifier = Modifier.size(52.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.PictureAsPdf,
                                                    contentDescription = null,
                                                    tint = brandColor
                                                )
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = companyProfile?.companyName?.ifBlank { strings.defaultCompanyName }
                                                ?: strings.defaultCompanyName,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = brandColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        companyProfile?.tagline?.takeIf { it.isNotBlank() }?.let {
                                            Text(
                                                text = it,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF525D6E)
                                            )
                                        }
                                        val contact = listOfNotNull(
                                            companyProfile?.contactEmail?.takeIf { it.isNotBlank() },
                                            companyProfile?.contactPhone?.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ")
                                        if (contact.isNotBlank()) {
                                            Text(
                                                text = contact,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF525D6E)
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = brandColor, thickness = 1.5.dp)

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${strings.reportHeaderPrefix}  •  ${visitTitleDisplay.uppercase(locale)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFD96B27),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = project.projectName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color(0xFF171D26)
                                    )
                                }

                                // Metadata Grid (always shows "—" for empty fields)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFFF7F5F0),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ReportMetaPair(
                                            strings.visitLabel,
                                            visitTitleDisplay,
                                            strings.dateLabel,
                                            visitDateDisplay
                                        )
                                        ReportMetaPair(
                                            strings.clientLabel,
                                            ReportLocalizedStrings.valueOrDash(project.clientName),
                                            strings.projectCodeLabel,
                                            ReportLocalizedStrings.valueOrDash(project.projectCode)
                                        )
                                        val clientContactLine = listOfNotNull(
                                            project.clientContactName.takeIf { it.isNotBlank() },
                                            project.clientEmail.takeIf { it.isNotBlank() },
                                            project.clientPhone.takeIf { it.isNotBlank() }
                                        ).joinToString(" • ").ifBlank { ReportLocalizedStrings.EMPTY_VALUE }
                                        ReportMetaPair(
                                            strings.clientContactLabel,
                                            clientContactLine,
                                            strings.weatherLabel,
                                            ReportLocalizedStrings.valueOrDash(project.weatherConditions)
                                        )
                                        ReportMetaPair(
                                            strings.inspectorLabel,
                                            ReportLocalizedStrings.valueOrDash(
                                                project.inspectorName.ifBlank { companyProfile?.inspectorName }
                                            ),
                                            strings.observationsLabel,
                                            "${strings.itemsLoggedFormat(observations.size)} ($resolvedCount $resolvedWord)"
                                        )
                                        ReportMetaPair(
                                            strings.siteAddressLabel,
                                            ReportLocalizedStrings.valueOrDash(project.siteAddress),
                                            strings.statusLabel,
                                            ReportLocalizedStrings.localizedProjectStatus(project.parsedStatus, normalizedLang)
                                        )
                                    }
                                }

                                // Project Intervenants Preview
                                if (intervenants.isNotEmpty()) {
                                    val attendeeSet = project.attendeeIntervenantIds.toSet()
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = strings.intervenantsHeaderFormat(intervenants.size),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = brandColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        intervenants.forEachIndexed { idx, iv ->
                                            val isPresent = attendeeSet.isNotEmpty() && iv.id in attendeeSet
                                            val presence = when {
                                                attendeeSet.isEmpty() -> strings.presenceListed
                                                isPresent -> strings.presencePresent
                                                else -> strings.presenceAbsent
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(
                                                        if (idx % 2 == 1) Color(0xFFF7F5F0) else Color.White,
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = ReportLocalizedStrings.valueOrDash(iv.name),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color(0xFF171D26),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    val sub = listOfNotNull(
                                                        iv.roleOrLot.takeIf { it.isNotBlank() },
                                                        iv.company.takeIf { it.isNotBlank() },
                                                        iv.phone.takeIf { it.isNotBlank() }
                                                    ).joinToString(" • ")
                                                    if (sub.isNotBlank()) {
                                                        Text(
                                                            text = sub,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color(0xFF525D6E)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = presence,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isPresent) Color(0xFF0F766E) else Color(0xFF525D6E)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Severity Counts Strip
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ObservationSeverity.entries.forEach { sev ->
                                        val count = observations.count { it.parsedSeverity == sev }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFF7F5F0),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    text = count.toString(),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = Color(0xFF171D26),
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = ReportLocalizedStrings.localizedSeverityShort(sev, normalizedLang),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF525D6E)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Status % Diagram (VSO / VO / RF / NC) + All Lots including GENERAL
                                if (observations.isNotEmpty()) {
                                    VisaStatusDistributionCard(
                                        observations = observations,
                                        onPaperSurface = true,
                                        language = normalizedLang
                                    )
                                }

                                if (reportOptions.includeExecutiveSummary && effectiveExecutiveSummary.isNotBlank()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = strings.executiveSummaryTitle,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = brandColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = effectiveExecutiveSummary,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF171D26)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Action Register Preview Table
                if (reportOptions.includeActionTable && observations.isNotEmpty()) {
                    item(key = "action_register_preview") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.actionRegisterTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = brandColor,
                                    fontWeight = FontWeight.Bold
                                )
                                observations.forEachIndexed { idx, obs ->
                                    val effectiveSubject = ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, normalizedLang)
                                    val assignedDisplay = ReportLocalizedStrings.valueOrDash(obs.assignedTo)
                                    val dueDisplay = ReportLocalizedStrings.formatDate(obs.dueDate, normalizedLang)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (idx % 2 == 1) Color(0xFFF7F5F0) else Color.White,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "OBS-%02d".format(Locale.US, idx + 1),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = brandColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = buildString {
                                                    append(obs.title)
                                                    if (obs.locationZone.isNotBlank()) append(" (${obs.locationZone})")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF171D26),
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "$effectiveSubject • ${strings.assignedLabel}: $assignedDisplay • ${strings.dueLabel}: $dueDisplay",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF525D6E)
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            VisaStatusBadge(status = obs.parsedVisaStatus)
                                            ResolutionBadge(status = obs.parsedResolution)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Annotated Site Plans Preview
                val planById = plans.associateBy { it.id }
                val obsNumberById = observations.mapIndexed { idx, obs -> obs.id to (idx + 1) }.toMap()
                val pinnedPlanGroups = if (reportOptions.includeAnnotatedPlans && plans.isNotEmpty()) {
                    observations
                        .filter { it.hasPlanPin && it.planId in planById }
                        .groupBy { it.planId to it.planPageIndex }
                        .entries
                        .sortedWith(
                            compareBy<Map.Entry<Pair<String, Int>, List<SiteObservation>>> { entry ->
                                plans.indexOfFirst { it.id == entry.key.first }.let { if (it < 0) Int.MAX_VALUE else it }
                            }.thenBy { it.key.second }
                        )
                } else {
                    emptyList()
                }
                if (pinnedPlanGroups.isNotEmpty()) {
                    itemsIndexed(
                        items = pinnedPlanGroups,
                        key = { _, entry -> "plan_preview_${entry.key.first}_${entry.key.second}" }
                    ) { _, entry ->
                        val (planId, pageIdx) = entry.key
                        val plan = planById[planId]
                        if (plan != null) {
                            AnnotatedPlanPreviewCard(
                                plan = plan,
                                pageIndex = pageIdx,
                                pinnedObservations = entry.value.map { (obsNumberById[it.id] ?: 1) to it },
                                brandColor = brandColor,
                                language = normalizedLang
                            )
                        }
                    }
                }

                // Detailed Observations Preview
                if (observations.isEmpty()) {
                    item(key = "no_obs") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.noObservationsMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(observations, key = { _, obs -> obs.id }) { idx, obs ->
                        val effectiveSubject = ReportLocalizedStrings.resolveEffectiveSubjectDisplay(obs, normalizedLang)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "OBS-%02d".format(Locale.US, idx + 1),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = brandColor,
                                            fontWeight = FontWeight.Bold
                                        )
                                        VisaStatusBadge(status = obs.parsedVisaStatus)
                                        SubjectBadge(subject = effectiveSubject)
                                        SeverityBadge(severity = obs.parsedSeverity)
                                    }
                                    ResolutionBadge(status = obs.parsedResolution)
                                }

                                if (obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank()) {
                                    SiteImageView(
                                        localPath = obs.photoLocalPath,
                                        base64Fallback = obs.photoBase64,
                                        contentDescription = stringResource(R.string.cd_site_photo),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(190.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }

                                Text(
                                    text = obs.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFF171D26)
                                )
                                val linkedPlanTitle = if (obs.hasPlanPin) {
                                    plans.firstOrNull { it.id == obs.planId }?.title.orEmpty()
                                } else {
                                    ""
                                }
                                val trackingLine = listOfNotNull(
                                    if (obs.hasPlanPin) {
                                        "Plan #${idx + 1}${if (linkedPlanTitle.isNotBlank()) " ($linkedPlanTitle, p.${obs.planPageIndex + 1})" else " (p.${obs.planPageIndex + 1})"}"
                                    } else null,
                                    obs.locationZone.takeIf { it.isNotBlank() }?.let { "${strings.zoneLabel}: $it" },
                                    "${strings.assignedLabel}: ${ReportLocalizedStrings.valueOrDash(obs.assignedTo)}",
                                    "${strings.dueLabel}: ${ReportLocalizedStrings.formatDate(obs.dueDate, normalizedLang)}"
                                ).joinToString("  •  ")
                                Text(
                                    text = trackingLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF525D6E)
                                )
                                Text(
                                    text = obs.effectiveReportText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF171D26)
                                )

                                if (obs.recommendedAction.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFF7F5F0),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = strings.recommendedActionTitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFD96B27),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = obs.recommendedAction,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFF171D26)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inspector Sign-Off Block Preview
                if (reportOptions.includeSignatureBlock) {
                    item(key = "signature_block_preview") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = strings.inspectorSignOffTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = brandColor,
                                    fontWeight = FontWeight.Bold
                                )
                                val sigB64 = companyProfile?.signatureBase64.orEmpty()
                                if (sigB64.isNotBlank()) {
                                    SiteImageView(
                                        localPath = "",
                                        base64Fallback = sigB64,
                                        contentDescription = "Inspector signature preview",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(74.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Text(
                                        text = when (normalizedLang) {
                                            ReportLanguage.FRENCH ->
                                                "Aucune signature enregistrée — appuyez sur Branding ci-dessus pour signer."
                                            ReportLanguage.ARABIC ->
                                                "لا يوجد توقيع محفوظ بعد — اضغط على الهوية أعلاه لإضافة توقيعك."
                                            ReportLanguage.ENGLISH ->
                                                "No signature saved yet — tap Branding above to draw your signature."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF525D6E)
                                    )
                                }
                                HorizontalDivider(color = Color(0xFFCBD5E1))
                                val fallbackInspector = when (normalizedLang) {
                                    ReportLanguage.FRENCH -> "Inspecteur de chantier"
                                    ReportLanguage.ARABIC -> "المهندس المشرف على الورش"
                                    ReportLanguage.ENGLISH -> "Site Inspector"
                                }
                                val inspectorDisplay = project.inspectorName.ifBlank {
                                    companyProfile?.inspectorName?.ifBlank { fallbackInspector } ?: fallbackInspector
                                }
                                Text(
                                    text = inspectorDisplay,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color(0xFF171D26)
                                )
                                companyProfile?.inspectorTitle?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF525D6E)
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

@Composable
private fun ReportMetaPair(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF525D6E),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = leftValue,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF171D26)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF525D6E),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = rightValue,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF171D26)
            )
        }
    }
}

@Composable
private fun AnnotatedPlanPreviewCard(
    plan: ProjectPlan,
    pageIndex: Int,
    pinnedObservations: List<Pair<Int, SiteObservation>>,
    brandColor: Color,
    language: ReportLanguage
) {
    val strings = remember(language) { ReportLocalizedStrings.of(language) }
    val locale = ReportLocalizedStrings.localeFor(language)
    var previewBitmap by remember(plan.id, pageIndex, pinnedObservations) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(plan.id, plan.pdfLocalPath, pageIndex, pinnedObservations) {
        val markers = pinnedObservations.map { (num, obs) ->
            PlanPinMarker(
                observationId = obs.id,
                number = num,
                label = obs.title,
                x = obs.planPinX,
                y = obs.planPinY,
                visaStatus = obs.parsedVisaStatus
            )
        }
        previewBitmap = PdfPlanHelper.renderAnnotatedPlanBitmap(
            pdfLocalPath = plan.pdfLocalPath,
            pageIndex = pageIndex,
            pins = markers,
            maxSidePx = 1100
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("report_annotated_plan_preview_${plan.id}_$pageIndex")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = brandColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = strings.annotatedPlanHeaderFormat(
                        plan.title.uppercase(locale),
                        pageIndex + 1,
                        plan.pageCount,
                        pinnedObservations.size
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = brandColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = strings.planLegendHint,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF525D6E)
            )
            val bmp = previewBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "${strings.annotatedPlansSectionTitle}: ${plan.title}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF7F5F0))
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF7F5F0)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                pinnedObservations.forEach { (num, obs) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF7F5F0), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#$num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(PdfPlanHelper.visaColorInt(obs.parsedVisaStatus))
                        )
                        Text(
                            text = "OBS-%02d".format(Locale.US, num),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = brandColor
                        )
                        Text(
                            text = obs.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF171D26),
                            modifier = Modifier.weight(1f)
                        )
                        VisaStatusBadge(status = obs.parsedVisaStatus)
                    }
                }
            }
        }
    }
}
