package com.kairos.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

class KairosTypeConverters {
    @TypeConverter fun fromTopicStatus(v: TopicStatus): String = v.name
    @TypeConverter fun toTopicStatus(v: String): TopicStatus = TopicStatus.valueOf(v)

    @TypeConverter fun fromFocusMode(v: FocusMode): String = v.name
    @TypeConverter fun toFocusMode(v: String): FocusMode = FocusMode.valueOf(v)

    @TypeConverter fun fromConfidence(v: ConfidenceRating?): String? = v?.name
    @TypeConverter fun toConfidence(v: String?): ConfidenceRating? = v?.let { ConfidenceRating.valueOf(it) }
}

@Dao
interface KairosDao {

    // Exams & Syllabus
    @Query("SELECT * FROM exam_groups WHERE isDeleted = 0 ORDER BY orderIndex ASC, createdAtMs DESC")
    fun observeExamGroups(): Flow<List<ExamGroupEntity>>

    @Upsert
    suspend fun upsertExamGroup(group: ExamGroupEntity)

    @Upsert
    suspend fun upsertExamGroups(groups: List<ExamGroupEntity>)

    @Query("UPDATE exam_groups SET orderIndex = :orderIndex, updatedAtMs = :now WHERE id = :id")
    suspend fun updateExamGroupOrder(id: String, orderIndex: Int, now: Long = System.currentTimeMillis())

    @Query("UPDATE exam_groups SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteExamGroup(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE exam_groups SET archivedAtMs = :archivedAtMs, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun setExamArchived(id: String, archivedAtMs: Long?, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM subject_papers WHERE isDeleted = 0 ORDER BY examDateTimeMs ASC")
    fun observeAllSubjectPapers(): Flow<List<SubjectPaperEntity>>

    @Upsert
    suspend fun upsertSubjectPaper(paper: SubjectPaperEntity)

    @Upsert
    suspend fun upsertSubjectPapers(papers: List<SubjectPaperEntity>)

    @Query("UPDATE subject_papers SET examDateTimeMs = :dateMs, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun updateSubjectExamDateOnly(id: String, dateMs: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE exam_groups SET datasetVersion = :version, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun updateExamGroupDatasetVersionOnly(id: String, version: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE subject_papers SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteSubjectPaper(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE subject_papers SET isDeleted = 1, updatedAtMs = :now WHERE id IN (:ids)")
    suspend fun softDeleteSubjectPapers(ids: List<String>, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM subject_papers WHERE id = :id LIMIT 1")
    suspend fun getSubjectPaperById(id: String): SubjectPaperEntity?

    @Query("SELECT * FROM syllabus_topics WHERE subjectPaperId = :paperId AND isDeleted = 0 ORDER BY orderIndex ASC, createdAtMs ASC")
    suspend fun getTopicsForPaperOnce(paperId: String): List<SyllabusTopicEntity>

    @Query("SELECT * FROM syllabus_topics WHERE isDeleted = 0 ORDER BY orderIndex ASC, createdAtMs ASC")
    fun observeAllTopics(): Flow<List<SyllabusTopicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopics(topics: List<SyllabusTopicEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTopic(topic: SyllabusTopicEntity)

    @Query("UPDATE syllabus_topics SET status = :status, updatedAtMs = :now WHERE id = :id")
    suspend fun updateTopicStatus(id: String, status: TopicStatus, now: Long = System.currentTimeMillis())

    @Query("UPDATE syllabus_topics SET masteryRating = :rating, updatedAtMs = :now WHERE id = :id")
    suspend fun updateTopicRating(id: String, rating: Int, now: Long = System.currentTimeMillis())

    @Query("UPDATE subject_papers SET masteryRating = :rating, updatedAtMs = :now WHERE id = :id")
    suspend fun updatePaperRating(id: String, rating: Int, now: Long = System.currentTimeMillis())

    @Query("UPDATE syllabus_topics SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteTopic(id: String, now: Long = System.currentTimeMillis())

    // Focus Sessions & Lecture Journey
    @Query("SELECT * FROM focus_sessions WHERE isDeleted = 0 ORDER BY startedAtMs DESC")
    fun observeAllSessions(): Flow<List<FocusSessionEntity>>

    @Upsert
    suspend fun upsertSession(session: FocusSessionEntity)

    @Upsert
    suspend fun upsertSessions(sessions: List<FocusSessionEntity>)

    @Update
    suspend fun updateSession(session: FocusSessionEntity)

    @Query("SELECT * FROM focus_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): FocusSessionEntity?

    @Query("UPDATE focus_sessions SET isDeleted = 1, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun markSessionRemoved(id: String, now: Long): Int

    @Query("UPDATE lecture_segments SET isDeleted = 1, updatedAtMs = :now WHERE focusSessionId = :sessionId AND isDeleted = 0")
    suspend fun markSessionLecturesRemoved(sessionId: String, now: Long)

    @Transaction
    suspend fun removeStudySession(id: String, now: Long = System.currentTimeMillis()): Boolean {
        if (markSessionRemoved(id, now) == 0) return false
        markSessionLecturesRemoved(id, now)
        return true
    }

    @Query("SELECT * FROM lecture_segments WHERE isDeleted = 0 ORDER BY startedAtMs DESC")
    fun observeAllLectureSegments(): Flow<List<LectureSegmentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLectureSegments(segments: List<LectureSegmentEntity>)

    @Transaction
    suspend fun saveSessionJourney(session: FocusSessionEntity, segments: List<LectureSegmentEntity>) {
        upsertSession(session)
        if (segments.isNotEmpty()) upsertLectureSegments(segments)
    }

    @Transaction
    suspend fun saveSessionReflection(session: FocusSessionEntity, revision: RevisionBlockEntity?) {
        upsertSession(session)
        if (revision != null) upsertRevisionBlock(revision)
    }

    @Query("UPDATE lecture_segments SET title = :title, manualResourceUrl = :url, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun correctLectureSegment(id: String, title: String, url: String?, now: Long = System.currentTimeMillis())

    @Query("UPDATE lecture_segments SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteLectureSegment(id: String, now: Long = System.currentTimeMillis())

    @Query("SELECT * FROM lecture_notes WHERE isDeleted = 0 ORDER BY createdAtMs DESC")
    fun observeAllLectureNotes(): Flow<List<LectureNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLectureNote(note: LectureNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLectureNotes(notes: List<LectureNoteEntity>)

    @Query("UPDATE lecture_notes SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteLectureNote(id: String, now: Long = System.currentTimeMillis())

    // Revision Blocks
    @Query("SELECT * FROM revision_blocks WHERE isDeleted = 0 ORDER BY scheduledAtMs ASC")
    fun observeAllRevisionBlocks(): Flow<List<RevisionBlockEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRevisionBlock(block: RevisionBlockEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRevisionBlocks(blocks: List<RevisionBlockEntity>)

    @Query("UPDATE revision_blocks SET isCompleted = :completed, completedAtMs = CASE WHEN :completed THEN :now ELSE NULL END, updatedAtMs = :now WHERE id = :id AND isDeleted = 0")
    suspend fun setRevisionCompleted(id: String, completed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE revision_blocks SET scheduledAtMs = :dueMs, updatedAtMs = :now WHERE id = :id AND isCompleted = 0 AND isDeleted = 0")
    suspend fun rescheduleRevision(id: String, dueMs: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE revision_blocks SET isDeleted = 1, updatedAtMs = :now WHERE id = :id AND isCompleted = 0")
    suspend fun skipRevision(id: String, now: Long = System.currentTimeMillis())

    // Study Plan Tasks & Embedded Pending Tasks
    @Query("SELECT * FROM study_plan_tasks WHERE isDeleted = 0 ORDER BY logicalDateIso ASC, orderIndex ASC, createdAtMs ASC")
    fun observeAllStudyPlanTasks(): Flow<List<StudyPlanTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyPlanTask(task: StudyPlanTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyPlanTasks(tasks: List<StudyPlanTaskEntity>)

    @Query("UPDATE study_plan_tasks SET isCompleted = :completed, updatedAtMs = :now WHERE id = :id")
    suspend fun setStudyPlanTaskCompleted(id: String, completed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE study_plan_tasks SET isDismissed = :dismissed, updatedAtMs = :now WHERE id = :id")
    suspend fun setStudyPlanTaskDismissed(id: String, dismissed: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE study_plan_tasks SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteStudyPlanTask(id: String, now: Long = System.currentTimeMillis())

    // Question Practice Logs (per chapter)
    @Query("SELECT * FROM question_practice_logs WHERE isDeleted = 0 ORDER BY loggedAtMs DESC")
    fun observeAllPracticeLogs(): Flow<List<QuestionPracticeLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPracticeLog(log: QuestionPracticeLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPracticeLogs(logs: List<QuestionPracticeLogEntity>)

    @Query("UPDATE question_practice_logs SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeletePracticeLog(id: String, now: Long = System.currentTimeMillis())

    // Mock Test Analysis (per chapter)
    @Query("SELECT * FROM mock_test_attempts WHERE isDeleted = 0 ORDER BY testDateIso DESC, createdAtMs DESC")
    fun observeAllMockAttempts(): Flow<List<MockTestAttemptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMockAttempt(attempt: MockTestAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMockAttempts(attempts: List<MockTestAttemptEntity>)

    @Query("UPDATE mock_test_attempts SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteMockAttempt(id: String, now: Long = System.currentTimeMillis())

    // Local Resources (per chapter)
    @Query("SELECT * FROM local_resources WHERE isDeleted = 0 ORDER BY createdAtMs DESC")
    fun observeAllLocalResources(): Flow<List<LocalResourceEntity>>

    @Query("SELECT * FROM local_resources WHERE id = :id AND isDeleted = 0")
    suspend fun getLocalResourceById(id: String): LocalResourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalResource(resource: LocalResourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLocalResources(resources: List<LocalResourceEntity>)

    @Query("UPDATE local_resources SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteLocalResource(id: String, now: Long = System.currentTimeMillis())

    // Calendar Event Overrides & Local Events
    @Query("SELECT * FROM calendar_event_overrides WHERE isDeleted = 0 ORDER BY startMs ASC")
    fun observeAllCalendarOverrides(): Flow<List<CalendarEventOverrideEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendarOverride(override: CalendarEventOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCalendarOverrides(overrides: List<CalendarEventOverrideEntity>)

    @Query("UPDATE calendar_event_overrides SET isDeleted = 1, updatedAtMs = :now WHERE id = :id")
    suspend fun softDeleteCalendarOverride(id: String, now: Long = System.currentTimeMillis())

    // Raw complete-table reads & clears for atomic full Backup & Restore (preserves tombstones too)
    @Query("SELECT * FROM exam_groups") suspend fun getAllExamGroupsRaw(): List<ExamGroupEntity>
    @Query("SELECT * FROM subject_papers") suspend fun getAllSubjectPapersRaw(): List<SubjectPaperEntity>
    @Query("SELECT * FROM syllabus_topics") suspend fun getAllTopicsRaw(): List<SyllabusTopicEntity>
    @Query("SELECT * FROM focus_sessions") suspend fun getAllSessionsRaw(): List<FocusSessionEntity>
    @Query("SELECT * FROM lecture_segments") suspend fun getAllLectureSegmentsRaw(): List<LectureSegmentEntity>
    @Query("SELECT * FROM lecture_notes") suspend fun getAllLectureNotesRaw(): List<LectureNoteEntity>
    @Query("SELECT * FROM revision_blocks") suspend fun getAllRevisionBlocksRaw(): List<RevisionBlockEntity>
    @Query("SELECT * FROM study_plan_tasks") suspend fun getAllStudyPlanTasksRaw(): List<StudyPlanTaskEntity>
    @Query("SELECT * FROM question_practice_logs") suspend fun getAllPracticeLogsRaw(): List<QuestionPracticeLogEntity>
    @Query("SELECT * FROM mock_test_attempts") suspend fun getAllMockAttemptsRaw(): List<MockTestAttemptEntity>
    @Query("SELECT * FROM local_resources") suspend fun getAllLocalResourcesRaw(): List<LocalResourceEntity>
    @Query("SELECT * FROM calendar_event_overrides") suspend fun getAllCalendarOverridesRaw(): List<CalendarEventOverrideEntity>

    @Query("DELETE FROM calendar_event_overrides") suspend fun clearCalendarOverrides()
    @Query("DELETE FROM local_resources") suspend fun clearLocalResources()
    @Query("DELETE FROM mock_test_attempts") suspend fun clearMockAttempts()
    @Query("DELETE FROM question_practice_logs") suspend fun clearPracticeLogs()
    @Query("DELETE FROM study_plan_tasks") suspend fun clearStudyPlanTasks()
    @Query("DELETE FROM revision_blocks") suspend fun clearRevisionBlocks()
    @Query("DELETE FROM lecture_notes") suspend fun clearLectureNotes()
    @Query("DELETE FROM lecture_segments") suspend fun clearLectureSegments()
    @Query("DELETE FROM focus_sessions") suspend fun clearSessions()
    @Query("DELETE FROM syllabus_topics") suspend fun clearTopics()
    @Query("DELETE FROM subject_papers") suspend fun clearSubjectPapers()
    @Query("DELETE FROM exam_groups") suspend fun clearExamGroups()
}
