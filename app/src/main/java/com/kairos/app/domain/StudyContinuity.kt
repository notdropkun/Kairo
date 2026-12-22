package com.kairos.app.domain

import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import java.net.URI
import java.time.LocalDate
import java.time.ZoneId

data class StudyBreak(val startedAtMs: Long, val endedAtMs: Long)
data class WeeklyStudyRecap(val studyMs: Long, val sessions: Int, val chapters: Int, val reviews: Int)

data class StudyFocusTarget(
    val mode: FocusMode,
    val paperId: String?,
    val topicId: String?,
    val minutes: Int? = null
)

object StudyContinuity {
    fun weeklyRecap(
        sessions: List<FocusSessionEntity>, revisions: List<RevisionBlockEntity>, end: LocalDate,
        zone: ZoneId, cutoffHour: Int, cutoffMinute: Int, activeSessionId: String?
    ): WeeklyStudyRecap {
        val first = end.minusDays(6)
        val study = sessions.filter {
            !it.isDeleted && it.id != activeSessionId && it.activeStudyMs > 0 &&
                it.logicalDateIso in first.toString()..end.toString()
        }
        val reviews = revisions.count {
            !it.isDeleted && it.isCompleted && StudyDayCalculator.logicalDateFor(
                it.completedAtMs ?: it.updatedAtMs, cutoffHour, zone, cutoffMinute
            ) in first..end
        }
        return WeeklyStudyRecap(study.sumOf { it.activeStudyMs }, study.size, study.mapNotNull { it.topicId }.toSet().size, reviews)
    }

    fun lastSession(
        sessions: List<FocusSessionEntity>,
        excludeSessionId: String? = null,
        paperId: String? = null,
        topicId: String? = null
    ): FocusSessionEntity? = sessions.asSequence()
        .filter { !it.isDeleted && it.activeStudyMs > 0 && it.id != excludeSessionId }
        .filter { paperId == null || it.subjectPaperId == paperId }
        .filter { topicId == null || it.topicId == topicId }
        .maxWithOrNull(compareBy<FocusSessionEntity> { it.endedAtMs }.thenBy { it.id })

    fun sharedResourceUrl(text: CharSequence): String? =
        Regex("""(?i)https?://[^\s<>]+""").findAll(text.take(16_384)).firstNotNullOfOrNull {
            resourceUrl(it.value)
        }

    /** Explicit resource links only. The app stores these without fetching them. */
    fun resourceUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty() || text.length > 4096) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!(uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) ||
            uri.host.isNullOrBlank() || uri.rawUserInfo != null
        ) return null
        return uri.toASCIIString()
    }

    fun encodeBreaks(intervals: List<StudyBreak>): String? = intervals.takeIf { it.isNotEmpty() }
        ?.joinToString(";") { "${it.startedAtMs},${it.endedAtMs}" }

    fun decodeBreaks(value: String?): List<StudyBreak> = value.orEmpty().split(';').mapNotNull { row ->
        val (start, end) = row.split(',', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val first = start.toLongOrNull() ?: return@mapNotNull null
        val last = end.toLongOrNull() ?: return@mapNotNull null
        if (first < 0L || last <= first) null else StudyBreak(first, last)
    }
}
