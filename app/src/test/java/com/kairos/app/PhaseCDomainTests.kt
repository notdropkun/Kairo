package com.kairos.app

import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.MockTestAttemptEntity
import com.kairos.app.data.local.QuestionPracticeLogEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.domain.ChapterAnalyticsCalculator
import com.kairos.app.domain.ExamReminderCalculator
import com.kairos.app.domain.FocusAnalyticsCalculator
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.domain.StudyPlanEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class PhaseCDomainTests {

    @Test
    fun `minute-precision cutoff places 03_59 on previous day and 04_00 on current day and handles DST`() {
        val zone = ZoneOffset.UTC
        val t0359 = LocalDateTime.of(2026, 12, 10, 3, 59).atZone(zone).toInstant().toEpochMilli()
        val t0400 = LocalDateTime.of(2026, 12, 10, 4, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals(LocalDate.of(2026, 12, 9), StudyDayCalculator.logicalDateFor(t0359, 4, zone, 0))
        assertEquals(LocalDate.of(2026, 12, 10), StudyDayCalculator.logicalDateFor(t0400, 4, zone, 0))

        // Custom PM cutoff 17:30
        val t1729 = LocalDateTime.of(2026, 12, 10, 17, 29).atZone(zone).toInstant().toEpochMilli()
        val t1730 = LocalDateTime.of(2026, 12, 10, 17, 30).atZone(zone).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2026, 12, 9), StudyDayCalculator.logicalDateFor(t1729, 17, zone, 30))
        assertEquals(LocalDate.of(2026, 12, 10), StudyDayCalculator.logicalDateFor(t1730, 17, zone, 30))

        // DST transition day (spring forward 2026-03-08 America/New_York)
        val ny = ZoneId.of("America/New_York")
        val dstBefore = LocalDateTime.of(2026, 3, 8, 3, 30).atZone(ny).toInstant().toEpochMilli()
        val dstAfter = LocalDateTime.of(2026, 3, 8, 4, 15).atZone(ny).toInstant().toEpochMilli()
        assertEquals(LocalDate.of(2026, 3, 7), StudyDayCalculator.logicalDateFor(dstBefore, 4, ny, 0))
        assertEquals(LocalDate.of(2026, 3, 8), StudyDayCalculator.logicalDateFor(dstAfter, 4, ny, 0))
    }

    @Test
    fun `changing cutoff preserves historical logicalDateIso attribution`() {
        val zone = ZoneOffset.UTC
        val sessionMs = LocalDateTime.of(2026, 12, 10, 2, 0).atZone(zone).toInstant().toEpochMilli()
        val historical = FocusSessionEntity(
            id = "s_hist",
            mode = FocusMode.NORMAL,
            logicalDateIso = "2026-12-09", // recorded under 4:00 AM cutoff
            startedAtMs = sessionMs,
            endedAtMs = sessionMs + 45 * 60_000L,
            activeStudyMs = 45 * 60_000L
        )
        // Recompute analytics under a new 1:00 AM cutoff: Dec 9 attribution must remain intact!
        val summary = FocusAnalyticsCalculator.compute(
            sessions = listOf(historical),
            subjectPapers = emptyList(),
            todayLogicalDate = LocalDate.of(2026, 12, 10),
            cutoffHour = 1,
            dailyGoalMinutes = 60,
            zoneId = zone,
            cutoffMinute = 0
        )
        val week = summary.byRange.values.first()
        assertEquals(45L, week.days[5].normalMinutes) // Dec 9 slot
        assertEquals(0L, week.days[6].normalMinutes)  // Dec 10 slot
    }

    @Test
    fun `study plan generates explainable suggestions without overwriting user edits or completed ticks`() {
        val today = LocalDate.of(2026, 12, 18)
        val zone = ZoneOffset.UTC
        val examMs = LocalDate.of(2026, 12, 25).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

        val paper = SubjectPaperEntity(id = "p1", examGroupId = "g1", name = "Physics", examDateTimeMs = examMs)
        val t1 = SyllabusTopicEntity(id = "t1", subjectPaperId = "p1", title = "Electrostatics", status = TopicStatus.NOT_STARTED, orderIndex = 0)
        val t2 = SyllabusTopicEntity(id = "t2", subjectPaperId = "p1", title = "Optics", status = TopicStatus.CONFIDENT, orderIndex = 1)
        val t3 = SyllabusTopicEntity(id = "t3", subjectPaperId = "p1", title = "Magnetism", status = TopicStatus.CONFIDENT, orderIndex = 2)
        val rev = RevisionBlockEntity(
            id = "r1",
            topicId = "t3",
            subjectPaperId = "p1",
            topicTitle = "Magnetism",
            scheduledAtMs = today.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
        )

        val existingUserTask = StudyPlanTaskEntity(
            id = "u1",
            logicalDateIso = today.toString(),
            title = "Custom Drill",
            isCompleted = true,
            orderIndex = 0
        )
        val oldPendingTask = StudyPlanTaskEntity(
            id = "old1",
            logicalDateIso = today.minusDays(1).toString(),
            title = "Yesterday Unfinished",
            isCompleted = false,
            orderIndex = 0
        )

        val suggestions = StudyPlanEngine.suggestMissingTasksForDay(
            todayLogicalDate = today,
            existingTasks = listOf(existingUserTask, oldPendingTask),
            papers = listOf(paper),
            topicsByPaper = mapOf("p1" to listOf(t1, t2, t3)),
            revisionBlocks = listOf(rev),
            zoneId = zone
        )

        // 1 existing today + 2 suggested (revision + incomplete Physics topic; never Optics which is CONFIDENT)
        assertEquals(2, suggestions.size)
        assertTrue(suggestions.any { it.topicId == "t3" && it.explanation.contains("Scheduled revision") })
        assertTrue(suggestions.any { it.topicId == "t1" && it.explanation.contains("Exam in 7d") })

        val overview = StudyPlanEngine.buildOverview(today, listOf(existingUserTask, oldPendingTask) + suggestions)
        assertEquals(3, overview.totalCount)
        assertEquals(1, overview.completedCount)
        assertEquals(1, overview.pendingTasks.size)
        assertEquals("old1", overview.pendingTasks.first().id)
    }

    @Test
    fun `auto adaptive study plan populates from exams and carries forward missed day cleanly`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val today = LocalDate.of(2026, 12, 23)
        val yesterday = today.minusDays(1)
        val examMs = today.plusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()

        val physics = SubjectPaperEntity(id = "phys", examGroupId = "g1", name = "Physics", examDateTimeMs = examMs, priority = 3)
        val chem = SubjectPaperEntity(id = "chem", examGroupId = "g1", name = "Chemistry", examDateTimeMs = examMs, priority = 2)
        val pTopic1 = SyllabusTopicEntity(id = "pt1", subjectPaperId = "phys", title = "Electrostatics", status = TopicStatus.LEARNING, orderIndex = 0)
        val pTopic2 = SyllabusTopicEntity(id = "pt2", subjectPaperId = "phys", title = "Current Electricity", status = TopicStatus.NOT_STARTED, orderIndex = 1)
        val cTopic1 = SyllabusTopicEntity(id = "ct1", subjectPaperId = "chem", title = "Solutions", status = TopicStatus.NOT_STARTED, orderIndex = 0)
        val doneTopic = SyllabusTopicEntity(id = "pt_done", subjectPaperId = "phys", title = "Magnetism", status = TopicStatus.CONFIDENT, orderIndex = 2)

        val missedValid = StudyPlanTaskEntity(
            id = "missed_1",
            logicalDateIso = yesterday.toString(),
            subjectPaperId = "phys",
            topicId = "pt1",
            title = "Physics: Electrostatics",
            estimatedMinutes = 35,
            isCompleted = false,
            orderIndex = 0
        )
        val missedAlreadyDoneTopic = StudyPlanTaskEntity(
            id = "missed_done_topic",
            logicalDateIso = yesterday.toString(),
            subjectPaperId = "phys",
            topicId = "pt_done",
            title = "Physics: Magnetism",
            estimatedMinutes = 35,
            isCompleted = false,
            orderIndex = 1
        )

        val updates = StudyPlanEngine.adaptAndPopulateTodayPlan(
            todayLogicalDate = today,
            existingTasks = listOf(missedValid, missedAlreadyDoneTopic),
            papers = listOf(physics, chem),
            topicsByPaper = mapOf("phys" to listOf(pTopic1, pTopic2, doneTopic), "chem" to listOf(cTopic1)),
            revisionBlocks = emptyList(),
            sessions = emptyList(),
            dailyBudgetMinutes = 110,
            zoneId = zone
        )

        // Carries forward missed Electrostatics, skips completed Magnetism, fills Chemistry + remaining slot within budget
        assertTrue(updates.any { it.id == "missed_1" && it.logicalDateIso == today.toString() && it.rescheduledFromDateIso == yesterday.toString() })
        assertTrue(updates.none { it.id == "missed_done_topic" })
        assertTrue(updates.any { it.subjectPaperId == "chem" })
        assertTrue(updates.size in 2..3)

        // Once today has any existing/dismissed row, does not overwrite user curation
        val dismissedToday = updates.first().copy(isDismissed = true)
        val secondPass = StudyPlanEngine.adaptAndPopulateTodayPlan(
            todayLogicalDate = today,
            existingTasks = listOf(dismissedToday),
            papers = listOf(physics, chem),
            topicsByPaper = mapOf("phys" to listOf(pTopic1, pTopic2, doneTopic), "chem" to listOf(cTopic1)),
            revisionBlocks = emptyList(),
            sessions = emptyList(),
            dailyBudgetMinutes = 110,
            zoneId = zone
        )
        assertTrue(secondPass.isEmpty())
    }

    @Test
    fun `chapter practice logger and mock analysis handle zero denominators and separate marks vs accuracy`() {
        val zeroLog = QuestionPracticeLogEntity(
            id = "l0",
            subjectPaperId = "p1",
            topicId = "t1",
            logicalDateIso = "2026-12-18",
            correctCount = 0,
            incorrectCount = 0,
            skippedCount = 5
        )
        val zeroSummary = ChapterAnalyticsCalculator.summarizePracticeLogs(listOf(zeroLog))
        assertEquals(0, zeroSummary.attempted)
        assertNull(zeroSummary.accuracyFraction)

        val log1 = QuestionPracticeLogEntity(
            id = "l1",
            subjectPaperId = "p1",
            topicId = "t1",
            logicalDateIso = "2026-12-18",
            correctCount = 15,
            incorrectCount = 5,
            skippedCount = 2
        )
        val s1 = ChapterAnalyticsCalculator.summarizePracticeLogs(listOf(zeroLog, log1))
        assertEquals(20, s1.attempted)
        assertEquals(0.75, s1.accuracyFraction!!, 0.0001)

        val mock = MockTestAttemptEntity(
            id = "m1",
            subjectPaperId = "p1",
            topicId = "t1",
            testLabel = "Chapter Test 1",
            testDateIso = "2026-12-18",
            obtainedMarks = 55.0,
            maxMarks = 100.0,
            correctCount = 15,
            incorrectCount = 5
        )
        val computed = ChapterAnalyticsCalculator.computeMockAttempt(mock)
        assertEquals(55.0, computed.percentageScore!!, 0.0001)
        assertEquals(0.75, computed.accuracyFraction!!, 0.0001)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `practice logger rejects negative counts`() {
        ChapterAnalyticsCalculator.validatePracticeLog(-1, 2, 0)
    }

    @Test
    fun `adaptive exam reminders honor 10d and 5d cadence, 61 to 60 boundary, grouping, and 2-day inactivity`() {
        assertTrue(ExamReminderCalculator.isExamDayDue(70))
        assertFalse(ExamReminderCalculator.isExamDayDue(61))
        assertTrue(ExamReminderCalculator.isExamDayDue(60))
        assertTrue(ExamReminderCalculator.isExamDayDue(5))
        assertTrue(ExamReminderCalculator.isExamDayDue(0))
        assertFalse(ExamReminderCalculator.isExamDayDue(-1))

        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 18)
        val g1 = ExamGroupEntity(id = "g1", title = "JEE Main")
        val g2 = ExamGroupEntity(id = "g2", title = "Boards")
        val p1 = SubjectPaperEntity(
            id = "p1",
            examGroupId = "g1",
            name = "Physics",
            examDateTimeMs = today.plusDays(60).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        )
        val p2 = SubjectPaperEntity(
            id = "p2",
            examGroupId = "g2",
            name = "Maths",
            examDateTimeMs = today.plusDays(70).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        )

        val plan = ExamReminderCalculator.evaluateExamRemindersForDate(
            targetDate = today,
            examGroups = listOf(g1, g2),
            papers = listOf(p1, p2),
            topicsByPaper = emptyMap(),
            zoneId = zone
        )
        assertNotNull(plan)
        assertEquals(2, plan!!.dueExams.size)
        assertTrue(plan.body.contains("JEE Main") && plan.body.contains("Boards"))

        // Completed exam should not notify
        val doneTopic = SyllabusTopicEntity(id = "dt", subjectPaperId = "p1", title = "Unit 1", status = TopicStatus.CONFIDENT)
        val planWithoutDone = ExamReminderCalculator.evaluateExamRemindersForDate(
            targetDate = today,
            examGroups = listOf(g1),
            papers = listOf(p1),
            topicsByPaper = mapOf("p1" to listOf(doneTopic)),
            zoneId = zone
        )
        assertNull(planWithoutDone)

        // Inactivity: 1 day away -> false; 2 days away -> true once; already shown -> false
        assertFalse(
            ExamReminderCalculator.evaluateInactivityReminder(
                todayCivilDate = today,
                lastForegroundOpenDateIso = today.minusDays(1).toString(),
                lastEpisodeDateIso = "",
                inactivityEnabled = true,
                voicePack = KaiVoicePack.CALM
            ).shouldNotify
        )
        val calmInactivity = ExamReminderCalculator.evaluateInactivityReminder(
            todayCivilDate = today,
            lastForegroundOpenDateIso = today.minusDays(2).toString(),
            lastEpisodeDateIso = "",
            inactivityEnabled = true,
            voicePack = KaiVoicePack.CALM
        )
        assertTrue(calmInactivity.shouldNotify)
        assertEquals("It's been a couple days. Zero guilt — let's do one easy block today.", calmInactivity.body)

        val chillInactivity = ExamReminderCalculator.evaluateInactivityReminder(
            todayCivilDate = today,
            lastForegroundOpenDateIso = today.minusDays(4).toString(),
            lastEpisodeDateIso = "",
            inactivityEnabled = true,
            voicePack = KaiVoicePack.CHILL
        )
        assertTrue(chillInactivity.shouldNotify)
        assertTrue(chillInactivity.body.contains("4") || chillInactivity.title.isNotBlank())
        assertTrue(chillInactivity.body != calmInactivity.body)

        assertFalse(
            ExamReminderCalculator.evaluateInactivityReminder(
                todayCivilDate = today,
                lastForegroundOpenDateIso = today.minusDays(4).toString(),
                lastEpisodeDateIso = calmInactivity.episodeDateIso,
                inactivityEnabled = true,
                voicePack = KaiVoicePack.CHILL
            ).shouldNotify
        )
    }
}
