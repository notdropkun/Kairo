package com.kairos.app

import android.content.Context
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ContinuumVisualFixture {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var container: AppContainer

    @Before
    fun init() {
        hiltRule.inject()
    }

    @Test
    fun populateEmptyReviewApp(): Unit = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("continuumVisualFixture") == "true")
        val context = ApplicationProvider.getApplicationContext<Context>()
        check(context.packageName == "dev.notdropkun.kairo.review2")
        val zone = ZoneId.of("America/New_York")
        val today = LocalDate.now(zone)
        val dao = container.dao
        container.database.withTransaction {
            check(dao.getAllExamGroupsRaw().isEmpty() && dao.getAllSessionsRaw().isEmpty())
            val exam = ExamGroupEntity(id = "fixture-exam", title = "Continuum test exam")
            dao.upsertExamGroup(exam)
            val papers = List(4) { index ->
                SubjectPaperEntity(
                    id = "fixture-paper-$index", examGroupId = exam.id, name = "Test subject ${index + 1}",
                    examDateTimeMs = today.plusDays(14L + index).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
                ).also { dao.upsertSubjectPaper(it) }
            }
            val topics = List(300) { index ->
                SyllabusTopicEntity(
                    id = "fixture-topic-$index", subjectPaperId = papers[index / 75].id,
                    title = "Fixture chapter ${(index + 1).toString().padStart(3, '0')}", orderIndex = index % 75
                )
            }
            dao.upsertTopics(topics)
            dao.upsertSessions(List(168) { index ->
                val day = today.minusDays((index / 24).toLong())
                val start = day.atTime(6, 0).plusMinutes((index % 24) * 15L).atZone(zone).toInstant().toEpochMilli()
                val topic = topics[index]
                FocusSessionEntity(
                    id = "fixture-session-$index", mode = FocusMode.NORMAL, logicalDateIso = day.toString(),
                    subjectPaperId = topic.subjectPaperId, topicId = topic.id,
                    startedAtMs = start, endedAtMs = start + 600_000, activeStudyMs = 600_000
                )
            })
            val dueTopic = topics.first()
            dao.upsertRevisionBlock(RevisionBlockEntity(
                id = "fixture-revision", topicId = dueTopic.id, subjectPaperId = dueTopic.subjectPaperId,
                topicTitle = dueTopic.title, scheduledAtMs = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
                isCompleted = false
            ))
            dao.upsertStudyPlanTasks(topics.take(8).mapIndexed { index, topic ->
                StudyPlanTaskEntity(
                    id = "fixture-task-$index", logicalDateIso = today.minusDays(1).toString(),
                    title = "Fixture task ${index + 1}", subjectPaperId = topic.subjectPaperId,
                    topicId = topic.id, orderIndex = index, estimatedMinutes = 15
                )
            })
        }
        container.preferencesRepository.setHasSeenIntro(true)
        container.preferencesRepository.setRevisionRemindersEnabled(true)
    }
}
