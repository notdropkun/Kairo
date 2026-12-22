package com.kairos.app

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.domain.AdaptiveStudyPlanning
import com.kairos.app.domain.StudyPlanningInput
import com.kairos.app.domain.StudySlot
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class AdaptiveStudyPlanningTest {
    private val day = LocalDate.of(2026, 12, 21)
    private fun at(hour: Int, minute: Int = 0) = day.atTime(hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val input = StudyPlanningInput(at(9), day, ZoneOffset.UTC, LocalTime.of(4, 0), 90, 10,
        listOf(SubjectPaperEntity(id = "p", examGroupId = "e", name = "Physics", examDateTimeMs = at(19))),
        listOf(SyllabusTopicEntity(id = "a", subjectPaperId = "p", title = "Optics"),
            SyllabusTopicEntity(id = "b", subjectPaperId = "p", title = "Mechanics", confidence = ConfidenceRating.ROUGH)),
        emptyList(), listOf(RevisionBlockEntity(id = "r", topicId = "a", subjectPaperId = "p",
            topicTitle = "Optics", scheduledAtMs = at(16))), emptyList(), listOf(StudySlot(at(9), at(10))))

    @Test fun rankingRespectsAvailableTimeAndCalendar() {
        val short = AdaptiveStudyPlanning.recommend(input, 15)
        val long = AdaptiveStudyPlanning.recommend(input, 90)
        assertEquals("Revise Optics", short.first().title)
        assertEquals(listOf(15, 15), short.map { it.target.minutes })
        assertEquals(listOf(30, 60), long.map { it.target.minutes })
        assertTrue(long.all { it.slot.startMs >= at(10) })
        assertEquals(long, AdaptiveStudyPlanning.recommend(input.copy(topics = input.topics.reversed()), 90))
        assertTrue(AdaptiveStudyPlanning.recommend(input.copy(commitments = listOf(StudySlot(at(9), at(20)))), 90).isEmpty())
        val undated = input.copy(papers = input.papers.map { it.copy(examDateTimeMs = 0) })
        assertTrue(AdaptiveStudyPlanning.recommend(undated, 15).none { "Exam" in it.reason })
    }

    @Test fun replansOnlyPendingTasksWithBreaksAndLimits() {
        val past = day.minusDays(1).toString()
        val pending = StudyPlanTaskEntity(id = "pending", logicalDateIso = past, title = "Optics", subjectPaperId = "p",
            topicId = "a", estimatedMinutes = 30)
        val second = pending.copy(id = "second", topicId = "b", orderIndex = 1)
        val completed = pending.copy(id = "done", isCompleted = true)
        val fixture = input.copy(tasks = listOf(pending, second, completed))
        val (moves, unresolved) = AdaptiveStudyPlanning.replan(fixture, 90)
        assertEquals(listOf("pending", "second"), moves.map { it.task.id })
        assertEquals(at(10), moves.first().slot.startMs)
        assertEquals(at(10, 40), moves.last().slot.startMs)
        assertTrue(unresolved.isEmpty())
        val limited = AdaptiveStudyPlanning.replan(fixture, 45)
        assertEquals(listOf("second"), limited.second.map { it.id })
        assertEquals(past, fixture.tasks.first().logicalDateIso)
    }
}
