package com.kairos.app

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.domain.RevisionReadiness
import com.kairos.app.domain.StudyDayCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RevisionReadinessTest {
    private val day = LocalDate.of(2026, 12, 21)
    private val zone = ZoneOffset.UTC

    @Test
    fun `the three measures have independent counts and use only explicit ratings`() {
        val selected = listOf(topic("a", TopicStatus.REVISED), topic("b"), topic("c"))
        val sessions = listOf(
            focus("1", "a", ConfidenceRating.ROUGH, 10),
            focus("2", "a", ConfidenceRating.OKAY, 20),
            focus("3", "b", null, 30),
            focus("4", "c", ConfidenceRating.SOLID, 40).copy(isDeleted = true)
        )
        val revisions = listOf(
            revision("r1", "a", day.minusDays(1)).copy(isCompleted = true),
            revision("r2", "b", day),
            revision("r3", "b", day),
            revision("r4", "c", day).copy(isDeleted = true)
        )
        val readiness = RevisionReadiness.forSubject(selected, sessions, revisions, day, zone, 4, 0)
        assertEquals(3, readiness.chosenCount)
        assertEquals(1, readiness.completedCount)
        assertEquals(2, readiness.reviewEligibleCount)
        assertEquals(1, readiness.reviewedCount)
        assertEquals(1, readiness.answeredCount)
        assertEquals(mapOf(ConfidenceRating.OKAY to 1), readiness.confidence)
        assertEquals(listOf("b", "c"), readiness.incomplete.map { it.id })
        assertEquals(listOf("r2"), readiness.due.map { it.id })
    }

    @Test
    fun `no topics has empty denominators and no ratings`() {
        val result = RevisionReadiness.forSubject(emptyList(), emptyList(), emptyList(), day, zone, 4, 0)
        assertEquals(0, result.chosenCount)
        assertEquals(0, result.reviewEligibleCount)
        assertTrue(result.confidence.isEmpty())
    }

    @Test
    fun `revision dates honor a late study-day cutoff`() {
        val epoch = RevisionReadiness.dueTime(day, zone, 20, 30)
        assertEquals(day, StudyDayCalculator.logicalDateFor(epoch, 20, zone, 30))
        val record = revision("r", "a", day).copy(scheduledAtMs = epoch)
        assertTrue(RevisionReadiness.dueBlocks(listOf(record), day.minusDays(1), zone, 20, 30).isEmpty())
        assertEquals(listOf(record), RevisionReadiness.dueBlocks(listOf(record), day, zone, 20, 30))
        assertEquals(listOf(1, 3, 7), ConfidenceRating.entries.map(RevisionReadiness::defaultDays))
    }

    private fun topic(id: String, status: TopicStatus = TopicStatus.NOT_STARTED) =
        SyllabusTopicEntity(id = id, subjectPaperId = "p", title = id, status = status)

    private fun focus(id: String, topic: String, rating: ConfidenceRating?, ended: Long) =
        FocusSessionEntity(id = id, mode = FocusMode.YOUTUBE, topicId = topic, logicalDateIso = day.toString(),
            startedAtMs = 1, endedAtMs = ended, activeStudyMs = ended - 1, reflectionConfidence = rating)

    private fun revision(id: String, topic: String, date: LocalDate) =
        RevisionBlockEntity(id = id, topicId = topic, subjectPaperId = "p", topicTitle = topic,
            scheduledAtMs = RevisionReadiness.dueTime(date, zone, 4, 0))
}
