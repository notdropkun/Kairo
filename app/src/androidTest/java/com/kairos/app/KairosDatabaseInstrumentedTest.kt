package com.kairos.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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

/**
 * Runs Room DAO integration checks against real on-device SQLite (in-memory database).
 */
@RunWith(AndroidJUnit4::class)
class KairosDatabaseInstrumentedTest {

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
    fun examHierarchyTopicsAndStudyPlanRoundTripOnDeviceSqlite() = runBlocking {
        dao.upsertExamGroup(ExamGroupEntity(id = "g", title = "Boards", orderIndex = 1))
        dao.upsertSubjectPaper(
            SubjectPaperEntity(
                id = "p",
                examGroupId = "g",
                name = "Physics",
                examDateTimeMs = 4_102_444_800_000L
            )
        )
        dao.upsertTopics(
            listOf(
                SyllabusTopicEntity(id = "t2", subjectPaperId = "p", title = "Optics", orderIndex = 2),
                SyllabusTopicEntity(id = "t1", subjectPaperId = "p", title = "Mechanics", orderIndex = 1)
            )
        )
        assertEquals(listOf("t1", "t2"), dao.getTopicsForPaperOnce("p").map { it.id })

        dao.updateTopicStatus("t1", TopicStatus.REVISED, now = 10L)
        dao.updateTopicRating("t1", 5, now = 11L)
        dao.updatePaperRating("p", 4, now = 12L)
        dao.softDeleteTopic("t2", now = 13L)
        assertEquals(4, dao.getSubjectPaperById("p")?.masteryRating)
        assertEquals(listOf("t1"), dao.observeAllTopics().first().map { it.id })
        assertEquals(2, dao.getAllTopicsRaw().size)

        dao.upsertStudyPlanTasks(
            listOf(
                StudyPlanTaskEntity(id = "task-b", logicalDateIso = "2026-12-27", title = "Two", orderIndex = 1),
                StudyPlanTaskEntity(id = "task-a", logicalDateIso = "2026-12-27", title = "One", orderIndex = 0)
            )
        )
        assertEquals(listOf("task-a", "task-b"), dao.observeAllStudyPlanTasks().first().map { it.id })
        dao.setStudyPlanTaskCompleted("task-a", true, now = 20L)
        dao.setStudyPlanTaskDismissed("task-b", true, now = 21L)
        val tasks = dao.observeAllStudyPlanTasks().first().associateBy { it.id }
        assertTrue(tasks.getValue("task-a").isCompleted)
        assertTrue(tasks.getValue("task-b").isDismissed)
        dao.softDeleteStudyPlanTask("task-a", now = 22L)
        assertEquals(listOf("task-b"), dao.observeAllStudyPlanTasks().first().map { it.id })
    }

    @Test
    fun sessionJourneyRemovalAndReflectionAreTransactional() = runBlocking {
        val session = FocusSessionEntity(
            id = "s1",
            mode = FocusMode.NORMAL,
            logicalDateIso = "2026-12-27",
            startedAtMs = 0L,
            endedAtMs = 2_000L,
            activeStudyMs = 1_500L
        )
        val other = session.copy(id = "s2", startedAtMs = 3_000L, endedAtMs = 4_000L)
        val lecture = LectureSegmentEntity(
            id = "l1",
            focusSessionId = "s1",
            lectureKey = "k1",
            title = "Lecture 1",
            channelName = "Channel",
            startedAtMs = 1L,
            endedAtMs = 2L,
            watchedMs = 1L
        )
        dao.saveSessionJourney(session, listOf(lecture))
        dao.saveSessionJourney(other, emptyList())
        assertEquals(1, dao.observeAllLectureSegments().first().size)

        val revision = RevisionBlockEntity(
            id = "r1",
            topicId = "t",
            subjectPaperId = "p",
            topicTitle = "Topic",
            scheduledAtMs = 5_000L
        )
        dao.saveSessionReflection(session.copy(reflectionNote = "done", reflectionConfidence = null), revision)
        assertEquals("done", dao.getSessionById("s1")?.reflectionNote)
        assertEquals(listOf("r1"), dao.observeAllRevisionBlocks().first().map { it.id })

        assertTrue(dao.removeStudySession("s1", now = 7_000L))
        assertFalse(dao.removeStudySession("s1", now = 7_001L))
        assertEquals(listOf("s2"), dao.observeAllSessions().first().map { it.id })
        assertTrue(dao.observeAllLectureSegments().first().isEmpty())
        assertTrue(dao.getSessionById("s1")!!.isDeleted)
    }

    @Test
    fun revisionsAndCalendarOverridesHonorGuardsAndTombstones() = runBlocking {
        dao.upsertRevisionBlock(
            RevisionBlockEntity(
                id = "r1",
                topicId = "t",
                subjectPaperId = "p",
                topicTitle = "Topic",
                scheduledAtMs = 1_000L
            )
        )
        dao.setRevisionCompleted("r1", true, now = 2_000L)
        dao.rescheduleRevision("r1", 9_000L, now = 3_000L)
        dao.skipRevision("r1", now = 3_100L)
        val completed = dao.observeAllRevisionBlocks().first().single()
        assertTrue(completed.isCompleted)
        assertEquals(1_000L, completed.scheduledAtMs)
        assertEquals(2_000L, completed.completedAtMs)

        dao.setRevisionCompleted("r1", false, now = 4_000L)
        assertNull(dao.observeAllRevisionBlocks().first().single().completedAtMs)
        dao.skipRevision("r1", now = 5_000L)
        assertTrue(dao.observeAllRevisionBlocks().first().isEmpty())
        assertTrue(dao.getAllRevisionBlocksRaw().single().isDeleted)

        dao.upsertCalendarOverrides(
            listOf(
                CalendarEventOverrideEntity(id = "o2", localEventTitle = "Late", startMs = 200L, endMs = 300L),
                CalendarEventOverrideEntity(id = "o1", localEventTitle = "Early", startMs = 100L, endMs = 200L)
            )
        )
        assertEquals(listOf("o1", "o2"), dao.observeAllCalendarOverrides().first().map { it.id })
        dao.softDeleteCalendarOverride("o1", now = 10L)
        assertEquals(listOf("o2"), dao.observeAllCalendarOverrides().first().map { it.id })
        dao.clearCalendarOverrides()
        assertTrue(dao.getAllCalendarOverridesRaw().isEmpty())
    }
}
