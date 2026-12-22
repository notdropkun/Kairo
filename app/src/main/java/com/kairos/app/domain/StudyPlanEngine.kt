package com.kairos.app.domain

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

data class StudyPlanOverview(
    val todayTasks: List<StudyPlanTaskEntity>,
    val pendingTasks: List<StudyPlanTaskEntity>,
    val completedCount: Int,
    val totalCount: Int,
    val plannedMinutes: Int
)

/**
 * Spec §12: Today's Study Plan + Embedded Pending Tasks (inside Exams, never Home).
 * - Explainable offline suggestions based on actual exam dates, incomplete topics, and revision blocks.
 * - Never infers Weak Topics, never imposes guilt/overdue penalties, never overwrites user edits or completed/unchecked items.
 * - Completing a plan task does NOT invent Focus minutes.
 */
object StudyPlanEngine {

    fun buildOverview(
        todayLogicalDate: LocalDate,
        allTasks: List<StudyPlanTaskEntity>
    ): StudyPlanOverview {
        val todayIso = todayLogicalDate.toString()
        val activeTasks = allTasks.filter { !it.isDeleted && !it.isDismissed }
        val todayTasks = activeTasks
            .filter { it.logicalDateIso == todayIso }
            .sortedWith(compareBy<StudyPlanTaskEntity> { it.isCompleted }.thenBy { it.orderIndex }.thenBy { it.createdAtMs })

        // Unfinished tasks from prior logical days shown calmly in embedded Pending Tasks (no red overdue pressure)
        val pendingTasks = activeTasks
            .filter { !it.isCompleted && it.logicalDateIso < todayIso }
            .sortedWith(compareByDescending<StudyPlanTaskEntity> { it.logicalDateIso }.thenBy { it.orderIndex })

        val completedCount = todayTasks.count { it.isCompleted }
        val plannedMinutes = todayTasks.sumOf { it.estimatedMinutes.coerceAtLeast(0) }
        return StudyPlanOverview(
            todayTasks = todayTasks,
            pendingTasks = pendingTasks,
            completedCount = completedCount,
            totalCount = todayTasks.size,
            plannedMinutes = plannedMinutes
        )
    }

    /**
     * Generates explainable offline suggestions for today ONLY for slots not already occupied
     * by existing/edited/completed/dismissed tasks on todayLogicalDate.
     */
    fun suggestMissingTasksForDay(
        todayLogicalDate: LocalDate,
        existingTasks: List<StudyPlanTaskEntity>,
        papers: List<SubjectPaperEntity>,
        topicsByPaper: Map<String, List<SyllabusTopicEntity>>,
        revisionBlocks: List<RevisionBlockEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        deviceId: String = "",
        maxSuggestions: Int = 3
    ): List<StudyPlanTaskEntity> {
        val todayIso = todayLogicalDate.toString()
        // Tombstones and dismissals count toward today's cap: do not resurrect a removed task.
        val existingToday = existingTasks.filter { it.logicalDateIso == todayIso }
        if (existingToday.size >= maxSuggestions) return emptyList()

        val existingTopicIdsToday = existingToday.mapNotNull { it.topicId }.toHashSet()
        // Leave older pending tasks in the backlog instead of duplicating them today.
        existingTopicIdsToday.addAll(existingTasks.filter {
            !it.isDeleted && !it.isDismissed && !it.isCompleted && it.logicalDateIso < todayIso
        }.mapNotNull { it.topicId })
        val activePapers = papers.filter { paper ->
            !paper.isDeleted && (paper.examDateTimeMs <= 0L ||
                !Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zoneId).toLocalDate().isBefore(todayLogicalDate))
        }
        val activePaperIds = activePapers.map { it.id }.toSet()
        val suggestions = mutableListOf<StudyPlanTaskEntity>()
        var nextOrder = (existingToday.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val nowMs = System.currentTimeMillis()

        // 1. Due or today's revision blocks first
        val dueRevisions = revisionBlocks
            .filter { !it.isDeleted && !it.isCompleted && it.subjectPaperId in activePaperIds }
            .filter { block -> topicsByPaper[block.subjectPaperId].orEmpty().any { it.id == block.topicId && !it.isDeleted } }
            .filter { block ->
                val blockDate = Instant.ofEpochMilli(block.scheduledAtMs).atZone(zoneId).toLocalDate()
                !blockDate.isAfter(todayLogicalDate)
            }
            .sortedBy { it.scheduledAtMs }

        for (rev in dueRevisions) {
            if (existingToday.size + suggestions.size >= maxSuggestions) break
            if (rev.topicId in existingTopicIdsToday) continue
            val paperName = papers.firstOrNull { it.id == rev.subjectPaperId }?.name ?: "Revision"
            val blockDate = Instant.ofEpochMilli(rev.scheduledAtMs).atZone(zoneId).toLocalDate()
            val explanation = if (blockDate == todayLogicalDate) {
                "Scheduled revision due today for $paperName"
            } else {
                "Scheduled revision from $blockDate for $paperName"
            }
            suggestions += StudyPlanTaskEntity(
                id = UUID.randomUUID().toString(),
                logicalDateIso = todayIso,
                subjectPaperId = rev.subjectPaperId,
                topicId = rev.topicId,
                title = "Revise: ${rev.topicTitle}",
                estimatedMinutes = 30,
                orderIndex = nextOrder++,
                explanation = explanation,
                isSuggested = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                deviceId = deviceId
            )
            existingTopicIdsToday += rev.topicId
        }

        // 2. Incomplete topics prioritized by nearest upcoming exam date & exam priority
        val rankedPapers = activePapers
            .sortedWith(
                compareBy<SubjectPaperEntity> {
                    val examDate = Instant.ofEpochMilli(it.examDateTimeMs).atZone(zoneId).toLocalDate()
                    val days = ChronoUnit.DAYS.between(todayLogicalDate, examDate)
                    if (it.examDateTimeMs <= 0L || days < 0L) Long.MAX_VALUE / 2 else days
                }.thenByDescending { it.priority }
            )

        for (paper in rankedPapers) {
            if (existingToday.size + suggestions.size >= maxSuggestions) break
            val examDate = Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zoneId).toLocalDate()
            val daysOut = ChronoUnit.DAYS.between(todayLogicalDate, examDate)
            val incompleteTopics = topicsByPaper[paper.id].orEmpty()
                .filter { !it.isDeleted && (it.status == TopicStatus.NOT_STARTED || it.status == TopicStatus.LEARNING) }
                .sortedBy { it.orderIndex }

            val candidate = incompleteTopics.firstOrNull { it.id !in existingTopicIdsToday } ?: continue
            val timingNote = when {
                daysOut == 0L -> "Exam is today"
                daysOut > 0L -> "Exam in ${daysOut}d"
                else -> "No exam date"
            }
            val statusNote = if (candidate.status == TopicStatus.LEARNING) "in progress" else "not started"
            suggestions += StudyPlanTaskEntity(
                id = UUID.randomUUID().toString(),
                logicalDateIso = todayIso,
                subjectPaperId = paper.id,
                topicId = candidate.id,
                title = "${paper.name}: ${candidate.title}",
                estimatedMinutes = 35,
                orderIndex = nextOrder++,
                explanation = "$timingNote • chapter $statusNote",
                isSuggested = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                deviceId = deviceId
            )
            existingTopicIdsToday += candidate.id
        }

        return suggestions
    }

    /**
     * Automatically adapts missed tasks from earlier days and fills remaining slots on todayLogicalDate
     * when today has not been planned/edited yet.
     * - Leaves today untouched once any row (active, completed, dismissed, or deleted) exists on todayLogicalDate.
     * - Carries forward up to 2 still-relevant missed tasks calmly (skipping finished chapters / past exams).
     * - Fills remaining slots (up to maxTasks & dailyBudgetMinutes) with due revisions and urgent/incomplete chapters.
     */
    fun adaptAndPopulateTodayPlan(
        todayLogicalDate: LocalDate,
        existingTasks: List<StudyPlanTaskEntity>,
        papers: List<SubjectPaperEntity>,
        topicsByPaper: Map<String, List<SyllabusTopicEntity>>,
        revisionBlocks: List<RevisionBlockEntity>,
        sessions: List<FocusSessionEntity>,
        dailyBudgetMinutes: Int = 90,
        zoneId: ZoneId = ZoneId.systemDefault(),
        deviceId: String = "",
        maxTasks: Int = 3,
        nowMs: Long = System.currentTimeMillis()
    ): List<StudyPlanTaskEntity> {
        val todayIso = todayLogicalDate.toString()
        if (existingTasks.any { it.logicalDateIso == todayIso }) return emptyList()

        val activePapers = papers.filter { paper ->
            !paper.isDeleted && (paper.examDateTimeMs <= 0L ||
                !Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zoneId).toLocalDate().isBefore(todayLogicalDate))
        }
        val paperMap = activePapers.associateBy { it.id }
        val activePaperIds = paperMap.keys
        val topicsById = topicsByPaper.values.flatten().filterNot { it.isDeleted }.associateBy { it.id }
        val dateLabelFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.US)

        fun daysUntilPaper(paper: SubjectPaperEntity?): Long {
            val ms = paper?.examDateTimeMs ?: 0L
            if (ms <= 0L) return Long.MAX_VALUE / 2
            return ChronoUnit.DAYS.between(
                todayLogicalDate,
                Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
            ).coerceAtLeast(0L)
        }

        val confidenceByTopic = sessions.filter { !it.isDeleted && it.reflectionConfidence != null }
            .sortedBy { it.endedAtMs }
            .associate { it.topicId to it.reflectionConfidence }
        val recentTopicId = sessions.filter { !it.isDeleted && it.logicalDateIso >= todayLogicalDate.minusDays(3).toString() }
            .maxByOrNull { it.endedAtMs }?.topicId

        val updates = mutableListOf<StudyPlanTaskEntity>()
        val usedTopicIds = HashSet<String>()
        var nextOrder = 0
        var minutesPlanned = 0
        val budget = dailyBudgetMinutes.coerceAtLeast(30)

        // 1. Calmly carry forward top missed incomplete tasks (missed 1+ days ago, still relevant & incomplete)
        val missedCandidates = existingTasks
            .filter { !it.isDeleted && !it.isDismissed && !it.isCompleted && it.logicalDateIso < todayIso }
            .filter { task ->
                val paperOk = task.subjectPaperId == null || task.subjectPaperId in activePaperIds
                val topic = task.topicId?.let { topicsById[it] }
                val hasDueRev = task.topicId != null && revisionBlocks.any {
                    !it.isDeleted && !it.isCompleted && it.topicId == task.topicId
                }
                val topicNeedsWork = topic == null || hasDueRev ||
                    topic.status == TopicStatus.NOT_STARTED || topic.status == TopicStatus.LEARNING
                paperOk && topicNeedsWork
            }
            .sortedWith(
                compareBy<StudyPlanTaskEntity> { daysUntilPaper(paperMap[it.subjectPaperId]) }
                    .thenByDescending { paperMap[it.subjectPaperId]?.priority ?: 0 }
                    .thenByDescending { it.logicalDateIso }
                    .thenBy { it.orderIndex }
            )

        val maxCarry = minOf(2, maxTasks)
        for (missed in missedCandidates) {
            if (updates.size >= maxCarry) break
            val est = missed.estimatedMinutes.coerceIn(15, 180)
            if (updates.isNotEmpty() && minutesPlanned + est > budget) continue
            val originIso = missed.rescheduledFromDateIso ?: missed.logicalDateIso
            val originLabel = runCatching { LocalDate.parse(originIso).format(dateLabelFormatter) }
                .getOrElse { originIso }
            val paper = paperMap[missed.subjectPaperId]
            val daysOut = if (paper != null && paper.examDateTimeMs > 0L) daysUntilPaper(paper) else null
            val timingNote = daysOut?.let { if (it == 0L) "Exam today" else "Exam in ${it}d" }
            val explanation = listOfNotNull("Adapted from $originLabel", timingNote).joinToString(" • ")
            updates += rescheduleTaskToDate(missed, todayLogicalDate, nowMs).copy(
                orderIndex = nextOrder++,
                explanation = explanation,
                isSuggested = true
            )
            missed.topicId?.let { usedTopicIds += it }
            minutesPlanned += est
        }

        // 2. Fill remaining slots with due revisions first
        val dueRevisions = revisionBlocks
            .filter { !it.isDeleted && !it.isCompleted && it.subjectPaperId in activePaperIds }
            .filter { it.topicId in topicsById }
            .filter { block ->
                val blockDate = Instant.ofEpochMilli(block.scheduledAtMs).atZone(zoneId).toLocalDate()
                !blockDate.isAfter(todayLogicalDate)
            }
            .sortedBy { it.scheduledAtMs }

        for (rev in dueRevisions) {
            if (updates.size >= maxTasks) break
            if (rev.topicId in usedTopicIds) continue
            val est = 30
            if (updates.isNotEmpty() && minutesPlanned + est > budget) continue
            val paperName = paperMap[rev.subjectPaperId]?.name ?: "Revision"
            val blockDate = Instant.ofEpochMilli(rev.scheduledAtMs).atZone(zoneId).toLocalDate()
            val explanation = if (blockDate == todayLogicalDate) {
                "Scheduled revision due today • $paperName"
            } else {
                "Adapted revision from ${blockDate.format(dateLabelFormatter)} • $paperName"
            }
            updates += StudyPlanTaskEntity(
                id = UUID.randomUUID().toString(),
                logicalDateIso = todayIso,
                subjectPaperId = rev.subjectPaperId,
                topicId = rev.topicId,
                title = "Revise: ${rev.topicTitle}",
                estimatedMinutes = est,
                orderIndex = nextOrder++,
                explanation = explanation,
                isSuggested = true,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                deviceId = deviceId
            )
            usedTopicIds += rev.topicId
            minutesPlanned += est
        }

        // 3. Fill remaining slots with incomplete chapters (prioritizing urgency, rough confidence, and momentum)
        val incompleteTopics = activePapers.flatMap { paper ->
            topicsByPaper[paper.id].orEmpty()
                .filter { !it.isDeleted && (it.status == TopicStatus.NOT_STARTED || it.status == TopicStatus.LEARNING) }
                .filter { it.id !in usedTopicIds }
                .map { paper to it }
        }.sortedWith(
            compareBy<Pair<SubjectPaperEntity, SyllabusTopicEntity>> { daysUntilPaper(it.first) }
                .thenByDescending { it.first.priority }
                .thenByDescending {
                    val conf = confidenceByTopic[it.second.id] ?: it.second.confidence
                    if (conf == ConfidenceRating.ROUGH) 1 else 0
                }
                .thenByDescending {
                    when {
                        it.second.id == recentTopicId -> 2
                        it.second.status == TopicStatus.LEARNING -> 1
                        else -> 0
                    }
                }
                .thenBy { it.second.orderIndex }
        )

        val pickedPapers = HashSet<String>()
        suspendOrCollectLoop@ for (diversifyOnly in listOf(true, false)) {
            for ((paper, topic) in incompleteTopics) {
                if (updates.size >= maxTasks) break@suspendOrCollectLoop
                if (topic.id in usedTopicIds) continue
                if (diversifyOnly && paper.id in pickedPapers) continue

                val est = 35
                if (updates.isNotEmpty() && minutesPlanned + est > budget) continue
                val daysOut = if (paper.examDateTimeMs > 0L) daysUntilPaper(paper) else null
                val timingNote = when {
                    daysOut == null -> "Active subject"
                    daysOut == 0L -> "Exam is today"
                    else -> "Exam in ${daysOut}d"
                }
                val reason = when {
                    (confidenceByTopic[topic.id] ?: topic.confidence) == ConfidenceRating.ROUGH -> "Needs practice"
                    topic.id == recentTopicId -> "Continue recent progress"
                    topic.status == TopicStatus.LEARNING -> "In progress"
                    else -> "Next chapter"
                }
                updates += StudyPlanTaskEntity(
                    id = UUID.randomUUID().toString(),
                    logicalDateIso = todayIso,
                    subjectPaperId = paper.id,
                    topicId = topic.id,
                    title = "${paper.name}: ${topic.title}",
                    estimatedMinutes = est,
                    orderIndex = nextOrder++,
                    explanation = "$timingNote • $reason",
                    isSuggested = true,
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                    deviceId = deviceId
                )
                usedTopicIds += topic.id
                pickedPapers += paper.id
                minutesPlanned += est
            }
        }

        return updates
    }

    fun rescheduleTaskToDate(
        task: StudyPlanTaskEntity,
        targetDate: LocalDate,
        nowMs: Long = System.currentTimeMillis()
    ): StudyPlanTaskEntity = task.copy(
        rescheduledFromDateIso = task.rescheduledFromDateIso ?: task.logicalDateIso,
        logicalDateIso = targetDate.toString(),
        plannedStartMs = null,
        isDismissed = false,
        updatedAtMs = nowMs
    )
}
