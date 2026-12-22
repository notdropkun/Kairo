package com.kairos.app.domain

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.LectureNoteEntity
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.ui.SubjectPaperSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class FocusRangeOption(val label: String, val days: Int) {
    WEEK("7D", 7),
    TWO_WEEKS("14D", 14),
    MONTH("30D", 30)
}

data class DailyFocusPoint(
    val date: LocalDate,
    val axisLabel: String,
    val fullLabel: String,
    val normalMinutes: Long,
    val youtubeMinutes: Long,
    val totalMinutes: Long,
    val sessionCount: Int,
    val starTier: StarTier
)

data class RhythmBucket(
    val bucketIndex: Int,
    val startHour24: Int,
    val startLabel: String,
    val rangeLabel: String,
    val totalMinutes: Long
)

data class SubjectFocusSlice(
    val subjectKey: String,
    val subjectName: String,
    val totalMinutes: Long,
    val sessionCount: Int,
    val latestConfidence: ConfidenceRating?,
    val isExamSubject: Boolean
)

data class ConfidenceCounts(
    val solid: Int = 0,
    val okay: Int = 0,
    val rough: Int = 0
) {
    val total: Int get() = solid + okay + rough
}

data class FocusRangeSummary(
    val range: FocusRangeOption = FocusRangeOption.WEEK,
    val days: List<DailyFocusPoint> = emptyList(),
    val totalMinutes: Long = 0L,
    val normalMinutes: Long = 0L,
    val youtubeMinutes: Long = 0L,
    val avgMinutesPerDay: Long = 0L,
    val activeDays: Int = 0,
    val goalHitDays: Int = 0,
    val bestDayLabel: String = "—",
    val bestDayMinutes: Long = 0L,
    val rhythmBuckets: List<RhythmBucket> = emptyList(),
    val peakWindowLabel: String = "—",
    val peakWindowMinutes: Long = 0L,
    val avgBlockMinutes: Long = 0L,
    val sessionCount: Int = 0,
    val subjects: List<SubjectFocusSlice> = emptyList(),
    val confidence: ConfidenceCounts = ConfidenceCounts()
)

data class RecentSessionRow(
    val id: String,
    val mode: FocusMode,
    val subjectName: String,
    val timeLabel: String,
    val durationMinutes: Long,
    val durationMs: Long,
    val confidence: ConfidenceRating?
)

data class FocusAnalyticsSummary(
    val currentStreakDays: Int = 0,
    val bestStreakDays: Int = 0,
    val byRange: Map<FocusRangeOption, FocusRangeSummary> = emptyMap(),
    val recentSessions: List<RecentSessionRow> = emptyList()
)

data class HistoryStampItem(
    val id: String,
    val timestampMs: Long,
    val timestampLabel: String,
    val noteText: String,
    val createdAtMs: Long,
    val fractionOfVideo: Float?
)

data class HistoryLectureItem(
    val id: String,
    val lectureKey: String,
    val title: String,
    val channelName: String,
    val subjectName: String,
    val watchedMs: Long,
    val durationMs: Long,
    val lastPositionMs: Long,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val thumbnailPath: String,
    val stamps: List<HistoryStampItem>,
    val startPositionMs: Long? = null,
    val manualResourceUrl: String? = null
)

internal fun HistoryLectureItem.knownPosition(): Long? = lastPositionMs.takeIf { it > 0L || it == 0L && startPositionMs != null }

data class HistorySessionNode(
    val id: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val mode: FocusMode,
    val subjectName: String,
    val timeWindowLabel: String,
    val dateGroupLabel: String,
    val activeStudyMs: Long,
    val confidence: ConfidenceRating?,
    val reflectionNote: String,
    val lectures: List<HistoryLectureItem>,
    val standaloneStamps: List<HistoryStampItem>,
    val isSyntheticNoteGroup: Boolean = false,
    val logicalDate: LocalDate? = null,
    val chapterTitle: String? = null,
    val breaks: List<StudyBreak> = emptyList(),
    val restMs: Long = 0L
)

data class LectureDeckCard(
    val lectureKey: String,
    val title: String,
    val channelName: String,
    val subjectName: String,
    val totalWatchedMs: Long,
    val durationMs: Long,
    val lastPositionMs: Long,
    val sessionCount: Int,
    val lastStudiedAtMs: Long,
    val thumbnailPath: String,
    val stamps: List<HistoryStampItem>
)

data class HistoryBundle(
    val timeline: List<HistorySessionNode> = emptyList(),
    val deckCards: List<LectureDeckCard> = emptyList(),
    val totalLecturesCount: Int = 0,
    val totalStampsCount: Int = 0,
    val totalWatchedMs: Long = 0L
)

object FocusAnalyticsCalculator {

    private val shortWeekdayFormatter = DateTimeFormatter.ofPattern("EEEEE", Locale.getDefault())
    private val dayMonthFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val fullDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun compute(
        sessions: List<FocusSessionEntity>,
        subjectPapers: List<SubjectPaperSummary>,
        todayLogicalDate: LocalDate,
        cutoffHour: Int,
        dailyGoalMinutes: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        cutoffMinute: Int = 0
    ): FocusAnalyticsSummary {
        val paperNames = subjectPapers.associate { it.paper.id to it.paper.name }

        val sessionsWithDay = sessions.map { s ->
            val recordedDay = runCatching {
                if (s.logicalDateIso.isNotBlank()) LocalDate.parse(s.logicalDateIso) else null
            }.getOrNull()
            s to (recordedDay ?: StudyDayCalculator.logicalDateFor(s.startedAtMs, cutoffHour, zoneId, cutoffMinute))
        }
        val sessionsByDay = sessionsWithDay.groupBy({ it.second }, { it.first })

        val activeDates = sessionsByDay
            .filterValues { list -> list.sumOf { it.activeStudyMs } >= 60_000L }
            .keys
            .sorted()

        val (currentStreak, bestStreak) = computeStreaks(activeDates, todayLogicalDate)

        val byRange = FocusRangeOption.entries.associateWith { option ->
            computeRangeSummary(
                option = option,
                sessionsByDay = sessionsByDay,
                paperNames = paperNames,
                todayLogicalDate = todayLogicalDate,
                cutoffHour = cutoffHour,
                cutoffMinute = cutoffMinute,
                dailyGoalMinutes = dailyGoalMinutes,
                zoneId = zoneId
            )
        }

        val recent = sessions
            .sortedByDescending { it.startedAtMs }
            .take(8)
            .map { s ->
                val recordedDay = runCatching {
                    if (s.logicalDateIso.isNotBlank()) LocalDate.parse(s.logicalDateIso) else null
                }.getOrNull()
                val day = recordedDay ?: StudyDayCalculator.logicalDateFor(s.startedAtMs, cutoffHour, zoneId, cutoffMinute)
                val dayText = when (day) {
                    todayLogicalDate -> "Today"
                    todayLogicalDate.minusDays(1) -> "Yesterday"
                    else -> day.format(dayMonthFormatter)
                }
                val startStr = Instant.ofEpochMilli(s.startedAtMs).atZone(zoneId).format(timeFormatter)
                RecentSessionRow(
                    id = s.id,
                    mode = s.mode,
                    subjectName = s.subjectPaperId?.let { paperNames[it] } ?: "General Study",
                    timeLabel = "$dayText · $startStr",
                    durationMinutes = (s.activeStudyMs / 60_000L),
                    durationMs = s.activeStudyMs,
                    confidence = s.reflectionConfidence
                )
            }

        return FocusAnalyticsSummary(
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak,
            byRange = byRange,
            recentSessions = recent
        )
    }

    private fun computeStreaks(
        sortedActiveDates: List<LocalDate>,
        todayLogicalDate: LocalDate
    ): Pair<Int, Int> {
        if (sortedActiveDates.isEmpty()) return 0 to 0
        val activeSet = sortedActiveDates.toHashSet()

        // Current streak allows starting from today OR yesterday if today isn't logged yet
        var anchor = todayLogicalDate
        if (anchor !in activeSet) {
            anchor = todayLogicalDate.minusDays(1)
        }
        var currentStreak = 0
        while (anchor in activeSet) {
            currentStreak += 1
            anchor = anchor.minusDays(1)
        }

        var bestStreak = 1
        var run = 1
        for (i in 1 until sortedActiveDates.size) {
            if (sortedActiveDates[i - 1].plusDays(1) == sortedActiveDates[i]) {
                run += 1
                if (run > bestStreak) bestStreak = run
            } else {
                run = 1
            }
        }
        return currentStreak to bestStreak
    }

    private fun computeRangeSummary(
        option: FocusRangeOption,
        sessionsByDay: Map<LocalDate, List<FocusSessionEntity>>,
        paperNames: Map<String, String>,
        todayLogicalDate: LocalDate,
        cutoffHour: Int,
        cutoffMinute: Int,
        dailyGoalMinutes: Int,
        zoneId: ZoneId
    ): FocusRangeSummary {
        val startDay = todayLogicalDate.minusDays((option.days - 1).toLong())
        val days = (0 until option.days).map { offset ->
            val day = startDay.plusDays(offset.toLong())
            val daySessions = sessionsByDay[day].orEmpty()
            val normalMin = daySessions.filter { it.mode == FocusMode.NORMAL }.sumOf { it.activeStudyMs } / 60_000L
            val youtubeMin = daySessions.filter { it.mode == FocusMode.YOUTUBE }.sumOf { it.activeStudyMs } / 60_000L
            val totalMin = normalMin + youtubeMin
            val axisLabel = when (option) {
                FocusRangeOption.WEEK -> if (day == todayLogicalDate) "Today" else day.format(shortWeekdayFormatter)
                FocusRangeOption.TWO_WEEKS -> if (day == todayLogicalDate) "Now" else day.dayOfMonth.toString()
                FocusRangeOption.MONTH -> if (day == todayLogicalDate) "Now" else day.dayOfMonth.toString()
            }
            val fullLabel = when (day) {
                todayLogicalDate -> "Today"
                todayLogicalDate.minusDays(1) -> "Yesterday"
                else -> day.format(fullDateFormatter)
            }
            DailyFocusPoint(
                date = day,
                axisLabel = axisLabel,
                fullLabel = fullLabel,
                normalMinutes = normalMin,
                youtubeMinutes = youtubeMin,
                totalMinutes = totalMin,
                sessionCount = daySessions.size,
                starTier = StudyDayCalculator.starTierForMinutes(totalMin, dailyGoalMinutes)
            )
        }

        val totalMin = days.sumOf { it.totalMinutes }
        val normalMin = days.sumOf { it.normalMinutes }
        val youtubeMin = days.sumOf { it.youtubeMinutes }
        val activeDays = days.count { it.totalMinutes > 0L }
        val goalHitDays = days.count { it.totalMinutes >= dailyGoalMinutes.toLong() }
        val bestDay = days.maxByOrNull { it.totalMinutes }

        val windowSessions = (0 until option.days).flatMap { offset ->
            sessionsByDay[startDay.plusDays(offset.toLong())].orEmpty()
        }

        val rhythmBuckets = computeRhythmBuckets(windowSessions, cutoffHour, cutoffMinute, zoneId)
        val peakBucket = rhythmBuckets.maxByOrNull { it.totalMinutes }

        val subjects = windowSessions
            .groupBy { it.subjectPaperId ?: "__general__" }
            .map { (key, list) ->
                val resolvedName = if (key == "__general__") "General Study" else paperNames[key] ?: "Deleted Subject"
                val latestConf = list.sortedByDescending { it.startedAtMs }.firstNotNullOfOrNull { it.reflectionConfidence }
                SubjectFocusSlice(
                    subjectKey = key,
                    subjectName = resolvedName,
                    totalMinutes = list.sumOf { it.activeStudyMs } / 60_000L,
                    sessionCount = list.size,
                    latestConfidence = latestConf,
                    isExamSubject = key != "__general__"
                )
            }
            .sortedByDescending { it.totalMinutes }

        val solidCount = windowSessions.count { it.reflectionConfidence == ConfidenceRating.SOLID }
        val okayCount = windowSessions.count { it.reflectionConfidence == ConfidenceRating.OKAY }
        val roughCount = windowSessions.count { it.reflectionConfidence == ConfidenceRating.ROUGH }

        val totalSessionMinutes = windowSessions.sumOf { it.activeStudyMs } / 60_000L
        val avgBlock = if (windowSessions.isNotEmpty()) (totalSessionMinutes / windowSessions.size).coerceAtLeast(0L) else 0L

        return FocusRangeSummary(
            range = option,
            days = days,
            totalMinutes = totalMin,
            normalMinutes = normalMin,
            youtubeMinutes = youtubeMin,
            avgMinutesPerDay = if (option.days > 0) totalMin / option.days else 0L,
            activeDays = activeDays,
            goalHitDays = goalHitDays,
            bestDayLabel = bestDay?.takeIf { it.totalMinutes > 0L }?.fullLabel ?: "—",
            bestDayMinutes = bestDay?.totalMinutes ?: 0L,
            rhythmBuckets = rhythmBuckets,
            peakWindowLabel = peakBucket?.takeIf { it.totalMinutes > 0L }?.rangeLabel ?: "—",
            peakWindowMinutes = peakBucket?.totalMinutes ?: 0L,
            avgBlockMinutes = avgBlock,
            sessionCount = windowSessions.size,
            subjects = subjects,
            confidence = ConfidenceCounts(solid = solidCount, okay = okayCount, rough = roughCount)
        )
    }

    /**
     * Distributes active minutes into 12 two-hour logical-day buckets starting at [cutoffHour].
     * Late-night blocks spanning midnight flow seamlessly in chronological study order.
     */
    private fun computeRhythmBuckets(
        sessions: List<FocusSessionEntity>,
        cutoffHour: Int,
        cutoffMinute: Int,
        zoneId: ZoneId
    ): List<RhythmBucket> {
        val safeCutoff = cutoffHour.coerceIn(0, 23)
        val bucketMinutes = LongArray(12)

        sessions.forEach { session ->
            val block = StudyDayCalculator.toContinuousBlock(
                startedAtMs = session.startedAtMs,
                endedAtMs = session.endedAtMs,
                activeStudyMs = session.activeStudyMs,
                cutoffHour = safeCutoff,
                zoneId = zoneId,
                cutoffMinute = cutoffMinute
            )
            val totalSpan = (block.endOffsetMinutes - block.startOffsetMinutes).coerceAtLeast(1)
            val activeMin = block.activeMinutes.coerceAtLeast(0)
            if (activeMin == 0) return@forEach

            var attributed = 0
            var firstMatchedIdx = -1
            for (b in 0 until 12) {
                val bStart = b * 120
                val bEnd = (b + 1) * 120
                val overlapStart = maxOf(block.startOffsetMinutes, bStart)
                val overlapEnd = minOf(block.endOffsetMinutes, bEnd)
                if (overlapEnd > overlapStart) {
                    if (firstMatchedIdx == -1) firstMatchedIdx = b
                    val share = ((overlapEnd - overlapStart).toFloat() / totalSpan.toFloat()) * activeMin
                    val whole = share.toInt()
                    bucketMinutes[b] += whole.toLong()
                    attributed += whole
                }
            }
            val remainder = activeMin - attributed
            if (remainder > 0) {
                val target = if (firstMatchedIdx >= 0) firstMatchedIdx else (block.startOffsetMinutes / 120).coerceIn(0, 11)
                bucketMinutes[target] += remainder.toLong()
            }
        }

        return (0 until 12).map { idx ->
            val hStart = (safeCutoff + idx * 2) % 24
            val hEnd = (hStart + 2) % 24
            RhythmBucket(
                bucketIndex = idx,
                startHour24 = hStart,
                startLabel = formatHourShort(hStart),
                rangeLabel = "${formatHourLabel(hStart)} – ${formatHourLabel(hEnd)}",
                totalMinutes = bucketMinutes[idx]
            )
        }
    }

    fun buildHistoryBundle(
        sessions: List<FocusSessionEntity>,
        segments: List<LectureSegmentEntity>,
        notes: List<LectureNoteEntity>,
        subjectPapers: List<SubjectPaperSummary>,
        cutoffHour: Int,
        todayLogicalDate: LocalDate,
        thumbnailPathResolver: (lectureKey: String) -> String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        cutoffMinute: Int = 0,
        topicTitles: Map<String, String> = emptyMap()
    ): HistoryBundle {
        val paperNames = subjectPapers.associate { it.paper.id to it.paper.name }
        val segmentsBySession = segments.groupBy { it.focusSessionId }
        val assignedNoteIds = HashSet<String>(notes.size)

        // Pre-index notes by lectureKey
        val notesByLecture = notes.groupBy { it.lectureKey }

        fun toStampItem(note: LectureNoteEntity, durationMs: Long): HistoryStampItem {
            val frac = if (durationMs > 0L && note.timestampMs >= 0L) {
                (note.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            } else null
            return HistoryStampItem(
                id = note.id,
                timestampMs = note.timestampMs,
                timestampLabel = if (note.timestampMs >= 0L) StudyDayCalculator.formatDurationHms(note.timestampMs) else "Position unknown",
                noteText = note.noteText,
                createdAtMs = note.createdAtMs,
                fractionOfVideo = frac
            )
        }

        val sessionNodes = sessions
            .sortedByDescending { it.startedAtMs }
            .map { session ->
                val recordedDay = runCatching {
                    if (session.logicalDateIso.isNotBlank()) LocalDate.parse(session.logicalDateIso) else null
                }.getOrNull()
                val day = recordedDay ?: StudyDayCalculator.logicalDateFor(session.startedAtMs, cutoffHour, zoneId, cutoffMinute)
                val dateLabel = when (day) {
                    todayLogicalDate -> "Today"
                    todayLogicalDate.minusDays(1) -> "Yesterday"
                    else -> day.format(fullDateFormatter)
                }
                val startStr = Instant.ofEpochMilli(session.startedAtMs).atZone(zoneId).format(timeFormatter)
                val endStr = Instant.ofEpochMilli(session.endedAtMs).atZone(zoneId).format(timeFormatter)
                val sessionSubject = session.subjectPaperId?.let { paperNames[it] } ?: "General Study"

                val segs = segmentsBySession[session.id].orEmpty().sortedBy { it.startedAtMs }
                val lectureItems = segs.map { seg ->
                    val segNotes = notesByLecture[seg.lectureKey].orEmpty()
                        .filter { note ->
                            note.id !in assignedNoteIds && note.createdAtMs >= seg.startedAtMs && note.createdAtMs <= seg.endedAtMs
                        }
                        .sortedBy { it.timestampMs }
                    segNotes.forEach { assignedNoteIds += it.id }

                    HistoryLectureItem(
                        id = seg.id,
                        lectureKey = seg.lectureKey,
                        title = seg.title,
                        channelName = seg.channelName,
                        subjectName = seg.subjectPaperId?.let { paperNames[it] } ?: sessionSubject,
                        watchedMs = seg.watchedMs,
                        durationMs = seg.durationMs,
                        lastPositionMs = seg.lastPositionMs,
                        startPositionMs = seg.startPositionMs,
                        manualResourceUrl = seg.manualResourceUrl,
                        startedAtMs = seg.startedAtMs,
                        endedAtMs = seg.endedAtMs,
                        thumbnailPath = thumbnailPathResolver(seg.lectureKey),
                        stamps = segNotes.map { toStampItem(it, seg.durationMs) }
                    )
                }

                // Any notes created during this session window without matching segment
                val looseSessionNotes = notes
                    .filter { it.id !in assignedNoteIds && it.createdAtMs in (session.startedAtMs - 30_000L)..(session.endedAtMs + 60_000L) }
                    .sortedBy { it.timestampMs }
                looseSessionNotes.forEach { assignedNoteIds += it.id }

                HistorySessionNode(
                    id = session.id,
                    startedAtMs = session.startedAtMs,
                    endedAtMs = session.endedAtMs,
                    mode = session.mode,
                    subjectName = sessionSubject,
                    timeWindowLabel = "$startStr – $endStr",
                    dateGroupLabel = dateLabel,
                    activeStudyMs = session.activeStudyMs,
                    confidence = session.reflectionConfidence,
                    reflectionNote = session.reflectionNote,
                    lectures = lectureItems,
                    standaloneStamps = looseSessionNotes.map { toStampItem(it, 0L) },
                    logicalDate = day,
                    chapterTitle = session.topicId?.let(topicTitles::get),
                    breaks = StudyContinuity.decodeBreaks(session.breakTimeline),
                    restMs = session.restMs
                )
            }
            .toMutableList()

        // Any orphan stamps (e.g. shared directly via Share sheet or live stamps not yet finished)
        val remainingNotes = notes.filter { it.id !in assignedNoteIds }.sortedByDescending { it.createdAtMs }
        if (remainingNotes.isNotEmpty()) {
            remainingNotes.groupBy { it.lectureKey }.forEach { (lectureKey, groupNotes) ->
                val latest = groupNotes.first()
                val earliest = groupNotes.minOf { it.createdAtMs }
                val day = StudyDayCalculator.logicalDateFor(latest.createdAtMs, cutoffHour, zoneId, cutoffMinute)
                val dateLabel = when (day) {
                    todayLogicalDate -> "Today"
                    todayLogicalDate.minusDays(1) -> "Yesterday"
                    else -> day.format(fullDateFormatter)
                }
                val startStr = Instant.ofEpochMilli(latest.createdAtMs).atZone(zoneId).format(timeFormatter)
                val subjectName = latest.subjectPaperId?.let { paperNames[it] } ?: "Saved Stamps"

                sessionNodes += HistorySessionNode(
                    id = "stamps_$lectureKey",
                    startedAtMs = earliest,
                    endedAtMs = latest.createdAtMs,
                    mode = FocusMode.YOUTUBE,
                    subjectName = subjectName,
                    timeWindowLabel = startStr,
                    dateGroupLabel = dateLabel,
                    activeStudyMs = 0L,
                    confidence = null,
                    reflectionNote = "",
                    lectures = listOf(
                        HistoryLectureItem(
                            id = "syn_$lectureKey",
                            lectureKey = lectureKey,
                            title = latest.lectureTitle,
                            channelName = latest.channelName,
                            subjectName = subjectName,
                            watchedMs = 0L,
                            durationMs = 0L,
                            lastPositionMs = groupNotes.maxOf { it.timestampMs },
                            startedAtMs = earliest,
                            endedAtMs = latest.createdAtMs,
                            thumbnailPath = thumbnailPathResolver(lectureKey),
                            stamps = groupNotes.sortedBy { it.timestampMs }.map { toStampItem(it, 0L) }
                        )
                    ),
                    standaloneStamps = emptyList(),
                    isSyntheticNoteGroup = true
                )
            }
        }

        val sortedTimeline = sessionNodes.sortedByDescending { it.startedAtMs }

        // Build 3D Deck Cards grouped by unique lectureKey across all segments + notes
        val allKeys = (segments.map { it.lectureKey } + notes.map { it.lectureKey }).distinct()
        val deckCards = allKeys.mapNotNull { key ->
            val matchingSegs = segments.filter { it.lectureKey == key }.sortedByDescending { it.endedAtMs }
            val matchingNotes = notes.filter { it.lectureKey == key }.sortedBy { it.timestampMs }
            val firstSeg = matchingSegs.firstOrNull()
            val firstNote = matchingNotes.firstOrNull()
            if (firstSeg == null && firstNote == null) return@mapNotNull null

            val maxDuration = matchingSegs.maxOfOrNull { it.durationMs } ?: 0L
            val maxPos = maxOf(
                firstSeg?.lastPositionMs ?: 0L,
                matchingNotes.maxOfOrNull { it.timestampMs } ?: 0L
            )
            val totalWatched = matchingSegs.sumOf { it.watchedMs }
            val latestTs = maxOf(
                firstSeg?.endedAtMs ?: 0L,
                matchingNotes.maxOfOrNull { it.createdAtMs } ?: 0L
            )
            val subjId = firstSeg?.subjectPaperId ?: firstNote?.subjectPaperId
            val subjName = subjId?.let { paperNames[it] } ?: "Lecture Study"

            LectureDeckCard(
                lectureKey = key,
                title = firstSeg?.title ?: firstNote?.lectureTitle ?: "Lecture",
                channelName = firstSeg?.channelName ?: firstNote?.channelName ?: "YouTube",
                subjectName = subjName,
                totalWatchedMs = totalWatched,
                durationMs = maxDuration,
                lastPositionMs = maxPos,
                sessionCount = matchingSegs.map { it.focusSessionId }.distinct().size.coerceAtLeast(1),
                lastStudiedAtMs = latestTs,
                thumbnailPath = thumbnailPathResolver(key),
                stamps = matchingNotes.map { toStampItem(it, maxDuration) }
            )
        }.sortedByDescending { it.lastStudiedAtMs }

        return HistoryBundle(
            timeline = sortedTimeline,
            deckCards = deckCards,
            totalLecturesCount = deckCards.size,
            totalStampsCount = notes.size,
            totalWatchedMs = segments.sumOf { it.watchedMs }
        )
    }

    fun formatWatchedVerbose(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return when {
            totalSec < 60L -> "${totalSec}s watched"
            else -> "${StudyDayCalculator.formatMinutesCompact(totalSec / 60L)} watched"
        }
    }

    private fun formatHourShort(hour24: Int): String {
        return when (hour24) {
            0 -> "12a"
            12 -> "12p"
            in 1..11 -> "${hour24}a"
            else -> "${hour24 - 12}p"
        }
    }

    private fun formatHourLabel(hour24: Int): String {
        return when (hour24) {
            0 -> "12 AM"
            12 -> "12 PM"
            in 1..11 -> "$hour24 AM"
            else -> "${hour24 - 12} PM"
        }
    }
}
