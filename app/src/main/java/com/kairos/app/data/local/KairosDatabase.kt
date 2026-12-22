package com.kairos.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExamGroupEntity::class,
        SubjectPaperEntity::class,
        SyllabusTopicEntity::class,
        FocusSessionEntity::class,
        LectureSegmentEntity::class,
        LectureNoteEntity::class,
        RevisionBlockEntity::class,
        StudyPlanTaskEntity::class,
        QuestionPracticeLogEntity::class,
        MockTestAttemptEntity::class,
        LocalResourceEntity::class,
        CalendarEventOverrideEntity::class
    ],
    version = 10,
    exportSchema = true
)
@TypeConverters(KairosTypeConverters::class)
abstract class KairosDatabase : RoomDatabase() {
    abstract fun dao(): KairosDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subject_papers ADD COLUMN masteryRating INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE syllabus_topics ADD COLUMN masteryRating INTEGER NOT NULL DEFAULT 3")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subject_papers ADD COLUMN maxMarks INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE subject_papers ADD COLUMN priority INTEGER NOT NULL DEFAULT 2")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exam_groups ADD COLUMN orderIndex INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE exam_groups ADD COLUMN presetId TEXT")
                db.execSQL("ALTER TABLE exam_groups ADD COLUMN datasetVersion TEXT")
                db.execSQL("ALTER TABLE subject_papers ADD COLUMN subjectCode TEXT")
                db.execSQL("ALTER TABLE subject_papers ADD COLUMN isOptional INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE focus_sessions ADD COLUMN studyDayCutoffMinute INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_plan_tasks` (
                        `id` TEXT NOT NULL,
                        `logicalDateIso` TEXT NOT NULL,
                        `subjectPaperId` TEXT,
                        `topicId` TEXT,
                        `title` TEXT NOT NULL,
                        `estimatedMinutes` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `isDismissed` INTEGER NOT NULL,
                        `rescheduledFromDateIso` TEXT,
                        `explanation` TEXT NOT NULL,
                        `isSuggested` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_logicalDateIso` ON `study_plan_tasks` (`logicalDateIso`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_subjectPaperId` ON `study_plan_tasks` (`subjectPaperId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `question_practice_logs` (
                        `id` TEXT NOT NULL,
                        `subjectPaperId` TEXT NOT NULL,
                        `topicId` TEXT NOT NULL,
                        `logicalDateIso` TEXT NOT NULL,
                        `sourceLabel` TEXT NOT NULL,
                        `correctCount` INTEGER NOT NULL,
                        `incorrectCount` INTEGER NOT NULL,
                        `skippedCount` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `loggedAtMs` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_practice_logs_subjectPaperId` ON `question_practice_logs` (`subjectPaperId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_practice_logs_topicId` ON `question_practice_logs` (`topicId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mock_test_attempts` (
                        `id` TEXT NOT NULL,
                        `subjectPaperId` TEXT NOT NULL,
                        `topicId` TEXT NOT NULL,
                        `testLabel` TEXT NOT NULL,
                        `testDateIso` TEXT NOT NULL,
                        `obtainedMarks` REAL NOT NULL,
                        `maxMarks` REAL NOT NULL,
                        `negativeMarkingPerWrong` REAL NOT NULL,
                        `correctCount` INTEGER,
                        `incorrectCount` INTEGER,
                        `skippedCount` INTEGER,
                        `notes` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_subjectPaperId` ON `mock_test_attempts` (`subjectPaperId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mock_test_attempts_topicId` ON `mock_test_attempts` (`topicId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_resources` (
                        `id` TEXT NOT NULL,
                        `subjectPaperId` TEXT NOT NULL,
                        `topicId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `relativePath` TEXT NOT NULL,
                        `originalFileName` TEXT NOT NULL,
                        `sizeBytes` INTEGER NOT NULL,
                        `sha256` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_resources_subjectPaperId` ON `local_resources` (`subjectPaperId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_resources_topicId` ON `local_resources` (`topicId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calendar_event_overrides` (
                        `id` TEXT NOT NULL,
                        `externalEventId` INTEGER,
                        `localEventTitle` TEXT NOT NULL,
                        `localEventDescription` TEXT NOT NULL,
                        `startMs` INTEGER NOT NULL,
                        `endMs` INTEGER NOT NULL,
                        `priority` INTEGER NOT NULL,
                        `calendarId` INTEGER,
                        `isLocalOnly` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deviceId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calendar_event_overrides_externalEventId` ON `calendar_event_overrides` (`externalEventId`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lecture_segments ADD COLUMN startPositionMs INTEGER")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE focus_sessions ADD COLUMN breakTimeline TEXT")
                db.execSQL("ALTER TABLE lecture_segments ADD COLUMN manualResourceUrl TEXT")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_resources ADD COLUMN webUrl TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE revision_blocks ADD COLUMN completedAtMs INTEGER")
                db.execSQL("ALTER TABLE revision_blocks ADD COLUMN sourceSessionId TEXT")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_plan_tasks ADD COLUMN plannedStartMs INTEGER")
                db.execSQL("ALTER TABLE study_plan_tasks ADD COLUMN replanBatch TEXT")
                db.execSQL("ALTER TABLE study_plan_tasks ADD COLUMN previousPlanDate TEXT")
                db.execSQL("ALTER TABLE study_plan_tasks ADD COLUMN previousPlanStartMs INTEGER")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exam_groups ADD COLUMN archivedAtMs INTEGER")
            }
        }

        fun build(context: Context): KairosDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                KairosDatabase::class.java,
                "kairos_db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
                .build()
        }
    }
}
