package com.kairos.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.FocusMode
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.domain.StudyFocusTarget
import com.kairos.app.ui.components.ResourceBookmarkDialog
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.focus.FocusHapticEvent
import com.kairos.app.focus.FocusPhase
import com.kairos.app.notifications.StudyReminderScheduler
import com.kairos.app.ui.KairosViewModel
import com.kairos.app.ui.StartupRoute
import com.kairos.app.ui.bits.SwipeToast
import com.kairos.app.ui.kairos2.KairoChromeBackdrop
import com.kairos.app.ui.kairos2.LocalKairoBackdrop
import com.kairos.app.ui.kairos2.captureKairoBackdrop
import com.kairos.app.ui.kairos2.rememberKairoBackdrop
import com.kairos.app.ui.kairos2.CrystalGlassHeader
import com.kairos.app.ui.kairos2.Kairos2NavTab
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.kairos2.KairoCompileRail
import com.kairos.app.ui.kairos2.LiquidRecompileDock
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.screens.CalendarScreen
import com.kairos.app.ui.screens.ExamsScreen
import com.kairos.app.ui.screens.FocusScreen
import com.kairos.app.ui.screens.HistoryScreen
import com.kairos.app.ui.screens.HomeScreen
import com.kairos.app.ui.screens.IntroOnboardingScreen
import com.kairos.app.ui.screens.SettingsOverlayV2
import com.kairos.app.ui.theme.KairosTheme
import com.kairos.app.ui.theme.LocalKairosColors
import com.kairos.app.ui.voice.KaiTourAnchors
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.KairoGuidedTourOverlay
import com.kairos.app.ui.voice.LocalKaiTourAnchors
import com.kairos.app.widget.KairosWidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

private enum class KairosTab(
    val navTab: Kairos2NavTab
) {
    HOME(Kairos2NavTab.HOME),
    EXAMS(Kairos2NavTab.EXAMS),
    FOCUS(Kairos2NavTab.FOCUS),
    CALENDAR(Kairos2NavTab.CALENDAR)
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: KairosViewModel by viewModels()
    private val pendingWidgetAction = mutableStateOf<Pair<String, java.time.LocalDate?>?>(null)
    private val pendingStudyMethods = mutableStateOf(false)
    private val pendingBookmark = mutableStateOf<Pair<String, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        // Keep home-screen widgets in sync with the current theme/build whenever the app opens
        KairosWidgetUpdater.refreshAll(this)

        setContent {
            val loadedPrefs by viewModel.loadedPreferences.collectAsStateWithLifecycle()
            val resolvedRoute by viewModel.startupRoute.collectAsStateWithLifecycle()
            // A quick DataStore emission must not remove the approved startup mark
            // before its first frame. Configuration recreation skips the launch-only motion.
            var compileRailFinished by remember { mutableStateOf(savedInstanceState != null) }
            val startupRoute = if (compileRailFinished) resolvedRoute else StartupRoute.LOADING
            val rawState by viewModel.uiState.collectAsStateWithLifecycle()
            val state = remember(rawState, loadedPrefs) {
                if (loadedPrefs != null) rawState.copy(preferences = loadedPrefs!!) else rawState
            }
            val toast by viewModel.toastMessage.collectAsStateWithLifecycle()
            val backupPreview by viewModel.backupPreview.collectAsStateWithLifecycle()
            val backupInFlight by viewModel.backupInFlight.collectAsStateWithLifecycle()
            val isDark = state.preferences.themeMode == ThemeMode.DARK
            val tourActive = startupRoute == StartupRoute.MAIN && !state.preferences.hasCompletedTour
            val tourAnchors = remember { KaiTourAnchors() }
            var tourOrigin by remember { mutableStateOf<Rect?>(null) }

            if (startupRoute == StartupRoute.INTRO) {
                DisposableEffect(Unit) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    val status = WindowInsetsCompat.Type.statusBars()
                    val oldBehavior = controller.systemBarsBehavior
                    val oldNavigationAppearance = controller.isAppearanceLightNavigationBars
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.isAppearanceLightNavigationBars = false
                    controller.hide(status)
                    onDispose {
                        controller.systemBarsBehavior = oldBehavior
                        controller.isAppearanceLightNavigationBars = oldNavigationAppearance
                        controller.show(status)
                    }
                }
            }

            LaunchedEffect(isDark, startupRoute, loadedPrefs == null) {
                if (loadedPrefs == null) return@LaunchedEffect
                // Primary screens render on hardcoded dark Graphite (#101115), so keep light bar icons
                val style = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {
                viewModel.refreshPermissionState()
            }

            var openAddEventRequest by remember { mutableStateOf(false) }
            var openAddEventPending by remember { mutableStateOf(false) }
            val calendarPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { perms ->
                viewModel.refreshPermissionState()
                val granted = perms.values.any { it }
                if (openAddEventPending) {
                    openAddEventPending = false
                    if (granted) openAddEventRequest = true
                }
            }

            val requestNotificationsIfNeeded = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            val createBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                if (uri != null) {
                    viewModel.createBackup(uri)
                }
            }

            val autoBackupDestLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    }
                    viewModel.setAutoBackupDestination(uri.toString())
                }
            }

            val historyExportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri -> if (uri != null) viewModel.exportStudyHistory(uri) }
            val restoreBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.inspectBackup(uri)
                }
            }

            val pickProfilePhotoLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    viewModel.importProfilePhoto(uri)
                }
            }

            LaunchedEffect(viewModel.focusCoordinator) {
                viewModel.focusCoordinator.haptics.collect { event ->
                    when (event) {
                        FocusHapticEvent.BlockCompleteRestStart, FocusHapticEvent.StarterComplete ->
                            viewModel.playSfx(KairosSfxEvent.FOCUS_COMPLETE)
                        FocusHapticEvent.NoteSaved -> viewModel.playSfx(KairosSfxEvent.GENERAL_TAP)
                        else -> Unit
                    }
                }
            }

            KairosTheme(
                themeMode = state.preferences.themeMode,
                darkAccent = state.preferences.darkAccent,
                lightAccent = state.preferences.lightAccent,
                hapticsEnabled = state.preferences.hapticsEnabled
            ) {
                val colors = LocalKairosColors.current

                CompositionLocalProvider(LocalKaiTourAnchors provides if (tourActive) tourAnchors else null) {
                AnimatedContent(
                    targetState = startupRoute,
                    transitionSpec = {
                        if (initialState == StartupRoute.LOADING || tourOrigin != null) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(380, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(280, easing = FastOutSlowInEasing))
                        }
                    },
                    label = "introOrMain"
                ) { route ->
                    when (route) {
                        StartupRoute.LOADING -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Kairos2Tokens.Graphite),
                                contentAlignment = Alignment.Center
                            ) {
                                KairoCompileRail(Modifier.size(196.dp)) { compileRailFinished = true }
                            }
                        }
                        StartupRoute.INTRO -> {
                        IntroOnboardingScreen(
                            initialName = state.preferences.studentName,
                            initialFocusMinutes = state.preferences.defaultFocusMinutes,
                            voiceEnabled = state.preferences.voiceEnabled,
                            onPlaySfx = { viewModel.playSfx(it) },
                            onToggleVoice = { viewModel.setVoiceEnabled(it) },
                            onFinishIntro = { name, focusMins, startTour, origin ->
                                tourOrigin = origin.takeIf { startTour }
                                viewModel.completeIntro(name, focusMins, startTour)
                            }
                        )
                        }
                        StartupRoute.MAIN -> {
                        val scope = rememberCoroutineScope()
                        val pagerState = rememberPagerState(
                            initialPage = 0,
                            pageCount = { KairosTab.entries.size }
                        )
                        var showHistory by remember { mutableStateOf(false) }
                        var settingsGearBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                        var showSettings by remember { mutableStateOf(false) }
                        var requestedPlanDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
                        var requestedFocus by remember { mutableStateOf<StudyFocusTarget?>(null) }
                        var showStudyPresets by rememberSaveable { mutableStateOf(false) }
                        var planOpenRequest by remember { mutableIntStateOf(0) }
                        var tourStop by remember { mutableStateOf<KaiTourStop?>(null) }
                        LaunchedEffect(tourActive) {
                            if (!tourActive) tourStop = null
                        }

                        val activeTab = KairosTab.entries[pagerState.targetPage.coerceIn(0, KairosTab.entries.lastIndex)]
                        val reducedMotion = rememberReducedMotion()

                        val tabEasing = remember { CubicBezierEasing(0.19f, 1f, 0.22f, 1f) }
                        val navigateToTab: (KairosTab) -> Unit = { target ->
                            showHistory = false
                            showSettings = false
                            showStudyPresets = false
                            val idx = target.ordinal
                            if (pagerState.currentPage != idx || pagerState.targetPage != idx) {
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = idx,
                                        animationSpec = tween(
                                            durationMillis = if (reducedMotion) 0 else 520,
                                            easing = tabEasing
                                        )
                                    )
                                }
                            }
                        }
                        val resumeStudy: (StudyFocusTarget) -> Unit = { target ->
                            if (state.focusState.phase == com.kairos.app.focus.FocusPhase.IDLE) {
                                requestedFocus = target
                                navigateToTab(KairosTab.FOCUS)
                            } else viewModel.showToast("Finish the current session before switching study context")
                        }
                        val openStudyMethods = pendingStudyMethods.value
                        LaunchedEffect(openStudyMethods) {
                            if (openStudyMethods) {
                                requestedFocus = null
                                navigateToTab(KairosTab.FOCUS)
                                showStudyPresets = viewModel.focusCoordinator.state.value.phase == FocusPhase.IDLE
                                pendingStudyMethods.value = false
                            }
                        }
                        pendingBookmark.value?.let { (title, url) ->
                            ResourceBookmarkDialog(
                                state = state,
                                onDismiss = { pendingBookmark.value = null },
                                onSave = viewModel::saveChapterBookmark,
                                initialTitle = title,
                                initialUrl = url
                            )
                        }

                        BackHandler(enabled = showHistory || showStudyPresets || pagerState.currentPage != 0) {
                            when {
                                showHistory -> showHistory = false
                                showStudyPresets -> showStudyPresets = false
                                else -> navigateToTab(KairosTab.HOME)
                            }
                        }

                        val widgetAction = pendingWidgetAction.value
                        LaunchedEffect(widgetAction) {
                            when (widgetAction?.first) {
                                KairosWidgetUpdater.ACTION_RESUME_STUDY -> {
                                    val recent = viewModel.resolveWidgetResume()
                                    if (recent != null && state.focusState.phase == com.kairos.app.focus.FocusPhase.IDLE) resumeStudy(recent)
                                    else navigateToTab(KairosTab.FOCUS)
                                    pendingWidgetAction.value = null
                                }
                                KairosWidgetUpdater.ACTION_OPEN_FOCUS -> {
                                    navigateToTab(KairosTab.FOCUS)
                                    pendingWidgetAction.value = null
                                }
                                KairosWidgetUpdater.ACTION_OPEN_CALENDAR -> {
                                    widgetAction.second?.let { date ->
                                        viewModel.selectMonth(java.time.YearMonth.from(date))
                                        viewModel.selectDate(date)
                                    }
                                    navigateToTab(KairosTab.CALENDAR)
                                    pendingWidgetAction.value = null
                                }
                                KairosWidgetUpdater.ACTION_OPEN_CALENDAR_ADD -> {
                                    navigateToTab(KairosTab.CALENDAR)
                                    if (!state.hasCalendarPermission) {
                                        openAddEventPending = true
                                        calendarPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CALENDAR,
                                                Manifest.permission.WRITE_CALENDAR
                                            )
                                        )
                                    } else {
                                        openAddEventRequest = true
                                    }
                                    pendingWidgetAction.value = null
                                }
                                KairosWidgetUpdater.ACTION_START_NORMAL_FOCUS -> {
                                    // Preserve safe non-auto-start behavior: open Focus tab ready for hold-to-start
                                    navigateToTab(KairosTab.FOCUS)
                                    pendingWidgetAction.value = null
                                }
                                KairosWidgetUpdater.ACTION_START_YOUTUBE_PILL -> {
                                    navigateToTab(KairosTab.FOCUS)
                                    if (viewModel.focusCoordinator.state.value.phase == com.kairos.app.focus.FocusPhase.IDLE) {
                                        viewModel.startYoutubeFloatingMode(null, null)
                                    }
                                    pendingWidgetAction.value = null
                                }
                                null -> Unit
                                else -> pendingWidgetAction.value = null
                            }
                        }

                        val backdrop = rememberKairoBackdrop()
                        CompositionLocalProvider(LocalKairoBackdrop provides backdrop) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Kairos2Tokens.Graphite)
                        ) {
                            Scaffold(
                                containerColor = Color.Transparent,
                                topBar = {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        KairoChromeBackdrop(Modifier.matchParentSize(), top = true, reducedMotion = reducedMotion)
                                        CrystalGlassHeader(
                                            onLogoTap = {
                                                viewModel.playSfx(KairosSfxEvent.GENERAL_TAP)
                                                navigateToTab(KairosTab.HOME)
                                            },
                                            onGearBounds = { settingsGearBounds = it },
                                            onSettingsTap = {
                                                viewModel.playSfx(KairosSfxEvent.SETTINGS_OPEN)
                                                showSettings = true
                                            },
                                            modifier = Modifier.statusBarsPadding()
                                        )
                                    }
                                },
                                bottomBar = {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        KairoChromeBackdrop(Modifier.matchParentSize(), top = false, reducedMotion = reducedMotion)
                                        LiquidRecompileDock(
                                            selectedTab = if (showHistory) Kairos2NavTab.FOCUS else activeTab.navTab,
                                            onSelectTab = { navTab ->
                                                val tab = KairosTab.entries.firstOrNull { it.navTab == navTab } ?: KairosTab.HOME
                                                navigateToTab(tab)
                                            },
                                            reducedMotion = reducedMotion,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .navigationBarsPadding()
                                                .padding(bottom = 10.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            ) { innerPadding ->
                                Box(modifier = Modifier.fillMaxSize().captureKairoBackdrop(backdrop)) {
                                    HorizontalPager(
                                        state = pagerState,
                                        beyondViewportPageCount = 1,
                                        userScrollEnabled = !tourActive && !showStudyPresets,
                                        modifier = Modifier.fillMaxSize()
                                    ) { page ->
                                        val tab = KairosTab.entries[page]
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            when (tab) {
                                                KairosTab.HOME -> HomeScreen(
                                                    artActive = activeTab == KairosTab.HOME && !showSettings,
                                                    state = state,
                                                    contentPadding = innerPadding,
                                                    onPlaySfx = { viewModel.playSfx(it) },
                                                    onCacheDailyAscii = { dateIso, preset ->
                                                        viewModel.setDailyAsciiCache(dateIso, preset)
                                                    },
                                                    onOpenExamsTab = {
                                                        requestedPlanDate = null
                                                        navigateToTab(KairosTab.EXAMS)
                                                    },
                                                    onOpenStudyPlan = { date ->
                                                        requestedPlanDate = date
                                                        planOpenRequest++
                                                        navigateToTab(KairosTab.EXAMS)
                                                    },
                                                    onResumeStudy = resumeStudy,
                                                    onDismissContinueStudying = {
                                                        viewModel.setShowContinueStudyingHome(false)
                                                    },
                                                    onNotify = viewModel::showToast,
                                                    tourActive = tourActive,
                                                    tourHomeStop = tourStop == KaiTourStop.HOME
                                                )

                                                KairosTab.FOCUS -> FocusScreen(
                                                    state = state,
                                                    coordinator = viewModel.focusCoordinator,
                                                    contentPadding = innerPadding,
                                                    contextRequest = requestedFocus,
                                                    onContextApplied = { requestedFocus = null },
                                                    showStudyPresets = showStudyPresets,
                                                    onOpenPresets = { showStudyPresets = true },
                                                    onClosePresets = { showStudyPresets = false },
                                                    onRequestNotificationsPermission = requestNotificationsIfNeeded,
                                                    onSetStudyReminderTime = { viewModel.setStudyReminderTime(it) },
                                                    onPlaySfx = { viewModel.playSfx(it) },
                                                    onSetFocusMinutes = { mins ->
                                                        viewModel.setFocusCycle(mins, state.preferences.defaultRestMinutes)
                                                    },
                                                    onStartNormal = { stopwatch, paper, topic, mins ->
                                                        viewModel.startNormalFocus(stopwatch, paper, topic, mins)
                                                    },
                                                    onStartStudyMethod = { method, paper, topic ->
                                                        viewModel.startNormalFocus(false, paper, topic, studyMethod = method)
                                                        showStudyPresets = false
                                                    },
                                                    onStartYoutube = { paper, topic ->
                                                        viewModel.startYoutubeFloatingMode(paper, topic)
                                                    },
                                                    onStartManualLecture = { paper, topic ->
                                                        viewModel.startYoutubeFloatingMode(paper, topic, manual = true)
                                                    },
                                                    onSubmitReflection = { pId, pName, tId, tTitle, conf, note, revisionDays ->
                                                        viewModel.submitReflection(pId, pName, tId, tTitle, conf, note, revisionDays)
                                                    },
                                                    onOpenHistory = { showHistory = true },
                                                    tourMode = when (tourStop.takeIf { tourActive }) {
                                                        KaiTourStop.FOCUS, KaiTourStop.CHRONOGRAPH -> FocusMode.NORMAL
                                                        KaiTourStop.YOUTUBE -> FocusMode.YOUTUBE
                                                        else -> null
                                                    }
                                                )

                                                KairosTab.EXAMS -> ExamsScreen(
                                                    state = state,
                                                    contentPadding = innerPadding,
                                                    onResumeStudy = resumeStudy,
                                                    onSaveBookmark = viewModel::saveChapterBookmark,
                                                    isActive = activeTab == KairosTab.EXAMS,
                                                    requestedPlanDate = requestedPlanDate,
                                                    planOpenRequest = planOpenRequest,
                                                    onUseCurrentStudyDay = { requestedPlanDate = null },
                                                    onPlaySfx = { viewModel.playSfx(it) },
                                                    onAddExamWithSubject = { exam, subject, dateMs, hrs, syllabus, pin, colorHex, maxMarks, priority ->
                                                        viewModel.addExamWithSubject(exam, subject, dateMs, hrs, syllabus, pin, colorHex, maxMarks, priority)
                                                    },
                                                    onAddExamFromTemplate = { template, stream, dateMs, colorHex, pin, selectedSubjects ->
                                                        viewModel.addExamFromOfficialTemplate(template, stream, dateMs, colorHex, pin, selectedSubjects)
                                                    },
                                                    onQuickExamPreset = viewModel::addQuickExamPreset,
                                                    onDismissExamPreset = viewModel::dismissExamPreset,
                                                    onApplyOfficialCbseDates = { groupId -> viewModel.applyOfficialCbseDates(groupId) },
                                                    onImportExamsFromAi = { items, colorHex, pin ->
                                                        viewModel.importExamsFromAi(items, colorHex, pin)
                                                    },
                                                    onUpdateSubjectPaperDetails = { id, newName, dateMs, marks, priority, hrs, added, removed ->
                                                        viewModel.updateSubjectPaperDetails(id, newName, dateMs, marks, priority, hrs, added, removed)
                                                    },
                                                    onReorderExamGroup = { groupId, earlier ->
                                                        viewModel.reorderExamGroups(groupId, earlier)
                                                    },
                                                    onDeleteExamGroup = { groupId ->
                                                        viewModel.deleteExamGroup(groupId)
                                                    },
                                                    onRestoreExamGroup = { groupId ->
                                                        viewModel.restoreExamGroup(groupId)
                                                    },
                                                    onSetExamArchived = viewModel::setExamArchived,
                                                    onToggleTopicDone = { topic ->
                                                        viewModel.toggleTopicDone(topic)
                                                    },
                                                    onUpdatePaperRating = { paperId, rating ->
                                                        viewModel.updatePaperRating(paperId, rating)
                                                    },
                                                    onDeleteTopic = { id ->
                                                        viewModel.deleteTopic(id)
                                                    },
                                                    onDeleteSubjectPaper = { id ->
                                                        viewModel.deleteSubjectPaper(id)
                                                    },
                                                    onScheduleRevision = { topic, summary, days ->
                                                        viewModel.scheduleRevisionBlock(topic, summary, days)
                                                    },
                                                    onRescheduleRevision = viewModel::rescheduleRevision,
                                                    onSkipRevision = viewModel::skipRevision,
                                                    previewStudyPlan = viewModel::previewStudyPlan,
                                                    onAddRecommendation = viewModel::addRecommendedStudy,
                                                    onApplyReplan = viewModel::applyStudyReplan,
                                                    onUndoReplan = viewModel::undoStudyReplan,
                                                    onAddStudyPlanTask = { title, mins, paperId, date ->
                                                        viewModel.addManualStudyPlanTask(title, mins, paperId, date = date)
                                                    },
                                                    onTogglePlanTaskDone = { task ->
                                                        viewModel.toggleStudyPlanTaskCompleted(task)
                                                    },
                                                    onMovePlanTask = { id, earlier ->
                                                        viewModel.moveStudyPlanTask(id, earlier)
                                                    },
                                                    onRemovePlanTask = { id ->
                                                        viewModel.removeStudyPlanTask(id)
                                                    },
                                                    onReschedulePendingToToday = { task ->
                                                        viewModel.reschedulePendingTaskToToday(task)
                                                    },
                                                    onDismissPlanTask = { id ->
                                                        viewModel.dismissStudyPlanTask(id)
                                                    },
                                                    onLogQuestionPractice = { pId, tId, c, i, s, src, notes ->
                                                        viewModel.logQuestionPractice(pId, tId, c, i, s, src, notes)
                                                    },
                                                    onDeletePracticeLog = { id ->
                                                        viewModel.deletePracticeLog(id)
                                                    },
                                                    onAddMockAttempt = { pId, tId, lbl, dIso, obt, max, neg ->
                                                        viewModel.addMockAttempt(pId, tId, lbl, dIso, obt, max, neg)
                                                    },
                                                    onDeleteMockAttempt = { id ->
                                                        viewModel.deleteMockAttempt(id)
                                                    },
                                                    onImportLocalResource = { pId, tId, uri, title ->
                                                        viewModel.importLocalResource(pId, tId, uri, title)
                                                    },
                                                    onDeleteLocalResource = { res ->
                                                        viewModel.deleteLocalResource(res)
                                                    },
                                                    onAssignLectureNoteTopic = { nId, pId, tId ->
                                                        viewModel.assignLectureNoteTopic(nId, pId, tId)
                                                    },
                                                    onDeleteLectureNote = { id ->
                                                        viewModel.deleteLectureNote(id)
                                                    },
                                                    onNotify = { message ->
                                                        viewModel.showToast(message)
                                                    },
                                                    tourPlanStop = tourStop == KaiTourStop.EXAMS
                                                )

                                                KairosTab.CALENDAR -> CalendarScreen(
                                                    state = state,
                                                    contentPadding = innerPadding,
                                                    onPlaySfx = { viewModel.playSfx(it) },
                                                    onRequestCalendarPermission = {
                                                        calendarPermLauncher.launch(
                                                            arrayOf(
                                                                Manifest.permission.READ_CALENDAR,
                                                                Manifest.permission.WRITE_CALENDAR
                                                            )
                                                        )
                                                    },
                                                    onSelectMonth = { viewModel.selectMonth(it) },
                                                    onSelectDate = { viewModel.selectDate(it) },
                                                    onAddLocalOrSyncedEvent = { title, desc, start, end, priority, calId ->
                                                        viewModel.upsertLocalCalendarEvent(title, desc, start, end, priority, calId)
                                                    },
                                                    onSetCalendarPriority = viewModel::setCalendarPriority,
                                                    onSetEventPriorityOverride = { extId, overrideId, title, desc, start, end, calId, priority ->
                                                        viewModel.setCalendarEventPriorityOverride(extId, overrideId, title, desc, start, end, calId, priority)
                                                    },
                                                    onDeleteCalendarEvent = { viewModel.deleteCalendarEvent(it) },
                                                    onDeleteLocalCalendarEvent = { viewModel.deleteLocalCalendarEvent(it) },
                                                    onToggleRevision = { viewModel.toggleRevisionCompleted(it) },
                                                    onOpenStudyPlan = { date ->
                                                        requestedPlanDate = date
                                                        planOpenRequest++
                                                        navigateToTab(KairosTab.EXAMS)
                                                    },
                                                    onSelectExamCalendar = viewModel::setExamCalendarId,
                                                    onSyncAllExamsToCalendar = viewModel::syncAllExamDatesToCalendar,
                                                    openAddEventRequest = openAddEventRequest,
                                                    onConsumeAddEventRequest = { openAddEventRequest = false },
                                                    tourCalendarStop = tourStop == KaiTourStop.CALENDAR
                                                )
                                            }
                                        }
                                    }

                                    // Smooth modal History timeline drawer layer
                                    AnimatedVisibility(
                                        visible = showHistory,
                                        enter = slideInVertically(
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)
                                        ) { it / 5 } + fadeIn(tween(260)) + scaleIn(initialScale = 0.96f, animationSpec = tween(280)),
                                        exit = slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it / 5 } +
                                            fadeOut(tween(200)) +
                                            scaleOut(targetScale = 0.96f, animationSpec = tween(220))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(colors.background.copy(alpha = 0.96f))
                                        ) {
                                            HistoryScreen(
                                                state = state,
                                                contentPadding = innerPadding,
                                                onPlaySfx = { viewModel.playSfx(it) },
                                                onBack = { showHistory = false },
                                                onDeleteNote = { id -> viewModel.deleteLectureNote(id) },
                                                onCorrectLecture = viewModel::correctLectureSegment,
                                                onAttachLecture = viewModel::attachManualLecture,
                                                onExportHistory = { historyExportLauncher.launch("kairo-study-history.json") },
                                                onRemoveLecture = viewModel::removeLectureSegment,
                                                onRemoveSession = viewModel::removeStudySession
                                            )
                                        }
                                    }
                                }
                            }

                            SwipeToast(
                                message = toast,
                                onDismiss = { viewModel.dismissToast() },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                            )

                            if (tourActive) {
                                KairoGuidedTourOverlay(
                                    voiceEnabled = state.preferences.voiceEnabled,
                                    hasCalendarPermission = state.hasCalendarPermission,
                                    origin = tourOrigin,
                                    onPlaySfx = { viewModel.playSfx(it) },
                                    onToggleVoice = { viewModel.setVoiceEnabled(it) },
                                    onRequestCalendarPermission = {
                                        calendarPermLauncher.launch(
                                            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                        )
                                    },
                                    onNavigateStop = { stop ->
                                        tourStop = stop
                                        val tab = KairosTab.entries.first { it.navTab.route == stop.route }
                                        showHistory = false
                                        if (reducedMotion) pagerState.scrollToPage(tab.ordinal)
                                        else pagerState.animateScrollToPage(tab.ordinal, animationSpec = tween(360))
                                    },
                                    onFinishTour = {
                                        tourOrigin = null
                                        viewModel.finishGuidedTour()
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            if (showSettings) {
                                SettingsOverlayV2(
                                    gearBounds = settingsGearBounds,
                                    preferences = state.preferences,
                                    hasCalendarPermission = state.hasCalendarPermission,
                                    backupPreview = backupPreview,
                                    backupInFlight = backupInFlight,
                                    onDismiss = { showSettings = false },
                                    onPlaySfx = { viewModel.playSfx(it) },
                                    onReplayTour = {
                                        showSettings = false
                                        viewModel.startGuidedTour()
                                    },
                                    onPickProfilePhoto = {
                                        pickProfilePhotoLauncher.launch(arrayOf("image/*"))
                                    },
                                    onSaveProfileDetails = { name, bio, photoPath ->
                                        viewModel.setProfileDetails(name, bio, photoPath)
                                    },
                                    onThemeMode = { viewModel.setThemeMode(it) },
                                    onDarkAccent = { viewModel.setDarkAccent(it) },
                                    onLightAccent = { viewModel.setLightAccent(it) },
                                    onCutoffTime = { h, m -> viewModel.setCutoffTime(h, m) },
                                    onFocusCycle = { f, r -> viewModel.setFocusCycle(f, r) },
                                    onNormalStopwatch = { viewModel.setNormalStopwatch(it) },
                                    onWaitPromptMinutes = { viewModel.setWaitPromptMinutes(it) },
                                    onGoals = { d, w -> viewModel.setGoals(d, w) },
                                    onSfxEnabled = { viewModel.setSfxEnabled(it) },
                                    onHapticsEnabled = { viewModel.setHapticsEnabled(it) },
                                    onVoiceEnabled = { viewModel.setVoiceEnabled(it) },
                                    onKaiVoicePack = { viewModel.setKaiVoicePack(it) },
                                    onKaiReactionsEnabled = { viewModel.setKaiReactionsEnabled(it) },
                                    onKaiAutoAppearEnabled = { viewModel.setKaiAutoAppearEnabled(it) },
                                    onSubtitlesEnabled = { viewModel.setSubtitlesEnabled(it) },
                                    onShowContinueStudyingHome = { viewModel.setShowContinueStudyingHome(it) },
                                    onExamRemindersEnabled = { viewModel.setExamRemindersEnabled(it) },
                                    onRevisionRemindersEnabled = { viewModel.setRevisionRemindersEnabled(it) },
                                    onInactivityReminderEnabled = { viewModel.setInactivityReminderEnabled(it) },
                                    onCalendarPreferences = { defPrio, twoWay ->
                                        viewModel.setCalendarPreferences(defPrio, twoWay)
                                    },
                                    writableCalendars = state.writableCalendars,
                                    onSetCalendarPriority = viewModel::setCalendarPriority,
                                    onSelectExamCalendar = viewModel::setExamCalendarId,
                                    onSyncAllExamsToCalendar = viewModel::syncAllExamDatesToCalendar,
                                    onRequestCalendarPermission = {
                                        calendarPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.READ_CALENDAR,
                                                Manifest.permission.WRITE_CALENDAR
                                            )
                                        )
                                    },
                                    onTriggerCreateBackup = {
                                        val stamp = java.time.LocalDate.now().toString().replace("-", "")
                                        createBackupLauncher.launch("kairos_backup_$stamp.kairos")
                                    },
                                    onTriggerRestoreBackup = {
                                        restoreBackupLauncher.launch(arrayOf("*/*"))
                                    },
                                    onPickAutoBackupDestination = {
                                        autoBackupDestLauncher.launch("kairo-auto-backup.kairos")
                                    },
                                    onAutoBackupFrequency = viewModel::setAutoBackupFrequency,
                                    onRunAutoBackupNow = viewModel::runAutoBackupNow,
                                    onConfirmRestoreBackup = { viewModel.confirmRestoreFromPreview() },
                                    onCancelRestorePreview = { viewModel.cancelBackupPreview() }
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
    }

    override fun onResume() {
        super.onResume()
        com.kairos.app.platform.AppUpdater.consumePendingCleanup(this)
        viewModel.refreshPermissionState()
        viewModel.recordForegroundOpen()
        viewModel.ensureStudyReminderScheduled()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == StudyReminderScheduler.ACTION_OPEN_STUDY_METHODS) pendingStudyMethods.value = true
        val widgetAction = intent?.getStringExtra(KairosWidgetUpdater.EXTRA_WIDGET_ACTION)
        if (!widgetAction.isNullOrBlank()) {
            val date = intent.getStringExtra(KairosWidgetUpdater.EXTRA_CALENDAR_DATE)
                ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            pendingWidgetAction.value = widgetAction to date
        }
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT) ?: return
            val url = StudyContinuity.sharedResourceUrl(sharedText) ?: return
            val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.take(240)
                ?.takeIf { it.isNotBlank() } ?: android.net.Uri.parse(url).host.orEmpty()
            val store = com.kairos.app.focus.LectureThumbnailStore
            val videoId = store.youtubeVideoId(url)
            val lecture = viewModel.focusCoordinator.state.value.currentLecture
            if (lecture == null || videoId == null) {
                pendingBookmark.value = title to url
                return
            }
            android.app.AlertDialog.Builder(this)
                .setTitle("Link this lecture?")
                .setMessage(lecture.title)
                .setNeutralButton("Save in chapter") { _, _ -> pendingBookmark.value = title to url }
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Link") { _, _ ->
                    lifecycleScope.launch {
                        val matches = viewModel.focusCoordinator.state.value.currentLecture?.lectureKey == lecture.lectureKey
                        val saved = matches && store.associateLink(this@MainActivity, lecture.lectureKey, videoId)
                        viewModel.showToast(if (saved) "Lecture link saved" else "Could not match this link to the active lecture")
                    }
                }
                .show()
        }
    }
}
