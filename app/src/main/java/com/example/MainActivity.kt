package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.service.FocusTimerForegroundService
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.navigation.NavRoutes
import com.example.ui.screens.AiQuestionGenerationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FocusModeScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ManualQuestionScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PdfImportScreen
import com.example.ui.screens.PermissionSetupScreen
import com.example.ui.screens.SessionConfigScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.UnlockChallengeScreen
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.FocusStudyTheme
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceSlate
import com.example.ui.theme.TextMuted
import com.example.ui.viewmodel.AsyncFeedback
import com.example.ui.viewmodel.FocusStudyViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: FocusStudyViewModel by viewModels()
    private val pendingSessionRedirect = mutableStateOf<Pair<String, Boolean>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        captureIntentRedirect(intent)

        setContent {
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            FocusStudyTheme(language = prefs.language) {
                FocusStudyAppRoot(
                    viewModel = viewModel,
                    pendingRedirect = pendingSessionRedirect.value,
                    onConsumeRedirect = { pendingSessionRedirect.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIntentRedirect(intent)
    }

    override fun onStart() {
        super.onStart()
        FocusTimerForegroundService.isAppInForeground = true
        FocusTimerForegroundService.hideOverlay(this)
        viewModel.refreshPermissions()
    }

    override fun onStop() {
        FocusTimerForegroundService.isAppInForeground = false
        val activeId = FocusTimerForegroundService.activeSessionId
        if (!activeId.isNullOrBlank() && viewModel.preferences.value.overlayBannerEnabled) {
            FocusTimerForegroundService.showOverlayIfActive(this)
        }
        super.onStop()
    }

    private fun captureIntentRedirect(intent: Intent?) {
        val sid = intent?.getStringExtra(FocusTimerForegroundService.EXTRA_SESSION_ID) ?: return
        val openEmergency = intent.getBooleanExtra(FocusTimerForegroundService.EXTRA_OPEN_EMERGENCY, false)
        pendingSessionRedirect.value = sid to openEmergency
    }
}

@Composable
private fun FocusStudyAppRoot(
    viewModel: FocusStudyViewModel,
    pendingRedirect: Pair<String, Boolean>?,
    onConsumeRedirect: () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val banks by viewModel.questionBanks.collectAsStateWithLifecycle()
    val questions by viewModel.allQuestions.collectAsStateWithLifecycle()
    val pdfs by viewModel.pdfDocuments.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val dailyStats by viewModel.dailyStats.collectAsStateWithLifecycle()
    val aiProviders by viewModel.aiProviders.collectAsStateWithLifecycle()
    val protection by viewModel.protectionSnapshot.collectAsStateWithLifecycle()
    val pdfExtractState by viewModel.pdfExtractState.collectAsStateWithLifecycle()
    val lastImportedPdf by viewModel.lastImportedPdf.collectAsStateWithLifecycle()
    val aiGenState by viewModel.aiGenState.collectAsStateWithLifecycle()
    val generatedDrafts by viewModel.generatedDrafts.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val manualSaveState by viewModel.manualSaveState.collectAsStateWithLifecycle()
    val ioFeedback by viewModel.ioFeedback.collectAsStateWithLifecycle()
    val deleteImpact by viewModel.deleteImpact.collectAsStateWithLifecycle()
    val lastEvaluation by viewModel.lastEvaluation.collectAsStateWithLifecycle()
    val isEvaluating by viewModel.isEvaluating.collectAsStateWithLifecycle()

    var openEmergencyOnFocus by remember { mutableStateOf(false) }

    LaunchedEffect(ioFeedback) {
        when (val fb = ioFeedback) {
            is AsyncFeedback.Success -> {
                snackbarHostState.showSnackbar(fb.message)
                viewModel.clearIoFeedback()
            }
            is AsyncFeedback.Error -> {
                snackbarHostState.showSnackbar(fb.message)
                viewModel.clearIoFeedback()
            }
            else -> Unit
        }
    }

    LaunchedEffect(pendingRedirect) {
        if (pendingRedirect != null) {
            val (sid, emergency) = pendingRedirect
            openEmergencyOnFocus = emergency
            navController.navigate(NavRoutes.focusMode(sid)) { launchSingleTop = true }
            onConsumeRedirect()
        }
    }

    val isLibraryRoute = currentRoute?.startsWith(NavRoutes.LIBRARY_ROOT) == true
    val showBottomBar = currentRoute in setOf(
        NavRoutes.DASHBOARD,
        NavRoutes.HISTORY,
        NavRoutes.SETTINGS,
    ) || isLibraryRoute
    val strings = LocalAppStrings.current

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = HairlineBorder)
                    NavigationBar(containerColor = SurfaceSlate, tonalElevation = 0.dp) {
                        val items = listOf(
                            Triple(NavRoutes.DASHBOARD, strings.navHome, Icons.Filled.CenterFocusStrong to Icons.Outlined.CenterFocusStrong),
                            Triple(NavRoutes.library(0), strings.navLibrary, Icons.Filled.LibraryBooks to Icons.Outlined.LibraryBooks),
                            Triple(NavRoutes.HISTORY, strings.navStats, Icons.Filled.History to Icons.Outlined.History),
                            Triple(NavRoutes.SETTINGS, strings.navSettings, Icons.Filled.Settings to Icons.Outlined.Settings),
                        )
                        items.forEachIndexed { idx, (route, label, iconPair) ->
                            val selected = when (idx) {
                                1 -> isLibraryRoute
                                else -> currentRoute == route
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(NavRoutes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(if (selected) iconPair.first else iconPair.second, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AccentIndigo,
                                    selectedTextColor = AccentIndigo,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted,
                                    indicatorColor = Color.Transparent,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = NavRoutes.SPLASH,
            ) {
                composable(NavRoutes.SPLASH) {
                    SplashScreen(
                        onFinished = {
                            val activeId = prefs.activeFocusSessionId
                            val destination = when {
                                !activeId.isNullOrBlank() && sessions.any {
                                    it.id == activeId && (it.status == "ACTIVE" || it.status == "UNLOCKING")
                                } -> NavRoutes.focusMode(activeId)
                                !prefs.onboardingCompleted -> NavRoutes.ONBOARDING
                                else -> NavRoutes.DASHBOARD
                            }
                            navController.navigate(destination) {
                                popUpTo(NavRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                composable(NavRoutes.ONBOARDING) {
                    OnboardingScreen(
                        currentLanguage = prefs.language,
                        onLanguageChange = viewModel::setLanguage,
                        onContinue = {
                            viewModel.completeOnboarding()
                            navController.navigate(NavRoutes.PERMISSIONS) {
                                popUpTo(NavRoutes.ONBOARDING) { inclusive = true }
                            }
                        },
                    )
                }

                composable(NavRoutes.PERMISSIONS) {
                    PermissionSetupScreen(
                        snapshot = protection,
                        onRefresh = viewModel::refreshPermissions,
                        onBack = if (navController.previousBackStackEntry != null) ({ navController.popBackStack() }) else null,
                        onContinue = {
                            navController.navigate(NavRoutes.DASHBOARD) {
                                popUpTo(NavRoutes.PERMISSIONS) { inclusive = true }
                            }
                        },
                    )
                }

                composable(NavRoutes.DASHBOARD) {
                    DashboardScreen(
                        language = prefs.language,
                        onLanguageChange = viewModel::setLanguage,
                        subjects = subjects,
                        banks = banks,
                        questions = questions,
                        sessions = sessions,
                        dailyStats = dailyStats,
                        protection = protection,
                        onStartStudying = { subjId -> navController.navigate(NavRoutes.sessionConfig(subjectId = subjId)) },
                        onOpenLibrarySubjects = { navController.navigate(NavRoutes.library(tab = 0)) },
                        onOpenSubjectInLibrary = { subjId -> navController.navigate(NavRoutes.library(tab = 1, subjectId = subjId)) },
                        onImportSamplePack = viewModel::importSamplePack,
                        onOpenStats = { navController.navigate(NavRoutes.STATISTICS) },
                        onOpenPermissions = { navController.navigate(NavRoutes.PERMISSIONS) },
                        onResumeActiveSession = { sid -> navController.navigate(NavRoutes.focusMode(sid)) },
                    )
                }

                composable(
                    route = NavRoutes.LIBRARY,
                    arguments = listOf(
                        navArgument("tab") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("subjectId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    val tabArg = entry.arguments?.getInt("tab") ?: 0
                    val subjArg = entry.arguments?.getString("subjectId")
                    LibraryScreen(
                        initialTab = tabArg,
                        initialSubjectId = subjArg,
                        subjects = subjects,
                        banks = banks,
                        questions = questions,
                        sessions = sessions,
                        deleteImpact = deleteImpact,
                        onSaveSubject = viewModel::saveSubject,
                        onRequestDeleteSubject = viewModel::requestSubjectDelete,
                        onDismissDeleteSubject = viewModel::dismissSubjectDelete,
                        onConfirmDeleteSubject = viewModel::confirmSubjectDelete,
                        onImportSamplePack = viewModel::importSamplePack,
                        onCreateBank = { subjId, title, chapter -> viewModel.saveBank(subjId, title, chapter) },
                        onDeleteBank = viewModel::deleteBank,
                        onAddManualQuestion = { sId, bId ->
                            viewModel.resetManualSaveState()
                            navController.navigate(NavRoutes.manualQuestion(subjectId = sId, bankId = bId))
                        },
                        onEditQuestion = { sId, bId, qId ->
                            viewModel.resetManualSaveState()
                            navController.navigate(NavRoutes.manualQuestion(subjectId = sId, bankId = bId, questionId = qId))
                        },
                        onDuplicateQuestion = viewModel::duplicateQuestion,
                        onDeleteQuestion = viewModel::deleteQuestion,
                        onExportBank = viewModel::exportBankToUri,
                        onImportQuestions = viewModel::importQuestionsFromUri,
                        onOpenPdfImport = { navController.navigate(NavRoutes.PDF_IMPORT) },
                        onStartSession = { sId, bId -> navController.navigate(NavRoutes.sessionConfig(subjectId = sId, bankId = bId)) },
                    )
                }

                composable(
                    route = NavRoutes.MANUAL_QUESTION,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("bankId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("questionId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    val subjIdArg = entry.arguments?.getString("subjectId")
                    val bankIdArg = entry.arguments?.getString("bankId")
                    val qIdArg = entry.arguments?.getString("questionId")
                    val existing = questions.firstOrNull { it.question.id == qIdArg }
                    ManualQuestionScreen(
                        subjects = subjects,
                        banks = banks,
                        initialSubjectId = subjIdArg,
                        initialBankId = bankIdArg,
                        existingQuestion = existing,
                        saveState = manualSaveState,
                        onCreateSubjectInline = { nameEn, nameFa, desc, hex, icon, onSaved ->
                            viewModel.saveSubject(null, nameEn, nameFa, desc, hex, icon, onSaved)
                        },
                        onBack = { navController.popBackStack() },
                        onSave = { exId, sId, bId, prompt, ref, ch, topic, diff, qt, opts, cIdx, alts, concepts, genRubric ->
                            viewModel.saveManualQuestion(
                                exId, sId, bId, prompt, ref, ch, topic, diff, qt, opts, cIdx, alts, concepts, genRubric,
                                onDone = { },
                            )
                        },
                    )
                }

                composable(NavRoutes.PDF_IMPORT) {
                    PdfImportScreen(
                        recentPdfs = pdfs,
                        selectedPdf = lastImportedPdf,
                        extractState = pdfExtractState,
                        onBack = { navController.popBackStack() },
                        onPdfPicked = viewModel::importPdf,
                        onProceedToAiGeneration = { pdfId -> navController.navigate(NavRoutes.aiGeneration(pdfId)) },
                    )
                }

                composable(
                    route = NavRoutes.AI_GENERATION,
                    arguments = listOf(
                        navArgument("pdfId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    val pdfId = entry.arguments?.getString("pdfId")
                    val pdf = pdfs.firstOrNull { it.id == pdfId } ?: lastImportedPdf
                    AiQuestionGenerationScreen(
                        pdf = pdf,
                        subjects = subjects,
                        genState = aiGenState,
                        drafts = generatedDrafts,
                        onCreateSubjectInline = { nameEn, nameFa, desc, hex, icon, onSaved ->
                            viewModel.saveSubject(null, nameEn, nameFa, desc, hex, icon, onSaved)
                        },
                        onBack = { navController.popBackStack() },
                        onGenerate = { focus, range, count, diff, types ->
                            if (pdf != null) {
                                viewModel.generateQuestionsFromPdf(pdf.id, focus, range, count, diff, types)
                            }
                        },
                        onUpdateDraft = viewModel::updateDraft,
                        onRemoveDraft = viewModel::removeDraft,
                        onSaveBankOffline = { subjId, title, chapter ->
                            viewModel.saveGeneratedBankOffline(subjId, title, chapter) {
                                navController.navigate(NavRoutes.library(tab = 1, subjectId = subjId)) {
                                    popUpTo(NavRoutes.DASHBOARD)
                                }
                            }
                        },
                    )
                }

                composable(
                    route = NavRoutes.SESSION_CONFIG,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("bankId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    ),
                ) { entry ->
                    val preSubjId = entry.arguments?.getString("subjectId")
                    val preBankId = entry.arguments?.getString("bankId")
                    SessionConfigScreen(
                        subjects = subjects,
                        banks = banks,
                        questions = questions,
                        preselectedSubjectId = preSubjId,
                        preselectedBankId = preBankId,
                        onCreateSubjectInline = { nameEn, nameFa, desc, hex, icon, onSaved ->
                            viewModel.saveSubject(null, nameEn, nameFa, desc, hex, icon, onSaved)
                        },
                        onAddQuestionForSubject = { sId ->
                            viewModel.resetManualSaveState()
                            navController.navigate(NavRoutes.manualQuestion(subjectId = sId))
                        },
                        onBack = { navController.popBackStack() },
                        onLaunch = { subjId, bankId, mixed, duration, qType, consecutive, order, retry ->
                            viewModel.startFocusSession(
                                subjId, bankId, mixed, duration, qType, consecutive, order, retry,
                                onStarted = { sessionId ->
                                    openEmergencyOnFocus = false
                                    navController.navigate(NavRoutes.focusMode(sessionId)) {
                                        popUpTo(NavRoutes.DASHBOARD)
                                    }
                                },
                                onError = { },
                            )
                        },
                    )
                }

                composable(
                    route = NavRoutes.FOCUS_MODE,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) { entry ->
                    val sid = entry.arguments?.getString("sessionId").orEmpty()
                    val session = sessions.firstOrNull { it.id == sid }
                    FocusModeScreen(
                        session = session,
                        immersiveEnabled = prefs.immersiveModeEnabled,
                        openEmergencyImmediately = openEmergencyOnFocus,
                        onFinishAndUnlock = {
                            openEmergencyOnFocus = false
                            viewModel.enterUnlocking(sid)
                            navController.navigate(NavRoutes.unlockChallenge(sid)) { launchSingleTop = true }
                        },
                        onEmergencyExit = {
                            openEmergencyOnFocus = false
                            viewModel.triggerEmergencyExit(sid) {
                                navController.navigate(NavRoutes.DASHBOARD) {
                                    popUpTo(NavRoutes.DASHBOARD) { inclusive = true }
                                }
                            }
                        },
                    )
                }

                composable(
                    route = NavRoutes.UNLOCK_CHALLENGE,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType }),
                ) { entry ->
                    val sid = entry.arguments?.getString("sessionId").orEmpty()
                    val session = sessions.firstOrNull { it.id == sid }
                    UnlockChallengeScreen(
                        session = session,
                        allQuestions = questions,
                        lastEvaluation = lastEvaluation,
                        isEvaluating = isEvaluating,
                        onBackToFocus = { navController.popBackStack() },
                        onSubmitAnswer = { item, answer -> viewModel.evaluateUnlockAnswer(sid, item, answer) },
                        onNextQuestion = viewModel::clearLastEvaluation,
                        onFinishedToDashboard = {
                            viewModel.clearLastEvaluation()
                            navController.navigate(NavRoutes.DASHBOARD) {
                                popUpTo(NavRoutes.DASHBOARD) { inclusive = true }
                            }
                        },
                        onEmergencyExit = {
                            viewModel.triggerEmergencyExit(sid) {
                                navController.navigate(NavRoutes.DASHBOARD) {
                                    popUpTo(NavRoutes.DASHBOARD) { inclusive = true }
                                }
                            }
                        },
                    )
                }

                composable(NavRoutes.HISTORY) {
                    HistoryScreen(
                        sessions = sessions,
                        onOpenStatistics = { navController.navigate(NavRoutes.STATISTICS) },
                    )
                }

                composable(NavRoutes.STATISTICS) {
                    StatisticsScreen(
                        sessions = sessions,
                        dailyStats = dailyStats,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(NavRoutes.SETTINGS) {
                    SettingsScreen(
                        prefs = prefs,
                        aiProviders = aiProviders,
                        protection = protection,
                        connectionState = connectionState,
                        onLanguageChange = viewModel::setLanguage,
                        onSaveAiConfig = viewModel::saveAiConfig,
                        onSelectProvider = { id ->
                            viewModel.resetConnectionState()
                            viewModel.setActiveProvider(id)
                        },
                        onTestConnection = viewModel::testAiConnection,
                        onPassThresholdChange = viewModel::setPassThreshold,
                        onOnlineEvalToggle = viewModel::setUseOnlineAiEvaluation,
                        onImmersiveToggle = viewModel::setImmersiveMode,
                        onOverlayToggle = viewModel::setOverlayEnabled,
                        onAccessibilityToggle = viewModel::setAccessibilityGuardEnabled,
                        onOpenPermissions = { navController.navigate(NavRoutes.PERMISSIONS) },
                    )
                }
            }
        }
    }
}
