package com.omari.sitereport

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.omari.sitereport.data.ai.AiAccountStore
import com.omari.sitereport.data.ai.MlKitGeminiNanoClient
import com.omari.sitereport.data.ai.OnDeviceAiAvailability
import com.omari.sitereport.data.ai.SiteAiService
import com.omari.sitereport.data.backup.LocalBackupManager
import com.omari.sitereport.data.local.ReportPreferencesStore
import com.omari.sitereport.data.model.ProjectStatus
import com.omari.sitereport.data.repository.SiteReportRepository
import com.omari.sitereport.firebase.configureAppCheck
import com.omari.sitereport.ui.components.PersonalAiAccountDialog
import com.omari.sitereport.ui.screens.AiReformulationStudioScreen
import com.omari.sitereport.ui.screens.CompanyProfileScreen
import com.omari.sitereport.ui.screens.MasterProjectEditorScreen
import com.omari.sitereport.ui.screens.ObservationEditorScreen
import com.omari.sitereport.ui.screens.ObservationReviewListScreen
import com.omari.sitereport.ui.screens.ProjectDetailScreen
import com.omari.sitereport.ui.screens.ProjectSetupSettingsScreen
import com.omari.sitereport.ui.screens.ProjectsScreen
import com.omari.sitereport.ui.screens.ReportPreviewScreen
import com.omari.sitereport.ui.screens.SitePhotoCaptureScreen
import com.omari.sitereport.ui.screens.SitePlanPinScreen
import com.omari.sitereport.ui.screens.VoiceDictationScreen
import com.omari.sitereport.ui.theme.SiteReportTheme
import com.omari.sitereport.ui.viewmodel.SiteReportViewModel
import com.omari.sitereport.ui.viewmodel.UiState

private object SiteRoutes {
    const val PROJECTS = "projects"
    const val COMPANY = "company"
    const val MASTER_PROJECT_EDITOR = "master_project_editor?masterProjectId={masterProjectId}"
    const val PROJECT_DETAIL = "project_detail/{projectId}"
    const val PROJECT_SETUP = "project_setup?projectId={projectId}&masterProjectId={masterProjectId}"
    const val OBSERVATION_EDITOR = "observation_editor/{projectId}?obsId={obsId}&planId={planId}&planPage={planPage}&pinX={pinX}&pinY={pinY}"
    const val SITE_PLAN = "site_plan/{projectId}?focusObsId={focusObsId}"
    const val PHOTO_CAPTURE = "photo_capture/{projectId}"
    const val VOICE_DICTATION = "voice_dictation/{projectId}?obsId={obsId}"
    const val AI_STUDIO = "ai_studio/{projectId}?obsId={obsId}"
    const val OBSERVATION_REVIEW = "observation_review/{projectId}"
    const val REPORT_PREVIEW = "report_preview/{projectId}"

    fun masterProjectEditor(masterProjectId: String? = null): String =
        if (masterProjectId.isNullOrBlank()) "master_project_editor"
        else "master_project_editor?masterProjectId=$masterProjectId"

    fun projectDetail(projectId: String) = "project_detail/$projectId"

    fun projectSetup(projectId: String? = null, masterProjectId: String? = null): String {
        val params = buildList {
            if (!projectId.isNullOrBlank()) add("projectId=$projectId")
            if (!masterProjectId.isNullOrBlank()) add("masterProjectId=$masterProjectId")
        }
        return if (params.isEmpty()) "project_setup" else "project_setup?${params.joinToString("&")}"
    }

    fun observationEditor(
        projectId: String,
        obsId: String? = null,
        planId: String? = null,
        planPage: Int = 0,
        pinX: Float = -1f,
        pinY: Float = -1f
    ): String {
        val params = buildList {
            if (!obsId.isNullOrBlank()) add("obsId=$obsId")
            if (!planId.isNullOrBlank() && pinX in 0f..1f && pinY in 0f..1f) {
                add("planId=$planId")
                add("planPage=$planPage")
                add("pinX=$pinX")
                add("pinY=$pinY")
            }
        }
        return if (params.isEmpty()) "observation_editor/$projectId"
        else "observation_editor/$projectId?${params.joinToString("&")}"
    }

    fun sitePlan(projectId: String, focusObsId: String? = null): String =
        if (focusObsId.isNullOrBlank()) "site_plan/$projectId"
        else "site_plan/$projectId?focusObsId=$focusObsId"

    fun photoCapture(projectId: String) = "photo_capture/$projectId"
    fun voiceDictation(projectId: String, obsId: String? = null): String =
        if (obsId.isNullOrBlank()) "voice_dictation/$projectId"
        else "voice_dictation/$projectId?obsId=$obsId"
    fun aiStudio(projectId: String, obsId: String? = null): String =
        if (obsId.isNullOrBlank()) "ai_studio/$projectId"
        else "ai_studio/$projectId?obsId=$obsId"
    fun observationReview(projectId: String) = "observation_review/$projectId"
    fun reportPreview(projectId: String) = "report_preview/$projectId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase AI call
        configureAppCheck(this, intent)

        // Enable edge-to-edge layout
        enableEdgeToEdge()

        setContent {
            SiteReportTheme {
                SiteReportApp()
            }
        }
    }
}

@Composable
private fun SiteReportApp() {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAiAccountDialog by remember { mutableStateOf(false) }
    var pendingAiAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val viewModel: SiteReportViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val aiAccountStore = AiAccountStore(app.applicationContext)
                SiteReportViewModel(
                    repository = SiteReportRepository(app.applicationContext),
                    aiAccountStore = aiAccountStore,
                    aiService = SiteAiService.createWithFirebaseAi(
                        configProvider = { aiAccountStore.currentConfig() },
                        onDeviceEngine = MlKitGeminiNanoClient()
                    ),
                    reportPreferencesStore = ReportPreferencesStore(app.applicationContext)
                )
            }
        }
    )

    val masterProjectsState by viewModel.masterProjectsState.collectAsStateWithLifecycle()
    val intervenantsByProject by viewModel.intervenantsByProject.collectAsStateWithLifecycle()
    val plansByProject by viewModel.plansByProject.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val companyProfileState by viewModel.companyProfileState.collectAsStateWithLifecycle()
    val observationsState by viewModel.observationsState.collectAsStateWithLifecycle()
    val aiAccountConfig by viewModel.aiAccountConfig.collectAsStateWithLifecycle()
    val onDeviceAiAvailability by viewModel.onDeviceAiAvailability.collectAsStateWithLifecycle()
    val onDeviceDownloadMessage by viewModel.onDeviceDownloadMessage.collectAsStateWithLifecycle()
    val aiConnectionTestState by viewModel.aiConnectionTestState.collectAsStateWithLifecycle()
    val aiReformulationState by viewModel.aiReformulationState.collectAsStateWithLifecycle()
    val aiSummaryState by viewModel.aiSummaryState.collectAsStateWithLifecycle()
    val batchPolishState by viewModel.batchPolishState.collectAsStateWithLifecycle()
    val reportLanguage by viewModel.reportLanguage.collectAsStateWithLifecycle()
    val pdfExportState by viewModel.pdfExportState.collectAsStateWithLifecycle()
    val wordExportState by viewModel.wordExportState.collectAsStateWithLifecycle()
    val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    fun requirePersonalAiOrPrompt(action: () -> Unit) {
        // Built-in Firebase AI Logic (Gemini via App Check) is always ready with zero API key setup.
        action()
    }

    fun requireCloudAudioAiOrPrompt(action: () -> Unit) {
        // Built-in Firebase AI Logic natively handles audio memo transcription & reformulation.
        action()
    }

    if (showAiAccountDialog) {
        PersonalAiAccountDialog(
            aiAccountConfig = aiAccountConfig,
            connectionTestState = aiConnectionTestState,
            onDeviceAiAvailability = onDeviceAiAvailability,
            onDeviceDownloadMessage = onDeviceDownloadMessage,
            onDownloadOnDeviceAi = { viewModel.downloadOnDeviceAiModel() },
            onSaveConfig = { config ->
                viewModel.saveAiAccountConfig(config)
                val nextAction = pendingAiAction
                pendingAiAction = null
                if (config.isConfigured) {
                    nextAction?.invoke()
                }
            },
            onTestConnection = { config -> viewModel.testAiConnection(config) },
            onClearConfig = { viewModel.clearAiAccountConfig() },
            onResetTestState = { viewModel.resetAiConnectionTestState() },
            onDismiss = {
                showAiAccountDialog = false
                if (!viewModel.aiAccountConfig.value.isConfigured) {
                    pendingAiAction = null
                } else {
                    val nextAction = pendingAiAction
                    pendingAiAction = null
                    nextAction?.invoke()
                }
            }
        )
    }

    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedbackMessage()
        }
    }

    val companyProfile = (companyProfileState as? UiState.Success)?.data
    val allMasterProjects = (masterProjectsState as? UiState.Success)?.data.orEmpty()
    val allProjects = (projectsState as? UiState.Success)?.data.orEmpty()
    val currentObservations = (observationsState as? UiState.Success)?.data.orEmpty()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevelTab = currentRoute == SiteRoutes.PROJECTS || currentRoute == SiteRoutes.COMPANY

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevelTab && !useNavigationRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = currentRoute == SiteRoutes.PROJECTS,
                            onClick = {
                                if (currentRoute != SiteRoutes.PROJECTS) {
                                    navController.navigate(SiteRoutes.PROJECTS) {
                                        popUpTo(SiteRoutes.PROJECTS) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == SiteRoutes.PROJECTS) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                                    contentDescription = stringResource(R.string.nav_projects)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_projects)) },
                            modifier = Modifier.testTag("nav_tab_projects")
                        )
                        NavigationBarItem(
                            selected = currentRoute == SiteRoutes.COMPANY,
                            onClick = {
                                if (currentRoute != SiteRoutes.COMPANY) {
                                    navController.navigate(SiteRoutes.COMPANY) {
                                        popUpTo(SiteRoutes.PROJECTS)
                                        launchSingleTop = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == SiteRoutes.COMPANY) Icons.Filled.Business else Icons.Outlined.Business,
                                    contentDescription = stringResource(R.string.nav_branding)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_branding)) },
                            modifier = Modifier.testTag("nav_tab_company")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelTab && useNavigationRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = currentRoute == SiteRoutes.PROJECTS,
                            onClick = {
                                navController.navigate(SiteRoutes.PROJECTS) {
                                    popUpTo(SiteRoutes.PROJECTS) { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == SiteRoutes.PROJECTS) Icons.Filled.Assignment else Icons.Outlined.Assignment,
                                    contentDescription = stringResource(R.string.nav_projects)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_projects)) }
                        )
                        NavigationRailItem(
                            selected = currentRoute == SiteRoutes.COMPANY,
                            onClick = {
                                navController.navigate(SiteRoutes.COMPANY) {
                                    popUpTo(SiteRoutes.PROJECTS)
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == SiteRoutes.COMPANY) Icons.Filled.Business else Icons.Outlined.Business,
                                    contentDescription = stringResource(R.string.nav_branding)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_branding)) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = SiteRoutes.PROJECTS
                    ) {
                        composable(SiteRoutes.PROJECTS) {
                            ProjectsScreen(
                                masterProjectsState = masterProjectsState,
                                projectsState = projectsState,
                                intervenantsByProject = intervenantsByProject,
                                globalCompanyProfile = companyProfile,
                                onNewMasterProject = {
                                    navController.navigate(SiteRoutes.masterProjectEditor())
                                },
                                onEditMasterProject = { masterId ->
                                    navController.navigate(SiteRoutes.masterProjectEditor(masterId))
                                },
                                onDeleteMasterProject = { masterId ->
                                    viewModel.deleteMasterProject(masterId)
                                },
                                onNewVisitForProject = { masterId ->
                                    navController.navigate(SiteRoutes.projectSetup(masterProjectId = masterId))
                                },
                                onOpenVisit = { projectId ->
                                    viewModel.selectProject(projectId)
                                    navController.navigate(SiteRoutes.projectDetail(projectId))
                                },
                                onPreviewReport = { projectId ->
                                    viewModel.selectProject(projectId)
                                    navController.navigate(SiteRoutes.reportPreview(projectId))
                                },
                                onOpenVisitSettings = { projectId ->
                                    navController.navigate(SiteRoutes.projectSetup(projectId = projectId))
                                },
                                onDuplicateVisit = { sourceProject ->
                                    viewModel.duplicateProjectForFollowUp(sourceProject) { createdId ->
                                        viewModel.selectProject(createdId)
                                        navController.navigate(SiteRoutes.projectDetail(createdId))
                                    }
                                },
                                onDeleteVisit = { projectId ->
                                    viewModel.deleteProject(projectId)
                                },
                                onOpenBranding = {
                                    navController.navigate(SiteRoutes.COMPANY) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = SiteRoutes.MASTER_PROJECT_EDITOR,
                            arguments = listOf(
                                navArgument("masterProjectId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val masterId = entry.arguments?.getString("masterProjectId")
                            val existingMaster = masterId?.let { id ->
                                allMasterProjects.firstOrNull { it.id == id }
                            }
                            val existingIvs = masterId?.let { intervenantsByProject[it] }.orEmpty()
                            val existingPlans = masterId?.let { plansByProject[it] }.orEmpty()
                            MasterProjectEditorScreen(
                                initialProject = existingMaster,
                                initialIntervenants = existingIvs,
                                initialPlans = existingPlans,
                                globalCompanyProfile = companyProfile,
                                onSave = { masterToSave, updatedIvs ->
                                    viewModel.saveMasterProject(
                                        project = masterToSave,
                                        intervenants = updatedIvs
                                    ) {
                                        navController.popBackStack()
                                    }
                                },
                                onImportPdfPlan = masterId?.let { mid ->
                                    { uri -> viewModel.importPdfPlan(context, mid, uri) }
                                },
                                onDeletePlan = { plan -> viewModel.deleteProjectPlan(plan) },
                                onOpenGlobalCompany = {
                                    navController.navigate(SiteRoutes.COMPANY) {
                                        launchSingleTop = true
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.PROJECT_SETUP,
                            arguments = listOf(
                                navArgument("projectId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("masterProjectId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId")
                            val masterProjectId = entry.arguments?.getString("masterProjectId")
                            val existingProject = projectId?.let { id ->
                                allProjects.firstOrNull { it.id == id }
                            }
                            ProjectSetupSettingsScreen(
                                initialProject = existingProject,
                                initialMasterProjectId = masterProjectId,
                                allMasterProjects = allMasterProjects,
                                intervenantsByProject = intervenantsByProject,
                                globalCompanyProfile = companyProfile,
                                onEditParentProject = { targetMasterId ->
                                    navController.navigate(SiteRoutes.masterProjectEditor(targetMasterId))
                                },
                                onCreateNewMasterProject = {
                                    navController.navigate(SiteRoutes.masterProjectEditor())
                                },
                                onSave = { projectToSave ->
                                    val isNew = existingProject == null
                                    if (isNew) {
                                        viewModel.createProject(projectToSave) { savedId ->
                                            viewModel.selectProject(savedId)
                                            navController.navigate(SiteRoutes.projectDetail(savedId)) {
                                                popUpTo(SiteRoutes.PROJECTS)
                                            }
                                        }
                                    } else {
                                        viewModel.updateProject(projectToSave) {
                                            navController.popBackStack()
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(SiteRoutes.COMPANY) {
                            CompanyProfileScreen(
                                companyProfile = companyProfile,
                                storageSummary = storageSummary,
                                backupState = backupState,
                                aiAccountConfig = aiAccountConfig,
                                aiConnectionTestState = aiConnectionTestState,
                                onDeviceAiAvailability = onDeviceAiAvailability,
                                onDeviceDownloadMessage = onDeviceDownloadMessage,
                                reportLanguage = reportLanguage,
                                onChangeReportLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                onRefreshStorageSummary = { viewModel.refreshStorageSummary(context) },
                                onSaveProfile = { updated ->
                                    viewModel.saveCompanyProfile(updated)
                                },
                                onExportBackupToUri = { destUri ->
                                    viewModel.exportBackupToUri(context, destUri)
                                },
                                onShareBackupZip = {
                                    viewModel.prepareShareBackupZip(context) { pkg ->
                                        val intent = LocalBackupManager.buildShareBackupIntent(
                                            fileUri = pkg.uri,
                                            title = pkg.fileName
                                        )
                                        runCatching {
                                            context.startActivity(intent)
                                        }.onFailure {
                                            Toast.makeText(
                                                context,
                                                "No app found to share backup ZIP.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onPrepareDriveBackupShare = {
                                    viewModel.prepareDriveBackupShare(context) { pkg ->
                                        val intent = LocalBackupManager.buildGoogleDriveUploadIntent(
                                            context = context,
                                            fileUri = pkg.uri,
                                            mimeType = "application/zip",
                                            title = pkg.fileName
                                        )
                                        runCatching {
                                            context.startActivity(intent)
                                        }.onFailure {
                                            Toast.makeText(
                                                context,
                                                "No app found to upload backup.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onRestoreBackupFromUri = { sourceUri ->
                                    viewModel.restoreBackupFromUri(context, sourceUri)
                                },
                                onDownloadOnDeviceAi = { viewModel.downloadOnDeviceAiModel() },
                                onSaveAiAccountConfig = { config ->
                                    viewModel.saveAiAccountConfig(config)
                                },
                                onTestAiConnection = { config ->
                                    viewModel.testAiConnection(config)
                                },
                                onClearAiAccountConfig = {
                                    viewModel.clearAiAccountConfig()
                                },
                                onResetAiConnectionTestState = {
                                    viewModel.resetAiConnectionTestState()
                                }
                            )
                        }

                        composable(
                            route = SiteRoutes.PROJECT_DETAIL,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            val parentMaster = project?.masterProjectId
                                ?.takeIf { it.isNotBlank() }
                                ?.let { mid -> allMasterProjects.firstOrNull { it.id == mid } }
                            val effectiveCompany = parentMaster?.resolveEffectiveCompanyProfile(companyProfile)
                                ?: companyProfile
                            val projectIntervenants = parentMaster?.id
                                ?.let { intervenantsByProject[it] }
                                .orEmpty()
                            val projectPlans = parentMaster?.id
                                ?.let { plansByProject[it] }
                                .orEmpty()
                            ProjectDetailScreen(
                                project = project,
                                observationsState = observationsState,
                                aiSummaryState = aiSummaryState,
                                batchPolishState = batchPolishState,
                                reportLanguage = reportLanguage,
                                defaultInspectorName = effectiveCompany?.inspectorName.orEmpty(),
                                intervenants = projectIntervenants,
                                plans = projectPlans,
                                usesGlobalCompany = parentMaster?.useGlobalCompanyProfile ?: true,
                                effectiveCompanyName = effectiveCompany?.companyName.orEmpty(),
                                onEditParentProject = parentMaster?.let { master ->
                                    { navController.navigate(SiteRoutes.masterProjectEditor(master.id)) }
                                },
                                onOpenPlanPinScreen = { focusObsId ->
                                    navController.navigate(SiteRoutes.sitePlan(projectId, focusObsId))
                                },
                                onBack = { navController.popBackStack() },
                                onChangeLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                onOpenProjectSettings = {
                                    navController.navigate(SiteRoutes.projectSetup(projectId = projectId))
                                },
                                onUpdateStatus = { status -> viewModel.updateProjectStatus(projectId, status) },
                                onDuplicateProject = { sourceProject ->
                                    viewModel.duplicateProjectForFollowUp(sourceProject) { createdId ->
                                        viewModel.selectProject(createdId)
                                        navController.navigate(SiteRoutes.projectDetail(createdId))
                                    }
                                },
                                onSaveExecutiveSummary = { summary ->
                                    viewModel.saveExecutiveSummary(projectId, summary)
                                },
                                onGenerateAiSummary = { proj, obsList ->
                                    // Always works at $0 (Gemini Nano -> optional BYOK -> offline dynamic template)
                                    viewModel.generateExecutiveSummaryWithAi(proj, obsList, reportLanguage)
                                },
                                onPolishAllDrafts = { proj, obsList ->
                                    requirePersonalAiOrPrompt {
                                        viewModel.polishAllDraftObservations(proj, obsList, reportLanguage)
                                    }
                                },
                                onAddObservation = {
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId))
                                },
                                onEditObservation = { obs ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId, obs.id))
                                },
                                onCycleVisaStatus = { obs ->
                                    viewModel.cycleObservationVisaStatus(projectId, obs)
                                },
                                onCycleResolution = { obs ->
                                    viewModel.cycleObservationResolution(projectId, obs)
                                },
                                onMoveObservation = { idx, delta ->
                                    viewModel.moveObservation(projectId, currentObservations, idx, delta)
                                },
                                onDeleteObservation = { obs ->
                                    viewModel.deleteObservation(
                                        projectId = projectId,
                                        observationId = obs.id,
                                        currentCount = currentObservations.size.toLong()
                                    )
                                },
                                onOpenPhotoCapture = {
                                    navController.navigate(SiteRoutes.photoCapture(projectId))
                                },
                                onOpenVoiceDictation = {
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.voiceDictation(projectId))
                                },
                                onOpenAiStudio = { targetObsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.aiStudio(projectId, targetObsId))
                                },
                                onOpenReviewList = {
                                    viewModel.resetWordExportState()
                                    navController.navigate(SiteRoutes.observationReview(projectId))
                                },
                                onOpenReportPreview = {
                                    viewModel.resetPdfExportState()
                                    viewModel.resetWordExportState()
                                    navController.navigate(SiteRoutes.reportPreview(projectId))
                                }
                            )
                        }

                        composable(
                            route = SiteRoutes.PHOTO_CAPTURE,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            SitePhotoCaptureScreen(
                                projectName = project?.projectName.orEmpty(),
                                observations = currentObservations,
                                isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED,
                                onPhotoCaptured = { locationZone, localPath, base64 ->
                                    viewModel.addQuickPhotoObservation(
                                        projectId = projectId,
                                        currentCount = currentObservations.size.toLong(),
                                        locationZone = locationZone,
                                        localPath = localPath,
                                        base64 = base64
                                    )
                                },
                                onUpdateObservationPhoto = { obs, localPath, base64 ->
                                    viewModel.updateObservationPhoto(
                                        projectId = projectId,
                                        observation = obs,
                                        currentCount = currentObservations.size.toLong(),
                                        localPath = localPath,
                                        base64 = base64
                                    )
                                },
                                onOpenVoiceDictation = { obs ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.voiceDictation(projectId, obs.id))
                                },
                                onOpenObservationEditor = { obs ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId, obs.id))
                                },
                                onDeleteObservation = { obs ->
                                    viewModel.deleteObservation(
                                        projectId = projectId,
                                        observationId = obs.id,
                                        currentCount = currentObservations.size.toLong()
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.VOICE_DICTATION,
                            arguments = listOf(
                                navArgument("projectId") { type = NavType.StringType },
                                navArgument("obsId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            val obsId = entry.arguments?.getString("obsId")
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            VoiceDictationScreen(
                                projectName = project?.projectName.orEmpty(),
                                observations = currentObservations,
                                initialObservationId = obsId,
                                isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED,
                                reportLanguage = reportLanguage,
                                onChangeLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                aiState = aiReformulationState,
                                onResetAiState = { viewModel.resetAiReformulation() },
                                onReformulateTextWithAi = { raw, loc, tone, lang, path, b64 ->
                                    requirePersonalAiOrPrompt {
                                        viewModel.reformulateObservationWithAi(
                                            rawComment = raw,
                                            locationZone = loc,
                                            projectName = project?.projectName.orEmpty(),
                                            tone = tone,
                                            language = lang,
                                            photoLocalPath = path,
                                            photoBase64 = b64
                                        )
                                    }
                                },
                                onTranscribeAndReformulateAudio = { audioPath, notes, loc, tone, lang, path, b64 ->
                                    requireCloudAudioAiOrPrompt {
                                        viewModel.transcribeAndReformulateAudioMemo(
                                            audioFilePath = audioPath,
                                            existingNotes = notes,
                                            locationZone = loc,
                                            projectName = project?.projectName.orEmpty(),
                                            tone = tone,
                                            language = lang,
                                            photoLocalPath = path,
                                            photoBase64 = b64
                                        )
                                    }
                                },
                                onSaveObservation = { updatedObs, closeAfterSave ->
                                    viewModel.saveObservation(
                                        projectId = projectId,
                                        observation = updatedObs,
                                        currentCount = currentObservations.size.toLong(),
                                        onSaved = {
                                            if (closeAfterSave) {
                                                navController.popBackStack()
                                            }
                                        }
                                    )
                                },
                                onOpenAiStudio = { targetObsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.aiStudio(projectId, targetObsId))
                                },
                                onOpenFullEditor = { targetObsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId, targetObsId))
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.AI_STUDIO,
                            arguments = listOf(
                                navArgument("projectId") { type = NavType.StringType },
                                navArgument("obsId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            val obsId = entry.arguments?.getString("obsId")
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            AiReformulationStudioScreen(
                                projectName = project?.projectName.orEmpty(),
                                observations = currentObservations,
                                initialObservationId = obsId,
                                isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED,
                                reportLanguage = reportLanguage,
                                onChangeLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                aiState = aiReformulationState,
                                batchPolishState = batchPolishState,
                                onResetAiState = { viewModel.resetAiReformulation() },
                                onReformulateWithAi = { raw, loc, tone, lang, path, b64, refinement, prevDraft ->
                                    requirePersonalAiOrPrompt {
                                        viewModel.reformulateObservationWithAi(
                                            rawComment = raw,
                                            locationZone = loc,
                                            projectName = project?.projectName.orEmpty(),
                                            tone = tone,
                                            language = lang,
                                            photoLocalPath = path,
                                            photoBase64 = b64,
                                            refinement = refinement,
                                            previousDraft = prevDraft
                                        )
                                    }
                                },
                                onPolishAllDrafts = {
                                    if (project != null) {
                                        requirePersonalAiOrPrompt {
                                            viewModel.polishAllDraftObservations(
                                                project = project,
                                                observations = currentObservations,
                                                language = reportLanguage
                                            )
                                        }
                                    }
                                },
                                onSaveObservation = { updatedObs, closeAfterSave ->
                                    viewModel.saveObservation(
                                        projectId = projectId,
                                        observation = updatedObs,
                                        currentCount = currentObservations.size.toLong(),
                                        onSaved = {
                                            if (closeAfterSave) {
                                                navController.popBackStack()
                                            }
                                        }
                                    )
                                },
                                onOpenVoiceDictation = { targetObsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.voiceDictation(projectId, targetObsId))
                                },
                                aiAccountConfig = aiAccountConfig,
                                onOpenAiAccountSetup = {
                                    viewModel.resetAiConnectionTestState()
                                    showAiAccountDialog = true
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.SITE_PLAN,
                            arguments = listOf(
                                navArgument("projectId") { type = NavType.StringType },
                                navArgument("focusObsId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            val focusObsId = entry.arguments?.getString("focusObsId")
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            val masterId = project?.masterProjectId.orEmpty()
                            val projectPlans = masterId.takeIf { it.isNotBlank() }
                                ?.let { plansByProject[it] }
                                .orEmpty()
                            SitePlanPinScreen(
                                project = project,
                                plans = projectPlans,
                                observations = currentObservations,
                                isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED,
                                initialFocusObservationId = focusObsId,
                                onImportPdfPlan = { uri ->
                                    if (masterId.isNotBlank()) {
                                        viewModel.importPdfPlan(context, masterId, uri)
                                    }
                                },
                                onDeletePlan = { plan -> viewModel.deleteProjectPlan(plan) },
                                onUpdateObservationPin = { obsId, pId, pageIdx, x, y ->
                                    viewModel.updateObservationPlanPin(obsId, pId, pageIdx, x, y)
                                },
                                onClearObservationPin = { obsId ->
                                    viewModel.clearObservationPlanPin(obsId)
                                },
                                onOpenObservation = { obsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId, obsId))
                                },
                                onCreateObservationAtPin = { pId, pageIdx, x, y ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(
                                        SiteRoutes.observationEditor(
                                            projectId = projectId,
                                            obsId = null,
                                            planId = pId,
                                            planPage = pageIdx,
                                            pinX = x,
                                            pinY = y
                                        )
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.OBSERVATION_EDITOR,
                            arguments = listOf(
                                navArgument("projectId") { type = NavType.StringType },
                                navArgument("obsId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("planId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("planPage") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                },
                                navArgument("pinX") {
                                    type = NavType.FloatType
                                    defaultValue = -1f
                                },
                                navArgument("pinY") {
                                    type = NavType.FloatType
                                    defaultValue = -1f
                                }
                            )
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            val obsId = entry.arguments?.getString("obsId")
                            val initialPlanId = entry.arguments?.getString("planId").orEmpty()
                            val initialPlanPage = entry.arguments?.getInt("planPage") ?: 0
                            val initialPinX = entry.arguments?.getFloat("pinX") ?: -1f
                            val initialPinY = entry.arguments?.getFloat("pinY") ?: -1f
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            val existingObs = obsId?.let { id ->
                                currentObservations.firstOrNull { it.id == id }
                            }
                            val masterId = project?.masterProjectId.orEmpty()
                            val projectIntervenants = masterId
                                .takeIf { it.isNotBlank() }
                                ?.let { intervenantsByProject[it] }
                                .orEmpty()
                            val projectPlans = masterId
                                .takeIf { it.isNotBlank() }
                                ?.let { plansByProject[it] }
                                .orEmpty()
                            ObservationEditorScreen(
                                projectName = project?.projectName.orEmpty(),
                                initialObservation = existingObs,
                                reportLanguage = reportLanguage,
                                onChangeLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                aiState = aiReformulationState,
                                onResetAiState = { viewModel.resetAiReformulation() },
                                onReformulateWithAi = { raw, loc, tone, lang, path, b64 ->
                                    requirePersonalAiOrPrompt {
                                        viewModel.reformulateObservationWithAi(
                                            rawComment = raw,
                                            locationZone = loc,
                                            projectName = project?.projectName.orEmpty(),
                                            tone = tone,
                                            language = lang,
                                            photoLocalPath = path,
                                            photoBase64 = b64
                                        )
                                    }
                                },
                                onSave = { updatedObs ->
                                    viewModel.saveObservation(
                                        projectId = projectId,
                                        observation = updatedObs,
                                        currentCount = currentObservations.size.toLong(),
                                        onSaved = { navController.popBackStack() }
                                    )
                                },
                                onBack = { navController.popBackStack() },
                                projectIntervenants = projectIntervenants,
                                projectPlans = projectPlans,
                                allVisitObservations = currentObservations,
                                initialPlanId = initialPlanId,
                                initialPlanPageIndex = initialPlanPage,
                                initialPinX = initialPinX,
                                initialPinY = initialPinY,
                                onImportPdfPlan = masterId.takeIf { it.isNotBlank() }?.let { mid ->
                                    { uri -> viewModel.importPdfPlan(context, mid, uri) }
                                }
                            )
                        }

                        composable(
                            route = SiteRoutes.OBSERVATION_REVIEW,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            ObservationReviewListScreen(
                                project = project,
                                observations = currentObservations,
                                isArchived = project?.parsedStatus == ProjectStatus.ARCHIVED,
                                batchPolishState = batchPolishState,
                                wordExportState = wordExportState,
                                onMoveObservation = { idx, delta ->
                                    viewModel.moveObservation(projectId, currentObservations, idx, delta)
                                },
                                onQuickSaveObservation = { updatedObs ->
                                    viewModel.saveObservation(
                                        projectId = projectId,
                                        observation = updatedObs,
                                        currentCount = currentObservations.size.toLong()
                                    )
                                },
                                onUpdateObservationPhoto = { obs, localPath, base64 ->
                                    viewModel.updateObservationPhoto(
                                        projectId = projectId,
                                        observation = obs,
                                        currentCount = currentObservations.size.toLong(),
                                        localPath = localPath,
                                        base64 = base64
                                    )
                                },
                                onCycleVisaStatus = { obs ->
                                    viewModel.cycleObservationVisaStatus(projectId, obs)
                                },
                                onCycleResolution = { obs ->
                                    viewModel.cycleObservationResolution(projectId, obs)
                                },
                                onDeleteObservation = { obs ->
                                    viewModel.deleteObservation(
                                        projectId = projectId,
                                        observationId = obs.id,
                                        currentCount = currentObservations.size.toLong()
                                    )
                                },
                                onPolishAllDrafts = {
                                    if (project != null) {
                                        requirePersonalAiOrPrompt {
                                            viewModel.polishAllDraftObservations(
                                                project = project,
                                                observations = currentObservations,
                                                language = reportLanguage
                                            )
                                        }
                                    }
                                },
                                onOpenAiStudio = { obsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.aiStudio(projectId, obsId))
                                },
                                onOpenFullEditor = { obsId ->
                                    viewModel.resetAiReformulation()
                                    navController.navigate(SiteRoutes.observationEditor(projectId, obsId))
                                },
                                onOpenPhotoCapture = {
                                    navController.navigate(SiteRoutes.photoCapture(projectId))
                                },
                                onExportWordDirect = { options ->
                                    if (project != null) {
                                        val parentMaster = project.masterProjectId
                                            .takeIf { it.isNotBlank() }
                                            ?.let { mid -> allMasterProjects.firstOrNull { it.id == mid } }
                                        val effectiveCompany = parentMaster?.resolveEffectiveCompanyProfile(companyProfile)
                                            ?: companyProfile
                                        val projectIvs = parentMaster?.id
                                            ?.let { intervenantsByProject[it] }
                                            .orEmpty()
                                        val projectPlans = parentMaster?.id
                                            ?.let { plansByProject[it] }
                                            .orEmpty()
                                        viewModel.exportReportWord(
                                            context = context,
                                            project = project,
                                            observations = currentObservations,
                                            companyProfile = effectiveCompany,
                                            intervenants = projectIvs,
                                            plans = projectPlans,
                                            options = options
                                        )
                                    }
                                },
                                onOpenReportPreview = {
                                    viewModel.resetPdfExportState()
                                    viewModel.resetWordExportState()
                                    navController.navigate(SiteRoutes.reportPreview(projectId))
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = SiteRoutes.REPORT_PREVIEW,
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { entry ->
                            val projectId = entry.arguments?.getString("projectId").orEmpty()
                            LaunchedEffect(projectId) {
                                viewModel.selectProject(projectId)
                            }
                            val project = allProjects.firstOrNull { it.id == projectId }
                            val parentMaster = project?.masterProjectId
                                ?.takeIf { it.isNotBlank() }
                                ?.let { mid -> allMasterProjects.firstOrNull { it.id == mid } }
                            val effectiveCompany = parentMaster?.resolveEffectiveCompanyProfile(companyProfile)
                                ?: companyProfile
                            val projectIvs = parentMaster?.id
                                ?.let { intervenantsByProject[it] }
                                .orEmpty()
                            val projectPlans = parentMaster?.id
                                ?.let { plansByProject[it] }
                                .orEmpty()
                            ReportPreviewScreen(
                                project = project,
                                observations = currentObservations,
                                companyProfile = effectiveCompany,
                                intervenants = projectIvs,
                                plans = projectPlans,
                                reportLanguage = reportLanguage,
                                onChangeReportLanguage = { lang -> viewModel.setReportLanguage(lang) },
                                pdfExportState = pdfExportState,
                                wordExportState = wordExportState,
                                onExportPdf = { pdfOptions ->
                                    if (project != null) {
                                        viewModel.exportReportPdf(
                                            context = context,
                                            project = project,
                                            observations = currentObservations,
                                            companyProfile = effectiveCompany,
                                            intervenants = projectIvs,
                                            plans = projectPlans,
                                            options = pdfOptions,
                                            language = reportLanguage
                                        )
                                    }
                                },
                                onExportWord = { wordOptions ->
                                    if (project != null) {
                                        viewModel.exportReportWord(
                                            context = context,
                                            project = project,
                                            observations = currentObservations,
                                            companyProfile = effectiveCompany,
                                            intervenants = projectIvs,
                                            plans = projectPlans,
                                            options = wordOptions,
                                            language = reportLanguage
                                        )
                                    }
                                },
                                onSaveReportToUri = { file, uri, formatLabel ->
                                    viewModel.saveReportFileToUri(context, file, uri, formatLabel)
                                },
                                onOpenReviewList = {
                                    viewModel.resetWordExportState()
                                    navController.navigate(SiteRoutes.observationReview(projectId))
                                },
                                onOpenBranding = {
                                    if (parentMaster != null) {
                                        navController.navigate(SiteRoutes.masterProjectEditor(parentMaster.id))
                                    } else {
                                        navController.navigate(SiteRoutes.COMPANY) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
