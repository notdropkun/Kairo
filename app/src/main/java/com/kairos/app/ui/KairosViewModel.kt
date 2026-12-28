package com.kairos.app.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kairos.app.AppContainer
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.backup.BackupPreview
import com.kairos.app.backup.BackupResult
import com.kairos.app.backup.KairosBackupManager
import com.kairos.app.data.calendar.SystemCalendarAccount
import com.kairos.app.data.calendar.SystemCalendarEvent
import com.kairos.app.data.local.CalendarEventOverrideEntity
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.LectureNoteEntity
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.data.local.LocalResourceEntity
import com.kairos.app.data.local.LocalResourceStore
import com.kairos.app.data.local.MockTestAttemptEntity
import com.kairos.app.data.local.QuestionPracticeLogEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.data.preferences.AmbientShaderStyle
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.data.preferences.KairoMood
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.domain.Cbse12Stream
import com.kairos.app.domain.Cbse2027Schedule
import com.kairos.app.domain.ExamTemplateId
import androidx.room.withTransaction
import com.kairos.app.domain.AdaptiveStudyPlanning
import com.kairos.app.domain.PlanMove
import com.kairos.app.domain.StudyOption
import com.kairos.app.domain.StudyPlanPreview
import com.kairos.app.domain.StudyPlanningInput
import com.kairos.app.domain.StudySlot
import kotlinx.coroutines.withContext
import com.kairos.app.domain.ChapterAnalyticsCalculator
import com.kairos.app.domain.ContinuousBlock
import com.kairos.app.domain.FocusAnalyticsCalculator
import com.kairos.app.domain.FocusAnalyticsSummary
import com.kairos.app.domain.HistoryBundle
import com.kairos.app.domain.OfficialExamTemplate
import com.kairos.app.domain.ParsedAiExamItem
import com.kairos.app.domain.StarTier
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.domain.StudyPlanEngine
import com.kairos.app.domain.StudyPlanOverview
import com.kairos.app.focus.FocusRuntimeState
import com.kairos.app.focus.KairosMediaListenerService
import com.kairos.app.focus.LectureThumbnailStore
import com.kairos.app.focus.MediaSessionBridge
import com.kairos.app.focus.StudyMethod
import com.kairos.app.notifications.StudyReminderScheduler
import com.kairos.app.widget.KairosWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

data class SubjectPaperSummary(
    val paper: SubjectPaperEntity,
    val examGroupTitle: String,
    val examColorHex: Long = 0xFF4F8CFF,
    val totalTopics: Int,
    val completedTopics: Int,
    val studiedMinutes: Long,
    val daysRemaining: Long
) {
    val syllabusProgress: Float
        get() = if (totalTopics == 0) 0f else completedTopics.toFloat() / totalTopics.toFloat()
}

data class DailyStudyAggregate(
    val logicalDate: LocalDate,
    val totalMinutes: Long,
    val starTier: StarTier
)

enum class StartupRoute {
    LOADING,
    INTRO,
    MAIN
}

object StartupRouteResolver {
    fun resolve(preferences: UserPreferences?): StartupRoute = when {
        preferences == null -> StartupRoute.LOADING
        !preferences.hasSeenIntro -> StartupRoute.INTRO
        else -> StartupRoute.MAIN
    }

    fun startupFlow(preferencesFlow: Flow<UserPreferences>): Flow<StartupRoute> =
        preferencesFlow
            .map { resolve(it) }
            .onStart { emit(StartupRoute.LOADING) }
            .distinctUntilChanged()
}

data class KairosUiState(
    val preferences: UserPreferences = UserPreferences(),
    val focusState: FocusRuntimeState = FocusRuntimeState(),
    val examGroups: List<ExamGroupEntity> = emptyList(),
    val subjectPapers: List<SubjectPaperSummary> = emptyList(),
    val topicsByPaper: Map<String, List<SyllabusTopicEntity>> = emptyMap(),
    val sessions: List<FocusSessionEntity> = emptyList(),
    val lectureSegments: List<LectureSegmentEntity> = emptyList(),
    val lectureNotes: List<LectureNoteEntity> = emptyList(),
    val revisionBlocks: List<RevisionBlockEntity> = emptyList(),
    val studyPlanTasks: List<StudyPlanTaskEntity> = emptyList(),
    val studyPlanOverview: StudyPlanOverview = StudyPlanOverview(emptyList(), emptyList(), 0, 0, 0),
    val practiceLogs: List<QuestionPracticeLogEntity> = emptyList(),
    val mockAttempts: List<MockTestAttemptEntity> = emptyList(),
    val localResources: List<LocalResourceEntity> = emptyList(),
    val calendarOverrides: List<CalendarEventOverrideEntity> = emptyList(),
    val visibleMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val calendarEvents: List<SystemCalendarEvent> = emptyList(),
    val writableCalendars: List<SystemCalendarAccount> = emptyList(),
    val hasCalendarPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasMediaListenerPermission: Boolean = false,
    val todayLogicalDate: LocalDate = LocalDate.now(),
    val todayStudyMinutes: Long = 0L,
    val weeklyStudyMinutes: Long = 0L,
    val dailyAggregates: Map<LocalDate, DailyStudyAggregate> = emptyMap(),
    val selectedDayTimelineBlocks: List<ContinuousBlock> = emptyList(),
    val focusAnalytics: FocusAnalyticsSummary = FocusAnalyticsSummary(),
    val historyBundle: HistoryBundle = HistoryBundle()
)

@HiltViewModel
class KairosViewModel @Inject constructor(
    @ApplicationContext appContext: Context,
    private val container: AppContainer
) : AndroidViewModel(appContext.applicationContext as Application) {

    private val dao = container.dao
    private val prefsRepo = container.preferencesRepository
    private val calendarRepo = container.calendarRepository
    val focusCoordinator = container.focusCoordinator

    private val visibleMonth = MutableStateFlow(YearMonth.now())
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val permissionTicker = MutableStateFlow(0)

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _backupPreview = MutableStateFlow<BackupPreview?>(null)
    val backupPreview: StateFlow<BackupPreview?> = _backupPreview.asStateFlow()

    private val _backupInFlight = MutableStateFlow(false)
    val backupInFlight: StateFlow<Boolean> = _backupInFlight.asStateFlow()
    private val planAdaptMutex = Mutex()
    private val attemptedAutoPlanKeys = HashSet<String>()

    val loadedPreferences: StateFlow<UserPreferences?> = prefsRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val startupRoute: StateFlow<StartupRoute> = StartupRouteResolver
        .startupFlow(prefsRepo.preferencesFlow)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = StartupRoute.LOADING
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val calendarEventsFlow = combine(visibleMonth, permissionTicker) { month, _ -> month }
        .flatMapLatest { month ->
            val zone = ZoneId.systemDefault()
            val startMs = month.atDay(1).minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = month.atEndOfMonth().plusDays(7).atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            calendarRepo.observeEventsInRange(startMs, endMs)
        }
        .flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writableCalendarsFlow = permissionTicker.flatMapLatest {
        flow { emit(calendarRepo.getWritableCalendars()) }
    }

    private val academicDataFlow = combine(
        dao.observeExamGroups(),
        dao.observeAllSubjectPapers(),
        dao.observeAllTopics(),
        dao.observeAllRevisionBlocks()
    ) { groups, papers, topics, revisions ->
        AcademicBundle(groups, papers, topics, revisions)
    }

    private val studyDataFlow = combine(
        dao.observeAllSessions(),
        dao.observeAllLectureSegments(),
        dao.observeAllLectureNotes()
    ) { sessions, segments, notes ->
        StudyBundle(sessions, segments, notes)
    }

    private val calendarBundleFlow = combine(
        visibleMonth,
        selectedDate,
        calendarEventsFlow,
        writableCalendarsFlow,
        permissionTicker
    ) { month, date, events, calendars, _ ->
        CalendarBundle(month, date, events, calendars)
    }

    private val chapterRecordsFlow = combine(
        dao.observeAllStudyPlanTasks(),
        dao.observeAllPracticeLogs(),
        dao.observeAllMockAttempts(),
        dao.observeAllLocalResources(),
        dao.observeAllCalendarOverrides()
    ) { planTasks, practiceLogs, mockAttempts, localResources, calendarOverrides ->
        ChapterRecordsBundle(planTasks, practiceLogs, mockAttempts, localResources, calendarOverrides)
    }

    private val derivedDomainFlow = combine(
        prefsRepo.preferencesFlow,
        academicDataFlow,
        studyDataFlow,
        chapterRecordsFlow
    ) { prefs, academic, study, chapterRecords ->
        val ctx = getApplication<Application>()
        val nowMs = System.currentTimeMillis()
        val cutoff = prefs.studyDayCutoffHour
        val cutoffMinute = prefs.studyDayCutoffMinute
        val todayLogical = StudyDayCalculator.logicalDateFor(nowMs, cutoff, cutoffMinute = cutoffMinute)

        val groupMap = academic.groups.associateBy { it.id }
        val topicsByPaper = academic.topics.groupBy { it.subjectPaperId }
        val minutesByPaper = study.sessions
            .filter { it.subjectPaperId != null }
            .groupBy { it.subjectPaperId!! }
            .mapValues { (_, list) -> list.sumOf { it.activeStudyMs } / 60_000L }

        val paperSummaries = academic.papers.map { paper ->
            val paperTopics = topicsByPaper[paper.id].orEmpty()
            val doneCount = paperTopics.count {
                it.status == TopicStatus.REVISED || it.status == TopicStatus.CONFIDENT
            }
            val group = groupMap[paper.examGroupId]
            SubjectPaperSummary(
                paper = paper,
                examGroupTitle = group?.title ?: "Exam",
                examColorHex = group?.colorHex ?: 0xFF4F8CFF,
                totalTopics = paperTopics.size,
                completedTopics = doneCount,
                studiedMinutes = minutesByPaper[paper.id] ?: 0L,
                daysRemaining = StudyDayCalculator.daysUntil(paper.examDateTimeMs, nowMs)
            )
        }

        val sessionsByDay = study.sessions.groupBy {
            val recorded = runCatching {
                if (it.logicalDateIso.isNotBlank()) LocalDate.parse(it.logicalDateIso) else null
            }.getOrNull()
            recorded ?: StudyDayCalculator.logicalDateFor(it.startedAtMs, cutoff, cutoffMinute = cutoffMinute)
        }
        val aggregates = sessionsByDay.mapValues { (date, list) ->
            val totalMin = list.sumOf { it.activeStudyMs } / 60_000L
            DailyStudyAggregate(
                logicalDate = date,
                totalMinutes = totalMin,
                starTier = StudyDayCalculator.starTierForMinutes(totalMin, prefs.dailyGoalMinutes)
            )
        }

        val todayMin = aggregates[todayLogical]?.totalMinutes ?: 0L
        val weekStart = todayLogical.minusDays(6)
        val weeklyMin = aggregates.entries
            .filter { !it.key.isBefore(weekStart) && !it.key.isAfter(todayLogical) }
            .sumOf { it.value.totalMinutes }

        val focusAnalytics = FocusAnalyticsCalculator.compute(
            sessions = study.sessions,
            subjectPapers = paperSummaries,
            todayLogicalDate = todayLogical,
            cutoffHour = cutoff,
            dailyGoalMinutes = prefs.dailyGoalMinutes,
            cutoffMinute = cutoffMinute
        )

        val historyBundle = FocusAnalyticsCalculator.buildHistoryBundle(
            sessions = study.sessions,
            segments = study.segments,
            notes = study.notes,
            subjectPapers = paperSummaries,
            cutoffHour = cutoff,
            todayLogicalDate = todayLogical,
            thumbnailPathResolver = { key -> LectureThumbnailStore.resolveExistingPath(ctx, key) },
            topicTitles = academic.topics.associate { it.id to it.title },
            cutoffMinute = cutoffMinute
        )

        val planOverview = StudyPlanEngine.buildOverview(
            todayLogicalDate = todayLogical,
            allTasks = chapterRecords.planTasks
        )

        DerivedDomainBundle(
            prefs = prefs,
            academic = academic,
            study = study,
            chapterRecords = chapterRecords,
            planOverview = planOverview,
            topicsByPaper = topicsByPaper,
            paperSummaries = paperSummaries,
            sessionsByDay = sessionsByDay,
            aggregates = aggregates,
            todayLogical = todayLogical,
            todayMin = todayMin,
            weeklyMin = weeklyMin,
            focusAnalytics = focusAnalytics,
            historyBundle = historyBundle
        )
    }
        .flowOn(Dispatchers.Default)

    init {
        viewModelScope.launch {
            derivedDomainFlow
                .map { domain ->
                    val sig = "${domain.todayLogical}:${domain.paperSummaries.size}:${domain.academic.topics.size}:${domain.academic.revisions.size}"
                    Triple(domain.todayLogical, domain.planOverview.totalCount == 0, sig)
                }
                .distinctUntilChanged()
                .collect { (todayLogical, emptyToday, sig) ->
                    if (emptyToday && attemptedAutoPlanKeys.add(sig)) {
                        ensureTodayStudyPlanAdapted(todayLogical)
                    }
                }
        }
    }

    private val cachedPermissions = permissionTicker.map {
        val ctx = getApplication<Application>()
        Triple(
            calendarRepo.hasCalendarPermission(),
            Settings.canDrawOverlays(ctx),
            KairosMediaListenerService.isEnabled(ctx)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = run {
            val ctx = getApplication<Application>()
            Triple(
                calendarRepo.hasCalendarPermission(),
                Settings.canDrawOverlays(ctx),
                KairosMediaListenerService.isEnabled(ctx)
            )
        }
    )

    val uiState: StateFlow<KairosUiState> = combine(
        derivedDomainFlow,
        focusCoordinator.state,
        calendarBundleFlow,
        cachedPermissions
    ) { domain, focus, cal, perms ->
        val selectedBlocks = domain.sessionsByDay[cal.selectedDate].orEmpty().map { s ->
            StudyDayCalculator.toContinuousBlock(
                startedAtMs = s.startedAtMs,
                endedAtMs = s.endedAtMs,
                activeStudyMs = s.activeStudyMs,
                cutoffHour = domain.prefs.studyDayCutoffHour,
                cutoffMinute = domain.prefs.studyDayCutoffMinute
            )
        }

        KairosUiState(
            preferences = domain.prefs,
            focusState = focus,
            examGroups = domain.academic.groups,
            subjectPapers = domain.paperSummaries,
            topicsByPaper = domain.topicsByPaper,
            sessions = domain.study.sessions,
            lectureSegments = domain.study.segments,
            lectureNotes = domain.study.notes,
            revisionBlocks = domain.academic.revisions,
            studyPlanTasks = domain.chapterRecords.planTasks,
            studyPlanOverview = domain.planOverview,
            practiceLogs = domain.chapterRecords.practiceLogs,
            mockAttempts = domain.chapterRecords.mockAttempts,
            localResources = domain.chapterRecords.localResources,
            calendarOverrides = domain.chapterRecords.calendarOverrides,
            visibleMonth = cal.visibleMonth,
            selectedDate = cal.selectedDate,
            calendarEvents = cal.events,
            writableCalendars = cal.writableCalendars,
            hasCalendarPermission = perms.first,
            hasOverlayPermission = perms.second,
            hasMediaListenerPermission = perms.third,
            todayLogicalDate = domain.todayLogical,
            todayStudyMinutes = domain.todayMin,
            weeklyStudyMinutes = domain.weeklyMin,
            dailyAggregates = domain.aggregates,
            selectedDayTimelineBlocks = selectedBlocks,
            focusAnalytics = domain.focusAnalytics,
            historyBundle = domain.historyBundle
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = KairosUiState()
    )

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun dismissToast() {
        _toastMessage.value = null
    }

    fun recordForegroundOpen() {
        viewModelScope.launch {
            prefsRepo.recordForegroundOpenDate(LocalDate.now().toString())
        }
    }

    fun refreshPermissionState() {
        permissionTicker.value += 1
    }

    fun selectMonth(month: YearMonth) {
        visibleMonth.value = month
    }

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    // Intro & Guided Tour
    fun completeIntro(studentName: String, focusMinutes: Int, startVoiceTour: Boolean) {
        viewModelScope.launch {
            if (studentName.isNotBlank()) prefsRepo.setStudentName(studentName)
            prefsRepo.setFocusCycle(focusMinutes, uiState.value.preferences.defaultRestMinutes)
            prefsRepo.setHasCompletedTour(!startVoiceTour)
            prefsRepo.setHasSeenIntro(true)
        }
    }

    fun startGuidedTour() {
        viewModelScope.launch {
            prefsRepo.setHasCompletedTour(false)
        }
    }

    fun finishGuidedTour() {
        viewModelScope.launch {
            prefsRepo.setHasCompletedTour(true)
        }
    }

    fun setVoiceEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setVoiceEnabled(enabled)
    }

    fun setKairoMood(mood: KairoMood) = viewModelScope.launch {
        prefsRepo.setKairoMood(mood)
    }

    fun addVaultItem(title: String, detail: String, tag: String, colorHex: Long) = viewModelScope.launch {
        prefsRepo.addVaultItem(title, detail, tag, colorHex)
        showToast("Saved to Formula & Mistake Vault")
    }

    fun removeVaultItem(id: String) = viewModelScope.launch {
        prefsRepo.removeVaultItem(id)
    }

    // Focus controls
    fun startNormalFocus(
        useStopwatch: Boolean,
        paper: SubjectPaperSummary?,
        topic: SyllabusTopicEntity?,
        overrideMinutes: Int? = null,
        studyMethod: StudyMethod = StudyMethod.CUSTOM
    ) {
        if (studyMethod == StudyMethod.CUSTOM && overrideMinutes != null && overrideMinutes > 0) {
            setFocusCycle(overrideMinutes, uiState.value.preferences.defaultRestMinutes)
        }
        val effectiveStopwatch = useStopwatch || (overrideMinutes == 0)
        focusCoordinator.startSession(
            mode = FocusMode.NORMAL,
            useStopwatch = effectiveStopwatch,
            subjectPaperId = paper?.paper?.id,
            subjectName = paper?.paper?.name ?: "General Study",
            topicId = topic?.id,
            topicTitle = topic?.title,
            overrideMinutes = overrideMinutes,
            studyMethod = studyMethod
        )
        playSfx(KairosSfxEvent.FOCUS_START)
        if (studyMethod == StudyMethod.CUSTOM) {
            showToast(if (effectiveStopwatch) "Open timer started" else "Focus block started")
        }
    }

    fun startYoutubeFloatingMode(
        paper: SubjectPaperSummary?,
        topic: SyllabusTopicEntity?,
        manual: Boolean = false
    ): Boolean {
        val ctx = getApplication<Application>()
        val hasOverlay = Settings.canDrawOverlays(ctx)
        val hasListener = KairosMediaListenerService.isEnabled(ctx)
        if (!manual && (!hasOverlay || !hasListener)) {
            showToast("Enable both permissions for automatic capture, or start a manual lecture")
            return false
        }

        focusCoordinator.startSession(
            mode = FocusMode.YOUTUBE,
            useStopwatch = false,
            subjectPaperId = paper?.paper?.id,
            subjectName = paper?.paper?.name ?: "YouTube Lecture",
            topicId = topic?.id,
            topicTitle = topic?.title,
            captureLecture = !manual
        )
        if (!manual) openYoutubeApp()
        return true
    }

    fun openYoutubeApp() {
        val ctx = getApplication<Application>()
        val pm = ctx.packageManager
        val candidates = listOfNotNull(MediaSessionBridge.lastYoutubePackage) +
            KairosMediaListenerService.KNOWN_YOUTUBE_PACKAGES

        val launchIntent = candidates.distinct().firstNotNullOfOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg)
        } ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(launchIntent) }
    }

    fun submitReflection(
        paperId: String?,
        subjectName: String,
        topicId: String?,
        topicTitle: String?,
        confidence: ConfidenceRating?,
        note: String,
        revisionDays: Int?
    ) {
        focusCoordinator.submitReflection(paperId, subjectName, topicId, topicTitle, confidence, note, revisionDays)
        showToast("Study session saved")
    }

    fun correctLectureSegment(id: String, title: String, url: String) {
        val cleanTitle = title.trim().take(240)
        if (cleanTitle.isBlank()) return
        val cleanUrl = com.kairos.app.domain.StudyContinuity.resourceUrl(url)
        if (url.isNotBlank() && cleanUrl == null) return
        if (focusCoordinator.state.value.sessionId != null) {
            showToast("Finish the current session before editing a lecture")
            return
        }
        viewModelScope.launch { dao.correctLectureSegment(id, cleanTitle, cleanUrl) }
    }

    fun attachManualLecture(sessionId: String, title: String, url: String) {
        val cleanTitle = title.trim().take(240)
        val cleanUrl = com.kairos.app.domain.StudyContinuity.resourceUrl(url)
        if (cleanTitle.isBlank() || cleanUrl == null && url.isNotBlank()) return
        if (focusCoordinator.state.value.sessionId == sessionId) {
            showToast("Finish this session before attaching a lecture")
            return
        }
        viewModelScope.launch {
            val session = dao.getSessionById(sessionId)?.takeIf { !it.isDeleted && it.mode == FocusMode.YOUTUBE }
                ?: return@launch
            dao.upsertLectureSegments(listOf(
                com.kairos.app.data.local.LectureSegmentEntity(
                    id = "manual-$sessionId",
                    focusSessionId = session.id,
                    subjectPaperId = session.subjectPaperId,
                    lectureKey = "manual:$sessionId",
                    title = cleanTitle,
                    channelName = "",
                    startedAtMs = session.startedAtMs,
                    endedAtMs = session.startedAtMs,
                    watchedMs = 0,
                    lastPositionMs = -1,
                    manualResourceUrl = cleanUrl,
                    deviceId = session.deviceId
                )
            ))
        }
    }

    fun removeLectureSegment(id: String) {
        if (focusCoordinator.state.value.sessionId != null) {
            showToast("Finish the current session before removing a lecture")
            return
        }
        viewModelScope.launch { dao.softDeleteLectureSegment(id) }
    }

    fun removeStudySession(id: String) {
        if (focusCoordinator.state.value.sessionId == id) return
        viewModelScope.launch {
            if (dao.removeStudySession(id)) showToast("Study session removed")
        }
    }

    fun deleteLectureNote(noteId: String) {
        viewModelScope.launch {
            dao.softDeleteLectureNote(noteId)
            showToast("Stamp removed")
        }
    }

    fun assignLectureNoteTopic(noteId: String, subjectPaperId: String, @Suppress("UNUSED_PARAMETER") topicId: String) {
        viewModelScope.launch {
            val current = uiState.value.lectureNotes.firstOrNull { it.id == noteId } ?: return@launch
            dao.upsertLectureNote(
                current.copy(
                    subjectPaperId = subjectPaperId,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            showToast("Attached lecture note to paper")
        }
    }

    fun playSfx(event: KairosSfxEvent) {
        container.soundEngine.play(event, sfxEnabled = uiState.value.preferences.sfxEnabled)
    }

    fun setDailyAsciiCache(dateIso: String, presetName: String) {
        viewModelScope.launch {
            prefsRepo.setDailyAsciiCache(dateIso, presetName)
        }
    }

    fun setCalendarPriority(key: String, priority: Int) {
        viewModelScope.launch {
            prefsRepo.setCalendarPriority(key, priority)
            refreshWidgets()
        }
    }

    fun setCalendarPreferences(defaultPriority: Int, twoWaySync: Boolean) {
        viewModelScope.launch {
            prefsRepo.setCalendarPreferences(defaultPriority, twoWaySync)
            refreshWidgets()
        }
    }

    fun reorderExamGroups(groupId: String, moveEarlier: Boolean) {
        viewModelScope.launch {
            val groups = uiState.value.examGroups.toMutableList()
            val idx = groups.indexOfFirst { it.id == groupId }
            if (idx < 0) return@launch
            val swapIdx = if (moveEarlier) idx - 1 else idx + 1
            if (swapIdx !in groups.indices) return@launch
            val item = groups.removeAt(idx)
            groups.add(swapIdx, item)
            val now = System.currentTimeMillis()
            groups.forEachIndexed { index, group ->
                dao.updateExamGroupOrder(group.id, index, now)
            }
            refreshWidgets()
        }
    }

    fun deleteExamGroup(groupId: String) {
        viewModelScope.launch {
            val papers = uiState.value.subjectPapers.filter { it.paper.examGroupId == groupId }.map { it.paper.id }
            if (papers.isNotEmpty()) {
                dao.softDeleteSubjectPapers(papers)
            }
            dao.softDeleteExamGroup(groupId)
            refreshWidgets()
            showToast("Exam folder removed")
        }
    }

    fun restoreExamGroup(groupId: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            dao.getAllExamGroupsRaw().firstOrNull { it.id == groupId }?.let { group ->
                dao.upsertExamGroup(group.copy(isDeleted = false, updatedAtMs = now))
            }
            val restoredPapers = dao.getAllSubjectPapersRaw()
                .filter { it.examGroupId == groupId && it.isDeleted }
                .map { it.copy(isDeleted = false, updatedAtMs = now) }
            if (restoredPapers.isNotEmpty()) {
                dao.upsertSubjectPapers(restoredPapers)
            }
            refreshWidgets()
            showToast("Exam folder restored")
        }
    }

    fun setExamArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            dao.setExamArchived(id, now.takeIf { archived }, now)
            refreshWidgets()
            showToast(if (archived) "Exam archived" else "Exam restored")
        }
    }

    fun setCalendarEventPriorityOverride(
        externalEventId: Long?,
        existingOverrideId: String?,
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        calendarId: Long?,
        priority: Int
    ) {
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val cleanPriority = priority.coerceIn(1, 3)
            val existing = existingOverrideId?.let { id ->
                uiState.value.calendarOverrides.firstOrNull { it.id == id }
            } ?: externalEventId?.let { extId ->
                uiState.value.calendarOverrides.firstOrNull { it.externalEventId == extId }
            }
            val entity = if (existing != null) {
                existing.copy(
                    priority = cleanPriority,
                    updatedAtMs = System.currentTimeMillis()
                )
            } else {
                CalendarEventOverrideEntity(
                    externalEventId = externalEventId,
                    localEventTitle = title.ifBlank { "Event" },
                    localEventDescription = description,
                    startMs = startMs,
                    endMs = endMs.coerceAtLeast(startMs + 15 * 60_000L),
                    priority = cleanPriority,
                    calendarId = calendarId,
                    isLocalOnly = externalEventId == null,
                    deviceId = deviceId
                )
            }
            dao.upsertCalendarOverride(entity)
            refreshWidgets()
        }
    }

    fun upsertLocalCalendarEvent(
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        priority: Int,
        syncToSystemCalendarId: Long?
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            var externalId: Long? = null
            if (syncToSystemCalendarId != null && calendarRepo.hasCalendarPermission()) {
                externalId = calendarRepo.insertEvent(
                    calendarId = syncToSystemCalendarId,
                    title = title.trim(),
                    description = description.trim(),
                    startMs = startMs,
                    endMs = endMs
                )
            }
            dao.upsertCalendarOverride(
                CalendarEventOverrideEntity(
                    externalEventId = externalId,
                    localEventTitle = title.trim(),
                    localEventDescription = description.trim(),
                    startMs = startMs,
                    endMs = endMs.coerceAtLeast(startMs + 15 * 60_000L),
                    priority = priority.coerceIn(1, 3),
                    calendarId = syncToSystemCalendarId,
                    isLocalOnly = externalId == null,
                    deviceId = deviceId
                )
            )
            refreshPermissionState()
            refreshWidgets()
            showToast(if (externalId != null) "Added & synced event" else "Added study event")
        }
    }

    fun deleteLocalCalendarEvent(overrideId: String) {
        viewModelScope.launch {
            dao.softDeleteCalendarOverride(overrideId)
            refreshWidgets()
            showToast("Event removed")
        }
    }

    fun importProfilePhoto(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val dir = java.io.File(ctx.filesDir, "profile_media").apply { mkdirs() }
            val outFile = java.io.File(dir, "avatar_${java.util.UUID.randomUUID()}.jpg")
            val copied = runCatching {
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                outFile.length() > 0L
            }.getOrDefault(false)
            if (copied) {
                val oldPath = uiState.value.preferences.profilePhotoPath
                if (oldPath.isNotBlank() && oldPath != outFile.absolutePath) {
                    runCatching { java.io.File(oldPath).delete() }
                }
                prefsRepo.setProfileDetails(
                    name = uiState.value.preferences.studentName,
                    bio = uiState.value.preferences.profileBio,
                    photoPath = outFile.absolutePath
                )
                showToast("Profile photo updated")
            } else {
                outFile.delete()
                showToast("Could not load selected image")
            }
        }
    }

    // Exams & Syllabus CRUD
    fun addExamWithSubject(
        examTitle: String,
        subjectName: String,
        examDateEpochMs: Long,
        targetHours: Float,
        bulkSyllabusText: String,
        pinToCalendar: Boolean,
        colorHex: Long = 0xFF4D74C8,
        maxMarks: Int = 100,
        priority: Int = 2
    ) {
        if (examTitle.isBlank() && subjectName.isBlank()) return
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val group = ExamGroupEntity(
                title = examTitle.ifBlank { subjectName }.trim(),
                colorHex = colorHex,
                deviceId = deviceId
            )
            dao.upsertExamGroup(group)

            val paper = SubjectPaperEntity(
                examGroupId = group.id,
                name = subjectName.ifBlank { examTitle }.trim(),
                examDateTimeMs = examDateEpochMs,
                targetHours = targetHours.coerceAtLeast(1f),
                maxMarks = maxMarks.coerceIn(1, 2000),
                priority = priority.coerceIn(1, 3),
                deviceId = deviceId
            )
            dao.upsertSubjectPaper(paper)

            val topicTitles = StudyDayCalculator.parseBulkSyllabus(bulkSyllabusText)
            if (topicTitles.isNotEmpty()) {
                val entities = topicTitles.mapIndexed { idx, title ->
                    SyllabusTopicEntity(
                        subjectPaperId = paper.id,
                        title = title,
                        orderIndex = idx,
                        deviceId = deviceId
                    )
                }
                dao.upsertTopics(entities)
            }

            if (pinToCalendar && calendarRepo.hasCalendarPermission()) {
                val cal = resolveTargetExamCalendar()
                if (cal != null) {
                    calendarRepo.insertEvent(
                        calendarId = cal.id,
                        title = "Exam: ${paper.name}",
                        description = "${group.title} • Added by Kairo",
                        startMs = examDateEpochMs,
                        endMs = examDateEpochMs + 3 * 3600_000L
                    )
                    refreshPermissionState()
                }
            }
            refreshWidgets()
            showToast("Added ${paper.name}")
        }
    }

    fun applyOfficialCbseDates(groupId: String) {
        viewModelScope.launch {
            if (_backupInFlight.value) return@launch
            val updatedCount = container.database.withTransaction {
                val group = dao.getAllExamGroupsRaw().firstOrNull { it.id == groupId && !it.isDeleted }
                    ?: return@withTransaction 0
                val templateId = ExamTemplateId.entries.firstOrNull { it.name == group.presetId }
                    ?: return@withTransaction 0
                val grade = Cbse2027Schedule.classNumber(templateId) ?: return@withTransaction 0
                if (group.datasetVersion != "cbse-class${grade}-2026-27-v1") return@withTransaction 0
                var count = 0
                dao.getAllSubjectPapersRaw().filter { it.examGroupId == groupId && !it.isDeleted }.forEach { paper ->
                    val date = Cbse2027Schedule.examEpochMs(templateId, paper.subjectCode) ?: return@forEach
                    dao.updateSubjectExamDateOnly(paper.id, date)
                    count++
                }
                if (count > 0) dao.updateExamGroupDatasetVersionOnly(groupId, "cbse-class${grade}-2026-27-datesheet-20261106")
                count
            }
            refreshWidgets()
            showToast("Updated $updatedCount official exam dates")
        }
    }

    private val addingQuickPresets = mutableSetOf<ExamTemplateId>()

    fun dismissExamPreset(id: ExamTemplateId) {
        viewModelScope.launch { prefsRepo.dismissExamPreset(id.name) }
    }

    fun addQuickExamPreset(id: ExamTemplateId) {
        val template = com.kairos.app.domain.ExamTemplatesCatalog.all.firstOrNull { it.id == id } ?: return
        val stream = Cbse12Stream.PCM
        val subjects = if (id == ExamTemplateId.CBSE_CLASS_12) {
            template.selectableSubjects(stream).filter { it.subjectCode in setOf("041", "042", "043") }
                .map { it.name }.toSet()
        } else null
        addExamFromOfficialTemplate(template, stream, template.defaultExamEpochMs(),
            template.defaultColorHex, false, subjects, quickPreset = true)
    }

    fun addExamFromOfficialTemplate(
        template: OfficialExamTemplate,
        cbse12Stream: Cbse12Stream,
        examDateEpochMs: Long,
        colorHex: Long,
        pinToCalendar: Boolean,
        selectedSubjectNames: Set<String>? = null,
        quickPreset: Boolean = false
    ) {
        if (quickPreset && !addingQuickPresets.add(template.id)) return
        val importJob = viewModelScope.launch {
            if (quickPreset && dao.getAllExamGroupsRaw().any { !it.isDeleted && it.presetId == template.id.name }) return@launch
            val deviceId = prefsRepo.ensureDeviceId()
            val zone = ZoneId.systemDefault()
            val streamSpecs = template.selectableSubjects(cbse12Stream)
            val chosenSpecs = if (selectedSubjectNames != null) {
                streamSpecs.filter { it.name in selectedSubjectNames }
            } else {
                streamSpecs.filter { it.isCoreDefault }
            }
            if (chosenSpecs.isEmpty()) {
                showToast("Select at least one subject")
                return@launch
            }
            val isCbse = Cbse2027Schedule.classNumber(template.id) != null

            val group = ExamGroupEntity(
                title = template.examName,
                description = template.updatedRoutine,
                colorHex = colorHex,
                presetId = template.id.name,
                datasetVersion = template.datasetVersion,
                deviceId = deviceId
            )
            dao.upsertExamGroup(group)

            val insertedPapers = mutableListOf<SubjectPaperEntity>()
            val allTopics = mutableListOf<SyllabusTopicEntity>()

            chosenSpecs.forEach { spec ->
                val paper = SubjectPaperEntity(
                    examGroupId = group.id,
                    name = spec.name,
                    examDateTimeMs = if (isCbse)
                        Cbse2027Schedule.examEpochMs(template.id, spec.subjectCode) ?: 0L
                    else examDateEpochMs,
                    targetHours = spec.targetHours,
                    subjectCode = spec.subjectCode,
                    isOptional = spec.isOptional,
                    deviceId = deviceId
                )
                dao.upsertSubjectPaper(paper)
                insertedPapers += paper

                spec.chapters.forEachIndexed { idx, chapterTitle ->
                    allTopics += SyllabusTopicEntity(
                        subjectPaperId = paper.id,
                        title = chapterTitle,
                        orderIndex = idx,
                        deviceId = deviceId
                    )
                }
            }
            if (allTopics.isNotEmpty()) {
                dao.upsertTopics(allTopics)
            }

            // Auto-create starter updated routine milestones cleanly in Kairos (+ calendar if permitted)
            (if (isCbse) emptyList() else template.starterMilestones).forEach { milestone ->
                val targetPaper = insertedPapers.getOrNull(milestone.subjectIndex) ?: insertedPapers.firstOrNull()
                if (targetPaper != null) {
                    val milestoneDate = LocalDate.now(zone).plusDays(milestone.dayOffset)
                    val scheduledMs = milestoneDate.atTime(18, 30).atZone(zone).toInstant().toEpochMilli()
                    var calEventId: Long? = null
                    if (pinToCalendar && calendarRepo.hasCalendarPermission()) {
                        val writable = resolveTargetExamCalendar()
                        if (writable != null) {
                            calEventId = calendarRepo.insertEvent(
                                calendarId = writable.id,
                                title = "Routine: ${milestone.topicTitle}",
                                description = "${template.examName} • Updated Kairos Routine",
                                startMs = scheduledMs,
                                endMs = scheduledMs + 45 * 60_000L
                            )
                        }
                    }
                    dao.upsertRevisionBlock(
                        RevisionBlockEntity(
                            topicId = "routine_${template.id.name}_${milestone.dayOffset}",
                            subjectPaperId = targetPaper.id,
                            topicTitle = milestone.topicTitle,
                            scheduledAtMs = scheduledMs,
                            calendarEventId = calEventId,
                            deviceId = deviceId
                        )
                    )
                }
            }

            if (pinToCalendar && calendarRepo.hasCalendarPermission()) {
                val cal = resolveTargetExamCalendar()
                if (cal != null) {
                    if (isCbse) {
                        // All-day planning marker uses the official civil date, without
                        // inventing paper duration. External calendar writes stay optional.
                        insertedPapers.forEach { paper ->
                            val date = Cbse2027Schedule.find(template.id, paper.subjectCode)?.date
                                ?: return@forEach
                            val start = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                            calendarRepo.insertEvent(
                                calendarId = cal.id,
                                title = "Exam: ${paper.name}",
                                description = "CBSE main theory examination (10:30 IST); check official timetable",
                                startMs = start,
                                endMs = start + 24 * 3600_000L,
                                allDay = true
                            )
                        }
                    } else {
                        calendarRepo.insertEvent(
                            calendarId = cal.id,
                            title = "Exam: ${template.examName}",
                            description = template.updatedRoutine,
                            startMs = examDateEpochMs,
                            endMs = examDateEpochMs + 3 * 3600_000L
                        )
                    }
                }
                refreshPermissionState()
            }

            refreshWidgets()
            showToast("Imported ${template.badge} • ${insertedPapers.size} subjects, ${allTopics.size} chapters")
        }
        if (quickPreset) importJob.invokeOnCompletion { addingQuickPresets.remove(template.id) }
    }

    fun addBulkTopics(subjectPaperId: String, rawText: String) {
        val titles = StudyDayCalculator.parseBulkSyllabus(rawText)
        if (titles.isEmpty()) return
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val existingCount = uiState.value.topicsByPaper[subjectPaperId]?.size ?: 0
            dao.upsertTopics(
                titles.mapIndexed { idx, t ->
                    SyllabusTopicEntity(
                        subjectPaperId = subjectPaperId,
                        title = t,
                        orderIndex = existingCount + idx,
                        deviceId = deviceId
                    )
                }
            )
            showToast("Imported ${titles.size} topic(s)")
        }
    }

    fun toggleTopicDone(topic: SyllabusTopicEntity) {
        val next = when (topic.status) {
            TopicStatus.NOT_STARTED, TopicStatus.LEARNING -> TopicStatus.REVISED
            TopicStatus.REVISED -> TopicStatus.CONFIDENT
            TopicStatus.CONFIDENT -> TopicStatus.NOT_STARTED
        }
        viewModelScope.launch { dao.updateTopicStatus(topic.id, next) }
    }

    fun updateTopicRating(topicId: String, rating: Int) {
        viewModelScope.launch { dao.updateTopicRating(topicId, rating.coerceIn(1, 5)) }
    }

    fun updatePaperRating(paperId: String, rating: Int) {
        viewModelScope.launch { dao.updatePaperRating(paperId, rating.coerceIn(1, 5)) }
    }

    fun deleteTopic(topicId: String) {
        viewModelScope.launch {
            dao.softDeleteTopic(topicId)
            showToast("Topic removed")
        }
    }

    fun deleteSubjectPaper(paperId: String) {
        viewModelScope.launch {
            dao.softDeleteSubjectPaper(paperId)
            refreshWidgets()
            showToast("Subject deleted")
        }
    }

    fun deleteSubjectPapers(paperIds: List<String>) {
        if (paperIds.isEmpty()) return
        viewModelScope.launch {
            dao.softDeleteSubjectPapers(paperIds)
            refreshWidgets()
            showToast("Deleted ${paperIds.size} exam(s)")
        }
    }

    fun updateSubjectPaperDetails(
        paperId: String,
        newName: String,
        examDateEpochMs: Long,
        maxMarks: Int,
        priority: Int,
        targetHours: Float,
        addedChaptersRaw: String,
        removedTopicIds: List<String>
    ) {
        viewModelScope.launch {
            val existing = dao.getSubjectPaperById(paperId) ?: return@launch
            val updated = existing.copy(
                name = newName.trim().ifBlank { existing.name },
                examDateTimeMs = examDateEpochMs,
                maxMarks = maxMarks.coerceIn(1, 2000),
                priority = priority.coerceIn(1, 3),
                targetHours = targetHours.coerceAtLeast(1f),
                updatedAtMs = System.currentTimeMillis()
            )
            dao.upsertSubjectPaper(updated)

            removedTopicIds.forEach { topicId ->
                dao.softDeleteTopic(topicId)
            }

            val addedTitles = StudyDayCalculator.parseBulkSyllabus(addedChaptersRaw)
            if (addedTitles.isNotEmpty()) {
                val deviceId = prefsRepo.ensureDeviceId()
                val currentCount = dao.getTopicsForPaperOnce(paperId).size
                dao.upsertTopics(
                    addedTitles.mapIndexed { idx, title ->
                        SyllabusTopicEntity(
                            subjectPaperId = paperId,
                            title = title,
                            orderIndex = currentCount + idx,
                            deviceId = deviceId
                        )
                    }
                )
            }
            refreshWidgets()
            showToast("Updated ${updated.name}")
        }
    }

    fun importExamsFromAi(
        items: List<ParsedAiExamItem>,
        colorHex: Long,
        pinToCalendar: Boolean
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val zone = ZoneId.systemDefault()
            val grouped = items.groupBy { it.examGroup }
            var totalSubjects = 0
            var totalChapters = 0

            val writableCal = if (pinToCalendar && calendarRepo.hasCalendarPermission()) {
                resolveTargetExamCalendar()
            } else null

            grouped.forEach { (groupTitle, groupItems) ->
                val group = ExamGroupEntity(
                    title = groupTitle,
                    description = "Imported via Kairos AI Importer",
                    colorHex = colorHex,
                    deviceId = deviceId
                )
                dao.upsertExamGroup(group)

                groupItems.forEach { item ->
                    val examEpochMs = item.examEpochMs(zone)
                    val paper = SubjectPaperEntity(
                        examGroupId = group.id,
                        name = item.subjectName,
                        examDateTimeMs = examEpochMs,
                        targetHours = item.targetHours.coerceAtLeast(1f),
                        maxMarks = item.maxMarks.coerceIn(1, 2000),
                        priority = item.priority.coerceIn(1, 3),
                        deviceId = deviceId
                    )
                    dao.upsertSubjectPaper(paper)
                    totalSubjects++

                    if (item.chapters.isNotEmpty()) {
                        dao.upsertTopics(
                            item.chapters.mapIndexed { idx, ch ->
                                SyllabusTopicEntity(
                                    subjectPaperId = paper.id,
                                    title = ch,
                                    orderIndex = idx,
                                    deviceId = deviceId
                                )
                            }
                        )
                        totalChapters += item.chapters.size
                    }

                    if (writableCal != null) {
                        calendarRepo.insertEvent(
                            calendarId = writableCal.id,
                            title = "Exam: ${paper.name} (${item.maxMarks}m)",
                            description = "${group.title} • Priority ${item.priority}",
                            startMs = examEpochMs,
                            endMs = examEpochMs + 3 * 3600_000L
                        )
                    }
                }
            }
            if (writableCal != null) refreshPermissionState()
            refreshWidgets()
            showToast("AI Imported $totalSubjects exam(s), $totalChapters chapters")
        }
    }

    fun scheduleRevisionBlock(topic: SyllabusTopicEntity, paper: SubjectPaperSummary, daysFromNow: Long) {
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val zone = ZoneId.systemDefault()
            val preferences = uiState.value.preferences
            val targetDate = StudyDayCalculator.logicalDateFor(
                System.currentTimeMillis(), preferences.studyDayCutoffHour, zone, preferences.studyDayCutoffMinute
            ).plusDays(daysFromNow.coerceIn(1, 365))
            val scheduledMs = com.kairos.app.domain.RevisionReadiness.dueTime(
                targetDate, zone, preferences.studyDayCutoffHour, preferences.studyDayCutoffMinute
            )

            var calEventId: Long? = null
            if (calendarRepo.hasCalendarPermission()) {
                val writable = resolveTargetExamCalendar()
                if (writable != null) {
                    calEventId = calendarRepo.insertEvent(
                        calendarId = writable.id,
                        title = "Revise: ${topic.title}",
                        description = "${paper.paper.name} revision block • Kairos",
                        startMs = scheduledMs,
                        endMs = scheduledMs + 45 * 60_000L
                    )
                }
            }

            dao.upsertRevisionBlock(
                RevisionBlockEntity(
                    topicId = topic.id,
                    subjectPaperId = paper.paper.id,
                    topicTitle = topic.title,
                    scheduledAtMs = scheduledMs,
                    calendarEventId = calEventId,
                    deviceId = deviceId
                )
            )
            refreshPermissionState()
            refreshWidgets()
            showToast("Revision scheduled ($targetDate)")
        }
    }

    fun toggleRevisionCompleted(block: RevisionBlockEntity) {
        viewModelScope.launch {
            dao.setRevisionCompleted(block.id, !block.isCompleted)
            refreshWidgets()
        }
    }

    fun rescheduleRevision(block: RevisionBlockEntity, daysFromNow: Long) {
        viewModelScope.launch {
            val state = uiState.value
            val due = state.todayLogicalDate.plusDays(daysFromNow.coerceIn(1, 365))
            dao.rescheduleRevision(block.id, com.kairos.app.domain.RevisionReadiness.dueTime(
                due, ZoneId.systemDefault(), state.preferences.studyDayCutoffHour, state.preferences.studyDayCutoffMinute
            ))
            refreshWidgets()
            showToast("Revision rescheduled for $due")
        }
    }

    fun skipRevision(block: RevisionBlockEntity) {
        viewModelScope.launch {
            dao.skipRevision(block.id)
            refreshWidgets()
            showToast("Revision skipped")
        }
    }

    // System Calendar Events
    fun addCalendarEvent(calendarId: Long, title: String, description: String, startMs: Long, endMs: Long) {
        if (title.isBlank()) return
        viewModelScope.launch {
            calendarRepo.insertEvent(calendarId, title.trim(), description.trim(), startMs, endMs)
            refreshPermissionState()
            refreshWidgets()
            showToast("Synced event to calendar")
        }
    }

    fun deleteCalendarEvent(eventId: Long) {
        viewModelScope.launch {
            calendarRepo.deleteEvent(eventId)
            refreshPermissionState()
            refreshWidgets()
            showToast("Event removed")
        }
    }

    // Preferences
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefsRepo.setThemeMode(mode)
        refreshWidgets()
    }
    fun setDarkAccent(accent: DarkAccent) = viewModelScope.launch {
        prefsRepo.setDarkAccent(accent)
        refreshWidgets()
    }
    fun setLightAccent(accent: LightAccent) = viewModelScope.launch {
        prefsRepo.setLightAccent(accent)
        refreshWidgets()
    }
    fun setAmbientShader(style: AmbientShaderStyle) = viewModelScope.launch { prefsRepo.setAmbientShader(style) }
    fun setRemindersBellOn(enabled: Boolean) = viewModelScope.launch { prefsRepo.setRemindersBellOn(enabled) }
    fun setStrictLockPin(pin: String) = viewModelScope.launch { prefsRepo.setStrictLockPin(pin) }
    fun setCutoffTime(hour: Int, minute: Int) = viewModelScope.launch {
        prefsRepo.setCutoffTime(hour, minute)
        refreshWidgets()
    }
    fun setCutoffHour(hour: Int) = setCutoffTime(hour, 0)
    fun setFocusCycle(focusMin: Int, restMin: Int) = viewModelScope.launch { prefsRepo.setFocusCycle(focusMin, restMin) }
    fun setNormalStopwatch(stopwatch: Boolean) = viewModelScope.launch { prefsRepo.setNormalModeStopwatch(stopwatch) }
    fun setWaitPromptMinutes(minutes: Int) = viewModelScope.launch { prefsRepo.setWaitPromptMinutes(minutes) }
    fun setGoals(dailyMin: Int, weeklyMin: Int) = viewModelScope.launch { prefsRepo.setGoals(dailyMin, weeklyMin) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }

    fun setSfxEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSfxEnabled(enabled) }
    fun setKaiReactionsEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setKaiReactionsEnabled(enabled) }
    fun setKaiAutoAppearEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setKaiAutoAppearEnabled(enabled) }
    fun setSubtitlesEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setSubtitlesEnabled(enabled) }
    fun setShowContinueStudyingHome(show: Boolean) = viewModelScope.launch { prefsRepo.setShowContinueStudyingHome(show) }
    fun setKaiVoicePack(pack: KaiVoicePack) = viewModelScope.launch { prefsRepo.setKaiVoicePack(pack) }
    fun setExamRemindersEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setExamRemindersEnabled(enabled) }
    fun setRevisionRemindersEnabled(enabled: Boolean) = viewModelScope.launch {
        prefsRepo.setRevisionRemindersEnabled(enabled)
        if (!enabled) com.kairos.app.notifications.KairosReminderScheduler.cancelRevisionNotification(getApplication())
    }
    fun setInactivityReminderEnabled(enabled: Boolean) = viewModelScope.launch { prefsRepo.setInactivityReminderEnabled(enabled) }

    fun setStudyReminderTime(time: LocalTime?) = viewModelScope.launch {
        prefsRepo.setStudyReminderTime(time)
        StudyReminderScheduler.reschedule(getApplication(), prefsRepo)
    }

    fun ensureStudyReminderScheduled() = viewModelScope.launch {
        StudyReminderScheduler.reschedule(getApplication(), prefsRepo, onlyIfMissing = true)
    }
    fun setExamCalendarId(calendarId: Long) = viewModelScope.launch {
        prefsRepo.setExamCalendarId(calendarId)
        refreshWidgets()
    }
    fun setAutoBackupDestination(uri: String) = viewModelScope.launch {
        prefsRepo.setAutoBackupDestination(uri)
        showToast("Auto-backup destination saved")
    }
    fun setAutoBackupFrequency(freq: com.kairos.app.data.preferences.AutoBackupFrequency) = viewModelScope.launch {
        prefsRepo.setAutoBackupFrequency(freq)
        if (freq != com.kairos.app.data.preferences.AutoBackupFrequency.OFF) {
            com.kairos.app.notifications.KairosReminderScheduler.scheduleDailyCheck(getApplication())
        }
    }
    fun runAutoBackupNow() = viewModelScope.launch {
        val status = com.kairos.app.notifications.KairosReminderScheduler.runAutoBackupIfDue(
            getApplication(), force = true
        )
        showToast(status)
    }

    private suspend fun resolveTargetExamCalendar(): com.kairos.app.data.calendar.SystemCalendarAccount? {
        val writable = calendarRepo.getWritableCalendars().filter { it.isWritable }
        if (writable.isEmpty()) return null
        if (writable.size == 1) return writable.first()
        val prefs = loadedPreferences.value ?: uiState.value.preferences
        if (prefs.examCalendarId > 0L) {
            writable.firstOrNull { it.id == prefs.examCalendarId }?.let { return it }
        }
        return writable.maxWithOrNull(
            compareBy<com.kairos.app.data.calendar.SystemCalendarAccount> {
                prefs.calendarPriorities[it.priorityKey] ?: prefs.calendarPriorityDefault
            }.thenBy { it.displayName }
        ) ?: writable.first()
    }

    fun syncAllExamDatesToCalendar() = viewModelScope.launch {
        if (!calendarRepo.hasCalendarPermission()) {
            showToast("Grant Calendar permission first")
            return@launch
        }
        val cal = resolveTargetExamCalendar()
        if (cal == null) {
            showToast("No writable calendar found on this device")
            return@launch
        }
        val zone = ZoneId.systemDefault()
        val nowDate = LocalDate.now(zone)
        val rangeStartMs = nowDate.minusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val rangeEndMs = nowDate.plusMonths(24).atStartOfDay(zone).toInstant().toEpochMilli()
        val existingEvents = calendarRepo.queryEventsInRange(rangeStartMs, rangeEndMs)
        val existingKeys = existingEvents.map { ev ->
            "${ev.title.trim().lowercase()}|${ev.startDateIn(zone)}"
        }.toMutableSet()

        val activeGroupIds = dao.getAllExamGroupsRaw()
            .filter { !it.isDeleted && it.archivedAtMs == null }
            .associateBy { it.id }
        val papers = dao.getAllSubjectPapersRaw()
            .filter { !it.isDeleted && it.examGroupId in activeGroupIds && it.examDateTimeMs > 0L }
        var added = 0
        papers.forEach { paper ->
            val groupTitle = activeGroupIds[paper.examGroupId]?.title.orEmpty()
            val title = "Exam: ${paper.name}"
            val examDate = java.time.Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zone).toLocalDate()
            val key = "${title.trim().lowercase()}|$examDate"
            if (key in existingKeys) return@forEach
            val isDateOnly = java.time.Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zone).toLocalTime() == java.time.LocalTime.MIDNIGHT
            val start = if (isDateOnly) examDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() else paper.examDateTimeMs
            val end = if (isDateOnly) start + 24 * 3600_000L else start + 3 * 3600_000L
            val inserted = calendarRepo.insertEvent(
                calendarId = cal.id,
                title = title,
                description = "$groupTitle • Synced from Kairo",
                startMs = start,
                endMs = end,
                allDay = isDateOnly
            )
            if (inserted != null) {
                existingKeys.add(key)
                added++
            }
        }
        refreshPermissionState()
        refreshWidgets()
        showToast(if (added == 0) "All exam dates already in ${cal.displayName}" else "Synced $added exam date(s) to ${cal.displayName}")
    }
    fun setProfileDetails(name: String, bio: String, photoPath: String) = viewModelScope.launch {
        prefsRepo.setProfileDetails(name, bio, photoPath)
    }

    private suspend fun ensureTodayStudyPlanAdapted(todayLogical: LocalDate) {
        planAdaptMutex.withLock {
            if (_backupInFlight.value) return
            val prefs = loadedPreferences.value ?: uiState.value.preferences
            val zone = ZoneId.systemDefault()
            val dailyBudget = (prefs.defaultFocusMinutes.coerceAtLeast(30) * 2).coerceIn(60, 120)
            val deviceId = prefsRepo.ensureDeviceId()
            container.database.withTransaction {
                if (_backupInFlight.value) return@withTransaction
                val allTasks = dao.getAllStudyPlanTasksRaw()
                val activeGroupIds = dao.getAllExamGroupsRaw()
                    .filter { !it.isDeleted && it.archivedAtMs == null }
                    .map { it.id }
                    .toSet()
                val papers = dao.getAllSubjectPapersRaw()
                    .filter { !it.isDeleted && it.examGroupId in activeGroupIds }
                val topicsByPaper = dao.getAllTopicsRaw()
                    .filter { !it.isDeleted }
                    .groupBy { it.subjectPaperId }
                val revisions = dao.getAllRevisionBlocksRaw().filter { !it.isDeleted }
                val sessions = dao.getAllSessionsRaw().filter { !it.isDeleted }
                val updates = StudyPlanEngine.adaptAndPopulateTodayPlan(
                    todayLogicalDate = todayLogical,
                    existingTasks = allTasks,
                    papers = papers,
                    topicsByPaper = topicsByPaper,
                    revisionBlocks = revisions,
                    sessions = sessions,
                    dailyBudgetMinutes = dailyBudget,
                    zoneId = zone,
                    deviceId = deviceId
                )
                if (updates.isNotEmpty()) {
                    dao.upsertStudyPlanTasks(updates)
                }
            }
        }
    }

    // Study Plan & Embedded Pending Tasks
    suspend fun resolveWidgetResume(): com.kairos.app.domain.StudyFocusTarget? {
        val last = com.kairos.app.domain.StudyContinuity.lastSession(
            dao.getAllSessionsRaw(), focusCoordinator.state.value.sessionId
        ) ?: return null
        if (last.logicalDateIso < uiState.value.todayLogicalDate.minusDays(6).toString()) return null
        val paper = last.subjectPaperId?.let { dao.getSubjectPaperById(it) }?.takeUnless { it.isDeleted }
        val topic = paper?.let { dao.getTopicsForPaperOnce(it.id) }?.firstOrNull { it.id == last.topicId }
        return com.kairos.app.domain.StudyFocusTarget(last.mode, paper?.id, topic?.id)
    }

    private suspend fun planningInput(): Pair<StudyPlanningInput, Boolean> {
        val state = uiState.value
        val prefs = state.preferences
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val cutoff = java.time.LocalTime.of(prefs.studyDayCutoffHour, prefs.studyDayCutoffMinute)
        val day = StudyDayCalculator.logicalDateFor(now, cutoff.hour, zone, cutoff.minute)
        val permitted = calendarRepo.hasCalendarPermission()
        val events = if (permitted) calendarRepo.queryEventsInRange(
            day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            day.plusDays(9).atStartOfDay(zone).toInstant().toEpochMilli()
        ) else emptyList()
        val blocks = events.map {
            if (it.allDay) StudySlot(it.startDateIn(zone).atStartOfDay(zone).toInstant().toEpochMilli(),
                it.endDateInclusiveIn(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
            else StudySlot(it.startMs, it.endMs)
        } + dao.getAllCalendarOverridesRaw().filter { !it.isDeleted && it.externalEventId == null }
            .map { StudySlot(it.startMs, it.endMs) }
        val activeGroupIds = dao.getAllExamGroupsRaw().filter { !it.isDeleted && it.archivedAtMs == null }.map { it.id }.toSet()
        val papers = dao.getAllSubjectPapersRaw().filter { !it.isDeleted && it.examGroupId in activeGroupIds }
        val revisions = dao.getAllRevisionBlocksRaw()
        val revisionSlots = revisions.filter { !it.isDeleted && !it.isCompleted && it.scheduledAtMs > 0 }
            .map { StudySlot(it.scheduledAtMs, it.scheduledAtMs + 45 * 60_000L) }
        return StudyPlanningInput(now, day, zone, cutoff, prefs.defaultFocusMinutes, prefs.defaultRestMinutes,
            papers, dao.getAllTopicsRaw(), dao.getAllSessionsRaw(), revisions,
            dao.getAllStudyPlanTasksRaw(), (blocks + revisionSlots).filter { it.endMs > it.startMs }) to permitted
    }

    suspend fun previewStudyPlan(minutes: Int, cap: Int): StudyPlanPreview = withContext(Dispatchers.Default) {
        val (input, known) = planningInput()
        val (moves, unresolved) = AdaptiveStudyPlanning.replan(input, cap)
        StudyPlanPreview(AdaptiveStudyPlanning.recommend(input, minutes), moves, unresolved, known,
            input.tasks.any { it.replanBatch != null && !it.isDeleted })
    }

    fun applyStudyReplan(moves: List<PlanMove>, cap: Int, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val (input, _) = withContext(Dispatchers.Default) { planningInput() }
            val fresh = withContext(Dispatchers.Default) { AdaptiveStudyPlanning.replan(input, cap).first }
            val applied = moves.isNotEmpty() && fresh == moves && container.database.withTransaction {
                if (_backupInFlight.value || dao.getAllStudyPlanTasksRaw().associateBy { it.id } != input.tasks.associateBy { it.id }) {
                    return@withTransaction false
                }
                val now = System.currentTimeMillis()
                val batch = "$now:${java.util.UUID.randomUUID()}"
                dao.upsertStudyPlanTasks(moves.map { move ->
                    move.task.copy(logicalDateIso = move.date.toString(), plannedStartMs = move.slot.startMs,
                        replanBatch = batch, previousPlanDate = move.task.logicalDateIso,
                        previousPlanStartMs = move.task.plannedStartMs, updatedAtMs = now)
                })
                true
            }
            showToast(if (applied) "Study plan updated" else "The plan changed. Review the latest options.")
            onResult(applied)
        }
    }

    fun undoStudyReplan(onResult: () -> Unit) {
        viewModelScope.launch {
            val undone = container.database.withTransaction {
                if (_backupInFlight.value) return@withTransaction false
                val candidates = dao.getAllStudyPlanTasksRaw().filter { it.replanBatch != null }
                val batch = candidates.maxByOrNull { it.replanBatch.orEmpty() }?.replanBatch ?: return@withTransaction false
                val appliedAt = batch.substringBefore(':').toLongOrNull() ?: return@withTransaction false
                val tasks = candidates.filter { it.replanBatch == batch }
                if (tasks.any { it.updatedAtMs != appliedAt || it.isDeleted || it.previousPlanDate == null }) {
                    return@withTransaction false
                }
                dao.upsertStudyPlanTasks(tasks.map {
                    it.copy(logicalDateIso = requireNotNull(it.previousPlanDate), plannedStartMs = it.previousPlanStartMs,
                        replanBatch = null, previousPlanDate = null, previousPlanStartMs = null,
                        updatedAtMs = System.currentTimeMillis())
                })
                true
            }
            showToast(if (undone) "Previous study plan restored" else "This plan has newer edits")
            onResult()
        }
    }

    fun addRecommendedStudy(option: StudyOption, available: Int, onResult: () -> Unit) {
        viewModelScope.launch {
            val (input, _) = withContext(Dispatchers.Default) { planningInput() }
            val valid = AdaptiveStudyPlanning.recommend(input, available).contains(option)
            val saved = valid && container.database.withTransaction {
                val tasks = dao.getAllStudyPlanTasksRaw()
                if (_backupInFlight.value || tasks.associateBy { it.id } != input.tasks.associateBy { it.id } ||
                    tasks.any { !it.isDeleted && !it.isDismissed && it.logicalDateIso == input.today.toString() &&
                        it.title == option.title && it.topicId == option.target.topicId }
                ) return@withTransaction false
                dao.upsertStudyPlanTask(StudyPlanTaskEntity(
                    logicalDateIso = input.today.toString(), subjectPaperId = option.target.paperId,
                    topicId = option.target.topicId, title = option.title, explanation = option.reason,
                    estimatedMinutes = requireNotNull(option.target.minutes), plannedStartMs = option.slot.startMs,
                    orderIndex = 1 + (tasks.filter { it.logicalDateIso == input.today.toString() }.maxOfOrNull { it.orderIndex } ?: -1),
                    isSuggested = true
                ))
                true
            }
            showToast(if (saved) "Added to study plan" else "This option is already planned or its time has changed")
            onResult()
        }
    }

    fun addManualStudyPlanTask(
        title: String,
        estimatedMinutes: Int,
        subjectPaperId: String? = null,
        topicId: String? = null,
        date: LocalDate? = null
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            val state = uiState.value
            val planDate = date ?: state.todayLogicalDate
            val maxOrder = StudyPlanEngine.buildOverview(planDate, state.studyPlanTasks)
                .todayTasks.maxOfOrNull { it.orderIndex } ?: -1
            dao.upsertStudyPlanTask(
                StudyPlanTaskEntity(
                    logicalDateIso = planDate.toString(),
                    subjectPaperId = subjectPaperId,
                    topicId = topicId,
                    title = title.trim(),
                    estimatedMinutes = estimatedMinutes.coerceIn(5, 180),
                    orderIndex = maxOrder + 1,
                    explanation = "Added manually",
                    isSuggested = false,
                    deviceId = deviceId
                )
            )
        }
    }

    fun toggleStudyPlanTaskCompleted(task: StudyPlanTaskEntity) {
        viewModelScope.launch {
            dao.setStudyPlanTaskCompleted(task.id, !task.isCompleted)
        }
    }

    fun dismissStudyPlanTask(taskId: String) {
        viewModelScope.launch {
            dao.setStudyPlanTaskDismissed(taskId, true)
        }
    }

    fun reschedulePendingTaskToToday(task: StudyPlanTaskEntity) {
        viewModelScope.launch {
            dao.upsertStudyPlanTask(
                StudyPlanEngine.rescheduleTaskToDate(task, uiState.value.todayLogicalDate)
            )
        }
    }

    fun moveStudyPlanTask(taskId: String, moveEarlier: Boolean) {
        viewModelScope.launch {
            val tasks = uiState.value.studyPlanTasks
            val date = tasks.firstOrNull { it.id == taskId }?.logicalDateIso ?: return@launch
            val planDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return@launch
            val list = StudyPlanEngine.buildOverview(planDate, tasks).todayTasks.toMutableList()
            val idx = list.indexOfFirst { it.id == taskId }
            if (idx < 0) return@launch
            val swapIdx = if (moveEarlier) idx - 1 else idx + 1
            if (swapIdx !in list.indices) return@launch
            val item = list.removeAt(idx)
            list.add(swapIdx, item)
            val now = System.currentTimeMillis()
            dao.upsertStudyPlanTasks(
                list.mapIndexed { i, t -> t.copy(orderIndex = i, updatedAtMs = now) }
            )
        }
    }

    fun removeStudyPlanTask(taskId: String) {
        viewModelScope.launch { dao.softDeleteStudyPlanTask(taskId) }
    }

    // Chapter Question Practice Logger
    fun logQuestionPractice(
        subjectPaperId: String,
        topicId: String,
        correctCount: Int,
        incorrectCount: Int,
        skippedCount: Int,
        sourceLabel: String = "",
        notes: String = ""
    ) {
        val (c, inc, sk) = runCatching {
            ChapterAnalyticsCalculator.validatePracticeLog(correctCount, incorrectCount, skippedCount)
        }.getOrElse {
            showToast("Practice counts must be non-negative")
            return
        }
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            dao.upsertPracticeLog(
                QuestionPracticeLogEntity(
                    subjectPaperId = subjectPaperId,
                    topicId = topicId,
                    logicalDateIso = uiState.value.todayLogicalDate.toString(),
                    sourceLabel = sourceLabel.trim(),
                    correctCount = c,
                    incorrectCount = inc,
                    skippedCount = sk,
                    notes = notes.trim(),
                    deviceId = deviceId
                )
            )
            showToast("Practice logged")
        }
    }

    fun deletePracticeLog(logId: String) {
        viewModelScope.launch { dao.softDeletePracticeLog(logId) }
    }

    // Chapter Mock Test Analysis
    fun addMockAttempt(
        subjectPaperId: String,
        topicId: String,
        testLabel: String,
        testDateIso: String,
        obtainedMarks: Double,
        maxMarks: Double,
        negativeMarkingPerWrong: Double = 0.0,
        correctCount: Int? = null,
        incorrectCount: Int? = null,
        skippedCount: Int? = null,
        notes: String = ""
    ) {
        if (testLabel.isBlank() || maxMarks <= 0.0) {
            showToast("Enter test name and max marks > 0")
            return
        }
        viewModelScope.launch {
            val deviceId = prefsRepo.ensureDeviceId()
            dao.upsertMockAttempt(
                MockTestAttemptEntity(
                    subjectPaperId = subjectPaperId,
                    topicId = topicId,
                    testLabel = testLabel.trim(),
                    testDateIso = testDateIso.ifBlank { LocalDate.now().toString() },
                    obtainedMarks = obtainedMarks,
                    maxMarks = maxMarks,
                    negativeMarkingPerWrong = negativeMarkingPerWrong.coerceAtLeast(0.0),
                    correctCount = correctCount?.coerceAtLeast(0),
                    incorrectCount = incorrectCount?.coerceAtLeast(0),
                    skippedCount = skippedCount?.coerceAtLeast(0),
                    notes = notes.trim(),
                    deviceId = deviceId
                )
            )
            showToast("Mock test recorded")
        }
    }

    fun deleteMockAttempt(attemptId: String) {
        viewModelScope.launch { dao.softDeleteMockAttempt(attemptId) }
    }

    // Chapter Local Resources (SAF copy)
    fun importLocalResource(
        subjectPaperId: String,
        topicId: String,
        uri: Uri,
        customTitle: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val imported = LocalResourceStore.importFromUri(ctx, uri)
            if (imported == null) {
                showToast("Could not import selected file")
                return@launch
            }
            val deviceId = prefsRepo.ensureDeviceId()
            dao.upsertLocalResource(
                LocalResourceEntity(
                    subjectPaperId = subjectPaperId,
                    topicId = topicId,
                    title = customTitle?.trim()?.ifBlank { null } ?: imported.originalFileName,
                    mimeType = imported.mimeType,
                    relativePath = imported.relativePath,
                    originalFileName = imported.originalFileName,
                    sizeBytes = imported.sizeBytes,
                    sha256 = imported.sha256,
                    deviceId = deviceId
                )
            )
            showToast("Added ${imported.originalFileName}")
        }
    }

    fun deleteLocalResource(resource: LocalResourceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.softDeleteLocalResource(resource.id)
            if (resource.webUrl == null) LocalResourceStore.deleteFile(getApplication(), resource.relativePath)
            showToast("Resource removed")
        }
    }

    fun saveChapterBookmark(
        id: String?,
        paperId: String,
        topicId: String,
        title: String,
        url: String,
        planMinutes: Int?
    ) {
        val urlToSave = com.kairos.app.domain.StudyContinuity.resourceUrl(url) ?: return
        val titleToSave = title.trim().take(240).takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            if (dao.getSubjectPaperById(paperId)?.isDeleted != false ||
                dao.getTopicsForPaperOnce(paperId).none { it.id == topicId }
            ) {
                showToast("This chapter is no longer available")
                return@launch
            }
            val existing = if (id != null) {
                dao.getLocalResourceById(id)?.takeIf { it.webUrl != null } ?: return@launch
            } else null
            val bookmark = existing?.copy(
                subjectPaperId = paperId, topicId = topicId, title = titleToSave,
                webUrl = urlToSave, updatedAtMs = System.currentTimeMillis()
            ) ?: LocalResourceEntity(
                subjectPaperId = paperId, topicId = topicId, title = titleToSave,
                mimeType = "text/uri-list", relativePath = "", originalFileName = "",
                sizeBytes = 0, sha256 = "", webUrl = urlToSave, deviceId = prefsRepo.ensureDeviceId()
            )
            dao.upsertLocalResource(bookmark)
            if (existing == null && planMinutes != null) addManualStudyPlanTask(titleToSave, planMinutes, paperId, topicId)
            showToast("Bookmark saved")
        }
    }

    // Complete-State SAF Backup & Restore
    fun exportStudyHistory(uri: Uri) {
        viewModelScope.launch {
            val saved = runCatching { KairosBackupManager.exportStudyHistory(getApplication(), container.database, uri) }
                .getOrDefault(false)
            showToast(if (saved) "Study history exported" else "Could not export study history")
        }
    }

    fun createBackup(targetUri: Uri) {
        if (_backupInFlight.value) return
        viewModelScope.launch {
            _backupInFlight.value = true
            try {
                val res = KairosBackupManager.exportToUri(
                    context = getApplication(),
                    db = container.database,
                    prefsRepo = prefsRepo,
                    targetUri = targetUri
                )
                when (res) {
                    is BackupResult.Success -> showToast(res.message)
                    is BackupResult.Failure -> showToast(res.reason)
                }
            } finally {
                _backupInFlight.value = false
            }
        }
    }

    fun inspectBackup(sourceUri: Uri) {
        if (_backupInFlight.value) return
        viewModelScope.launch {
            _backupInFlight.value = true
            try {
                val res = KairosBackupManager.inspectBackupUri(getApplication(), sourceUri)
                res.onSuccess { preview ->
                    _backupPreview.value = preview
                }.onFailure { err ->
                    showToast("Invalid backup: ${err.message ?: "corrupt archive"}")
                }
            } finally {
                _backupInFlight.value = false
            }
        }
    }

    fun confirmRestoreFromPreview() {
        val preview = _backupPreview.value ?: return
        if (_backupInFlight.value) return
        viewModelScope.launch {
            _backupInFlight.value = true
            try {
                val res = KairosBackupManager.restoreFromPreview(
                    context = getApplication(),
                    db = container.database,
                    prefsRepo = prefsRepo,
                    preview = preview,
                    onBeforeSwap = { focusCoordinator.resetForRestore() }
                )
                _backupPreview.value = null
                when (res) {
                    is BackupResult.Success -> {
                        StudyReminderScheduler.reschedule(getApplication(), prefsRepo)
                        showToast(res.message)
                    }
                    is BackupResult.Failure -> showToast(res.reason)
                }
            } finally {
                _backupInFlight.value = false
            }
        }
    }

    fun cancelBackupPreview() {
        _backupPreview.value?.let { KairosBackupManager.discardPreview(it) }
        _backupPreview.value = null
    }

    private fun refreshWidgets() {
        KairosWidgetUpdater.refreshAll(getApplication())
    }

    private data class AcademicBundle(
        val groups: List<ExamGroupEntity>,
        val papers: List<SubjectPaperEntity>,
        val topics: List<SyllabusTopicEntity>,
        val revisions: List<RevisionBlockEntity>
    )

    private data class StudyBundle(
        val sessions: List<FocusSessionEntity>,
        val segments: List<LectureSegmentEntity>,
        val notes: List<LectureNoteEntity>
    )

    private data class CalendarBundle(
        val visibleMonth: YearMonth,
        val selectedDate: LocalDate,
        val events: List<SystemCalendarEvent>,
        val writableCalendars: List<SystemCalendarAccount>
    )

    private data class ChapterRecordsBundle(
        val planTasks: List<StudyPlanTaskEntity>,
        val practiceLogs: List<QuestionPracticeLogEntity>,
        val mockAttempts: List<MockTestAttemptEntity>,
        val localResources: List<LocalResourceEntity>,
        val calendarOverrides: List<CalendarEventOverrideEntity>
    )

    private data class DerivedDomainBundle(
        val prefs: UserPreferences,
        val academic: AcademicBundle,
        val study: StudyBundle,
        val chapterRecords: ChapterRecordsBundle,
        val planOverview: StudyPlanOverview,
        val topicsByPaper: Map<String, List<SyllabusTopicEntity>>,
        val paperSummaries: List<SubjectPaperSummary>,
        val sessionsByDay: Map<LocalDate, List<FocusSessionEntity>>,
        val aggregates: Map<LocalDate, DailyStudyAggregate>,
        val todayLogical: LocalDate,
        val todayMin: Long,
        val weeklyMin: Long,
        val focusAnalytics: FocusAnalyticsSummary,
        val historyBundle: HistoryBundle
    )
}
