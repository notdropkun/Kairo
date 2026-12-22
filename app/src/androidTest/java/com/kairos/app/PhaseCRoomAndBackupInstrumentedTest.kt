package com.kairos.app

import android.content.Context
import android.content.ContextWrapper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kairos.app.backup.BackupResult
import com.kairos.app.backup.KairosBackupManager
import com.kairos.app.data.local.CalendarEventOverrideEntity
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.KairosDatabase
import com.kairos.app.data.local.LectureNoteEntity
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.data.local.LocalResourceEntity
import com.kairos.app.data.local.LocalResourceStore
import com.kairos.app.data.local.MockTestAttemptEntity
import com.kairos.app.data.local.QuestionPracticeLogEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class PhaseCRoomAndBackupInstrumentedTest {

    @Test
    fun migration_3_to_10_preserves_existing_data_without_destructive_fallback() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_mig_3_4_${System.currentTimeMillis()}"
        ctx.deleteDatabase(dbName)

        // Create an authentic v3 database manually and insert v3 rows
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `exam_groups` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `colorHex` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `subject_papers` (`id` TEXT NOT NULL, `examGroupId` TEXT NOT NULL, `name` TEXT NOT NULL, `examDateTimeMs` INTEGER NOT NULL, `targetHours` REAL NOT NULL, `maxMarks` INTEGER NOT NULL, `priority` INTEGER NOT NULL, `masteryRating` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`examGroupId`) REFERENCES `exam_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subject_papers_examGroupId` ON `subject_papers` (`examGroupId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `syllabus_topics` (`id` TEXT NOT NULL, `subjectPaperId` TEXT NOT NULL, `title` TEXT NOT NULL, `status` TEXT NOT NULL, `confidence` TEXT, `masteryRating` INTEGER NOT NULL, `orderIndex` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`subjectPaperId`) REFERENCES `subject_papers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_syllabus_topics_subjectPaperId` ON `syllabus_topics` (`subjectPaperId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` TEXT NOT NULL, `mode` TEXT NOT NULL, `subjectPaperId` TEXT, `topicId` TEXT, `logicalDateIso` TEXT NOT NULL, `startedAtMs` INTEGER NOT NULL, `endedAtMs` INTEGER NOT NULL, `activeStudyMs` INTEGER NOT NULL, `restMs` INTEGER NOT NULL, `extensionsUsedMin` INTEGER NOT NULL, `reflectionConfidence` TEXT, `reflectionNote` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_subjectPaperId` ON `focus_sessions` (`subjectPaperId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_logicalDateIso` ON `focus_sessions` (`logicalDateIso`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `lecture_segments` (`id` TEXT NOT NULL, `focusSessionId` TEXT NOT NULL, `subjectPaperId` TEXT, `lectureKey` TEXT NOT NULL, `title` TEXT NOT NULL, `channelName` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `startedAtMs` INTEGER NOT NULL, `endedAtMs` INTEGER NOT NULL, `watchedMs` INTEGER NOT NULL, `lastPositionMs` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`focusSessionId`) REFERENCES `focus_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lecture_segments_focusSessionId` ON `lecture_segments` (`focusSessionId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lecture_segments_subjectPaperId` ON `lecture_segments` (`subjectPaperId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `lecture_notes` (`id` TEXT NOT NULL, `lectureKey` TEXT NOT NULL, `lectureTitle` TEXT NOT NULL, `channelName` TEXT NOT NULL, `subjectPaperId` TEXT, `timestampMs` INTEGER NOT NULL, `noteText` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lecture_notes_lectureKey` ON `lecture_notes` (`lectureKey`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lecture_notes_subjectPaperId` ON `lecture_notes` (`subjectPaperId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `revision_blocks` (`id` TEXT NOT NULL, `topicId` TEXT NOT NULL, `subjectPaperId` TEXT NOT NULL, `topicTitle` TEXT NOT NULL, `scheduledAtMs` INTEGER NOT NULL, `calendarEventId` INTEGER, `isCompleted` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_revision_blocks_topicId` ON `revision_blocks` (`topicId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_revision_blocks_subjectPaperId` ON `revision_blocks` (`subjectPaperId`)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.use { db ->
            db.execSQL("INSERT INTO exam_groups VALUES ('eg1','Boards','Notes',5211336,1000,1000,0,'dev1')")
            db.execSQL("INSERT INTO subject_papers VALUES ('sp1','eg1','Physics',1799999999000,40.0,70,3,4,1000,1000,0,'dev1')")
            db.execSQL("INSERT INTO syllabus_topics VALUES ('st1','sp1','Electrostatics','REVISED','SOLID',4,0,1000,1000,0,'dev1')")
            db.execSQL("INSERT INTO focus_sessions VALUES ('fs1','NORMAL','sp1','st1','2026-12-17',1000,2800000,2700000,0,0,'SOLID','clean',1000,1000,0,'dev1')")
            db.execSQL("INSERT INTO lecture_segments VALUES ('ls1','fs1','sp1','legacy','Lecture','Channel',50000,1000,2000,1000,7000,1000,1000,0,'dev1')")
        }
        helper.close()

        val roomDb = Room.databaseBuilder(ctx, KairosDatabase::class.java, dbName)
            .addMigrations(KairosDatabase.MIGRATION_1_2, KairosDatabase.MIGRATION_2_3, KairosDatabase.MIGRATION_3_4,
                KairosDatabase.MIGRATION_4_5, KairosDatabase.MIGRATION_5_6, KairosDatabase.MIGRATION_6_7,
                KairosDatabase.MIGRATION_7_8, KairosDatabase.MIGRATION_8_9, KairosDatabase.MIGRATION_9_10)
            .build()

        runBlocking {
            val groups = roomDb.dao().getAllExamGroupsRaw()
            assertEquals(1, groups.size)
            assertEquals("Boards", groups.first().title)
            val papers = roomDb.dao().getAllSubjectPapersRaw()
            assertEquals(1, papers.size)
            assertEquals(70, papers.first().maxMarks)
            val topics = roomDb.dao().getAllTopicsRaw()
            assertEquals(TopicStatus.REVISED, topics.first().status)
            val sessions = roomDb.dao().getAllSessionsRaw()
            assertEquals(2700000L, sessions.first().activeStudyMs)
            val lecture = roomDb.dao().getAllLectureSegmentsRaw().single()
            assertEquals(7000L, lecture.lastPositionMs)
            assertNull(lecture.manualResourceUrl)
            assertNull(lecture.startPositionMs)
        }
        roomDb.close()
        ctx.deleteDatabase(dbName)
    }

    @Test
    fun journal_keeps_separate_segments_and_corrections_without_changing_study_time(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.inMemoryDatabaseBuilder(context, KairosDatabase::class.java).build()
        try {
            val dao = room.dao()
            val session = FocusSessionEntity(
                id = "journey", mode = FocusMode.YOUTUBE, logicalDateIso = "2026-12-21",
                startedAtMs = 1000, endedAtMs = 9000, activeStudyMs = 5500, restMs = 1500,
                breakTimeline = "3500,5000"
            )
            val a = LectureSegmentEntity(
                id = "a", focusSessionId = session.id, lectureKey = "A", title = "A", channelName = "",
                startedAtMs = 1000, endedAtMs = 3500, watchedMs = 2500,
                startPositionMs = 0, lastPositionMs = 2500
            )
            val b = LectureSegmentEntity(
                id = "b", focusSessionId = session.id, lectureKey = "B", title = "B", channelName = "",
                startedAtMs = 6000, endedAtMs = 9000, watchedMs = 3000, lastPositionMs = -1
            )
            dao.saveSessionJourney(session.copy(endedAtMs = 3500, activeStudyMs = 2500), listOf(a))
            dao.saveSessionJourney(session, listOf(a, b))
            dao.correctLectureSegment(b.id, "Lecture B", "https://example.org/b")
            assertEquals(5500L, dao.getAllSessionsRaw().single().activeStudyMs)
            assertEquals("3500,5000", dao.getAllSessionsRaw().single().breakTimeline)
            val segments = dao.getAllLectureSegmentsRaw().associateBy { it.id }
            assertEquals(5500L, segments.values.sumOf { it.watchedMs })
            assertEquals("Lecture B", segments.getValue("b").title)
            assertEquals("https://example.org/b", segments.getValue("b").manualResourceUrl)
            assertEquals(-1L, segments.getValue("b").lastPositionMs)
            dao.softDeleteLectureSegment(b.id)
            assertEquals(listOf("a"), dao.observeAllLectureSegments().first().map { it.id })
            assertEquals(5500L, dao.getAllSessionsRaw().single().activeStudyMs)

            val unrelated = session.copy(id = "other-session", mode = FocusMode.NORMAL)
            dao.upsertSession(unrelated)
            dao.upsertLectureNote(LectureNoteEntity(
                lectureKey = "A", lectureTitle = "A", channelName = "",
                timestampMs = 1_000, noteText = "Keep this note"
            ))
            assertTrue(dao.removeStudySession(session.id, now = 10_000))
            assertFalse(dao.removeStudySession(session.id, now = 11_000))
            assertEquals(listOf(unrelated.id), dao.observeAllSessions().first().map { it.id })
            assertTrue(dao.observeAllLectureSegments().first().isEmpty())
            assertEquals("Keep this note", dao.observeAllLectureNotes().first().single().noteText)
        } finally {
            room.close()
        }
    }

    @Test
    fun backup_and_restore_roundtrip_and_failure_rollback(): Unit = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val testId = java.util.UUID.randomUUID().toString()
        val root = File(app.cacheDir, "backup-test-$testId").apply { mkdirs() }
        val isolatedPrefs = "backup-test-$testId"
        val ctx = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }
            override fun getCacheDir(): File = root
            override fun getSharedPreferences(name: String?, mode: Int) =
                app.getSharedPreferences("$isolatedPrefs-$name", mode)
        }
        val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(root, "test.preferences_pb")
        }
        val db = Room.inMemoryDatabaseBuilder(app, KairosDatabase::class.java).build()
        try {
            verifyBackup(ctx, db, UserPreferencesRepository(ctx, dataStore))
        } finally {
            db.close()
            storeScope.cancel()
            app.deleteSharedPreferences("$isolatedPrefs-kairos_widget_prefs")
            root.deleteRecursively()
        }
    }

    private suspend fun verifyBackup(ctx: Context, db: KairosDatabase, prefsRepo: UserPreferencesRepository) {
        val dao = db.dao()

        // Seed comprehensive state across all 12 tables, prefs, widget prefs, and resource bytes
        dao.upsertExamGroup(ExamGroupEntity(id = "bk_eg", title = "JEE Main 2027", orderIndex = 2, presetId = "JEE_MAIN"))
        dao.upsertSubjectPaper(SubjectPaperEntity(id = "bk_sp", examGroupId = "bk_eg", name = "Physics", examDateTimeMs = 1800000000000L))
        dao.upsertTopic(SyllabusTopicEntity(id = "bk_st", subjectPaperId = "bk_sp", title = "Optics", status = TopicStatus.NOT_STARTED))
        dao.setExamArchived("bk_eg", 5000L)
        dao.upsertSession(FocusSessionEntity(id = "bk_fs", mode = FocusMode.NORMAL, subjectPaperId = "bk_sp", topicId = "bk_st", logicalDateIso = "2026-12-18", startedAtMs = 1000L, endedAtMs = 2000L, activeStudyMs = 1000L))
        dao.upsertLectureSegments(listOf(LectureSegmentEntity(id = "bk_ls", focusSessionId = "bk_fs", subjectPaperId = "bk_sp", lectureKey = "k", title = "L1", channelName = "Ch", startedAtMs = 1000L, endedAtMs = 2000L, watchedMs = 1000L, startPositionMs = 500L, lastPositionMs = 1500L, manualResourceUrl = "https://example.org/lecture")))
        dao.upsertLectureNote(LectureNoteEntity(id = "bk_ln", lectureKey = "k", lectureTitle = "L1", channelName = "Ch", subjectPaperId = "bk_sp", timestampMs = 500L, noteText = "Check formula"))
        dao.upsertRevisionBlock(RevisionBlockEntity(id = "bk_rb", topicId = "bk_st", subjectPaperId = "bk_sp", topicTitle = "Optics", scheduledAtMs = 5000L, isCompleted = false))
        dao.saveSessionReflection(dao.getAllSessionsRaw().single().copy(reflectionConfidence = com.kairos.app.data.local.ConfidenceRating.ROUGH),
            RevisionBlockEntity(id = "reflection-bk_fs", topicId = "bk_st", subjectPaperId = "bk_sp", topicTitle = "Optics",
                scheduledAtMs = 6000L, sourceSessionId = "bk_fs"))
        dao.rescheduleRevision("reflection-bk_fs", 7000L)
        dao.setRevisionCompleted("reflection-bk_fs", true, now = 8000L)
        dao.upsertStudyPlanTask(StudyPlanTaskEntity(id = "bk_spt_checked", logicalDateIso = "2026-12-18", title = "Checked",
            isCompleted = true, isDismissed = false, plannedStartMs = 7000L, previousPlanDate = "2026-12-17"))
        dao.upsertStudyPlanTask(StudyPlanTaskEntity(id = "bk_spt_unchecked", logicalDateIso = "2026-12-18", title = "Unchecked", isCompleted = false, isDismissed = true))
        dao.upsertPracticeLog(QuestionPracticeLogEntity(id = "bk_pl", subjectPaperId = "bk_sp", topicId = "bk_st", logicalDateIso = "2026-12-18", correctCount = 12, incorrectCount = 3, skippedCount = 1))
        dao.upsertMockAttempt(MockTestAttemptEntity(id = "bk_ma", subjectPaperId = "bk_sp", topicId = "bk_st", testLabel = "Mock 1", testDateIso = "2026-12-18", obtainedMarks = 48.0, maxMarks = 60.0))
        dao.upsertCalendarOverride(CalendarEventOverrideEntity(id = "bk_co", localEventTitle = "Test Event", startMs = 1000L, endMs = 2000L, priority = 3))

        val resDir = LocalResourceStore.rootDir(ctx)
        val resFile = File(resDir, "sample_notes.pdf").apply { writeText("PDF_BYTES_VERIFIED") }
        val resSha = LocalResourceStore.sha256(resFile)
        dao.upsertLocalResource(
            LocalResourceEntity(
                id = "bk_lr",
                subjectPaperId = "bk_sp",
                topicId = "bk_st",
                title = "Sample Notes",
                mimeType = "application/pdf",
                relativePath = "sample_notes.pdf",
                originalFileName = "sample_notes.pdf",
                sizeBytes = resFile.length(),
                sha256 = resSha
            )
        )
        dao.upsertLocalResource(LocalResourceEntity(
            id = "bk_web", subjectPaperId = "bk_sp", topicId = "bk_st", title = "Class notes",
            mimeType = "text/uri-list", relativePath = "", originalFileName = "", sizeBytes = 0, sha256 = "",
            webUrl = "https://example.org/notes"
        ))

        prefsRepo.setCalendarPriority("test-calendar", 3)
        prefsRepo.setCutoffTime(5, 35)
        prefsRepo.setHasSeenIntro(true)
        prefsRepo.setHasCompletedTour(false) // explicit false must survive!
        prefsRepo.setStudentName("Aarav")
        prefsRepo.addVaultItem("Newton II", "F = ma", "Formula", 0xFF4D74C8)
        ctx.getSharedPreferences("kairos_widget_prefs", Context.MODE_PRIVATE).edit().putInt("calendar_month_offset", 2).commit()

        val exportFile = File(ctx.cacheDir, "roundtrip_test.kbackup")
        val exportResult = KairosBackupManager.exportToUri(ctx, db, prefsRepo, Uri.fromFile(exportFile))
        assertTrue(exportResult is BackupResult.Success)

        // Update a parent in place and verify Room does not cascade-delete the lecture.
        dao.upsertSession(dao.getAllSessionsRaw().single().copy(reflectionNote = "Updated"))
        assertEquals(1, dao.getAllLectureSegmentsRaw().size)

        // Mutate the isolated fixture before restoring.
        dao.clearExamGroups()
        dao.clearStudyPlanTasks()
        dao.clearLocalResources()
        resFile.delete()
        prefsRepo.setCutoffTime(1, 0)
        prefsRepo.setStudentName("Wiped")

        // Inspect & Restore
        val preview = KairosBackupManager.inspectBackupUri(ctx, Uri.fromFile(exportFile)).getOrThrow()
        assertEquals(2, preview.counts["study_plan_tasks"])
        assertTrue(preview.attachmentCount >= 1)

        val restoreResult = KairosBackupManager.restoreFromPreview(ctx, db, prefsRepo, preview)
        assertTrue(restoreResult is BackupResult.Success)
        assertEquals(5000L, dao.getAllExamGroupsRaw().single().archivedAtMs)
        dao.setExamArchived("bk_eg", null)
        assertNull(dao.getAllExamGroupsRaw().single().archivedAtMs)
        assertEquals("bk_sp", dao.getAllTopicsRaw().single().subjectPaperId)
        assertEquals("https://example.org/notes", dao.getLocalResourceById("bk_web")?.webUrl)
        assertEquals("bk_st", dao.getLocalResourceById("bk_web")?.topicId)
        val reflectionRevision = dao.getAllRevisionBlocksRaw().single { it.id == "reflection-bk_fs" }
        assertEquals("bk_fs", reflectionRevision.sourceSessionId)
        assertEquals(7000L, reflectionRevision.scheduledAtMs)
        assertEquals(8000L, reflectionRevision.completedAtMs)
        assertEquals(TopicStatus.NOT_STARTED, dao.getAllTopicsRaw().single().status)

        // Verify exact logical state + unchecked/false distinctions + file SHA-256
        val restoredPrefs = prefsRepo.preferencesFlow.first()
        assertEquals("Aarav", restoredPrefs.studentName)
        assertEquals(5, restoredPrefs.studyDayCutoffHour)
        assertEquals(35, restoredPrefs.studyDayCutoffMinute)
        assertEquals(mapOf("test-calendar" to 3), restoredPrefs.calendarPriorities)
        val lecture = dao.getAllLectureSegmentsRaw().single()
        assertEquals(500L, lecture.startPositionMs)
        assertEquals(1500L, lecture.lastPositionMs)
        assertEquals("https://example.org/lecture", lecture.manualResourceUrl)
        assertTrue(restoredPrefs.hasSeenIntro)
        assertFalse(restoredPrefs.hasCompletedTour)
        assertTrue(restoredPrefs.vaultItems.any { it.title == "Newton II" })
        assertEquals(2, ctx.getSharedPreferences("kairos_widget_prefs", Context.MODE_PRIVATE).getInt("calendar_month_offset", 0))

        val restoredTasks = dao.getAllStudyPlanTasksRaw().associateBy { it.id }
        assertTrue(restoredTasks["bk_spt_checked"]!!.isCompleted)
        assertEquals(7000L, restoredTasks["bk_spt_checked"]?.plannedStartMs)
        assertEquals("2026-12-17", restoredTasks["bk_spt_checked"]?.previousPlanDate)
        assertFalse(restoredTasks["bk_spt_unchecked"]!!.isCompleted)
        assertTrue(restoredTasks["bk_spt_unchecked"]!!.isDismissed)

        val restoredRes = LocalResourceStore.resolveFile(ctx, "sample_notes.pdf")!!
        assertTrue(restoredRes.exists())
        assertEquals(resSha, LocalResourceStore.sha256(restoredRes))

        val historyExport = File(ctx.cacheDir, "history.json")
        assertTrue(KairosBackupManager.exportStudyHistory(ctx, db, Uri.fromFile(historyExport)))
        val exported = org.json.JSONObject(historyExport.readText())
        assertEquals("bk_st", exported.getJSONArray("sessions").getJSONObject(0).getString("topicId"))
        assertEquals("https://example.org/lecture", exported.getJSONArray("lectures").getJSONObject(0).getString("manualResourceUrl"))

        val legacy = File(ctx.cacheDir, "legacy-format.kbackup")
        rewriteBackup(exportFile, legacy, version = 1)
        val legacyPreview = KairosBackupManager.inspectBackupUri(ctx, Uri.fromFile(legacy)).getOrThrow()
        assertEquals(1, legacyPreview.formatVersion)
        KairosBackupManager.discardPreview(legacyPreview)
        val duplicate = File(ctx.cacheDir, "duplicate-record.kbackup")
        rewriteBackup(exportFile, duplicate) { database ->
            val sessions = database.getJSONArray("focus_sessions")
            sessions.put(sessions.getJSONObject(0))
        }
        assertTrue(KairosBackupManager.inspectBackupUri(ctx, Uri.fromFile(duplicate)).isFailure)
        val inconsistent = File(ctx.cacheDir, "invalid-link.kbackup")
        rewriteBackup(exportFile, inconsistent) { database ->
            database.getJSONArray("subject_papers").getJSONObject(0).put("examGroupId", "missing")
        }
        val invalidLink = KairosBackupManager.inspectBackupUri(ctx, Uri.fromFile(inconsistent)).getOrThrow()
        assertTrue(KairosBackupManager.restoreFromPreview(ctx, db, prefsRepo, invalidLink) is BackupResult.Failure)
        assertEquals("bk_eg", dao.getAllSubjectPapersRaw().single().examGroupId)
        assertEquals(resSha, LocalResourceStore.sha256(LocalResourceStore.resolveFile(ctx, "sample_notes.pdf")!!))

        // Reject path-traversal archive and preserve live state intact
        val badZip = File(ctx.cacheDir, "bad_traversal.kbackup")
        ZipOutputStream(FileOutputStream(badZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        val badInspect = KairosBackupManager.inspectBackupUri(ctx, Uri.fromFile(badZip))
        assertTrue(badInspect.isFailure)
        assertEquals("Aarav", prefsRepo.preferencesFlow.first().studentName)

        exportFile.delete()
        badZip.delete()
    }

    private fun rewriteBackup(source: File, destination: File, version: Int = 2, edit: (org.json.JSONObject) -> Unit = {}) {
        java.util.zip.ZipFile(source).use { zip ->
            val manifest = org.json.JSONObject(zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().use { it.readText() })
            val database = org.json.JSONObject(zip.getInputStream(zip.getEntry("database.json")).bufferedReader().use { it.readText() })
            edit(database)
            val bytes = database.toString().toByteArray(Charsets.UTF_8)
            val checksum = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            manifest.put("formatVersion", version)
            manifest.getJSONObject("payloadChecksums").put("database.json", checksum)
            ZipOutputStream(destination.outputStream()).use { output ->
                zip.entries().asSequence().filterNot { it.isDirectory }.forEach { entry ->
                    output.putNextEntry(ZipEntry(entry.name))
                    when (entry.name) {
                        "manifest.json" -> output.write(manifest.toString().toByteArray(Charsets.UTF_8))
                        "database.json" -> output.write(bytes)
                        else -> zip.getInputStream(entry).use { it.copyTo(output) }
                    }
                    output.closeEntry()
                }
            }
        }
    }
}
