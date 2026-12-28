package com.kairos.app.focus

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.kairos.app.domain.StudyBreak
import com.kairos.app.domain.StudyContinuity
import java.time.ZoneId
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.KairosDao
import com.kairos.app.data.local.LectureNoteEntity
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.data.preferences.UserPreferencesRepository
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.domain.RevisionReadiness
import com.kairos.app.widget.KairosWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface FocusHapticEvent {
    data object BlockCompleteRestStart : FocusHapticEvent
    data object StarterComplete : FocusHapticEvent
    data object RestComplete : FocusHapticEvent
    data object StillStudyingCheckIn : FocusHapticEvent
    data object NoteSaved : FocusHapticEvent
}

/**
 * Single source of truth for Kairos Focus Engine (both Normal Mode and YouTube Floating Mode).
 * Uses monotonic elapsedRealtime clocks to prevent drift across sleep/backgrounding.
 */
class FocusCoordinator(
    private val context: Context,
    private val dao: KairosDao,
    private val prefsRepo: UserPreferencesRepository
) {
    private val sessionWrites = Mutex()
    private var writeGeneration = 0
    private var finishing = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(FocusRuntimeState())
    val state: StateFlow<FocusRuntimeState> = _state.asStateFlow()

    private val _haptics = MutableSharedFlow<FocusHapticEvent>(extraBufferCapacity = 8)
    val haptics: SharedFlow<FocusHapticEvent> = _haptics.asSharedFlow()

    private var tickerJob: Job? = null
    private var mediaJob: Job? = null
    private var mediaRescanJob: Job? = null

    private var currentPrefs: UserPreferences = UserPreferences()
    private var sessionWallStart = 0L
    private var sessionMonotonicStart = 0L
    private var sessionZone = ZoneId.systemDefault()
    private var sessionCutoffHour = 4
    private var sessionCutoffMinute = 0
    private val sessionBreaks = mutableListOf<StudyBreak>()
    private var breakSince: Long? = null

    private fun sessionNow(elapsed: Long = SystemClock.elapsedRealtime()): Long =
        sessionWallStart + (elapsed - sessionMonotonicStart).coerceAtLeast(0L)

    private fun activeBreak(endMs: Long): StudyBreak? =
        breakSince?.takeIf { endMs > it }?.let { StudyBreak(it, endMs) }

    private fun closeBreak(endMs: Long) {
        activeBreak(endMs)?.let(sessionBreaks::add)
        breakSince = null
    }

    private var lastTickElapsedMs: Long = 0L
    private var lastDraftPersistElapsedMs: Long = 0L
    private var youtubePausedSinceElapsedMs: Long? = null
    private var activeSegmentStartedEpochMs: Long = 0L
    private var activeSegmentWatchedMs: Long = 0L
    private var segmentStartPositionMs: Long? = null
    private var playbackAnchor: YoutubeMediaSnapshot? = null
    private var activeSegmentId: String? = null
    private var activeSegmentInfo: ActiveLectureInfo? = null
    private var currentJourney = mutableListOf<LectureJourneyItem>()
    private var pendingReflectionSessionId: String? = null

    init {
        scope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                currentPrefs = prefs
            }
        }
    }

    fun startSession(
        mode: FocusMode,
        useStopwatch: Boolean,
        subjectPaperId: String?,
        subjectName: String,
        topicId: String?,
        topicTitle: String?,
        overrideMinutes: Int? = null,
        captureLecture: Boolean = true,
        studyMethod: StudyMethod = StudyMethod.CUSTOM
    ) {
        if (_state.value.phase != FocusPhase.IDLE) return
        val nowEpoch = System.currentTimeMillis()
        sessionWallStart = nowEpoch
        sessionMonotonicStart = SystemClock.elapsedRealtime()
        sessionZone = ZoneId.systemDefault()
        sessionCutoffHour = currentPrefs.studyDayCutoffHour
        sessionCutoffMinute = currentPrefs.studyDayCutoffMinute
        sessionBreaks.clear()
        breakSince = null
        val sessionId = UUID.randomUUID().toString()
        val method = if (mode == FocusMode.NORMAL) studyMethod else StudyMethod.CUSTOM
        val targetMins = (method.focusMinutes ?: overrideMinutes ?: currentPrefs.defaultFocusMinutes).coerceIn(0, 180)
        val effectiveStopwatch = method == StudyMethod.CUSTOM &&
            (useStopwatch || (mode == FocusMode.NORMAL && targetMins == 0))
        val focusMs = targetMins * 60_000L
        val restMs = (method.breakMinutes ?: currentPrefs.defaultRestMinutes) * 60_000L

        currentJourney.clear()
        activeSegmentInfo = null
        playbackAnchor = null
        segmentStartPositionMs = null
        activeSegmentWatchedMs = 0L
        activeSegmentStartedEpochMs = 0L
        youtubePausedSinceElapsedMs = null
        pendingReflectionSessionId = null
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        lastDraftPersistElapsedMs = lastTickElapsedMs

        val automaticLecture = mode == FocusMode.YOUTUBE && captureLecture
        MediaSessionBridge.setCapture(automaticLecture)
        val initialPhase = if (automaticLecture) {
            FocusPhase.ARMED_WAIT_LECTURE
        } else {
            FocusPhase.FOCUSING
        }

        _state.value = FocusRuntimeState(
            sessionId = sessionId,
            phase = initialPhase,
            mode = mode,
            manualLecture = mode == FocusMode.YOUTUBE && !automaticLecture,
            useStopwatch = effectiveStopwatch,
            studyMethod = method,
            subjectPaperId = subjectPaperId,
            subjectName = subjectName.ifBlank { "General Study" },
            topicId = topicId,
            topicTitle = topicTitle,
            sessionStartedAtMs = nowEpoch,
            activeStudyMs = 0L,
            blockElapsedMs = 0L,
            targetBlockMs = focusMs,
            extensionsUsedMin = 0,
            restRemainingMs = restMs,
            totalRestMs = 0L,
            waitRemainingMs = 0L,
            currentLecture = null,
            lectureJourney = emptyList(),
            capturedNotesCount = 0
        )

        startForegroundService()
        startTicker()
        if (automaticLecture) {
            MediaSessionBridge.requestRescan()
            startMediaObserver()
        } else {
            mediaJob?.cancel()
            mediaRescanJob?.cancel()
        }
        KairosWidgetUpdater.refreshAll(context)
    }

    fun pauseFocus() {
        val current = _state.value
        if (current.phase == FocusPhase.FOCUSING ||
            current.phase == FocusPhase.WAITING_SOLVING ||
            current.phase == FocusPhase.YOUTUBE_PAUSED_PROMPT ||
            current.phase == FocusPhase.STILL_STUDYING_CHECKIN
        ) {
            youtubePausedSinceElapsedMs = null
            advanceClock()
            if (_state.value.phase == FocusPhase.RESTING || _state.value.phase == FocusPhase.REST_OVER ||
                _state.value.phase == FocusPhase.STARTER_COMPLETE
            ) return
            closeActiveLectureSegment(sessionNow())
            _state.update { it.copy(phase = FocusPhase.PAUSED, waitRemainingMs = 0L) }
            persistDraftSession()
            KairosWidgetUpdater.refreshAll(context)
        }
    }

    fun resumeFocus() {
        val current = _state.value
        if (finishing) return
        if (current.phase == FocusPhase.STARTER_COMPLETE) {
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            _state.update { it.copy(phase = FocusPhase.FOCUSING, useStopwatch = true) }
            KairosWidgetUpdater.refreshAll(context)
            return
        }
        if (current.phase == FocusPhase.PAUSED ||
            current.phase == FocusPhase.YOUTUBE_PAUSED_PROMPT ||
            current.phase == FocusPhase.STILL_STUDYING_CHECKIN ||
            current.phase == FocusPhase.WAITING_SOLVING
        ) {
            lastTickElapsedMs = SystemClock.elapsedRealtime()
            youtubePausedSinceElapsedMs = null
            _state.update { it.copy(phase = FocusPhase.FOCUSING, waitRemainingMs = 0L) }
            if (current.mode == FocusMode.YOUTUBE) {
                MediaSessionBridge.resumeYoutube()
            }
            KairosWidgetUpdater.refreshAll(context)
        }
    }

    /**
     * When the student pauses YouTube to solve a problem on paper: keeps active study timer
     * counting during a configurable 5 or 10 minute solving window before gentle check-in.
     */
    fun enterSolvingWaitMode(minutes: Int = currentPrefs.waitPromptMinutes) {
        val current = _state.value
        if (current.sessionId == null) return
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        youtubePausedSinceElapsedMs = null
        _state.update {
            it.copy(
                phase = FocusPhase.WAITING_SOLVING,
                waitRemainingMs = minutes.coerceIn(1, 15) * 60_000L,
                checkInAutoPauseInSec = 60
            )
        }
    }

    fun addTimePacket(minutes: Int) {
        val current = _state.value
        if (current.sessionId == null || !current.canAddTimePacket) return
        val allowed = (10 - current.extensionsUsedMin).coerceAtLeast(0)
        val deltaMin = minutes.coerceIn(0, allowed)
        if (deltaMin <= 0) return

        val wasResting = current.phase == FocusPhase.RESTING || current.phase == FocusPhase.REST_OVER
        if (wasResting) closeBreak(sessionNow())
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        _state.update {
            it.copy(
                phase = FocusPhase.FOCUSING,
                targetBlockMs = it.targetBlockMs + deltaMin * 60_000L,
                extensionsUsedMin = it.extensionsUsedMin + deltaMin
            )
        }
        if (wasResting && current.mode == FocusMode.YOUTUBE) {
            MediaSessionBridge.resumeYoutube()
        }
    }

    fun skipRestAndContinue() {
        val current = _state.value
        if (current.sessionId == null) return
        if (current.studyMethod == StudyMethod.FOCUS_53_17) {
            if (finishing || (current.phase != FocusPhase.RESTING && current.phase != FocusPhase.REST_OVER)) return
            advanceClock()
        }
        closeBreak(sessionNow())
        lastTickElapsedMs = SystemClock.elapsedRealtime()
        val nextFocusMs = (current.studyMethod.focusMinutes ?: currentPrefs.defaultFocusMinutes) * 60_000L
        val nextRestMs = (current.studyMethod.breakMinutes ?: currentPrefs.defaultRestMinutes) * 60_000L
        _state.update {
            it.copy(
                phase = FocusPhase.FOCUSING,
                blockElapsedMs = 0L,
                targetBlockMs = nextFocusMs,
                extensionsUsedMin = 0,
                restRemainingMs = nextRestMs
            )
        }
        if (current.mode == FocusMode.YOUTUBE) {
            MediaSessionBridge.resumeYoutube()
        }
    }

    fun addExtraRestMinutes(minutes: Int = 5) {
        if (_state.value.phase == FocusPhase.REST_OVER) breakSince = sessionNow()
        _state.update {
            if (it.phase == FocusPhase.RESTING || it.phase == FocusPhase.REST_OVER) {
                it.copy(
                    phase = FocusPhase.RESTING,
                    restRemainingMs = it.restRemainingMs + minutes * 60_000L
                )
            } else it
        }
    }

    fun saveTimestampNote(noteText: String) {
        val current = _state.value
        val lecture = current.currentLecture
        val cleanText = noteText.trim()
        if (cleanText.isBlank()) return

        scope.launch(Dispatchers.IO) {
            val deviceId = prefsRepo.ensureDeviceId()
            val entity = LectureNoteEntity(
                lectureKey = lecture?.lectureKey ?: "general|study",
                lectureTitle = lecture?.title ?: current.subjectName,
                channelName = lecture?.channelName ?: "Kairos Focus",
                subjectPaperId = current.subjectPaperId,
                timestampMs = if (lecture == null) current.activeStudyMs else lecture.positionMs.takeIf { lecture.positionKnown } ?: -1L,
                noteText = cleanText,
                deviceId = deviceId
            )
            dao.upsertLectureNote(entity)
            _state.update { it.copy(capturedNotesCount = it.capturedNotesCount + 1) }
            _haptics.tryEmit(FocusHapticEvent.NoteSaved)
        }
    }

    fun finishSessionAndOpenReflection() = finishSession(showReflection = true)

    fun finishFiveMinuteStart() {
        if (_state.value.phase == FocusPhase.STARTER_COMPLETE) finishSession(showReflection = false)
    }

    private fun finishSession(showReflection: Boolean) {
        if (finishing || _state.value.phase == FocusPhase.REFLECTION_PENDING) return
        advanceClock()
        val current = _state.value
        val sessionId = current.sessionId ?: return
        tickerJob?.cancel()
        mediaJob?.cancel()
        mediaRescanJob?.cancel()
        closeActiveLectureSegment(sessionNow())
        closeBreak(sessionNow())
        MediaSessionBridge.setCapture(false)

        if (current.phase == FocusPhase.ARMED_WAIT_LECTURE && current.activeStudyMs < 5000L) {
            pendingReflectionSessionId = null
            stopForegroundService()
            _state.value = FocusRuntimeState(
                subjectPaperId = current.subjectPaperId,
                subjectName = current.subjectName,
                topicId = current.topicId,
                topicTitle = current.topicTitle
            )
            KairosWidgetUpdater.refreshAll(context)
            return
        }

        val nowEpoch = sessionNow()
        finishing = true

        scope.launch {
            try {
                persistSessionToDb(current, nowEpoch, confidence = null, note = "")
            } finally {
                finishing = false
            }
            if (_state.value.sessionId != sessionId) return@launch
            pendingReflectionSessionId = sessionId.takeIf { showReflection }
            stopForegroundService()
            _state.value = if (showReflection) {
                current.copy(
                    phase = FocusPhase.REFLECTION_PENDING,
                    lectureJourney = currentJourney.toList()
                )
            } else FocusRuntimeState()
            KairosWidgetUpdater.refreshAll(context)
        }
    }

    fun submitReflection(
        subjectPaperId: String?,
        subjectName: String,
        topicId: String?,
        topicTitle: String?,
        confidence: ConfidenceRating?,
        note: String,
        revisionDays: Int? = null
    ) {
        if (_state.value.phase != FocusPhase.REFLECTION_PENDING) return
        val sessionId = pendingReflectionSessionId ?: _state.value.sessionId
        scope.launch {
            if (sessionId != null) sessionWrites.withLock {
                val existing = dao.getSessionById(sessionId)
                if (existing != null) {
                    val revision = if (
                        revisionDays != null && revisionDays in 1..365 && subjectPaperId != null && topicId != null && topicTitle != null
                    ) {
                        val studyDate = StudyDayCalculator.logicalDateFor(existing.endedAtMs, sessionCutoffHour, sessionZone, sessionCutoffMinute)
                        RevisionBlockEntity(
                            id = "reflection-$sessionId",
                            topicId = topicId,
                            subjectPaperId = subjectPaperId,
                            topicTitle = topicTitle,
                            scheduledAtMs = RevisionReadiness.dueTime(
                                studyDate.plusDays(revisionDays.toLong()), sessionZone, sessionCutoffHour, sessionCutoffMinute
                            ),
                            sourceSessionId = sessionId,
                            deviceId = existing.deviceId
                        )
                    } else null
                    dao.saveSessionReflection(
                        existing.copy(
                            subjectPaperId = subjectPaperId,
                            topicId = topicId,
                            reflectionConfidence = confidence,
                            reflectionNote = note.trim(),
                            updatedAtMs = System.currentTimeMillis()
                        ),
                        revision
                    )
                }
            }
            pendingReflectionSessionId = null
            _state.value = FocusRuntimeState(
                subjectPaperId = subjectPaperId,
                subjectName = subjectName.ifBlank { "General Study" },
                topicId = topicId,
                topicTitle = topicTitle
            )
            KairosWidgetUpdater.refreshAll(context)
        }
    }

    fun dismissReflectionWithoutSavingExtra() {
        pendingReflectionSessionId = null
        _state.value = FocusRuntimeState()
        KairosWidgetUpdater.refreshAll(context)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(500L)
                advanceClock()
            }
        }
    }

    private fun advanceClock() {
        val current = _state.value
        if (current.sessionId == null) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsed = (nowElapsed - lastTickElapsedMs).coerceAtLeast(0L)
        val delta = if (current.mode == FocusMode.YOUTUBE && !current.manualLecture && current.phase == FocusPhase.FOCUSING) {
            elapsed.coerceAtMost(5_000L)
        } else elapsed
        lastTickElapsedMs = nowElapsed
        if (delta > 0L) onTick(delta, nowElapsed)
    }

    private fun onTick(deltaMs: Long, nowElapsed: Long) {
        val current = _state.value
        if (current.sessionId == null) return

        // Checkpoint active study time periodically so process death cannot lose a whole block.
        if ((current.phase == FocusPhase.FOCUSING || current.phase == FocusPhase.WAITING_SOLVING) &&
            nowElapsed - lastDraftPersistElapsedMs >= 10_000L
        ) {
            lastDraftPersistElapsedMs = nowElapsed
            persistDraftSession()
        }

        when (current.phase) {
            FocusPhase.FOCUSING -> {
                val observedDelta = if (
                    current.mode == FocusMode.YOUTUBE && !current.manualLecture && activeSegmentInfo?.isPlaying != true
                ) 0L else deltaMs
                val activeDelta = if (current.useStopwatch) observedDelta else
                    minOf(observedDelta, current.blockRemainingMs)
                val newActive = current.activeStudyMs + activeDelta
                val newBlock = current.blockElapsedMs + activeDelta
                val updatedLecture = current.currentLecture
                if (activeSegmentInfo?.isPlaying == true) activeSegmentWatchedMs += activeDelta

                // Check YouTube 3-second pause debounce
                val pausedSince = youtubePausedSinceElapsedMs
                if (current.mode == FocusMode.YOUTUBE &&
                    pausedSince != null &&
                    (nowElapsed - pausedSince) >= 3000L
                ) {
                    youtubePausedSinceElapsedMs = null
                    _state.update {
                        it.copy(
                            phase = FocusPhase.YOUTUBE_PAUSED_PROMPT,
                            activeStudyMs = newActive,
                            blockElapsedMs = newBlock,
                            currentLecture = updatedLecture
                        )
                    }
                    return
                }

                // Check block completion (when not open-ended stopwatch)
                if (!current.useStopwatch && newBlock >= current.targetBlockMs) {
                    if (current.studyMethod == StudyMethod.FIVE_MINUTE_START) {
                        _state.update {
                            it.copy(
                                phase = FocusPhase.STARTER_COMPLETE,
                                activeStudyMs = newActive,
                                blockElapsedMs = current.targetBlockMs
                            )
                        }
                        _haptics.tryEmit(FocusHapticEvent.StarterComplete)
                        persistDraftSession()
                        KairosWidgetUpdater.refreshAll(context)
                        return
                    }
                    if (current.mode == FocusMode.YOUTUBE) {
                        MediaSessionBridge.pauseYoutube()
                    }
                    closeActiveLectureSegment(sessionNow(nowElapsed))
                    val restMs = (current.studyMethod.breakMinutes ?: currentPrefs.defaultRestMinutes) * 60_000L
                    val elapsedRestMs = if (current.studyMethod == StudyMethod.FOCUS_53_17) observedDelta - activeDelta else 0L
                    breakSince = sessionNow(nowElapsed) - elapsedRestMs
                    if (elapsedRestMs < restMs) _haptics.tryEmit(FocusHapticEvent.BlockCompleteRestStart)
                    _state.update {
                        it.copy(
                            phase = FocusPhase.RESTING,
                            activeStudyMs = newActive,
                            blockElapsedMs = current.targetBlockMs,
                            restRemainingMs = restMs,
                            currentLecture = updatedLecture
                        )
                    }
                    if (elapsedRestMs > 0L) onTick(elapsedRestMs, nowElapsed)
                    persistDraftSession()
                    KairosWidgetUpdater.refreshAll(context)
                } else {
                    _state.update {
                        it.copy(
                            activeStudyMs = newActive,
                            blockElapsedMs = newBlock,
                            currentLecture = updatedLecture
                        )
                    }
                }
            }

            FocusPhase.WAITING_SOLVING -> {
                val activeDelta = minOf(deltaMs, current.waitRemainingMs)
                val newActive = current.activeStudyMs + activeDelta
                val newBlock = current.blockElapsedMs + activeDelta
                val newWait = (current.waitRemainingMs - deltaMs).coerceAtLeast(0L)
                if (newWait == 0L) {
                    _haptics.tryEmit(FocusHapticEvent.StillStudyingCheckIn)
                    _state.update {
                        it.copy(
                            phase = FocusPhase.STILL_STUDYING_CHECKIN,
                            activeStudyMs = newActive,
                            blockElapsedMs = newBlock,
                            waitRemainingMs = 60_000L,
                            checkInAutoPauseInSec = 60
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            activeStudyMs = newActive,
                            blockElapsedMs = newBlock,
                            waitRemainingMs = newWait
                        )
                    }
                }
            }

            FocusPhase.STILL_STUDYING_CHECKIN -> {
                val newCheckInMs = (current.waitRemainingMs - deltaMs).coerceAtLeast(0L)
                val remainingSec = ((newCheckInMs + 999L) / 1000L).toInt()
                if (newCheckInMs <= 0L) {
                    pauseFocus()
                } else {
                    _state.update {
                        it.copy(
                            waitRemainingMs = newCheckInMs,
                            checkInAutoPauseInSec = remainingSec
                        )
                    }
                }
            }

            FocusPhase.RESTING -> {
                val newRestRemaining = (current.restRemainingMs - deltaMs).coerceAtLeast(0L)
                val newTotalRest = current.totalRestMs + minOf(deltaMs, current.restRemainingMs)
                if (newRestRemaining == 0L) {
                    closeBreak(sessionNow(nowElapsed) - (deltaMs - current.restRemainingMs).coerceAtLeast(0L))
                    _haptics.tryEmit(FocusHapticEvent.RestComplete)
                    _state.update {
                        it.copy(
                            phase = FocusPhase.REST_OVER,
                            restRemainingMs = 0L,
                            totalRestMs = newTotalRest
                        )
                    }
                } else {
                    _state.update {
                        it.copy(
                            restRemainingMs = newRestRemaining,
                            totalRestMs = newTotalRest
                        )
                    }
                }
            }

            else -> Unit
        }
    }

    private fun startMediaObserver() {
        mediaJob?.cancel()
        mediaRescanJob?.cancel()
        mediaRescanJob = scope.launch {
            while (isActive) {
                MediaSessionBridge.publish(KairosMediaListenerService.pollSnapshotDirectly(context))
                delay(1500L)
            }
        }
        mediaJob = scope.launch {
            MediaSessionBridge.snapshot.collect { snap ->
                if (!MediaSessionBridge.captureEnabled) return@collect
                advanceClock()
                val current = _state.value
                if (current.sessionId == null || current.mode != FocusMode.YOUTUBE) return@collect
                val nowEpoch = sessionNow()
                if (snap == null) {
                    val hadSegment = activeSegmentInfo != null
                    closeActiveLectureSegment(nowEpoch)
                    if (hadSegment) persistDraftSession()
                    if (current.phase == FocusPhase.FOCUSING && youtubePausedSinceElapsedMs == null) {
                        youtubePausedSinceElapsedMs = SystemClock.elapsedRealtime()
                    }
                    _state.update { it.copy(currentLecture = null, lectureJourney = currentJourney.toList()) }
                    return@collect
                }
                val prevLecture = activeSegmentInfo

                val seek = playbackAnchor?.let {
                    it.lectureKey == snap.lectureKey && isPlaybackDiscontinuity(it, snap)
                } == true
                val tracking = snap.isPlaying && current.phase != FocusPhase.PAUSED &&
                    current.phase != FocusPhase.RESTING && current.phase != FocusPhase.REST_OVER
                if (prevLecture != null && (prevLecture.lectureKey != snap.lectureKey || !tracking || seek)) {
                    if (!seek && prevLecture.lectureKey == snap.lectureKey && snap.positionKnown) {
                        activeSegmentInfo = prevLecture.copy(positionMs = snap.positionMs, positionKnown = true)
                    }
                    closeActiveLectureSegment(nowEpoch)
                    persistDraftSession()
                }

                if (tracking && activeSegmentInfo == null) {
                    activeSegmentId = java.util.UUID.randomUUID().toString()
                    activeSegmentStartedEpochMs = nowEpoch
                    segmentStartPositionMs = snap.positionMs.takeIf { snap.positionKnown }
                }

                val updatedInfo = ActiveLectureInfo(
                    lectureKey = snap.lectureKey,
                    title = snap.title,
                    channelName = snap.channelName,
                    durationMs = snap.durationMs,
                    positionMs = snap.positionMs,
                    isPlaying = snap.isPlaying,
                    positionKnown = snap.positionKnown
                )
                val previousKnownPosition = activeSegmentInfo?.takeIf { it.positionKnown }?.positionMs
                activeSegmentInfo = if (!tracking) null else if (!updatedInfo.positionKnown && previousKnownPosition != null) {
                    updatedInfo.copy(positionMs = previousKnownPosition, positionKnown = true)
                } else updatedInfo
                playbackAnchor = snap.takeIf { tracking }

                if (snap.isPlaying) {
                    youtubePausedSinceElapsedMs = null
                    if (current.phase == FocusPhase.ARMED_WAIT_LECTURE) {
                        lastTickElapsedMs = SystemClock.elapsedRealtime()
                    }
                    // Start/resume timer when user selects & plays a lecture
                    val shouldStartOrResume = current.phase == FocusPhase.ARMED_WAIT_LECTURE ||
                        current.phase == FocusPhase.YOUTUBE_PAUSED_PROMPT ||
                        current.phase == FocusPhase.WAITING_SOLVING ||
                        current.phase == FocusPhase.STILL_STUDYING_CHECKIN
                    _state.update {
                        it.copy(
                            phase = if (shouldStartOrResume) FocusPhase.FOCUSING else it.phase,
                            sessionStartedAtMs = if (current.phase == FocusPhase.ARMED_WAIT_LECTURE) nowEpoch else it.sessionStartedAtMs,
                            currentLecture = updatedInfo,
                            lectureJourney = currentJourney.toList(),
                            waitRemainingMs = if (shouldStartOrResume) 0L else it.waitRemainingMs
                        )
                    }
                    if (current.phase == FocusPhase.ARMED_WAIT_LECTURE) {
                        KairosWidgetUpdater.refreshAll(context)
                    }
                } else {
                    // Video paused while focusing -> start 3s debounce (never interrupt ARMED_WAIT_LECTURE)
                    if (current.phase == FocusPhase.FOCUSING && youtubePausedSinceElapsedMs == null) {
                        youtubePausedSinceElapsedMs = SystemClock.elapsedRealtime()
                    }
                    _state.update {
                        it.copy(
                            currentLecture = updatedInfo,
                            lectureJourney = currentJourney.toList()
                        )
                    }
                }
            }
        }
    }

    private fun captureLectureSegment(nowEpoch: Long): LectureJourneyItem? {
        val seg = activeSegmentInfo ?: return null
        val segmentId = activeSegmentId ?: return null
        if (activeSegmentWatchedMs <= 0L) return null
        return LectureJourneyItem(
            id = segmentId,
            lectureKey = seg.lectureKey,
            title = seg.title,
            channelName = seg.channelName,
            durationMs = seg.durationMs,
            startedAtMs = activeSegmentStartedEpochMs,
            endedAtMs = nowEpoch.coerceAtLeast(activeSegmentStartedEpochMs),
            watchedMs = activeSegmentWatchedMs,
            lastPositionMs = if (seg.positionKnown) seg.positionMs else -1L,
            startPositionMs = segmentStartPositionMs
        )
    }

    private fun closeActiveLectureSegment(nowEpoch: Long) {
        captureLectureSegment(nowEpoch)?.let(currentJourney::add)
        activeSegmentId = null
        activeSegmentInfo = null
        playbackAnchor = null
        segmentStartPositionMs = null
        activeSegmentWatchedMs = 0L
        activeSegmentStartedEpochMs = 0L
    }

    private fun persistDraftSession() {
        val current = _state.value
        if (current.sessionId == null) return
        val nowEpoch = sessionNow()
        val journey = currentJourney.toList() + listOfNotNull(captureLectureSegment(nowEpoch))
        scope.launch {
            persistSessionToDb(current, nowEpoch, confidence = null, note = "", journey = journey)
        }
    }

    private suspend fun persistSessionToDb(
        snapshot: FocusRuntimeState,
        endedAtMs: Long,
        confidence: ConfidenceRating?,
        note: String,
        journey: List<LectureJourneyItem> = currentJourney.toList(),
        breaks: List<StudyBreak> = sessionBreaks.toList() + listOfNotNull(activeBreak(endedAtMs)),
        zone: ZoneId = sessionZone,
        cutoffHour: Int = sessionCutoffHour,
        cutoffMinute: Int = sessionCutoffMinute,
        generation: Int = writeGeneration
    ) = sessionWrites.withLock {
        if (generation != writeGeneration) return@withLock
        val sessionId = snapshot.sessionId ?: return@withLock
        val deviceId = prefsRepo.ensureDeviceId()
        val logicalDate = StudyDayCalculator.logicalDateFor(
            epochMs = snapshot.sessionStartedAtMs,
            cutoffHour = cutoffHour,
            zoneId = zone,
            cutoffMinute = cutoffMinute
        ).toString()

        val session = FocusSessionEntity(
                id = sessionId,
                mode = snapshot.mode,
                subjectPaperId = snapshot.subjectPaperId,
                topicId = snapshot.topicId,
                logicalDateIso = logicalDate,
                startedAtMs = snapshot.sessionStartedAtMs,
                endedAtMs = endedAtMs,
                activeStudyMs = snapshot.activeStudyMs,
                restMs = snapshot.totalRestMs,
                extensionsUsedMin = snapshot.extensionsUsedMin,
                reflectionConfidence = confidence,
                reflectionNote = note,
                studyDayCutoffMinute = cutoffMinute,
                breakTimeline = StudyContinuity.encodeBreaks(breaks),
                deviceId = deviceId
        )

        val segments = journey.map { item ->
                LectureSegmentEntity(
                    id = item.id,
                    focusSessionId = sessionId,
                    subjectPaperId = snapshot.subjectPaperId,
                    lectureKey = item.lectureKey,
                    title = item.title,
                    channelName = item.channelName,
                    durationMs = item.durationMs,
                    startedAtMs = item.startedAtMs,
                    endedAtMs = item.endedAtMs,
                    watchedMs = item.watchedMs,
                    lastPositionMs = item.lastPositionMs,
                    startPositionMs = item.startPositionMs,
                    deviceId = deviceId
                )
        }
        dao.saveSessionJourney(session, segments)
    }

    private fun startForegroundService() {
        val intent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_START
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun resetForRestore() {
        writeGeneration++
        finishing = false
        MediaSessionBridge.setCapture(false)
        sessionBreaks.clear()
        breakSince = null
        tickerJob?.cancel()
        mediaJob?.cancel()
        mediaRescanJob?.cancel()
        currentJourney.clear()
        activeSegmentInfo = null
        playbackAnchor = null
        segmentStartPositionMs = null
        activeSegmentWatchedMs = 0L
        activeSegmentStartedEpochMs = 0L
        youtubePausedSinceElapsedMs = null
        pendingReflectionSessionId = null
        _state.value = FocusRuntimeState()
        stopForegroundService()
    }

    private fun stopForegroundService() {
        val intent = Intent(context, FocusTimerService::class.java).apply {
            action = FocusTimerService.ACTION_STOP
        }
        context.startService(intent)
    }
}
