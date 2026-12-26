package com.kairos.app.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.kairos.app.BuildConfig
import com.kairos.app.data.local.CalendarEventOverrideEntity
import com.kairos.app.data.local.ConfidenceRating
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
import com.kairos.app.focus.LectureThumbnailStore
import com.kairos.app.notifications.KairosReminderScheduler
import com.kairos.app.widget.KairosWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.ZoneId
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class BackupAttachmentRecord(
    val archivePath: String,
    val originalRelativePath: String,
    val category: String, // "thumbnail", "resource", "profile"
    val sizeBytes: Long,
    val sha256: String
)

data class BackupPreview(
    val stagedZipPath: String,
    val formatVersion: Int,
    val roomSchemaVersion: Int,
    val appVersionName: String,
    val createdAtUtcMs: Long,
    val createdZoneId: String,
    val counts: Map<String, Int>,
    val attachmentCount: Int,
    val totalArchiveBytes: Long,
    val caveats: List<String>
)

sealed interface BackupResult {
    data class Success(val message: String, val counts: Map<String, Int>, val attachmentCount: Int) : BackupResult
    data class Failure(val reason: String) : BackupResult
}

/**
 * Spec §13: Complete-state offline & SAF (local + Google Drive) Backup & Restore.
 * - Exports every Room table (including tombstones), DataStore preferences (minus secrets),
 *   widget prefs, lecture thumbnails, local resource files, and local profile photo.
 * - Validates checksums, traversal/bomb limits, and schema versions before restore.
 * - Captures a reversible pre-restore snapshot and rolls back automatically on any failure.
 */
object KairosBackupManager {

    const val FORMAT_VERSION = 2
    const val MAX_SUPPORTED_SCHEMA = 10
    private const val MAX_ARCHIVE_BYTES = 512L * 1024L * 1024L
    private const val MAX_UNCOMPRESSED_BYTES = 768L * 1024L * 1024L
    private const val WIDGET_PREFS_NAME = com.kairos.app.widget.CalendarWidgetProvider.PREFS_NAME

    private val OS_CAVEATS = listOf(
        "OS-managed permissions (Overlay, Notification Listener, Calendar, Notifications) must be granted again on a fresh install.",
        "Launcher home-screen widget placements are OS-managed and must be re-added manually if missing."
    )

    suspend fun exportToUri(
        context: Context,
        db: KairosDatabase,
        prefsRepo: UserPreferencesRepository,
        targetUri: Uri
    ): BackupResult = withContext(Dispatchers.IO) {
        val stageFile = File(context.cacheDir, "kairos_export_${UUID.randomUUID()}.kbackup")
        try {
            val summary = stageBackupToFile(context, db, prefsRepo, stageFile)
            context.contentResolver.openOutputStream(targetUri, "w")?.use { out ->
                FileInputStream(stageFile).use { input ->
                    input.copyTo(out)
                }
                out.flush()
            } ?: return@withContext BackupResult.Failure("Unable to open destination stream from provider.")

            BackupResult.Success(
                message = "Backup saved (${summary.counts.values.sum()} records, ${summary.attachmentCount} files)",
                counts = summary.counts,
                attachmentCount = summary.attachmentCount
            )
        } catch (t: Throwable) {
            BackupResult.Failure(t.message ?: "Backup export failed")
        } finally {
            runCatching { stageFile.delete() }
        }
    }

    suspend fun exportStudyHistory(context: Context, db: KairosDatabase, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val payload = db.withTransaction {
            val dao = db.dao()
            val sessions = dao.getAllSessionsRaw().filterNot { it.isDeleted }
            val ids = sessions.map { it.id }.toSet()
            JSONObject().apply {
                put("formatVersion", 1)
                put("format", "kairo-study-history")
                put("createdAtUtcMs", System.currentTimeMillis())
                put("sessions", JSONArray(sessions.map { it.toJson() }))
                put("lectures", JSONArray(dao.getAllLectureSegmentsRaw().filter { !it.isDeleted && it.focusSessionId in ids }.map { it.toJson() }))
                put("notes", JSONArray(dao.getAllLectureNotesRaw().filterNot { it.isDeleted }.map { it.toJson() }))
                put("revisions", JSONArray(dao.getAllRevisionBlocksRaw().filterNot { it.isDeleted }.map { it.toJson() }))
                put("subjects", JSONArray(dao.getAllSubjectPapersRaw().filterNot { it.isDeleted }.map { it.toJson() }))
                put("chapters", JSONArray(dao.getAllTopicsRaw().filterNot { it.isDeleted }.map { it.toJson() }))
            }
        }
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
        output.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString(2)) }
        true
    }

    suspend fun inspectBackupUri(
        context: Context,
        sourceUri: Uri
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val stageFile = File(context.cacheDir, "kairos_restore_stage_${UUID.randomUUID()}.kbackup")
            var totalRead = 0L
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(stageFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        totalRead += r
                        if (totalRead > MAX_ARCHIVE_BYTES) {
                            throw IllegalStateException("Backup archive exceeds 512 MB safety limit.")
                        }
                        out.write(buf, 0, r)
                    }
                    out.flush()
                }
            } ?: throw IllegalStateException("Unable to read selected backup file.")

            validateStagedZip(stageFile)
        }
    }

    suspend fun restoreFromPreview(
        context: Context,
        db: KairosDatabase,
        prefsRepo: UserPreferencesRepository,
        preview: BackupPreview,
        onBeforeSwap: () -> Unit = {}
    ): BackupResult = withContext(Dispatchers.IO) {
        val stagedFile = File(preview.stagedZipPath)
        if (!stagedFile.exists()) {
            return@withContext BackupResult.Failure("Staged backup file is no longer available.")
        }
        val rollbackSnapshot = File(context.cacheDir, "kairos_pre_restore_${UUID.randomUUID()}.kbackup")
        var snapshotCreated = false
        var keepRollbackSnapshot = false
        try {
            // Re-validate integrity right before applying
            validateStagedZip(stagedFile)
            onBeforeSwap()

            // Create reversible pre-restore snapshot of live state
            stageBackupToFile(context, db, prefsRepo, rollbackSnapshot)
            snapshotCreated = true

            applyValidatedArchive(context, db, prefsRepo, stagedFile)

            KairosReminderScheduler.markLastExamDedupeOnRestore(context)
            KairosReminderScheduler.scheduleDailyCheck(context)
            KairosWidgetUpdater.refreshAll(context)

            BackupResult.Success(
                message = "Restore completed (${preview.counts.values.sum()} records, ${preview.attachmentCount} files)",
                counts = preview.counts,
                attachmentCount = preview.attachmentCount
            )
        } catch (t: Throwable) {
            if (snapshotCreated && rollbackSnapshot.exists()) {
                val undone = withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching { applyValidatedArchive(context, db, prefsRepo, rollbackSnapshot) }.isSuccess
                }
                keepRollbackSnapshot = !undone
                if (undone) runCatching { KairosWidgetUpdater.refreshAll(context) }
            }
            if (t is kotlinx.coroutines.CancellationException) throw t
            BackupResult.Failure(if (keepRollbackSnapshot) {
                "Restore and rollback failed. A recovery backup is saved at ${rollbackSnapshot.absolutePath}."
            } else "Restore failed. Your previous data is available.")
        } finally {
            runCatching { stagedFile.delete() }
            if (!keepRollbackSnapshot) runCatching { rollbackSnapshot.delete() }
        }
    }

    fun discardPreview(preview: BackupPreview) {
        runCatching { File(preview.stagedZipPath).delete() }
    }

    internal suspend fun stageBackupToFile(
        context: Context,
        db: KairosDatabase,
        prefsRepo: UserPreferencesRepository,
        outFile: File
    ): BackupPreview {
        val dao = db.dao()
        val examGroups = dao.getAllExamGroupsRaw()
        val subjectPapers = dao.getAllSubjectPapersRaw()
        val topics = dao.getAllTopicsRaw()
        val sessions = dao.getAllSessionsRaw()
        val segments = dao.getAllLectureSegmentsRaw()
        val notes = dao.getAllLectureNotesRaw()
        val revisions = dao.getAllRevisionBlocksRaw()
        val planTasks = dao.getAllStudyPlanTasksRaw()
        val practiceLogs = dao.getAllPracticeLogsRaw()
        val mockAttempts = dao.getAllMockAttemptsRaw()
        val localResources = dao.getAllLocalResourcesRaw()
        val calendarOverrides = dao.getAllCalendarOverridesRaw()

        val dbJson = JSONObject().apply {
            put("exam_groups", JSONArray(examGroups.map { it.toJson() }))
            put("subject_papers", JSONArray(subjectPapers.map { it.toJson() }))
            put("syllabus_topics", JSONArray(topics.map { it.toJson() }))
            put("focus_sessions", JSONArray(sessions.map { it.toJson() }))
            put("lecture_segments", JSONArray(segments.map { it.toJson() }))
            put("lecture_notes", JSONArray(notes.map { it.toJson() }))
            put("revision_blocks", JSONArray(revisions.map { it.toJson() }))
            put("study_plan_tasks", JSONArray(planTasks.map { it.toJson() }))
            put("question_practice_logs", JSONArray(practiceLogs.map { it.toJson() }))
            put("mock_test_attempts", JSONArray(mockAttempts.map { it.toJson() }))
            put("local_resources", JSONArray(localResources.map { it.toJson() }))
            put("calendar_event_overrides", JSONArray(calendarOverrides.map { it.toJson() }))
        }

        val prefsJson = prefsRepo.exportTypedSnapshot()
        val widgetPrefsJson = exportWidgetPrefs(context)

        // Collect all physical attachments (fail explicitly if a live LocalResourceEntity file is missing!)
        val attachmentFiles = mutableListOf<Pair<BackupAttachmentRecord, File>>()

        localResources.filter { !it.isDeleted && it.webUrl == null }.forEach { res ->
            val file = LocalResourceStore.resolveFile(context, res.relativePath)
                ?: throw IllegalStateException("Invalid local resource path: ${res.relativePath}")
            if (!file.exists() || !file.isFile) {
                throw IllegalStateException("Missing local resource file '${res.originalFileName}' required for complete backup.")
            }
            val hash = sha256(file)
            attachmentFiles += BackupAttachmentRecord(
                archivePath = "attachments/resources/${res.relativePath}",
                originalRelativePath = res.relativePath,
                category = "resource",
                sizeBytes = file.length(),
                sha256 = hash
            ) to file
        }

        // Thumbnails directory
        val thumbDir = File(context.filesDir, "lecture_thumbs")
        if (thumbDir.exists() && thumbDir.isDirectory) {
            thumbDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { tf ->
                attachmentFiles += BackupAttachmentRecord(
                    archivePath = "attachments/thumbnails/${tf.name}",
                    originalRelativePath = tf.name,
                    category = "thumbnail",
                    sizeBytes = tf.length(),
                    sha256 = sha256(tf)
                ) to tf
            }
        }

        // Optional local profile photo (must resolve canonically inside filesDir/profile_media)
        val profilePhotoPath = findPreferenceString(prefsJson, UserPreferencesRepository.Keys.PROFILE_PHOTO_PATH.name)
        if (profilePhotoPath.isNotBlank()) {
            val profileRoot = File(context.filesDir, "profile_media").canonicalFile
            val photoFile = runCatching { File(profilePhotoPath).canonicalFile }.getOrNull()
            if (photoFile != null &&
                photoFile.path.startsWith(profileRoot.path + File.separator) &&
                photoFile.exists() && photoFile.isFile
            ) {
                attachmentFiles += BackupAttachmentRecord(
                    archivePath = "attachments/profile/${photoFile.name}",
                    originalRelativePath = photoFile.name,
                    category = "profile",
                    sizeBytes = photoFile.length(),
                    sha256 = sha256(photoFile)
                ) to photoFile
            }
        }

        val dbBytes = dbJson.toString().toByteArray(Charsets.UTF_8)
        val prefsBytes = prefsJson.toString().toByteArray(Charsets.UTF_8)
        val widgetBytes = widgetPrefsJson.toString().toByteArray(Charsets.UTF_8)

        val counts = linkedMapOf(
            "exam_groups" to examGroups.size,
            "subject_papers" to subjectPapers.size,
            "syllabus_topics" to topics.size,
            "focus_sessions" to sessions.size,
            "lecture_segments" to segments.size,
            "lecture_notes" to notes.size,
            "revision_blocks" to revisions.size,
            "study_plan_tasks" to planTasks.size,
            "question_practice_logs" to practiceLogs.size,
            "mock_test_attempts" to mockAttempts.size,
            "local_resources" to localResources.size,
            "calendar_event_overrides" to calendarOverrides.size
        )

        val createdUtc = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault().id

        val manifest = JSONObject().apply {
            put("formatVersion", FORMAT_VERSION)
            put("appVersionCode", BuildConfig.VERSION_CODE)
            put("appVersionName", BuildConfig.VERSION_NAME)
            put("roomSchemaVersion", MAX_SUPPORTED_SCHEMA)
            put("createdAtUtcMs", createdUtc)
            put("createdZoneId", zoneId)
            put("counts", JSONObject(counts))
            put("payloadChecksums", JSONObject().apply {
                put("database.json", sha256(dbBytes))
                put("preferences.json", sha256(prefsBytes))
                put("widget_prefs.json", sha256(widgetBytes))
            })
            put("attachments", JSONArray(attachmentFiles.map { (rec, _) ->
                JSONObject().apply {
                    put("archivePath", rec.archivePath)
                    put("originalRelativePath", rec.originalRelativePath)
                    put("category", rec.category)
                    put("sizeBytes", rec.sizeBytes)
                    put("sha256", rec.sha256)
                }
            }))
            put("caveats", JSONArray(OS_CAVEATS))
        }

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            writeZipBytes(zos, "manifest.json", manifest.toString(2).toByteArray(Charsets.UTF_8))
            writeZipBytes(zos, "database.json", dbBytes)
            writeZipBytes(zos, "preferences.json", prefsBytes)
            writeZipBytes(zos, "widget_prefs.json", widgetBytes)
            attachmentFiles.forEach { (rec, file) ->
                zos.putNextEntry(ZipEntry(rec.archivePath))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }

        return BackupPreview(
            stagedZipPath = outFile.absolutePath,
            formatVersion = FORMAT_VERSION,
            roomSchemaVersion = MAX_SUPPORTED_SCHEMA,
            appVersionName = BuildConfig.VERSION_NAME,
            createdAtUtcMs = createdUtc,
            createdZoneId = zoneId,
            counts = counts,
            attachmentCount = attachmentFiles.size,
            totalArchiveBytes = outFile.length(),
            caveats = OS_CAVEATS
        )
    }

    internal fun validateStagedZip(zipFile: File): BackupPreview {
        ZipFile(zipFile).use { zip ->
            var totalUncompressed = 0L
            val entriesByName = mutableMapOf<String, ZipEntry>()
            val enumEntries = zip.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                val name = entry.name
                if (name.contains("..") || name.startsWith("/") || name.contains("\\") || name.contains('\u0000')) {
                    throw SecurityException("Rejected unsafe archive entry path: $name")
                }
                if (!entry.isDirectory) {
                    require(entriesByName.put(name, entry) == null) { "Duplicate archive entry: $name" }
                }
            }

            val manifestEntry = entriesByName["manifest.json"]
                ?: throw IllegalStateException("Missing manifest.json in backup.")
            val manifestBytes = readEntryBounded(zip, manifestEntry, totalUncompressed).also {
                totalUncompressed += it.size
            }
            val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))

            val formatVersion = manifest.getInt("formatVersion")
            if (formatVersion !in 1..FORMAT_VERSION) {
                throw IllegalStateException("Unsupported backup format version: $formatVersion")
            }
            val schemaVersion = manifest.getInt("roomSchemaVersion")
            if (schemaVersion !in 1..MAX_SUPPORTED_SCHEMA) {
                throw IllegalStateException("Incompatible database schema version: $schemaVersion")
            }

            val checksums = manifest.getJSONObject("payloadChecksums")
            listOf("database.json", "preferences.json", "widget_prefs.json").forEach { reqName ->
                val entry = entriesByName[reqName]
                    ?: throw IllegalStateException("Missing $reqName in backup.")
                val bytes = readEntryBounded(zip, entry, totalUncompressed)
                totalUncompressed += bytes.size
                val expected = checksums.getString(reqName)
                val actual = sha256(bytes)
                if (!expected.equals(actual, ignoreCase = true)) {
                    throw IllegalStateException("Checksum mismatch for $reqName.")
                }
                if (reqName == "database.json") {
                    val database = JSONObject(String(bytes, Charsets.UTF_8))
                    val declared = manifest.getJSONObject("counts")
                    declared.keys().forEach { table ->
                        require(database.optJSONArray(table)?.length() == declared.getInt(table)) {
                            "Missing records or count mismatch in $table"
                        }
                    }
                    require(database.has("exam_groups") && database.has("focus_sessions")) { "Missing core study tables" }
                    database.keys().forEach { table ->
                        val rows = database.getJSONArray(table)
                        val ids = HashSet<String>()
                        for (i in 0 until rows.length()) {
                            val id = rows.getJSONObject(i).getString("id")
                            require(id.isNotBlank() && ids.add(id)) { "Duplicate or empty record ID in $table" }
                        }
                        if (table == "local_resources") {
                            for (i in 0 until rows.length()) {
                                val row = rows.getJSONObject(i)
                                val webUrl = row.optString("webUrl", "")
                                val rel = row.optString("relativePath", "")
                                if (webUrl.isBlank() && rel.isNotBlank()) {
                                    require(rel.matches(Regex("[^/\\\\]+")) && rel != "." && rel != "..") {
                                        "Invalid local resource relativePath in backup"
                                    }
                                }
                            }
                        }
                        if (formatVersion >= 2) require(declared.has(table)) { "Missing record count in $table" }
                    }
                }
            }

            val attachments = manifest.optJSONArray("attachments") ?: JSONArray()
            val attachmentPaths = HashSet<String>()
            for (i in 0 until attachments.length()) {
                val att = attachments.getJSONObject(i)
                val archPath = att.getString("archivePath")
                require(attachmentPaths.add(archPath) &&
                    archPath.matches(Regex("attachments/(resources|thumbnails|profile)/[^/]+"))) {
                    "Duplicate or invalid attachment path"
                }
                val expectedSize = att.getLong("sizeBytes")
                val expectedSha = att.getString("sha256")
                val entry = entriesByName[archPath]
                    ?: throw IllegalStateException("Missing attachment in backup: $archPath")
                val actualSha = hashEntryBounded(zip, entry, expectedSize, totalUncompressed)
                totalUncompressed += expectedSize
                if (!expectedSha.equals(actualSha, ignoreCase = true)) {
                    throw IllegalStateException("Attachment checksum mismatch: $archPath")
                }
            }

            val countsObj = manifest.getJSONObject("counts")
            val counts = linkedMapOf<String, Int>()
            countsObj.keys().forEach { k -> counts[k] = countsObj.getInt(k) }

            return BackupPreview(
                stagedZipPath = zipFile.absolutePath,
                formatVersion = formatVersion,
                roomSchemaVersion = schemaVersion,
                appVersionName = manifest.optString("appVersionName", "unknown"),
                createdAtUtcMs = manifest.getLong("createdAtUtcMs"),
                createdZoneId = manifest.optString("createdZoneId", ZoneId.systemDefault().id),
                counts = counts,
                attachmentCount = attachments.length(),
                totalArchiveBytes = zipFile.length(),
                caveats = OS_CAVEATS
            )
        }
    }

    private suspend fun applyValidatedArchive(
        context: Context,
        db: KairosDatabase,
        prefsRepo: UserPreferencesRepository,
        zipFile: File
    ) {
        val tempExtractDir = File(context.cacheDir, "kairos_restore_files_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            lateinit var dbJson: JSONObject
            lateinit var prefsJson: JSONObject
            lateinit var widgetPrefsJson: JSONObject
            lateinit var manifest: JSONObject

            ZipFile(zipFile).use { zip ->
                manifest = JSONObject(String(zip.getInputStream(zip.getEntry("manifest.json")).readBytes(), Charsets.UTF_8))
                dbJson = JSONObject(String(zip.getInputStream(zip.getEntry("database.json")).readBytes(), Charsets.UTF_8))
                prefsJson = JSONObject(String(zip.getInputStream(zip.getEntry("preferences.json")).readBytes(), Charsets.UTF_8))
                widgetPrefsJson = JSONObject(String(zip.getInputStream(zip.getEntry("widget_prefs.json")).readBytes(), Charsets.UTF_8))

                val attachments = manifest.optJSONArray("attachments") ?: JSONArray()
                for (i in 0 until attachments.length()) {
                    val att = attachments.getJSONObject(i)
                    val archPath = att.getString("archivePath")
                    val outTarget = File(tempExtractDir, archPath).canonicalFile
                    if (!outTarget.path.startsWith(tempExtractDir.canonicalFile.path + File.separator)) {
                        throw SecurityException("Path traversal blocked during extraction")
                    }
                    outTarget.parentFile?.mkdirs()
                    zip.getInputStream(zip.getEntry(archPath)).use { inp ->
                        FileOutputStream(outTarget).use { out -> inp.copyTo(out) }
                    }
                }
            }

            // Reconcile active session snapshot so restored device never inherits stale elapsedRealtime
            reconcileRestoredActiveSession(prefsJson)

            // 1. Atomic Room Transaction
            val dao = db.dao()
            db.withTransaction {
                dao.clearCalendarOverrides()
                dao.clearLocalResources()
                dao.clearMockAttempts()
                dao.clearPracticeLogs()
                dao.clearStudyPlanTasks()
                dao.clearRevisionBlocks()
                dao.clearLectureNotes()
                dao.clearLectureSegments()
                dao.clearSessions()
                dao.clearTopics()
                dao.clearSubjectPapers()
                dao.clearExamGroups()

                dao.upsertExamGroups(dbJson.optJSONArray("exam_groups").toExamGroups())
                dao.upsertSubjectPapers(dbJson.optJSONArray("subject_papers").toSubjectPapers())
                dao.upsertTopics(dbJson.optJSONArray("syllabus_topics").toTopics())
                dao.upsertSessions(dbJson.optJSONArray("focus_sessions").toSessions())
                dao.upsertLectureSegments(dbJson.optJSONArray("lecture_segments").toSegments())
                dao.upsertLectureNotes(dbJson.optJSONArray("lecture_notes").toNotes())
                dao.upsertRevisionBlocks(dbJson.optJSONArray("revision_blocks").toRevisions())
                dao.upsertStudyPlanTasks(dbJson.optJSONArray("study_plan_tasks").toPlanTasks())
                dao.upsertPracticeLogs(dbJson.optJSONArray("question_practice_logs").toPracticeLogs())
                dao.upsertMockAttempts(dbJson.optJSONArray("mock_test_attempts").toMockAttempts())
                dao.upsertLocalResources(dbJson.optJSONArray("local_resources").toLocalResources())
                dao.upsertCalendarOverrides(dbJson.optJSONArray("calendar_event_overrides").toCalendarOverrides())
            }

            // 2. Restore files atomically into app-controlled directories
            val resTarget = LocalResourceStore.rootDir(context)
            resTarget.listFiles()?.forEach { it.deleteRecursively() }
            File(tempExtractDir, "attachments/resources").listFiles()?.forEach { src ->
                src.copyTo(File(resTarget, src.name), overwrite = true)
            }

            val thumbTarget = File(context.filesDir, "lecture_thumbs").apply { mkdirs() }
            thumbTarget.listFiles()?.forEach { it.deleteRecursively() }
            File(tempExtractDir, "attachments/thumbnails").listFiles()?.forEach { src ->
                src.copyTo(File(thumbTarget, src.name), overwrite = true)
            }

            val profileTarget = File(context.filesDir, "profile_media").apply { mkdirs() }
            profileTarget.listFiles()?.forEach { it.deleteRecursively() }
            var restoredPhotoAbs = ""
            File(tempExtractDir, "attachments/profile").listFiles()?.firstOrNull()?.let { src ->
                val dest = File(profileTarget, src.name)
                src.copyTo(dest, overwrite = true)
                restoredPhotoAbs = dest.absolutePath
            }
            updatePreferenceString(prefsJson, UserPreferencesRepository.Keys.PROFILE_PHOTO_PATH.name, restoredPhotoAbs)

            // 3. Restore DataStore & Widget SharedPreferences
            prefsRepo.restoreFromTypedSnapshot(prefsJson)
            restoreWidgetPrefs(context, widgetPrefsJson)
        } finally {
            runCatching { tempExtractDir.deleteRecursively() }
        }
    }

    private fun reconcileRestoredActiveSession(prefsJson: JSONObject) {
        val entries = prefsJson.optJSONArray("entries") ?: return
        for (i in 0 until entries.length()) {
            val item = entries.getJSONObject(i)
            if (item.getString("key") == UserPreferencesRepository.Keys.ACTIVE_SESSION_SNAPSHOT.name) {
                item.put("value", "")
            }
        }
    }

    private fun findPreferenceString(prefsJson: JSONObject, keyName: String): String {
        val entries = prefsJson.optJSONArray("entries") ?: return ""
        for (i in 0 until entries.length()) {
            val item = entries.getJSONObject(i)
            if (item.getString("key") == keyName && item.getString("type") == "string") {
                return item.optString("value", "")
            }
        }
        return ""
    }

    private fun updatePreferenceString(prefsJson: JSONObject, keyName: String, newValue: String) {
        val entries = prefsJson.optJSONArray("entries") ?: return
        for (i in 0 until entries.length()) {
            val item = entries.getJSONObject(i)
            if (item.getString("key") == keyName) {
                item.put("value", newValue)
                return
            }
        }
    }

    private fun exportWidgetPrefs(context: Context): JSONObject {
        val sp = context.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE)
        val obj = JSONObject()
        sp.all.forEach { (k, v) ->
            when (v) {
                is Int, is Long, is Float, is Boolean, is String -> obj.put(k, v)
            }
        }
        return obj
    }

    private fun restoreWidgetPrefs(context: Context, json: JSONObject) {
        val editor = context.getSharedPreferences(WIDGET_PREFS_NAME, Context.MODE_PRIVATE).edit().clear()
        json.keys().forEach { k ->
            when (val v = json.get(k)) {
                is Boolean -> editor.putBoolean(k, v)
                is Int -> editor.putInt(k, v)
                is Long -> editor.putLong(k, v)
                is Double -> editor.putFloat(k, v.toFloat())
                is String -> editor.putString(k, v)
            }
        }
        editor.commit()
    }

    private fun writeZipBytes(zos: ZipOutputStream, name: String, bytes: ByteArray) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(bytes)
        zos.closeEntry()
    }

    private fun readEntryBounded(zip: ZipFile, entry: ZipEntry, currentTotal: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        zip.getInputStream(entry).use { inp ->
            val buf = ByteArray(8192)
            var count = 0L
            while (true) {
                val r = inp.read(buf)
                if (r <= 0) break
                count += r
                if (currentTotal + count > MAX_UNCOMPRESSED_BYTES) {
                    throw SecurityException("Uncompressed backup size exceeds safety cap.")
                }
                out.write(buf, 0, r)
            }
        }
        return out.toByteArray()
    }

    private fun hashEntryBounded(zip: ZipFile, entry: ZipEntry, expectedSize: Long, currentTotal: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var count = 0L
        zip.getInputStream(entry).use { inp ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val r = inp.read(buf)
                if (r <= 0) break
                count += r
                if (currentTotal + count > MAX_UNCOMPRESSED_BYTES) {
                    throw SecurityException("Uncompressed backup size exceeds safety cap.")
                }
                digest.update(buf, 0, r)
            }
        }
        if (count != expectedSize) {
            throw IllegalStateException("Attachment byte count mismatch for ${entry.name}: expected $expectedSize, got $count")
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun sha256(file: File): String = LocalResourceStore.sha256(file)
}

// --- Entity JSON Serialization Helpers ---

private fun ExamGroupEntity.toJson() = JSONObject().apply {
    put("id", id); put("title", title); put("description", description); put("colorHex", colorHex)
    put("orderIndex", orderIndex); put("presetId", presetId ?: JSONObject.NULL)
    put("datasetVersion", datasetVersion ?: JSONObject.NULL)
    put("archivedAtMs", archivedAtMs ?: JSONObject.NULL)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toExamGroups(): List<ExamGroupEntity> = buildList {
    if (this@toExamGroups == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            ExamGroupEntity(
                id = o.getString("id"),
                title = o.getString("title"),
                description = o.optString("description", ""),
                colorHex = o.getLong("colorHex"),
                orderIndex = o.optInt("orderIndex", 0),
                presetId = if (o.isNull("presetId")) null else o.getString("presetId"),
                datasetVersion = if (o.isNull("datasetVersion")) null else o.getString("datasetVersion"),
                archivedAtMs = if (o.isNull("archivedAtMs")) null else o.getLong("archivedAtMs"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun SubjectPaperEntity.toJson() = JSONObject().apply {
    put("id", id); put("examGroupId", examGroupId); put("name", name)
    put("examDateTimeMs", examDateTimeMs); put("targetHours", targetHours.toDouble())
    put("maxMarks", maxMarks); put("priority", priority); put("masteryRating", masteryRating)
    put("subjectCode", subjectCode ?: JSONObject.NULL); put("isOptional", isOptional)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toSubjectPapers(): List<SubjectPaperEntity> = buildList {
    if (this@toSubjectPapers == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            SubjectPaperEntity(
                id = o.getString("id"),
                examGroupId = o.getString("examGroupId"),
                name = o.getString("name"),
                examDateTimeMs = o.getLong("examDateTimeMs"),
                targetHours = o.getDouble("targetHours").toFloat(),
                maxMarks = o.optInt("maxMarks", 100),
                priority = o.optInt("priority", 2),
                masteryRating = o.optInt("masteryRating", 3),
                subjectCode = if (o.isNull("subjectCode")) null else o.getString("subjectCode"),
                isOptional = o.optBoolean("isOptional", false),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun SyllabusTopicEntity.toJson() = JSONObject().apply {
    put("id", id); put("subjectPaperId", subjectPaperId); put("title", title)
    put("status", status.name); put("confidence", confidence?.name ?: JSONObject.NULL)
    put("masteryRating", masteryRating); put("orderIndex", orderIndex)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toTopics(): List<SyllabusTopicEntity> = buildList {
    if (this@toTopics == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            SyllabusTopicEntity(
                id = o.getString("id"),
                subjectPaperId = o.getString("subjectPaperId"),
                title = o.getString("title"),
                status = TopicStatus.valueOf(o.getString("status")),
                confidence = if (o.isNull("confidence")) null else ConfidenceRating.valueOf(o.getString("confidence")),
                masteryRating = o.optInt("masteryRating", 3),
                orderIndex = o.optInt("orderIndex", 0),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun FocusSessionEntity.toJson() = JSONObject().apply {
    put("id", id); put("mode", mode.name)
    put("subjectPaperId", subjectPaperId ?: JSONObject.NULL)
    put("topicId", topicId ?: JSONObject.NULL)
    put("logicalDateIso", logicalDateIso)
    put("startedAtMs", startedAtMs); put("endedAtMs", endedAtMs)
    put("activeStudyMs", activeStudyMs); put("restMs", restMs)
    put("extensionsUsedMin", extensionsUsedMin)
    put("reflectionConfidence", reflectionConfidence?.name ?: JSONObject.NULL)
    put("reflectionNote", reflectionNote)
    put("studyDayCutoffMinute", studyDayCutoffMinute)
    put("breakTimeline", breakTimeline ?: JSONObject.NULL)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toSessions(): List<FocusSessionEntity> = buildList {
    if (this@toSessions == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            FocusSessionEntity(
                id = o.getString("id"),
                mode = FocusMode.valueOf(o.getString("mode")),
                subjectPaperId = if (o.isNull("subjectPaperId")) null else o.getString("subjectPaperId"),
                topicId = if (o.isNull("topicId")) null else o.getString("topicId"),
                logicalDateIso = o.getString("logicalDateIso"),
                startedAtMs = o.getLong("startedAtMs"),
                endedAtMs = o.getLong("endedAtMs"),
                activeStudyMs = o.getLong("activeStudyMs"),
                restMs = o.optLong("restMs", 0L),
                extensionsUsedMin = o.optInt("extensionsUsedMin", 0),
                reflectionConfidence = if (o.isNull("reflectionConfidence")) null else ConfidenceRating.valueOf(o.getString("reflectionConfidence")),
                reflectionNote = o.optString("reflectionNote", ""),
                studyDayCutoffMinute = o.optInt("studyDayCutoffMinute", 0),
                breakTimeline = if (o.isNull("breakTimeline")) null else o.getString("breakTimeline"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun LectureSegmentEntity.toJson() = JSONObject().apply {
    put("id", id); put("focusSessionId", focusSessionId)
    put("subjectPaperId", subjectPaperId ?: JSONObject.NULL)
    put("lectureKey", lectureKey); put("title", title); put("channelName", channelName)
    put("durationMs", durationMs); put("startedAtMs", startedAtMs); put("endedAtMs", endedAtMs)
    put("watchedMs", watchedMs); put("lastPositionMs", lastPositionMs)
    put("startPositionMs", startPositionMs ?: JSONObject.NULL)
    put("manualResourceUrl", manualResourceUrl ?: JSONObject.NULL)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toSegments(): List<LectureSegmentEntity> = buildList {
    if (this@toSegments == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            LectureSegmentEntity(
                id = o.getString("id"),
                focusSessionId = o.getString("focusSessionId"),
                subjectPaperId = if (o.isNull("subjectPaperId")) null else o.getString("subjectPaperId"),
                lectureKey = o.getString("lectureKey"),
                title = o.getString("title"),
                channelName = o.getString("channelName"),
                durationMs = o.optLong("durationMs", 0L),
                startedAtMs = o.getLong("startedAtMs"),
                endedAtMs = o.getLong("endedAtMs"),
                watchedMs = o.getLong("watchedMs"),
                lastPositionMs = o.optLong("lastPositionMs", -1L),
                manualResourceUrl = if (o.isNull("manualResourceUrl")) null else o.getString("manualResourceUrl"),
                startPositionMs = if (o.isNull("startPositionMs")) null else o.getLong("startPositionMs"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun LectureNoteEntity.toJson() = JSONObject().apply {
    put("id", id); put("lectureKey", lectureKey); put("lectureTitle", lectureTitle)
    put("channelName", channelName); put("subjectPaperId", subjectPaperId ?: JSONObject.NULL)
    put("timestampMs", timestampMs); put("noteText", noteText)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toNotes(): List<LectureNoteEntity> = buildList {
    if (this@toNotes == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            LectureNoteEntity(
                id = o.getString("id"),
                lectureKey = o.getString("lectureKey"),
                lectureTitle = o.getString("lectureTitle"),
                channelName = o.getString("channelName"),
                subjectPaperId = if (o.isNull("subjectPaperId")) null else o.getString("subjectPaperId"),
                timestampMs = o.getLong("timestampMs"),
                noteText = o.getString("noteText"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun RevisionBlockEntity.toJson() = JSONObject().apply {
    put("id", id); put("topicId", topicId); put("subjectPaperId", subjectPaperId)
    put("topicTitle", topicTitle); put("scheduledAtMs", scheduledAtMs)
    put("calendarEventId", calendarEventId ?: JSONObject.NULL); put("isCompleted", isCompleted)
    put("completedAtMs", completedAtMs ?: JSONObject.NULL)
    put("sourceSessionId", sourceSessionId ?: JSONObject.NULL)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toRevisions(): List<RevisionBlockEntity> = buildList {
    if (this@toRevisions == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            RevisionBlockEntity(
                id = o.getString("id"),
                topicId = o.getString("topicId"),
                subjectPaperId = o.getString("subjectPaperId"),
                topicTitle = o.getString("topicTitle"),
                scheduledAtMs = o.getLong("scheduledAtMs"),
                calendarEventId = if (o.isNull("calendarEventId")) null else o.getLong("calendarEventId"),
                isCompleted = o.getBoolean("isCompleted"),
                completedAtMs = if (o.isNull("completedAtMs")) null else o.getLong("completedAtMs"),
                sourceSessionId = if (o.isNull("sourceSessionId")) null else o.getString("sourceSessionId"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun StudyPlanTaskEntity.toJson() = JSONObject().apply {
    put("id", id); put("logicalDateIso", logicalDateIso)
    put("subjectPaperId", subjectPaperId ?: JSONObject.NULL)
    put("topicId", topicId ?: JSONObject.NULL)
    put("title", title); put("estimatedMinutes", estimatedMinutes); put("orderIndex", orderIndex)
    put("isCompleted", isCompleted); put("isDismissed", isDismissed)
    put("rescheduledFromDateIso", rescheduledFromDateIso ?: JSONObject.NULL)
    put("plannedStartMs", plannedStartMs ?: JSONObject.NULL)
    put("replanBatch", replanBatch ?: JSONObject.NULL)
    put("previousPlanDate", previousPlanDate ?: JSONObject.NULL)
    put("previousPlanStartMs", previousPlanStartMs ?: JSONObject.NULL)
    put("explanation", explanation); put("isSuggested", isSuggested)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toPlanTasks(): List<StudyPlanTaskEntity> = buildList {
    if (this@toPlanTasks == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            StudyPlanTaskEntity(
                id = o.getString("id"),
                logicalDateIso = o.getString("logicalDateIso"),
                subjectPaperId = if (o.isNull("subjectPaperId")) null else o.getString("subjectPaperId"),
                topicId = if (o.isNull("topicId")) null else o.getString("topicId"),
                title = o.getString("title"),
                estimatedMinutes = o.optInt("estimatedMinutes", 30),
                orderIndex = o.optInt("orderIndex", 0),
                isCompleted = o.getBoolean("isCompleted"),
                isDismissed = o.getBoolean("isDismissed"),
                rescheduledFromDateIso = if (o.isNull("rescheduledFromDateIso")) null else o.getString("rescheduledFromDateIso"),
                plannedStartMs = if (o.isNull("plannedStartMs")) null else o.getLong("plannedStartMs"),
                replanBatch = if (o.isNull("replanBatch")) null else o.getString("replanBatch"),
                previousPlanDate = if (o.isNull("previousPlanDate")) null else o.getString("previousPlanDate"),
                previousPlanStartMs = if (o.isNull("previousPlanStartMs")) null else o.getLong("previousPlanStartMs"),
                explanation = o.optString("explanation", ""),
                isSuggested = o.getBoolean("isSuggested"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun QuestionPracticeLogEntity.toJson() = JSONObject().apply {
    put("id", id); put("subjectPaperId", subjectPaperId); put("topicId", topicId)
    put("logicalDateIso", logicalDateIso); put("sourceLabel", sourceLabel)
    put("correctCount", correctCount); put("incorrectCount", incorrectCount); put("skippedCount", skippedCount)
    put("notes", notes); put("loggedAtMs", loggedAtMs)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toPracticeLogs(): List<QuestionPracticeLogEntity> = buildList {
    if (this@toPracticeLogs == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            QuestionPracticeLogEntity(
                id = o.getString("id"),
                subjectPaperId = o.getString("subjectPaperId"),
                topicId = o.getString("topicId"),
                logicalDateIso = o.getString("logicalDateIso"),
                sourceLabel = o.optString("sourceLabel", ""),
                correctCount = o.getInt("correctCount"),
                incorrectCount = o.getInt("incorrectCount"),
                skippedCount = o.getInt("skippedCount"),
                notes = o.optString("notes", ""),
                loggedAtMs = o.getLong("loggedAtMs"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun MockTestAttemptEntity.toJson() = JSONObject().apply {
    put("id", id); put("subjectPaperId", subjectPaperId); put("topicId", topicId)
    put("testLabel", testLabel); put("testDateIso", testDateIso)
    put("obtainedMarks", obtainedMarks); put("maxMarks", maxMarks)
    put("negativeMarkingPerWrong", negativeMarkingPerWrong)
    put("correctCount", correctCount ?: JSONObject.NULL)
    put("incorrectCount", incorrectCount ?: JSONObject.NULL)
    put("skippedCount", skippedCount ?: JSONObject.NULL)
    put("notes", notes)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toMockAttempts(): List<MockTestAttemptEntity> = buildList {
    if (this@toMockAttempts == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            MockTestAttemptEntity(
                id = o.getString("id"),
                subjectPaperId = o.getString("subjectPaperId"),
                topicId = o.getString("topicId"),
                testLabel = o.getString("testLabel"),
                testDateIso = o.getString("testDateIso"),
                obtainedMarks = o.getDouble("obtainedMarks"),
                maxMarks = o.getDouble("maxMarks"),
                negativeMarkingPerWrong = o.optDouble("negativeMarkingPerWrong", 0.0),
                correctCount = if (o.isNull("correctCount")) null else o.getInt("correctCount"),
                incorrectCount = if (o.isNull("incorrectCount")) null else o.getInt("incorrectCount"),
                skippedCount = if (o.isNull("skippedCount")) null else o.getInt("skippedCount"),
                notes = o.optString("notes", ""),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun LocalResourceEntity.toJson() = JSONObject().apply {
    put("id", id); put("subjectPaperId", subjectPaperId); put("topicId", topicId)
    put("title", title); put("mimeType", mimeType); put("relativePath", relativePath)
    put("originalFileName", originalFileName); put("sizeBytes", sizeBytes); put("sha256", sha256)
    put("webUrl", webUrl ?: JSONObject.NULL)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toLocalResources(): List<LocalResourceEntity> = buildList {
    if (this@toLocalResources == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            LocalResourceEntity(
                id = o.getString("id"),
                subjectPaperId = o.getString("subjectPaperId"),
                topicId = o.getString("topicId"),
                title = o.getString("title"),
                mimeType = o.getString("mimeType"),
                relativePath = o.getString("relativePath"),
                originalFileName = o.getString("originalFileName"),
                sizeBytes = o.getLong("sizeBytes"),
                sha256 = o.getString("sha256"),
                webUrl = if (o.isNull("webUrl")) null else
                    com.kairos.app.domain.StudyContinuity.resourceUrl(o.getString("webUrl"))
                        ?: throw IllegalArgumentException("Invalid bookmark URL in backup"),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}

private fun CalendarEventOverrideEntity.toJson() = JSONObject().apply {
    put("id", id)
    put("externalEventId", externalEventId ?: JSONObject.NULL)
    put("localEventTitle", localEventTitle); put("localEventDescription", localEventDescription)
    put("startMs", startMs); put("endMs", endMs); put("priority", priority)
    put("calendarId", calendarId ?: JSONObject.NULL); put("isLocalOnly", isLocalOnly)
    put("createdAtMs", createdAtMs); put("updatedAtMs", updatedAtMs); put("isDeleted", isDeleted); put("deviceId", deviceId)
}

private fun JSONArray?.toCalendarOverrides(): List<CalendarEventOverrideEntity> = buildList {
    if (this@toCalendarOverrides == null) return@buildList
    for (i in 0 until length()) {
        val o = getJSONObject(i)
        add(
            CalendarEventOverrideEntity(
                id = o.getString("id"),
                externalEventId = if (o.isNull("externalEventId")) null else o.getLong("externalEventId"),
                localEventTitle = o.getString("localEventTitle"),
                localEventDescription = o.optString("localEventDescription", ""),
                startMs = o.getLong("startMs"),
                endMs = o.getLong("endMs"),
                priority = o.optInt("priority", 1),
                calendarId = if (o.isNull("calendarId")) null else o.getLong("calendarId"),
                isLocalOnly = o.optBoolean("isLocalOnly", true),
                createdAtMs = o.getLong("createdAtMs"),
                updatedAtMs = o.getLong("updatedAtMs"),
                isDeleted = o.getBoolean("isDeleted"),
                deviceId = o.optString("deviceId", "")
            )
        )
    }
}
