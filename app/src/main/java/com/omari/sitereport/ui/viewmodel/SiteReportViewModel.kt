package com.omari.sitereport.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omari.sitereport.data.ai.AiAccountConfig
import com.omari.sitereport.data.ai.AiAccountStore
import com.omari.sitereport.data.ai.AiAuthenticationException
import com.omari.sitereport.data.ai.AiConnectionTestResult
import com.omari.sitereport.data.ai.AiNetworkException
import com.omari.sitereport.data.ai.AiNotConfiguredException
import com.omari.sitereport.data.ai.AiQuotaExceededException
import com.omari.sitereport.data.ai.DynamicExecutiveSummaryGenerator
import com.omari.sitereport.data.ai.OnDeviceAiAvailability
import com.omari.sitereport.data.ai.OnDeviceDownloadProgress
import com.omari.sitereport.data.ai.SiteAiService
import com.omari.sitereport.data.backup.LocalBackupManager
import com.omari.sitereport.data.backup.ShareableBackupPackage
import com.omari.sitereport.data.backup.StorageSummary
import com.omari.sitereport.data.local.ReportPreferencesStore
import com.omari.sitereport.data.model.CompanyProfile
import com.omari.sitereport.data.model.MasterProject
import com.omari.sitereport.data.model.ObservationVisaStatus
import com.omari.sitereport.data.model.PdfReportOptions
import com.omari.sitereport.data.model.ProjectIntervenant
import com.omari.sitereport.data.model.ProjectPlan
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.model.ReformulatedObservation
import com.omari.sitereport.data.model.ReformulationRefinement
import com.omari.sitereport.data.model.ReformulationTone
import com.omari.sitereport.data.model.ReportLanguage
import com.omari.sitereport.data.model.SiteObservation
import com.omari.sitereport.data.model.SiteProject
import com.omari.sitereport.data.repository.SiteReportRepository
import com.omari.sitereport.media.PdfPlanHelper
import com.omari.sitereport.media.PhotoStorageHelper
import com.omari.sitereport.pdf.GeneratedPdfReport
import com.omari.sitereport.pdf.GeneratedWordReport
import com.omari.sitereport.pdf.ReportLocalizedStrings
import com.omari.sitereport.pdf.SiteReportDocxExporter
import com.omari.sitereport.pdf.SiteReportPdfExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "SiteReportVM"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiActionState<out T> {
    data object Idle : AiActionState<Nothing>
    data object Loading : AiActionState<Nothing>
    data class Streaming(val partialText: String) : AiActionState<Nothing>
    data class Success<T>(val result: T) : AiActionState<T>
    data class Error(val message: String) : AiActionState<Nothing>
}

sealed interface BatchPolishState {
    data object Idle : BatchPolishState
    data class Running(val current: Int, val total: Int) : BatchPolishState
    data class Done(val polishedCount: Int) : BatchPolishState
    data class Error(val message: String) : BatchPolishState
}

sealed interface PdfExportState {
    data object Idle : PdfExportState
    data object Generating : PdfExportState
    data class Ready(val report: GeneratedPdfReport) : PdfExportState
    data class Error(val message: String) : PdfExportState
}

sealed interface WordExportState {
    data object Idle : WordExportState
    data object Generating : WordExportState
    data class Ready(val report: GeneratedWordReport) : WordExportState
    data class Error(val message: String) : WordExportState
}

sealed interface BackupOperationState {
    data object Idle : BackupOperationState
    data class Working(val label: String) : BackupOperationState
    data class Success(val message: String) : BackupOperationState
    data class Error(val message: String) : BackupOperationState
}

sealed interface AiConnectionTestState {
    data object Idle : AiConnectionTestState
    data object Testing : AiConnectionTestState
    data class Result(val result: AiConnectionTestResult) : AiConnectionTestState
}

@OptIn(ExperimentalCoroutinesApi::class)
class SiteReportViewModel(
    private val repository: SiteReportRepository,
    private val aiAccountStore: AiAccountStore,
    private val aiService: SiteAiService,
    private val reportPreferencesStore: ReportPreferencesStore? = null
) : ViewModel() {

    val aiAccountConfig: StateFlow<AiAccountConfig> = aiAccountStore.configFlow

    private val _onDeviceAiAvailability = MutableStateFlow(OnDeviceAiAvailability.UNAVAILABLE)
    val onDeviceAiAvailability: StateFlow<OnDeviceAiAvailability> =
        _onDeviceAiAvailability.asStateFlow()

    private val _onDeviceDownloadMessage = MutableStateFlow<String?>(null)
    val onDeviceDownloadMessage: StateFlow<String?> = _onDeviceDownloadMessage.asStateFlow()

    private val _aiConnectionTestState =
        MutableStateFlow<AiConnectionTestState>(AiConnectionTestState.Idle)
    val aiConnectionTestState: StateFlow<AiConnectionTestState> =
        _aiConnectionTestState.asStateFlow()

    val companyProfileState: StateFlow<UiState<CompanyProfile?>> =
        repository.observeCompanyProfile()
            .map<CompanyProfile?, UiState<CompanyProfile?>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing local company profile", error)
                emit(UiState.Error(error.localizedMessage ?: "Failed to load company profile."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val masterProjectsState: StateFlow<UiState<List<MasterProject>>> =
        repository.observeMasterProjects()
            .map<List<MasterProject>, UiState<List<MasterProject>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing master projects", error)
                emit(UiState.Error(error.localizedMessage ?: "Failed to load projects."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val intervenantsByProject: StateFlow<Map<String, List<ProjectIntervenant>>> =
        repository.observeAllIntervenants()
            .map { list -> list.groupBy { it.masterProjectId } }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing intervenants", error)
                emit(emptyMap())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyMap()
            )

    val plansByProject: StateFlow<Map<String, List<ProjectPlan>>> =
        repository.observeAllPlans()
            .map { list -> list.groupBy { it.masterProjectId } }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing PDF plans", error)
                emit(emptyMap())
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = emptyMap()
            )

    val projectsState: StateFlow<UiState<List<SiteProject>>> =
        repository.observeProjects()
            .map<List<SiteProject>, UiState<List<SiteProject>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing local site visits", error)
                emit(UiState.Error(error.localizedMessage ?: "Failed to load site visits."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    val observationsState: StateFlow<UiState<List<SiteObservation>>> =
        _selectedProjectId.flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) {
                flowOf<UiState<List<SiteObservation>>>(UiState.Success(emptyList()))
            } else {
                repository.observeObservations(projectId)
                    .map<List<SiteObservation>, UiState<List<SiteObservation>>> { UiState.Success(it) }
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing local observations", error)
                        emit(UiState.Error(error.localizedMessage ?: "Failed to load observations."))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _reportLanguage = MutableStateFlow(
        ReportLocalizedStrings.normalizeForReport(
            reportPreferencesStore?.loadReportLanguage() ?: ReportLanguage.FRENCH
        )
    )
    val reportLanguage: StateFlow<ReportLanguage> = _reportLanguage.asStateFlow()

    private val _aiReformulationState =
        MutableStateFlow<AiActionState<ReformulatedObservation>>(AiActionState.Idle)
    val aiReformulationState: StateFlow<AiActionState<ReformulatedObservation>> =
        _aiReformulationState.asStateFlow()

    private val _aiSummaryState = MutableStateFlow<AiActionState<String>>(AiActionState.Idle)
    val aiSummaryState: StateFlow<AiActionState<String>> = _aiSummaryState.asStateFlow()

    private val _batchPolishState = MutableStateFlow<BatchPolishState>(BatchPolishState.Idle)
    val batchPolishState: StateFlow<BatchPolishState> = _batchPolishState.asStateFlow()

    private val _pdfExportState = MutableStateFlow<PdfExportState>(PdfExportState.Idle)
    val pdfExportState: StateFlow<PdfExportState> = _pdfExportState.asStateFlow()

    private val _wordExportState = MutableStateFlow<WordExportState>(WordExportState.Idle)
    val wordExportState: StateFlow<WordExportState> = _wordExportState.asStateFlow()

    private val _storageSummary = MutableStateFlow(StorageSummary())
    val storageSummary: StateFlow<StorageSummary> = _storageSummary.asStateFlow()

    private val _backupState = MutableStateFlow<BackupOperationState>(BackupOperationState.Idle)
    val backupState: StateFlow<BackupOperationState> = _backupState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    /**
     * Tracks the exact observations+language fingerprint for which the current executive summary
     * was explicitly generated or manually edited, so auto-refresh always triggers whenever
     * observations or report language change.
     */
    private val syncedSummaryFingerprintByProject = mutableMapOf<String, String>()

    init {
        refreshOnDeviceAiStatus()
    }

    override fun onCleared() {
        runCatching { aiService.close() }
        super.onCleared()
    }

    fun refreshOnDeviceAiStatus() {
        viewModelScope.launch {
            _onDeviceAiAvailability.value = aiService.checkOnDeviceAiAvailability()
        }
    }

    fun downloadOnDeviceAiModel() {
        viewModelScope.launch {
            _onDeviceAiAvailability.value = OnDeviceAiAvailability.DOWNLOADING
            _onDeviceDownloadMessage.value = "Starting Gemini Nano download…"
            aiService.downloadOnDeviceModel().collect { progress ->
                when (progress) {
                    is OnDeviceDownloadProgress.Started -> {
                        val mb = progress.bytesToDownload / (1024L * 1024L)
                        _onDeviceDownloadMessage.value = if (mb > 0L) {
                            "Downloading Gemini Nano (~$mb MB)…"
                        } else {
                            "Downloading Gemini Nano on device…"
                        }
                    }
                    is OnDeviceDownloadProgress.Progress -> {
                        val mb = progress.bytesDownloaded / (1024L * 1024L)
                        _onDeviceDownloadMessage.value = "Downloaded $mb MB…"
                    }
                    is OnDeviceDownloadProgress.Completed -> {
                        _onDeviceAiAvailability.value = OnDeviceAiAvailability.AVAILABLE
                        _onDeviceDownloadMessage.value = null
                        _feedbackMessage.value = "On-device Gemini Nano is ready (100% free, no API key needed)."
                    }
                    is OnDeviceDownloadProgress.Failed -> {
                        _onDeviceDownloadMessage.value = null
                        _onDeviceAiAvailability.value = aiService.checkOnDeviceAiAvailability()
                        _feedbackMessage.value = progress.message
                    }
                }
            }
        }
    }

    fun selectProject(projectId: String?) {
        _selectedProjectId.value = projectId
        _pdfExportState.value = PdfExportState.Idle
        _wordExportState.value = WordExportState.Idle
        _aiSummaryState.value = AiActionState.Idle
        _batchPolishState.value = BatchPolishState.Idle
    }

    fun setReportLanguage(language: ReportLanguage) {
        val normalized = ReportLocalizedStrings.normalizeForReport(language)
        if (_reportLanguage.value == normalized) return
        _reportLanguage.value = normalized
        reportPreferencesStore?.saveReportLanguage(normalized)
        val activeProjectId = _selectedProjectId.value
        if (!activeProjectId.isNullOrBlank()) {
            viewModelScope.launch {
                refreshDynamicExecutiveSummary(activeProjectId)
            }
        }
    }

    fun consumeFeedbackMessage() {
        _feedbackMessage.value = null
    }

    fun resetAiReformulation() {
        _aiReformulationState.value = AiActionState.Idle
    }

    fun resetPdfExportState() {
        _pdfExportState.value = PdfExportState.Idle
    }

    fun resetWordExportState() {
        _wordExportState.value = WordExportState.Idle
    }

    fun resetBackupState() {
        _backupState.value = BackupOperationState.Idle
    }

    fun resetAiConnectionTestState() {
        _aiConnectionTestState.value = AiConnectionTestState.Idle
    }

    fun saveAiAccountConfig(config: AiAccountConfig) {
        try {
            val saved = aiAccountStore.saveConfig(config)
            _feedbackMessage.value = if (saved.isConfigured) {
                "AI key saved locally (${saved.provider.shortName} • ${saved.effectiveModelName})."
            } else {
                "Custom AI key cleared."
            }
            if (saved.isConfigured) {
                // Immediately verify the saved key and auto-select a supported model if needed
                viewModelScope.launch {
                    _aiConnectionTestState.value = AiConnectionTestState.Testing
                    val result = aiService.testConnection(saved)
                    if (result.success) {
                        val resolvedModel = result.recommendedModel?.takeIf { it.isNotBlank() }
                            ?: saved.effectiveModelName
                        runCatching {
                            aiAccountStore.saveConfig(
                                saved.copy(
                                    modelName = resolvedModel,
                                    verifiedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                    _aiConnectionTestState.value = AiConnectionTestState.Result(result)
                }
            }
        } catch (e: Exception) {
            _feedbackMessage.value = e.localizedMessage ?: "Invalid AI configuration."
        }
    }

    fun clearAiAccountConfig() {
        aiAccountStore.clearConfig()
        _aiConnectionTestState.value = AiConnectionTestState.Idle
        _feedbackMessage.value = "Custom AI API key removed from this device."
    }

    fun testAiConnection(config: AiAccountConfig) {
        viewModelScope.launch {
            _aiConnectionTestState.value = AiConnectionTestState.Testing
            val result = aiService.testConnection(config)
            if (result.success) {
                val resolvedModel = result.recommendedModel?.takeIf { it.isNotBlank() }
                    ?: config.effectiveModelName
                runCatching {
                    aiAccountStore.saveConfig(
                        config.copy(
                            modelName = resolvedModel,
                            verifiedAt = System.currentTimeMillis()
                        )
                    )
                }
                _feedbackMessage.value = "Connected and saved (${config.provider.shortName} • $resolvedModel)."
            }
            _aiConnectionTestState.value = AiConnectionTestState.Result(result)
        }
    }

    private fun formatAiError(e: Exception, fallback: String): String = when (e) {
        is AiNotConfiguredException,
        is AiAuthenticationException,
        is com.omari.sitereport.data.ai.AiModelNotFoundException,
        is AiQuotaExceededException,
        is AiNetworkException,
        is IllegalArgumentException -> e.message ?: fallback
        is java.io.IOException -> "Unable to reach your AI provider. Check your internet connection and try again."
        else -> e.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun computeObservationsFingerprint(
        observations: List<SiteObservation>,
        language: ReportLanguage
    ): String = buildString {
        append(ReportLocalizedStrings.normalizeForReport(language).name)
        append('|')
        append(observations.size)
        observations.forEach { obs ->
            append('|')
            append(obs.id)
            append(':')
            append(obs.title)
            append(':')
            append(obs.severity)
            append(':')
            append(obs.visaStatus)
            append(':')
            append(obs.resolutionStatus)
            append(':')
            append(obs.category)
            append(':')
            append(obs.subject)
            append(':')
            append(obs.locationZone)
            append(':')
            append(obs.assignedTo)
            append(':')
            append(obs.dueDate)
        }
    }

    /**
     * Recomputes and persists an up-to-date Executive Summary from the visit's live observations
     * using the zero-cost offline template so the report never contains stale counts or text.
     */
    private suspend fun refreshDynamicExecutiveSummary(projectId: String): SiteProject? {
        val pair = repository.getProjectAndObservationsOnce(projectId) ?: return null
        val (project, observations) = pair
        val lang = _reportLanguage.value
        val freshSummary = DynamicExecutiveSummaryGenerator.generate(
            project = project,
            observations = observations,
            language = lang
        )
        repository.updateProjectExecutiveSummary(projectId, freshSummary)
        syncedSummaryFingerprintByProject[projectId] = computeObservationsFingerprint(observations, lang)
        return project.copy(executiveSummary = freshSummary)
    }

    /**
     * Ensures the project passed into PDF/Word exporters always carries an up-to-date
     * Executive Summary matching the exact current observations and selected report language.
     */
    private suspend fun ensureFreshProjectSummaryForExport(
        project: SiteProject,
        observations: List<SiteObservation>,
        language: ReportLanguage
    ): SiteProject {
        val currentFingerprint = computeObservationsFingerprint(observations, language)
        val cachedFingerprint = syncedSummaryFingerprintByProject[project.id]
        if (project.executiveSummary.isNotBlank() && cachedFingerprint == currentFingerprint) {
            return project
        }
        val freshSummary = DynamicExecutiveSummaryGenerator.generate(
            project = project,
            observations = observations,
            language = language
        )
        if (project.id.isNotBlank()) {
            repository.updateProjectExecutiveSummary(project.id, freshSummary)
            syncedSummaryFingerprintByProject[project.id] = currentFingerprint
        }
        return project.copy(executiveSummary = freshSummary)
    }

    fun refreshStorageSummary(context: Context) {
        viewModelScope.launch {
            runCatching {
                LocalBackupManager.computeStorageSummary(context.applicationContext, repository)
            }.onSuccess { summary ->
                _storageSummary.value = summary
            }
        }
    }

    fun exportBackupToUri(
        context: Context,
        destinationUri: Uri,
        destinationLabel: String = "Google Drive / Device Storage"
    ) {
        viewModelScope.launch {
            _backupState.value = BackupOperationState.Working("Creating backup archive…")
            try {
                val result = LocalBackupManager.exportBackupToUri(
                    context = context.applicationContext,
                    destinationUri = destinationUri,
                    repository = repository,
                    destinationLabel = destinationLabel
                )
                val msg = "Backup saved (${result.masterProjectCount} projects, ${result.projectCount} visits, ${result.observationCount} observations)."
                _backupState.value = BackupOperationState.Success(msg)
                _feedbackMessage.value = msg
                refreshStorageSummary(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup export failed", e)
                val msg = e.localizedMessage ?: "Failed to save backup file."
                _backupState.value = BackupOperationState.Error(msg)
                _feedbackMessage.value = msg
            }
        }
    }

    fun prepareShareBackupZip(
        context: Context,
        onReady: (ShareableBackupPackage) -> Unit
    ) {
        viewModelScope.launch {
            _backupState.value = BackupOperationState.Working("Preparing ZIP backup archive…")
            try {
                val pkg = LocalBackupManager.createShareableBackupZip(
                    context = context.applicationContext,
                    repository = repository
                )
                val msg = "ZIP backup ready (${pkg.result.masterProjectCount} projects, ${pkg.result.projectCount} visits). Choose Google Drive or any app."
                _backupState.value = BackupOperationState.Success(msg)
                refreshStorageSummary(context)
                onReady(pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Shareable ZIP backup preparation failed", e)
                val msg = e.localizedMessage ?: "Failed to prepare ZIP backup."
                _backupState.value = BackupOperationState.Error(msg)
                _feedbackMessage.value = msg
            }
        }
    }

    fun prepareDriveBackupShare(
        context: Context,
        onReady: (ShareableBackupPackage) -> Unit
    ) {
        viewModelScope.launch {
            _backupState.value = BackupOperationState.Working("Preparing Google Drive backup…")
            try {
                val pkg = LocalBackupManager.createShareableBackupZip(
                    context = context.applicationContext,
                    repository = repository
                )
                val msg = "Backup ready (${pkg.result.masterProjectCount} projects, ${pkg.result.projectCount} visits). Choose your Google Drive account/folder."
                _backupState.value = BackupOperationState.Success(msg)
                refreshStorageSummary(context)
                onReady(pkg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Google Drive backup preparation failed", e)
                val msg = e.localizedMessage ?: "Failed to prepare backup for Google Drive."
                _backupState.value = BackupOperationState.Error(msg)
                _feedbackMessage.value = msg
            }
        }
    }

    fun restoreBackupFromUri(
        context: Context,
        sourceUri: Uri
    ) {
        viewModelScope.launch {
            _backupState.value = BackupOperationState.Working("Restoring backup archive…")
            try {
                val result = LocalBackupManager.restoreBackupFromUri(
                    context = context.applicationContext,
                    sourceUri = sourceUri,
                    repository = repository
                )
                syncedSummaryFingerprintByProject.clear()
                val msg = "Restored ${result.restoredMasterProjects} projects, ${result.restoredProjects} visits, and ${result.restoredObservations} observations."
                _backupState.value = BackupOperationState.Success(msg)
                _feedbackMessage.value = msg
                refreshStorageSummary(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Backup restore failed", e)
                val msg = e.localizedMessage ?: "Could not restore the selected backup archive."
                _backupState.value = BackupOperationState.Error(msg)
                _feedbackMessage.value = msg
            }
        }
    }

    fun saveReportFileToUri(
        context: Context,
        sourceFile: File,
        destinationUri: Uri,
        formatLabel: String
    ) {
        viewModelScope.launch {
            try {
                LocalBackupManager.copyFileToUri(
                    context = context.applicationContext,
                    sourceFile = sourceFile,
                    destinationUri = destinationUri
                )
                _feedbackMessage.value = "$formatLabel report saved to selected location."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving report to URI", e)
                _feedbackMessage.value = e.localizedMessage ?: "Could not save $formatLabel report."
            }
        }
    }

    fun saveCompanyProfile(profile: CompanyProfile, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveCompanyProfile(profile)
            result.onSuccess {
                _feedbackMessage.value = "Global company profile saved on device."
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save company profile."
            }
        }
    }

    fun saveMasterProject(
        project: MasterProject,
        intervenants: List<ProjectIntervenant>,
        onSaved: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val isNew = project.id.isBlank()
            repository.saveMasterProject(project, intervenants).onSuccess { savedId ->
                _feedbackMessage.value = if (isNew) {
                    "Project created with ${intervenants.size} intervenant${if (intervenants.size == 1) "" else "s"}."
                } else {
                    "Project shared details & intervenants updated."
                }
                onSaved(savedId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save project."
            }
        }
    }

    fun deleteMasterProject(masterProjectId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteMasterProject(masterProjectId).onSuccess {
                _feedbackMessage.value = "Project and its visits deleted."
                onDeleted()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete project."
            }
        }
    }

    fun importPdfPlan(
        context: Context,
        masterProjectId: String,
        sourceUri: Uri,
        onImported: (String) -> Unit = {}
    ) {
        if (masterProjectId.isBlank()) {
            _feedbackMessage.value = "Enregistrez d'abord le projet avant d'importer un plan PDF."
            return
        }
        viewModelScope.launch {
            try {
                val imported = PdfPlanHelper.importPdfPlan(context.applicationContext, sourceUri)
                val plan = ProjectPlan(
                    masterProjectId = masterProjectId,
                    title = imported.title,
                    pdfLocalPath = imported.pdfLocalPath,
                    pageCount = imported.pageCount
                )
                repository.savePlan(plan).onSuccess { savedId ->
                    val pagesText = if (imported.pageCount == 1) "1 page" else "${imported.pageCount} pages"
                    _feedbackMessage.value = "Plan PDF « ${imported.title} » ajouté ($pagesText)."
                    onImported(savedId)
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Impossible d'enregistrer le plan PDF."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF plan import failed", e)
                _feedbackMessage.value = e.localizedMessage ?: "Impossible d'importer ce fichier PDF."
            }
        }
    }

    fun deleteProjectPlan(plan: ProjectPlan) {
        viewModelScope.launch {
            PdfPlanHelper.clearCacheForPath(plan.pdfLocalPath)
            repository.deletePlan(plan.id).onSuccess {
                _feedbackMessage.value = "Plan « ${plan.title} » supprimé."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Impossible de supprimer le plan."
            }
        }
    }

    fun updateObservationPlanPin(
        observationId: String,
        planId: String,
        pageIndex: Int,
        pinX: Float,
        pinY: Float
    ) {
        viewModelScope.launch {
            repository.updateObservationPlanPin(
                observationId = observationId,
                planId = planId,
                pageIndex = pageIndex,
                pinX = pinX,
                pinY = pinY
            ).onSuccess {
                _feedbackMessage.value = "Point positionné sur le plan (page ${pageIndex + 1})."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Impossible d'enregistrer la position sur le plan."
            }
        }
    }

    fun clearObservationPlanPin(observationId: String) {
        viewModelScope.launch {
            repository.clearObservationPlanPin(observationId).onSuccess {
                _feedbackMessage.value = "Repère retiré du plan."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Impossible de retirer le repère."
            }
        }
    }

    fun createProject(project: SiteProject, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.createProject(project)
            result.onSuccess { id ->
                _feedbackMessage.value = "Site visit created."
                onCreated(id)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not create site visit."
            }
        }
    }

    fun duplicateProjectForFollowUp(sourceProject: SiteProject, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val today = SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date())
            val followUp = SiteProject(
                masterProjectId = sourceProject.masterProjectId,
                visitTitle = "",
                projectName = sourceProject.projectName,
                projectCode = sourceProject.projectCode,
                clientName = sourceProject.clientName,
                clientContactName = sourceProject.clientContactName,
                clientEmail = sourceProject.clientEmail,
                clientPhone = sourceProject.clientPhone,
                siteAddress = sourceProject.siteAddress,
                visitDate = today,
                inspectorName = sourceProject.inspectorName,
                weatherConditions = sourceProject.weatherConditions,
                status = ProjectStatus.IN_PROGRESS.name,
                executiveSummary = "",
                observationCount = 0L,
                attendeeIntervenantIds = sourceProject.attendeeIntervenantIds
            )
            repository.createProject(followUp).onSuccess { newId ->
                _feedbackMessage.value = "Follow-up visit created under ${sourceProject.projectName}."
                onCreated(newId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not create follow-up visit."
            }
        }
    }

    fun updateProject(project: SiteProject, onUpdated: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.updateProject(project)
            result.onSuccess {
                _feedbackMessage.value = "Site visit updated."
                onUpdated()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not update site visit."
            }
        }
    }

    fun saveProjectWithBranding(
        project: SiteProject,
        updatedCompanyProfile: CompanyProfile?,
        onCompleted: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (updatedCompanyProfile != null && updatedCompanyProfile.companyName.isNotBlank()) {
                val brandResult = repository.saveCompanyProfile(updatedCompanyProfile)
                if (brandResult.isFailure) {
                    _feedbackMessage.value = brandResult.exceptionOrNull()?.localizedMessage
                        ?: "Could not save global company branding."
                    return@launch
                }
            }

            if (project.id.isBlank()) {
                repository.createProject(project).onSuccess { newId ->
                    _feedbackMessage.value = "Site visit created."
                    onCompleted(newId)
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not create site visit."
                }
            } else {
                repository.updateProject(project).onSuccess {
                    _feedbackMessage.value = "Site visit settings saved."
                    onCompleted(project.id)
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Could not update site visit."
                }
            }
        }
    }

    fun updateProjectStatus(projectId: String, status: ProjectStatus) {
        viewModelScope.launch {
            repository.updateProjectStatus(projectId, status).onSuccess {
                _feedbackMessage.value = "Status updated to ${status.label}."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Unable to update status."
            }
        }
    }

    fun saveExecutiveSummary(projectId: String, summary: String) {
        viewModelScope.launch {
            repository.updateProjectExecutiveSummary(projectId, summary).onSuccess {
                val pair = repository.getProjectAndObservationsOnce(projectId)
                if (pair != null) {
                    syncedSummaryFingerprintByProject[projectId] =
                        computeObservationsFingerprint(pair.second, _reportLanguage.value)
                }
                _feedbackMessage.value = "Executive summary saved."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save executive summary."
            }
        }
    }

    fun deleteProject(projectId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onSuccess {
                syncedSummaryFingerprintByProject.remove(projectId)
                if (_selectedProjectId.value == projectId) {
                    _selectedProjectId.value = null
                }
                _feedbackMessage.value = "Site visit deleted."
                onDeleted()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Failed to delete site visit."
            }
        }
    }

    fun saveObservation(
        projectId: String,
        observation: SiteObservation,
        currentCount: Long,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveObservation(projectId, observation, currentCount).onSuccess {
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Observation saved on device."
                onSaved()
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save observation."
            }
        }
    }

    fun addQuickPhotoObservation(
        projectId: String,
        currentCount: Long,
        locationZone: String,
        localPath: String,
        base64: String,
        onSaved: (String) -> Unit = {}
    ) {
        val cleanZone = locationZone.trim().take(120)
        val seqNumber = currentCount + 1L
        val defaultTitle = if (cleanZone.isNotBlank()) {
            "Site Photo #$seqNumber – $cleanZone".take(150)
        } else {
            "Site Photo #$seqNumber"
        }
        val newObs = SiteObservation(
            title = defaultTitle,
            locationZone = cleanZone,
            photoLocalPath = localPath,
            photoBase64 = base64
        )
        viewModelScope.launch {
            repository.saveObservation(projectId, newObs, currentCount).onSuccess { newId ->
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Photo saved to device gallery."
                onSaved(newId)
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save captured photo."
            }
        }
    }

    fun updateObservationPhoto(
        projectId: String,
        observation: SiteObservation,
        currentCount: Long,
        localPath: String,
        base64: String
    ) {
        viewModelScope.launch {
            val updated = observation.copy(
                photoLocalPath = localPath,
                photoBase64 = base64
            )
            repository.saveObservation(projectId, updated, currentCount).onSuccess {
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Annotated photo updated."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not save annotated photo."
            }
        }
    }

    fun cycleObservationVisaStatus(projectId: String, observation: SiteObservation) {
        val nextVisa = observation.parsedVisaStatus.next()
        updateObservationVisaStatus(projectId, observation, nextVisa)
    }

    fun updateObservationVisaStatus(
        projectId: String,
        observation: SiteObservation,
        visaStatus: ObservationVisaStatus
    ) {
        viewModelScope.launch {
            repository.updateObservationVisaStatus(projectId, observation.id, visaStatus).onSuccess {
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Statut mis à jour : ${visaStatus.code} (${visaStatus.shortLabel})."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Unable to update observation status."
            }
        }
    }

    fun cycleObservationResolution(projectId: String, observation: SiteObservation) {
        val nextStatus = observation.parsedResolution.next()
        viewModelScope.launch {
            repository.updateObservationResolution(projectId, observation.id, nextStatus).onSuccess {
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Marked as ${nextStatus.label}."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Unable to update resolution status."
            }
        }
    }

    fun moveObservation(
        projectId: String,
        observations: List<SiteObservation>,
        index: Int,
        delta: Int
    ) {
        val targetIndex = index + delta
        if (index !in observations.indices || targetIndex !in observations.indices) return
        val first = observations[index]
        val second = observations[targetIndex]
        viewModelScope.launch {
            repository.swapObservationOrder(projectId, first, second).onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not reorder observation."
            }
        }
    }

    fun deleteObservation(projectId: String, observationId: String, currentCount: Long) {
        viewModelScope.launch {
            repository.deleteObservation(projectId, observationId, currentCount).onSuccess {
                refreshDynamicExecutiveSummary(projectId)
                _feedbackMessage.value = "Observation removed."
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Could not delete observation."
            }
        }
    }

    fun reformulateObservationWithAi(
        rawComment: String,
        locationZone: String,
        projectName: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String,
        refinement: ReformulationRefinement? = null,
        previousDraft: String = ""
    ) {
        if (rawComment.isBlank() && photoLocalPath.isBlank() && photoBase64.isBlank()) {
            _aiReformulationState.value = AiActionState.Error(
                "Add a spoken/typed comment or capture a site photo before reformulating."
            )
            return
        }

        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        _reportLanguage.value = normalizedLang
        reportPreferencesStore?.saveReportLanguage(normalizedLang)
        viewModelScope.launch {
            _aiReformulationState.value = AiActionState.Loading
            var bitmap: Bitmap? = null
            try {
                bitmap = PhotoStorageHelper.loadBitmapForProcessing(
                    localPath = photoLocalPath,
                    base64Fallback = photoBase64,
                    maxSide = 1024
                )
                val reformulated = aiService.reformulateObservation(
                    rawComment = rawComment,
                    locationZone = locationZone,
                    projectName = projectName,
                    tone = tone,
                    language = normalizedLang,
                    photoBitmap = bitmap,
                    refinement = refinement,
                    previousDraft = previousDraft
                )
                _aiReformulationState.value = AiActionState.Success(reformulated)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI reformulation timed out", e)
                _aiReformulationState.value = AiActionState.Error(
                    "AI reformulation timed out. You can still edit and save your observation directly on device."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI reformulation failed", e)
                _aiReformulationState.value = AiActionState.Error(
                    formatAiError(
                        e,
                        "AI reformulation failed. Check your AI settings or edit locally."
                    )
                )
            } finally {
                bitmap?.recycle()
            }
        }
    }

    fun transcribeAndReformulateAudioMemo(
        audioFilePath: String,
        existingNotes: String,
        locationZone: String,
        projectName: String,
        tone: ReformulationTone,
        language: ReportLanguage,
        photoLocalPath: String,
        photoBase64: String
    ) {
        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        _reportLanguage.value = normalizedLang
        reportPreferencesStore?.saveReportLanguage(normalizedLang)
        viewModelScope.launch {
            _aiReformulationState.value = AiActionState.Loading
            var bitmap: Bitmap? = null
            try {
                val audioBytes = withContext(Dispatchers.IO) {
                    val file = File(audioFilePath)
                    require(file.exists() && file.length() > 0L) {
                        "Voice recording file could not be read. Please record again."
                    }
                    file.readBytes()
                }
                bitmap = PhotoStorageHelper.loadBitmapForProcessing(
                    localPath = photoLocalPath,
                    base64Fallback = photoBase64,
                    maxSide = 1024
                )
                val reformulated = aiService.transcribeAndReformulateVoiceMemo(
                    audioBytes = audioBytes,
                    mimeType = "audio/mp4",
                    existingNotes = existingNotes,
                    locationZone = locationZone,
                    projectName = projectName,
                    tone = tone,
                    language = normalizedLang,
                    photoBitmap = bitmap
                )
                _aiReformulationState.value = AiActionState.Success(reformulated)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI voice memo transcription timed out", e)
                _aiReformulationState.value = AiActionState.Error(
                    "Voice transcription timed out. Use Live Dictation to transcribe directly on your device."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI voice memo transcription failed", e)
                _aiReformulationState.value = AiActionState.Error(
                    formatAiError(
                        e,
                        "Voice transcription failed. Configure a Custom Gemini API Key or use built-in Live Dictation."
                    )
                )
            } finally {
                bitmap?.recycle()
            }
        }
    }

    fun polishAllDraftObservations(
        project: SiteProject,
        observations: List<SiteObservation>,
        language: ReportLanguage = _reportLanguage.value,
        tone: ReformulationTone = ReformulationTone.FORMAL_ENGINEERING
    ) {
        val drafts = observations.filter { obs ->
            obs.professionalComment.isBlank() &&
                (obs.rawComment.isNotBlank() || obs.photoLocalPath.isNotBlank() || obs.photoBase64.isNotBlank())
        }
        if (drafts.isEmpty()) {
            _feedbackMessage.value = "All observations already have polished wording."
            return
        }

        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        viewModelScope.launch {
            var polishedCount = 0
            try {
                drafts.forEachIndexed { idx, obs ->
                    _batchPolishState.value = BatchPolishState.Running(idx + 1, drafts.size)
                    var bitmap: Bitmap? = null
                    try {
                        bitmap = PhotoStorageHelper.loadBitmapForProcessing(
                            localPath = obs.photoLocalPath,
                            base64Fallback = obs.photoBase64,
                            maxSide = 1024
                        )
                        val result = aiService.reformulateObservation(
                            rawComment = obs.rawComment,
                            locationZone = obs.locationZone,
                            projectName = project.projectName,
                            tone = tone,
                            language = normalizedLang,
                            photoBitmap = bitmap
                        )
                        val updated = obs.copy(
                            title = result.suggestedTitle.ifBlank { obs.title },
                            professionalComment = result.professionalComment,
                            recommendedAction = result.recommendedAction.ifBlank { obs.recommendedAction },
                            category = result.suggestedCategory.name,
                            severity = result.suggestedSeverity.name
                        )
                        repository.saveObservation(project.id, updated, observations.size.toLong())
                            .onSuccess { polishedCount++ }
                    } finally {
                        bitmap?.recycle()
                    }
                }
                if (polishedCount > 0) {
                    refreshDynamicExecutiveSummary(project.id)
                }
                _batchPolishState.value = BatchPolishState.Done(polishedCount)
                _feedbackMessage.value = "AI polished $polishedCount draft observation${if (polishedCount == 1) "" else "s"}."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Batch AI polish failed", e)
                _batchPolishState.value = BatchPolishState.Error(
                    formatAiError(
                        e,
                        "Batch AI polish failed. Check your AI settings; your local observations remain saved."
                    )
                )
            }
        }
    }

    /**
     * Generates an Executive Summary using progressive fallback:
     * 1) On-device Gemini Nano ($0, no API key),
     * 2) Optional user-provided Gemini API key (BYOK),
     * 3) Zero-cost offline dynamic summary computed directly from the visit's observations.
     */
    fun generateExecutiveSummaryWithAi(
        project: SiteProject,
        observations: List<SiteObservation>,
        language: ReportLanguage = _reportLanguage.value
    ) {
        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        viewModelScope.launch {
            _aiSummaryState.value = AiActionState.Loading
            try {
                val summary = aiService.generateExecutiveSummary(
                    project = project,
                    observations = observations,
                    language = normalizedLang,
                    onStreamingChunk = { partial ->
                        _aiSummaryState.value = AiActionState.Streaming(partial)
                    }
                )
                _aiSummaryState.value = AiActionState.Success(summary)
                repository.updateProjectExecutiveSummary(project.id, summary)
                syncedSummaryFingerprintByProject[project.id] =
                    computeObservationsFingerprint(observations, normalizedLang)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI summary timed out after fallback attempt", e)
                _aiSummaryState.value = AiActionState.Error(
                    "Executive summary generation timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI executive summary generation failed", e)
                _aiSummaryState.value = AiActionState.Error(
                    formatAiError(e, "Failed to generate executive summary.")
                )
            }
        }
    }

    fun exportReportPdf(
        context: Context,
        project: SiteProject,
        observations: List<SiteObservation>,
        companyProfile: CompanyProfile?,
        intervenants: List<ProjectIntervenant> = emptyList(),
        plans: List<ProjectPlan> = emptyList(),
        options: PdfReportOptions = PdfReportOptions(),
        language: ReportLanguage = _reportLanguage.value
    ) {
        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        viewModelScope.launch {
            _pdfExportState.value = PdfExportState.Generating
            try {
                val freshProject = ensureFreshProjectSummaryForExport(project, observations, normalizedLang)
                val report = SiteReportPdfExporter.generateReportPdf(
                    context = context.applicationContext,
                    project = freshProject,
                    observations = observations,
                    companyProfile = companyProfile,
                    intervenants = intervenants,
                    plans = plans,
                    options = options,
                    language = normalizedLang
                )
                _pdfExportState.value = PdfExportState.Ready(report)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF generation failed", e)
                _pdfExportState.value = PdfExportState.Error(
                    e.localizedMessage ?: "Failed to generate PDF report."
                )
            }
        }
    }

    fun exportReportWord(
        context: Context,
        project: SiteProject,
        observations: List<SiteObservation>,
        companyProfile: CompanyProfile?,
        intervenants: List<ProjectIntervenant> = emptyList(),
        plans: List<ProjectPlan> = emptyList(),
        options: PdfReportOptions = PdfReportOptions(),
        language: ReportLanguage = _reportLanguage.value
    ) {
        val normalizedLang = ReportLocalizedStrings.normalizeForReport(language)
        viewModelScope.launch {
            _wordExportState.value = WordExportState.Generating
            try {
                val freshProject = ensureFreshProjectSummaryForExport(project, observations, normalizedLang)
                val report = SiteReportDocxExporter.generateReportDocx(
                    context = context.applicationContext,
                    project = freshProject,
                    observations = observations,
                    companyProfile = companyProfile,
                    intervenants = intervenants,
                    plans = plans,
                    options = options,
                    language = normalizedLang
                )
                _wordExportState.value = WordExportState.Ready(report)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Word DOCX generation failed", e)
                _wordExportState.value = WordExportState.Error(
                    e.localizedMessage ?: "Failed to generate Word (.docx) report."
                )
            }
        }
    }
}
