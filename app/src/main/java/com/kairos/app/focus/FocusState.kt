package com.kairos.app.focus

import com.kairos.app.data.local.FocusMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FocusPhase {
    IDLE,
    ARMED_WAIT_LECTURE,
    FOCUSING,
    STARTER_COMPLETE,
    YOUTUBE_PAUSED_PROMPT,
    WAITING_SOLVING,
    STILL_STUDYING_CHECKIN,
    PAUSED,
    RESTING,
    REST_OVER,
    REFLECTION_PENDING
}

enum class StudyMethod(val focusMinutes: Int? = null, val breakMinutes: Int? = null) {
    CUSTOM,
    FIVE_MINUTE_START(focusMinutes = 5),
    FOCUS_53_17(focusMinutes = 53, breakMinutes = 17)
}

data class ActiveLectureInfo(
    val lectureKey: String,
    val title: String,
    val channelName: String,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val positionKnown: Boolean = true
)

data class LectureJourneyItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val lectureKey: String,
    val title: String,
    val channelName: String,
    val durationMs: Long,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedMs: Long,
    val lastPositionMs: Long,
    val startPositionMs: Long? = null
)

data class FocusRuntimeState(
    val sessionId: String? = null,
    val phase: FocusPhase = FocusPhase.IDLE,
    val mode: FocusMode = FocusMode.NORMAL,
    val manualLecture: Boolean = false,
    val useStopwatch: Boolean = false,
    val studyMethod: StudyMethod = StudyMethod.CUSTOM,
    val subjectPaperId: String? = null,
    val subjectName: String = "General Study",
    val topicId: String? = null,
    val topicTitle: String? = null,
    val sessionStartedAtMs: Long = 0L,
    val activeStudyMs: Long = 0L,
    val blockElapsedMs: Long = 0L,
    val targetBlockMs: Long = 45 * 60_000L,
    val extensionsUsedMin: Int = 0,
    val restRemainingMs: Long = 10 * 60_000L,
    val totalRestMs: Long = 0L,
    val waitRemainingMs: Long = 0L,
    val checkInAutoPauseInSec: Int = 60,
    val currentLecture: ActiveLectureInfo? = null,
    val lectureJourney: List<LectureJourneyItem> = emptyList(),
    val capturedNotesCount: Int = 0
) {
    val blockRemainingMs: Long
        get() = (targetBlockMs - blockElapsedMs).coerceAtLeast(0L)

    val canAddTimePacket: Boolean
        get() = studyMethod == StudyMethod.CUSTOM && !useStopwatch && extensionsUsedMin < 10

    val remainingPacketAllowanceMin: Int
        get() = (10 - extensionsUsedMin).coerceAtLeast(0)
}

data class YoutubeMediaSnapshot(
    val packageName: String,
    val title: String,
    val channelName: String,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val lectureKey: String,
    val positionKnown: Boolean,
    val playbackSpeed: Float,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val observedElapsedMs: Long = 0L
)

internal data class FallbackLectureIdentity(
    val title: String,
    val channel: String?,
    val mediaId: String?,
    val queueItemId: Long?
) {
    fun refineWith(next: FallbackLectureIdentity): FallbackLectureIdentity? {
        if (title != next.title || conflicts(channel, next.channel) ||
            conflicts(mediaId, next.mediaId) || conflicts(queueItemId, next.queueItemId)
        ) return null
        return copy(
            channel = next.channel ?: channel,
            mediaId = next.mediaId ?: mediaId,
            queueItemId = next.queueItemId ?: queueItemId
        )
    }

    private fun <T> conflicts(previous: T?, next: T?): Boolean = previous != null && next != null && previous != next
}

internal fun isPlaybackDiscontinuity(previous: YoutubeMediaSnapshot, next: YoutubeMediaSnapshot): Boolean {
    if (previous.lectureKey != next.lectureKey) return true
    if (!previous.positionKnown || !next.positionKnown || !previous.isPlaying) return false
    val elapsed = (next.observedElapsedMs - previous.observedElapsedMs).coerceAtLeast(0L)
    val expected = previous.positionMs + (elapsed * previous.playbackSpeed).toLong()
    return kotlin.math.abs(next.positionMs - expected) > 2_500L
}

object MediaSessionBridge {
    private val _snapshot = MutableStateFlow<YoutubeMediaSnapshot?>(null)
    val snapshot: StateFlow<YoutubeMediaSnapshot?> = _snapshot.asStateFlow()

    @Volatile
    var lastYoutubePackage: String? = null

    @Volatile
    var pauseAction: (() -> Unit)? = null

    @Volatile
    var resumeAction: (() -> Unit)? = null

    @Volatile
    var refreshSessionsAction: (() -> Unit)? = null

    @Volatile
    var captureEnabled: Boolean = false
        private set

    fun setCapture(enabled: Boolean) {
        captureEnabled = enabled
        if (!enabled) publish(null)
        requestRescan()
    }

    fun publish(snapshot: YoutubeMediaSnapshot?) {
        if (snapshot != null && !captureEnabled) return
        if (snapshot != null) {
            lastYoutubePackage = snapshot.packageName
        }
        _snapshot.value = snapshot
    }

    fun pauseYoutube() {
        pauseAction?.invoke()
    }

    fun resumeYoutube() {
        resumeAction?.invoke()
    }

    fun requestRescan() {
        refreshSessionsAction?.invoke()
    }
}
