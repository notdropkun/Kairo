package com.kairos.app.domain

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class StudySlot(val startMs: Long, val endMs: Long)

data class StudyOption(val title: String, val reason: String, val target: StudyFocusTarget, val slot: StudySlot)

data class PlanMove(val task: StudyPlanTaskEntity, val date: LocalDate, val slot: StudySlot)

data class StudyPlanPreview(
    val recommendations: List<StudyOption>,
    val moves: List<PlanMove>,
    val unresolved: List<StudyPlanTaskEntity>,
    val deviceCalendarAvailable: Boolean,
    val canUndo: Boolean
)

data class StudyPlanningInput(
    val nowMs: Long,
    val today: LocalDate,
    val zone: ZoneId,
    val cutoff: LocalTime,
    val focusMinutes: Int,
    val breakMinutes: Int,
    val papers: List<SubjectPaperEntity>,
    val topics: List<SyllabusTopicEntity>,
    val sessions: List<FocusSessionEntity>,
    val revisions: List<RevisionBlockEntity>,
    val tasks: List<StudyPlanTaskEntity>,
    val commitments: List<StudySlot>
)

object AdaptiveStudyPlanning {
    private const val MINUTE = 60_000L
    val timeChoices = listOf(15, 30, 60, 90)

    fun recommend(input: StudyPlanningInput, available: Int): List<StudyOption> {
        val maxMinutes = minOf(available, input.focusMinutes.takeIf { it > 0 } ?: available)
        if (maxMinutes < 15) return emptyList()
        val papers = input.papers.filterNot { it.isDeleted }.associateBy { it.id }
        val topics = input.topics.filter { !it.isDeleted && it.subjectPaperId in papers }
        val latest = StudyContinuity.lastSession(input.sessions)?.takeIf {
            it.logicalDateIso >= input.today.minusDays(3).toString()
        }
        val confidence = input.sessions.filter { !it.isDeleted && it.reflectionConfidence != null }
            .sortedBy { it.endedAtMs }.associate { it.topicId to it.reflectionConfidence }
        val due = RevisionReadiness.dueBlocks(input.revisions, input.today.plusDays(2), input.zone,
            input.cutoff.hour, input.cutoff.minute).associateBy { it.topicId }
        val busy = input.commitments + plannedSlots(input.tasks, input.breakMinutes)
        val options = topics.mapNotNull { topic ->
            val paper = papers.getValue(topic.subjectPaperId)
            val examDays = paper.examDateTimeMs.takeIf { it > 0 }?.let {
                ChronoUnit.DAYS.between(input.today, Instant.ofEpochMilli(it).atZone(input.zone).toLocalDate())
            }
            if (examDays != null && examDays < 0) return@mapNotNull null
            val revision = due[topic.id]
            val resume = latest?.topicId == topic.id
            val incomplete = topic.status == TopicStatus.LEARNING || topic.status == TopicStatus.NOT_STARTED
            val (label, reason, score) = when {
                revision != null -> Triple("Revise", "Revision scheduled", 40)
                resume -> Triple("Continue", "Last study session", 32)
                incomplete && maxMinutes >= 30 -> Triple("Study", "Chapter still incomplete", 24)
                else -> Triple("Recall", "Short practice with this chapter", 12)
            }
            val minutes = when (label) {
                "Study" -> minOf(60, maxMinutes)
                "Continue", "Revise" -> minOf(30, maxMinutes)
                else -> 15
            }
            val slot = findSlot(input, input.today, minutes, busy, paper.examDateTimeMs) ?: return@mapNotNull null
            val urgency = when {
                examDays == null -> 0
                examDays <= 7 -> 25 - examDays.toInt()
                examDays <= 30 -> 10
                else -> 0
            }
            val rough = (confidence[topic.id] ?: topic.confidence) == ConfidenceRating.ROUGH
            val explanation = listOfNotNull(reason, examDays?.let { if (it == 0L) "Exam today" else "Exam in $it days" },
                "You asked for more practice".takeIf { rough }).joinToString(" · ")
            val mode = if (label == "Continue") latest?.mode ?: FocusMode.NORMAL else FocusMode.NORMAL
            (score + urgency + if (rough) 8 else 0) to StudyOption(
                "$label ${topic.title}", explanation, StudyFocusTarget(mode, paper.id, topic.id, minutes), slot
            )
        }.toMutableList()
        if (latest?.subjectPaperId == null && latest != null) {
            val minutes = minOf(maxMinutes, 30)
            findSlot(input, input.today, minutes, busy, 0)?.let { slot ->
                options += 32 to StudyOption("Continue general study", "Last study session",
                    StudyFocusTarget(latest.mode, null, null, minutes), slot)
            }
        }
        return options.sortedWith(compareByDescending<Pair<Int, StudyOption>> { it.first }
            .thenBy { it.second.target.paperId }.thenBy { it.second.target.topicId })
            .take(3).map { it.second }
    }

    fun replan(input: StudyPlanningInput, capMinutes: Int): Pair<List<PlanMove>, List<StudyPlanTaskEntity>> {
        val current = input.tasks.filter { !it.isDeleted && !it.isDismissed }
        val (pending, later) = current.filter { !it.isCompleted && it.logicalDateIso < input.today.toString() }
            .sortedWith(compareBy<StudyPlanTaskEntity> { it.logicalDateIso }.thenBy { it.orderIndex }.thenBy { it.id })
            .let { it.take(8) to it.drop(8) }
        val totals = current.groupBy { it.logicalDateIso }.mapValues { (_, tasks) ->
            tasks.sumOf { it.estimatedMinutes.coerceIn(0, 180) }
        }.toMutableMap()
        val papers = input.papers.associateBy { it.id }
        val topicIds = input.topics.filterNot { it.isDeleted }.map { it.id }.toSet()
        val busy = (input.commitments + plannedSlots(current, input.breakMinutes)).toMutableList()
        val moves = mutableListOf<PlanMove>()
        val unresolved = mutableListOf<StudyPlanTaskEntity>()
        for (task in pending) {
            val minutes = task.estimatedMinutes
            val paper = papers[task.subjectPaperId]
            val move = if (minutes !in 5..180 || task.subjectPaperId != null && paper == null ||
                task.topicId != null && task.topicId !in topicIds) null else (0L..6L).firstNotNullOfOrNull { offset ->
                val day = input.today.plusDays(offset)
                if (totals.getOrDefault(day.toString(), 0) + minutes > capMinutes) null else
                    findSlot(input, day, minutes, busy, paper?.examDateTimeMs ?: 0)?.let { PlanMove(task, day, it) }
            }
            if (move == null) unresolved += task else {
                moves += move
                totals.merge(move.date.toString(), minutes, Int::plus)
                busy += withBreak(move.slot, input.breakMinutes)
            }
        }
        return moves to (unresolved + later)
    }

    fun plannedSlots(tasks: List<StudyPlanTaskEntity>, breakMinutes: Int): List<StudySlot> = tasks.mapNotNull { task ->
        task.plannedStartMs?.takeIf { !task.isDeleted && !task.isDismissed && !task.isCompleted }?.let {
            withBreak(StudySlot(it, it + task.estimatedMinutes.coerceIn(0, 180) * MINUTE), breakMinutes)
        }
    }

    private fun withBreak(slot: StudySlot, minutes: Int): StudySlot {
        val gap = minutes.coerceIn(0, 60) * MINUTE
        return StudySlot(slot.startMs - gap, slot.endMs + gap)
    }

    private fun findSlot(input: StudyPlanningInput, date: LocalDate, minutes: Int, busy: List<StudySlot>, deadline: Long): StudySlot? {
        val dayStart = date.atTime(input.cutoff).atZone(input.zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atTime(input.cutoff).atZone(input.zone).toInstant().toEpochMilli()
        val length = minutes * MINUTE
        val ordered = busy.filter { it.endMs > dayStart && it.startMs < dayEnd }.sortedBy { it.startMs }
        val clockStep = 5 * MINUTE
        for (civil in listOf(date, date.plusDays(1))) {
            val morning = civil.atTime(9, 0).atZone(input.zone).toInstant().toEpochMilli()
            val evening = civil.atTime(20, 0).atZone(input.zone).toInstant().toEpochMilli()
            var start = maxOf(dayStart, morning, ((input.nowMs + clockStep - 1) / clockStep) * clockStep)
            val end = minOf(dayEnd, evening, deadline.takeIf { it > 0 } ?: Long.MAX_VALUE)
            for (block in ordered) {
                if (block.endMs <= start) continue
                if (start + length <= block.startMs) break
                start = block.endMs
            }
            if (start + length <= end) return StudySlot(start, start + length)
        }
        return null
    }
}
