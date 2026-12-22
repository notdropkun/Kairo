package com.kairos.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class TopicStatus {
    NOT_STARTED,
    LEARNING,
    REVISED,
    CONFIDENT
}

enum class FocusMode {
    NORMAL,
    YOUTUBE
}

enum class ConfidenceRating {
    ROUGH,
    OKAY,
    SOLID
}

@Entity(tableName = "exam_groups")
data class ExamGroupEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val colorHex: Long = 0xFF4F8CFF,
    val orderIndex: Int = 0,
    val presetId: String? = null,
    val datasetVersion: String? = null,
    val archivedAtMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "subject_papers",
    foreignKeys = [
        ForeignKey(
            entity = ExamGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["examGroupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("examGroupId")]
)
data class SubjectPaperEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val examGroupId: String,
    val name: String,
    val examDateTimeMs: Long,
    val targetHours: Float = 20f,
    val maxMarks: Int = 100,
    val priority: Int = 2, // 1 = Low, 2 = Medium, 3 = High
    val masteryRating: Int = 3,
    val subjectCode: String? = null,
    val isOptional: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "syllabus_topics",
    foreignKeys = [
        ForeignKey(
            entity = SubjectPaperEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectPaperId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subjectPaperId")]
)
data class SyllabusTopicEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val subjectPaperId: String,
    val title: String,
    val status: TopicStatus = TopicStatus.NOT_STARTED,
    val confidence: ConfidenceRating? = null,
    val masteryRating: Int = 3,
    val orderIndex: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "focus_sessions",
    indices = [Index("subjectPaperId"), Index("logicalDateIso")]
)
data class FocusSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val mode: FocusMode,
    val subjectPaperId: String? = null,
    val topicId: String? = null,
    val logicalDateIso: String, // YYYY-MM-DD under user's cutoff at time of creation
    val startedAtMs: Long,
    val endedAtMs: Long,
    val activeStudyMs: Long,
    val restMs: Long = 0L,
    val extensionsUsedMin: Int = 0,
    val reflectionConfidence: ConfidenceRating? = null,
    val reflectionNote: String = "",
    val studyDayCutoffMinute: Int = 0,
    val breakTimeline: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "lecture_segments",
    foreignKeys = [
        ForeignKey(
            entity = FocusSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["focusSessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("focusSessionId"), Index("subjectPaperId")]
)
data class LectureSegmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val focusSessionId: String,
    val subjectPaperId: String? = null,
    val lectureKey: String, // normalized title + channel
    val title: String,
    val channelName: String,
    val durationMs: Long = 0L,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val watchedMs: Long,
    val lastPositionMs: Long = 0L,
    val startPositionMs: Long? = null,
    val manualResourceUrl: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "lecture_notes",
    indices = [Index("lectureKey"), Index("subjectPaperId")]
)
data class LectureNoteEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val lectureKey: String,
    val lectureTitle: String,
    val channelName: String,
    val subjectPaperId: String? = null,
    val timestampMs: Long,
    val noteText: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "revision_blocks",
    indices = [Index("topicId"), Index("subjectPaperId")]
)
data class RevisionBlockEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val topicId: String,
    val subjectPaperId: String,
    val topicTitle: String,
    val scheduledAtMs: Long,
    val calendarEventId: Long? = null,
    val isCompleted: Boolean = false,
    val completedAtMs: Long? = null,
    val sourceSessionId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "study_plan_tasks",
    indices = [Index("logicalDateIso"), Index("subjectPaperId")]
)
data class StudyPlanTaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val logicalDateIso: String,
    val subjectPaperId: String? = null,
    val topicId: String? = null,
    val title: String,
    val estimatedMinutes: Int = 30,
    val orderIndex: Int = 0,
    val isCompleted: Boolean = false,
    val isDismissed: Boolean = false,
    val rescheduledFromDateIso: String? = null,
    val plannedStartMs: Long? = null,
    val replanBatch: String? = null,
    val previousPlanDate: String? = null,
    val previousPlanStartMs: Long? = null,
    val explanation: String = "",
    val isSuggested: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "question_practice_logs",
    indices = [Index("subjectPaperId"), Index("topicId")]
)
data class QuestionPracticeLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val subjectPaperId: String,
    val topicId: String,
    val logicalDateIso: String,
    val sourceLabel: String = "",
    val correctCount: Int = 0,
    val incorrectCount: Int = 0,
    val skippedCount: Int = 0,
    val notes: String = "",
    val loggedAtMs: Long = System.currentTimeMillis(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "mock_test_attempts",
    indices = [Index("subjectPaperId"), Index("topicId")]
)
data class MockTestAttemptEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val subjectPaperId: String,
    val topicId: String,
    val testLabel: String,
    val testDateIso: String,
    val obtainedMarks: Double,
    val maxMarks: Double,
    val negativeMarkingPerWrong: Double = 0.0,
    val correctCount: Int? = null,
    val incorrectCount: Int? = null,
    val skippedCount: Int? = null,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "local_resources",
    indices = [Index("subjectPaperId"), Index("topicId")]
)
data class LocalResourceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val subjectPaperId: String,
    val topicId: String,
    val title: String,
    val mimeType: String,
    val relativePath: String,
    val originalFileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val webUrl: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)

@Entity(
    tableName = "calendar_event_overrides",
    indices = [Index("externalEventId")]
)
data class CalendarEventOverrideEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val externalEventId: Long? = null,
    val localEventTitle: String,
    val localEventDescription: String = "",
    val startMs: Long,
    val endMs: Long,
    val priority: Int = 1, // 1=Normal, 2=Important, 3=High
    val calendarId: Long? = null,
    val isLocalOnly: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deviceId: String = ""
)
