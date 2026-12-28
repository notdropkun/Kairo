package com.kairos.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.data.local.CalendarEventOverrideEntity
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.KairosDao
import com.kairos.app.data.local.KairosDatabase
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class KairosDatabaseDaoTest {

    private lateinit var db: KairosDatabase
    private lateinit var dao: KairosDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KairosDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.dao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `exam hierarchy queries hide soft deleted rows and order deterministically`() = runBlocking {
        val groupA = ExamGroupEntity(id = "a", title = "Group A", orderIndex = 1, createdAtMs = 100L)
        val groupB = ExamGroupEntity(id = "b", title = "Group B", orderIndex = 0, createdAtMs = 200L)
        dao.upsertExamGroups(listOf(groupA, groupB))
        assertEquals(listOf("b", "a"), dao.observeExamGroups().first().map { it.id })

        dao.updateExamGroupDatasetVersionOnly("a", "2027-v1", now = 10L)
        dao.setExamArchived("a", 1234L, now = 11L)
        val updatedA = dao.getAllExamGroupsRaw().first { it.id == "a" }
        assertEquals("2027-v1", updatedA.datasetVersion)
        assertEquals(1234L, updatedA.archivedAtMs)

        dao.softDeleteExamGroup("b", now = 20L)
        assertEquals(listOf("a"), dao.observeExamGroups().first().map { it.id })
        assertEquals(2, dao.getAllExamGroupsRaw().size)

        val paper = SubjectPaperEntity(id = "p1", examGroupId = "a", name = "Physics", examDateTimeMs = 5000L)
        dao.upsertSubjectPaper(paper)
        assertEquals("Physics", dao.getSubjectPaperById("p1")?.name)
        dao.updateSubjectExamDateOnly("p1", 9000L, now = 30L)
        assertEquals(9000L, dao.getSubjectPaperById("p1")?.examDateTimeMs)

        dao.softDeleteSubjectPaper("p1", now = 40L)
        assertTrue(dao.observeAllSubjectPapers().first().isEmpty())
        assertEquals(1, dao.getAllSubjectPapersRaw().size)
    }

    @Test
    fun `topic ordering status rating and soft delete updates are persisted`() = runBlocking {
        dao.upsertExamGroup(ExamGroupEntity(id = "g", title = "Group"))
        dao.upsertSubjectPaper(SubjectPaperEntity(id = "p", examGroupId = "g", name = "Math", examDateTimeMs = 0L))
        dao.upsertTopics(
            listOf(
                SyllabusTopicEntity(id = "t2", subjectPaperId = "p", title = "Second", orderIndex = 2),
                SyllabusTopicEntity(id = "t1", subjectPaperId = "p", title = "First", orderIndex = 1)
            )
        )
        assertEquals(listOf("t1", "t2"), dao.getTopicsForPaperOnce("p").map { it.id })

        dao.updateTopicStatus("t1", TopicStatus.REVISED, now = 5L)
        dao.updateTopicRating("t1", 5, now = 6L)
        dao.updatePaperRating("p", 4, now = 7L)
        dao.softDeleteTopic("t2", now = 8L)

        assertEquals(4, dao.getSubjectPaperById("p")?.masteryRating)
        assertEquals(listOf("t1"), dao.observeAllTopics().first().map { it.id })
        val t1 = dao.getTopicsForPaperOnce("p").single()
        assertEquals(TopicStatus.REVISED, t1.status)
        assertEquals(5, t1.masteryRating)
        assertEquals(2, dao.getAllTopicsRaw().size)

        dao.softDeleteSubjectPapers(listOf("p"), now = 9L)
        assertTrue(dao.observeAllSubjectPapers().first().isEmpty())
    }

    @Test
    fun `study plan tasks toggle completion and dismissal and hide soft deleted rows`() = runBlocking {
        val t1 = StudyPlanTaskEntity(id = "t1", logicalDateIso = "2026-12-27", title = "One", orderIndex = 1)
        val t2 = StudyPlanTaskEntity(id = "t2", logicalDateIso = "2026-12-27", title = "Two", orderIndex = 0)
        dao.upsertStudyPlanTasks(listOf(t1, t2))
        assertEquals(listOf("t2", "t1"), dao.observeAllStudyPlanTasks().first().map { it.id })

        dao.setStudyPlanTaskCompleted("t2", true, now = 50L)
        dao.setStudyPlanTaskDismissed("t1", true, now = 51L)
        val tasks = dao.observeAllStudyPlanTasks().first().associateBy { it.id }
        assertTrue(tasks.getValue("t2").isCompleted)
        assertTrue(tasks.getValue("t1").isDismissed)

        dao.softDeleteStudyPlanTask("t2", now = 52L)
        assertEquals(listOf("t1"), dao.observeAllStudyPlanTasks().first().map { it.id })
        assertEquals(2, dao.getAllStudyPlanTasksRaw().size)
    }

    @Test
    fun `revision completion reschedule and skip honor completion guards`() = runBlocking {
        val block = RevisionBlockEntity(
            id = "r1",
            topicId = "t",
            subjectPaperId = "p",
            topicTitle = "Topic",
            scheduledAtMs = 1000L
        )
        dao.upsertRevisionBlock(block)
        dao.setRevisionCompleted("r1", true, now = 2000L)
        val completed = dao.observeAllRevisionBlocks().first().single()
        assertTrue(completed.isCompleted)
        assertEquals(2000L, completed.completedAtMs)

        // Completed revisions are not moved by reschedule or skip.
        dao.rescheduleRevision("r1", 9000L, now = 3000L)
        dao.skipRevision("r1", now = 3100L)
        assertEquals(1000L, dao.observeAllRevisionBlocks().first().single().scheduledAtMs)

        dao.setRevisionCompleted("r1", false, now = 4000L)
        val reopened = dao.observeAllRevisionBlocks().first().single()
        assertFalse(reopened.isCompleted)
        assertNull(reopened.completedAtMs)

        dao.rescheduleRevision("r1", 9000L, now = 5000L)
        assertEquals(9000L, dao.observeAllRevisionBlocks().first().single().scheduledAtMs)

        dao.skipRevision("r1", now = 6000L)
        assertTrue(dao.observeAllRevisionBlocks().first().isEmpty())
        assertTrue(dao.getAllRevisionBlocksRaw().single().isDeleted)
    }

    @Test
    fun `removeStudySession soft deletes session and lectures and is idempotent`() = runBlocking {
        val session1 = FocusSessionEntity(
            id = "s1",
            mode = FocusMode.NORMAL,
            logicalDateIso = "2026-12-27",
            startedAtMs = 0L,
            endedAtMs = 1000L,
            activeStudyMs = 1000L
        )
        val session2 = session1.copy(id = "s2", startedAtMs = 100L, endedAtMs = 1100L)
        val lecture1 = LectureSegmentEntity(
            id = "l1",
            focusSessionId = "s1",
            lectureKey = "k1",
            title = "Lecture 1",
            channelName = "Channel",
            startedAtMs = 1L,
            endedAtMs = 2L,
            watchedMs = 1L
        )
        val lecture2 = lecture1.copy(id = "l2", focusSessionId = "s2", lectureKey = "k2", title = "Lecture 2")
        dao.saveSessionJourney(session1, listOf(lecture1))
        dao.saveSessionJourney(session2, listOf(lecture2))

        assertTrue(dao.removeStudySession("s1", now = 7000L))
        assertFalse(dao.removeStudySession("s1", now = 7001L))
        assertEquals(listOf("s2"), dao.observeAllSessions().first().map { it.id })
        assertEquals(listOf("l2"), dao.observeAllLectureSegments().first().map { it.id })
        assertTrue(dao.getSessionById("s1")!!.isDeleted)
    }

    @Test
    fun `saveSessionReflection persists session notes and revision block atomically`() = runBlocking {
        val session = FocusSessionEntity(
            id = "s1",
            mode = FocusMode.YOUTUBE,
            logicalDateIso = "2026-12-27",
            startedAtMs = 0L,
            endedAtMs = 500L,
            activeStudyMs = 500L
        )
        val revision = RevisionBlockEntity(
            id = "rev",
            topicId = "t",
            subjectPaperId = "p",
            topicTitle = "Topic",
            scheduledAtMs = 5000L
        )
        dao.saveSessionReflection(session.copy(reflectionNote = "done"), revision)
        assertEquals("done", dao.getSessionById("s1")?.reflectionNote)
        assertTrue(dao.observeAllRevisionBlocks().first().any { it.id == "rev" })

        dao.correctLectureSegment("missing", "Ignored", null, now = 10L)
        assertTrue(dao.observeAllLectureSegments().first().isEmpty())
    }

    @Test
    fun `calendar overrides order by start time hide tombstones and clear all rows`() = runBlocking {
        val late = CalendarEventOverrideEntity(id = "o2", localEventTitle = "Late", startMs = 200L, endMs = 300L)
        val early = CalendarEventOverrideEntity(id = "o1", localEventTitle = "Early", startMs = 100L, endMs = 200L)
        dao.upsertCalendarOverrides(listOf(late, early))
        assertEquals(listOf("o1", "o2"), dao.observeAllCalendarOverrides().first().map { it.id })

        dao.softDeleteCalendarOverride("o1", now = 10L)
        assertEquals(listOf("o2"), dao.observeAllCalendarOverrides().first().map { it.id })
        assertEquals(2, dao.getAllCalendarOverridesRaw().size)

        dao.clearCalendarOverrides()
        assertTrue(dao.observeAllCalendarOverrides().first().isEmpty())
        assertTrue(dao.getAllCalendarOverridesRaw().isEmpty())
    }
}
