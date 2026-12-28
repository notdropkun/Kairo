package com.kairos.app

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.data.preferences.AmbientShaderStyle
import com.kairos.app.data.preferences.AutoBackupFrequency
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.data.preferences.KairoMood
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class UserPreferencesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var scope: CoroutineScope
    private lateinit var store: DataStore<Preferences>
    private lateinit var repository: UserPreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(tempFolder.root, "test_prefs_${System.nanoTime()}.preferences_pb")
        store = PreferenceDataStoreFactory.create(scope = scope) { file }
        repository = UserPreferencesRepository(context, store)
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun prefs() = runBlocking { repository.preferencesFlow.first() }

    @Test
    fun `study reminders are off until a time is chosen and can be turned off again`() = runBlocking {
        assertNull(prefs().studyReminderTime)
        repository.setStudyReminderTime(LocalTime.of(18, 25))
        assertEquals(LocalTime.of(18, 25), prefs().studyReminderTime)
        repository.setStudyReminderTime(null)
        assertNull(prefs().studyReminderTime)
    }

    @Test
    fun `preferencesFlow exposes documented defaults before any writes`() {
        val defaults = prefs()
        assertEquals(ThemeMode.DARK, defaults.themeMode)
        assertEquals(DarkAccent.BLUE, defaults.darkAccent)
        assertEquals(LightAccent.INDIGO_INK, defaults.lightAccent)
        assertEquals(AmbientShaderStyle.HEAT_WAVE, defaults.ambientShader)
        assertFalse(defaults.hasSeenIntro)
        assertFalse(defaults.hasCompletedTour)
        assertTrue(defaults.voiceEnabled)
        assertTrue(defaults.sfxEnabled)
        assertTrue(defaults.hapticsEnabled)
        assertTrue(defaults.kaiReactionsEnabled)
        assertTrue(defaults.kaiAutoAppearEnabled)
        assertTrue(defaults.subtitlesEnabled)
        assertEquals(KaiVoicePack.CALM, defaults.kaiVoicePack)
        assertEquals(KairoMood.AUTO, defaults.kairoMood)
        assertEquals("", defaults.studentName)
        assertEquals("", defaults.profileBio)
        assertEquals("", defaults.profilePhotoPath)
        assertEquals("", defaults.strictLockPin)
        assertTrue(defaults.remindersBellOn)
        assertTrue(defaults.examRemindersEnabled)
        assertFalse(defaults.revisionRemindersEnabled)
        assertTrue(defaults.inactivityReminderEnabled)
        assertEquals(4, defaults.studyDayCutoffHour)
        assertEquals(0, defaults.studyDayCutoffMinute)
        assertEquals(45, defaults.defaultFocusMinutes)
        assertEquals(10, defaults.defaultRestMinutes)
        assertFalse(defaults.normalModeStopwatch)
        assertEquals(5, defaults.waitPromptMinutes)
        assertTrue(defaults.showContinueStudyingHome)
        assertEquals(240, defaults.dailyGoalMinutes)
        assertEquals(1500, defaults.weeklyGoalMinutes)
        assertEquals(1, defaults.calendarPriorityDefault)
        assertTrue(defaults.calendarPriorities.isEmpty())
        assertFalse(defaults.calendarTwoWaySyncEnabled)
        assertEquals(-1L, defaults.examCalendarId)
        assertEquals("", defaults.autoBackupUri)
        assertEquals(AutoBackupFrequency.OFF, defaults.autoBackupFrequency)
        assertEquals(0L, defaults.lastAutoBackupMs)
        assertEquals("", defaults.dailyAsciiCachedDateIso)
        assertEquals("", defaults.dailyAsciiCachedPreset)
        assertEquals(0.5f, defaults.pillXFraction, 0.0001f)
        assertEquals(48f, defaults.pillYDp, 0.0001f)
        assertEquals("", defaults.deviceId)
        assertTrue(defaults.vaultItems.isEmpty())
    }

    @Test
    fun `cutoff focus cycle wait prompt and goals clamp to supported ranges`() {
        runBlocking {
            repository.setCutoffTime(-5, 99)
        }
        var current = prefs()
        assertEquals(0, current.studyDayCutoffHour)
        assertEquals(59, current.studyDayCutoffMinute)

        runBlocking {
            repository.setCutoffTime(30, -1)
        }
        current = prefs()
        assertEquals(23, current.studyDayCutoffHour)
        assertEquals(0, current.studyDayCutoffMinute)

        runBlocking {
            repository.setCutoffHour(22)
        }
        current = prefs()
        assertEquals(22, current.studyDayCutoffHour)
        assertEquals(0, current.studyDayCutoffMinute)

        runBlocking {
            repository.setFocusCycle(-10, 1)
        }
        current = prefs()
        assertEquals(0, current.defaultFocusMinutes)
        assertEquals(5, current.defaultRestMinutes)

        runBlocking {
            repository.setFocusCycle(999, 999)
        }
        current = prefs()
        assertEquals(180, current.defaultFocusMinutes)
        assertEquals(30, current.defaultRestMinutes)

        runBlocking {
            repository.setGoals(1, 1)
        }
        current = prefs()
        assertEquals(30, current.dailyGoalMinutes)
        assertEquals(180, current.weeklyGoalMinutes)

        runBlocking {
            repository.setGoals(9999, 99999)
        }
        current = prefs()
        assertEquals(720, current.dailyGoalMinutes)
        assertEquals(5040, current.weeklyGoalMinutes)

        runBlocking {
            repository.setWaitPromptMinutes(0)
        }
        assertEquals(3, prefs().waitPromptMinutes)

        runBlocking {
            repository.setWaitPromptMinutes(99)
        }
        assertEquals(15, prefs().waitPromptMinutes)
    }

    @Test
    fun `pill position and calendar priority setters clamp inputs and preserve existing entries`() {
        runBlocking {
            repository.savePillPosition(-2f, -10f)
            repository.setCalendarPriority("mathematics", 0)
            repository.setCalendarPriority("physics", 9)
            repository.setCalendarPriority("chemistry", 2)
            repository.setCalendarPreferences(0, true)
        }
        var current = prefs()
        assertEquals(0f, current.pillXFraction, 0.0001f)
        assertEquals(8f, current.pillYDp, 0.0001f)
        assertEquals(mapOf("mathematics" to 1, "physics" to 3, "chemistry" to 2), current.calendarPriorities)
        assertEquals(1, current.calendarPriorityDefault)
        assertTrue(current.calendarTwoWaySyncEnabled)

        runBlocking {
            repository.savePillPosition(5f, 120f)
            repository.setCalendarPreferences(9, false)
        }
        current = prefs()
        assertEquals(1f, current.pillXFraction, 0.0001f)
        assertEquals(120f, current.pillYDp, 0.0001f)
        assertEquals(3, current.calendarPriorityDefault)
        assertFalse(current.calendarTwoWaySyncEnabled)
    }

    @Test
    fun `ensureDeviceId creates a stable non blank identifier`() {
        val first = runBlocking { repository.ensureDeviceId() }
        val second = runBlocking { repository.ensureDeviceId() }
        assertTrue(first.isNotBlank())
        assertEquals(first, second)
        assertEquals(first, prefs().deviceId)
    }

    @Test
    fun `vault items are trimmed newest first removable and capped at sixty`() {
        runBlocking {
            repository.addVaultItem("   ", "ignored", "Formula", 0xFF4F8CFF)
            repeat(65) { index ->
                repository.addVaultItem("  Item $index  ", "  Detail $index  ", "Tag$index", 0xFF000000L + index)
            }
        }
        val items = prefs().vaultItems
        assertEquals(60, items.size)
        assertEquals("Item 64", items.first().title)
        assertEquals("Detail 64", items.first().detail)
        assertEquals("Tag64", items.first().tag)
        assertEquals("Item 5", items.last().title)

        val toRemove = items[10]
        runBlocking { repository.removeVaultItem(toRemove.id) }
        val remaining = prefs().vaultItems
        assertEquals(59, remaining.size)
        assertFalse(remaining.any { it.id == toRemove.id })
    }

    @Test
    fun `malformed vault json decodes to empty and still accepts new items`() {
        runBlocking {
            store.edit { it[stringPreferencesKey("study_vault_json")] = "{not-json" }
        }
        assertTrue(prefs().vaultItems.isEmpty())

        runBlocking { repository.addVaultItem("Recovered", "Detail", "Formula", 0xFF4F8CFF) }
        val items = prefs().vaultItems
        assertEquals(1, items.size)
        assertEquals("Recovered", items.single().title)
    }

    @Test
    fun `dismissExamPreset stores unique ids`() {
        runBlocking {
            repository.dismissExamPreset("cbse10")
            repository.dismissExamPreset("jee")
            repository.dismissExamPreset("cbse10")
        }
        assertEquals(setOf("cbse10", "jee"), prefs().dismissedExamPresets)
    }

    @Test
    fun `profile reminder theme voice and backup setters persist trimmed values`() {
        runBlocking {
            repository.setStudentName("  Aarav  ")
            repository.setProfileDetails("  Aarav Sharma ", " Class 12 ", " /photo/avatar.jpg ")
            repository.setStrictLockPin(" 1234 ")
            repository.setRemindersBellOn(false)
            repository.setExamRemindersEnabled(false)
            repository.setRevisionRemindersEnabled(true)
            repository.setInactivityReminderEnabled(false)
            repository.setThemeMode(ThemeMode.LIGHT)
            repository.setDarkAccent(DarkAccent.EMERALD)
            repository.setLightAccent(LightAccent.FOREST_SAGE)
            repository.setAmbientShader(AmbientShaderStyle.TOPOGRAPHY)
            repository.setKaiVoicePack(KaiVoicePack.CHILL)
            repository.setKairoMood(KairoMood.HYPE)
            repository.setVoiceEnabled(false)
            repository.setHapticsEnabled(false)
            repository.setSfxEnabled(false)
            repository.setKaiReactionsEnabled(false)
            repository.setKaiAutoAppearEnabled(false)
            repository.setSubtitlesEnabled(false)
            repository.setShowContinueStudyingHome(false)
            repository.setNormalModeStopwatch(true)
            repository.setHasSeenIntro(true)
            repository.setHasCompletedTour(true)
            repository.setExamCalendarId(42L)
            repository.setAutoBackupDestination(" content://backup/tree ")
            repository.setAutoBackupFrequency(AutoBackupFrequency.WEEKLY)
            repository.recordAutoBackupResult(123456L, "x".repeat(160))
            repository.setDailyAsciiCache("2026-12-27", "LIGHTHOUSE")
            repository.setActiveSessionSnapshotJson("{\"sessionId\":\"s1\"}")
        }
        val current = prefs()
        assertEquals("Aarav Sharma", current.studentName)
        assertEquals("Class 12", current.profileBio)
        assertEquals("/photo/avatar.jpg", current.profilePhotoPath)
        assertEquals("1234", current.strictLockPin)
        assertFalse(current.remindersBellOn)
        assertFalse(current.examRemindersEnabled)
        assertTrue(current.revisionRemindersEnabled)
        assertFalse(current.inactivityReminderEnabled)
        assertEquals(ThemeMode.LIGHT, current.themeMode)
        assertEquals(DarkAccent.EMERALD, current.darkAccent)
        assertEquals(LightAccent.FOREST_SAGE, current.lightAccent)
        assertEquals(AmbientShaderStyle.TOPOGRAPHY, current.ambientShader)
        assertEquals(KaiVoicePack.CHILL, current.kaiVoicePack)
        assertEquals(KairoMood.HYPE, current.kairoMood)
        assertFalse(current.voiceEnabled)
        assertFalse(current.hapticsEnabled)
        assertFalse(current.sfxEnabled)
        assertFalse(current.kaiReactionsEnabled)
        assertFalse(current.kaiAutoAppearEnabled)
        assertFalse(current.subtitlesEnabled)
        assertFalse(current.showContinueStudyingHome)
        assertTrue(current.normalModeStopwatch)
        assertTrue(current.hasSeenIntro)
        assertTrue(current.hasCompletedTour)
        assertEquals(42L, current.examCalendarId)
        assertEquals("content://backup/tree", current.autoBackupUri)
        assertEquals(AutoBackupFrequency.WEEKLY, current.autoBackupFrequency)
        assertEquals(123456L, current.lastAutoBackupMs)
        assertEquals(140, current.lastAutoBackupStatus.length)
        assertEquals("2026-12-27", current.dailyAsciiCachedDateIso)
        assertEquals("LIGHTHOUSE", current.dailyAsciiCachedPreset)
        assertEquals("{\"sessionId\":\"s1\"}", current.activeSessionSnapshotJson)
    }

    @Test
    fun `foreground open resets inactivity episode marker`() {
        runBlocking {
            repository.recordInactivityEpisodeShown("2026-12-26")
            repository.recordForegroundOpenDate("2026-12-27")
        }
        var current = prefs()
        assertEquals("2026-12-27", current.lastForegroundOpenDateIso)
        assertEquals("", current.lastInactivityEpisodeDateIso)

        runBlocking { repository.recordInactivityEpisodeShown("2026-12-27") }
        current = prefs()
        assertEquals("2026-12-27", current.lastInactivityEpisodeDateIso)
    }

    @Test
    fun `typed snapshot round trips boolean int float and string values and clears stale keys`() {
        runBlocking {
            repository.setThemeMode(ThemeMode.LIGHT)
            repository.setCutoffTime(22, 15)
            repository.savePillPosition(0.25f, 90f)
            repository.setStudentName("Meera")
            repository.setHasSeenIntro(true)
        }
        val snapshot = runBlocking { repository.exportTypedSnapshot() }

        runBlocking {
            repository.setThemeMode(ThemeMode.DARK)
            repository.setCutoffTime(6, 0)
            repository.savePillPosition(0.9f, 300f)
            repository.setProfileDetails("Changed", "stale bio", "/new/photo.jpg")
            repository.restoreFromTypedSnapshot(snapshot)
        }
        val restored = prefs()
        assertEquals(ThemeMode.LIGHT, restored.themeMode)
        assertEquals(22, restored.studyDayCutoffHour)
        assertEquals(15, restored.studyDayCutoffMinute)
        assertEquals(0.25f, restored.pillXFraction, 0.0001f)
        assertEquals(90f, restored.pillYDp, 0.0001f)
        assertEquals("Meera", restored.studentName)
        assertTrue(restored.hasSeenIntro)
        assertEquals("", restored.profileBio)
    }

    @Test
    fun `typed snapshot export omits legacy secret key and restore ignores it`() {
        runBlocking {
            store.edit {
                it[stringPreferencesKey("eleven_labs_api_key")] = "legacy-secret"
                it[stringPreferencesKey("student_name")] = "Aarav"
            }
            val snapshot = repository.exportTypedSnapshot()
            val entries = snapshot.getJSONArray("entries")
            val exportedKeys = (0 until entries.length()).map { entries.getJSONObject(it).getString("key") }
            assertFalse(exportedKeys.contains("eleven_labs_api_key"))
            assertTrue(exportedKeys.contains("student_name"))

            val crafted = JSONObject().put(
                "entries",
                JSONArray()
                    .put(JSONObject().put("key", "student_name").put("type", "string").put("value", "Restored"))
                    .put(JSONObject().put("key", "eleven_labs_api_key").put("type", "string").put("value", "leaked"))
            )
            repository.restoreFromTypedSnapshot(crafted)
        }
        assertNull(runBlocking { store.data.first() }[stringPreferencesKey("eleven_labs_api_key")])
        assertEquals("Restored", prefs().studentName)
    }

    @Test
    fun `typed snapshot export tags primitive types including long and string sets`() {
        runBlocking {
            store.edit {
                it[booleanPreferencesKey("k_bool")] = true
                it[intPreferencesKey("k_int")] = 7
                it[longPreferencesKey("k_long")] = 99L
                it[floatPreferencesKey("k_float")] = 1.5f
                it[stringPreferencesKey("k_string")] = "text"
                it[stringSetPreferencesKey("k_set")] = setOf("a", "b")
            }
            val snapshot = repository.exportTypedSnapshot()
            val entries = snapshot.getJSONArray("entries")
            val types = (0 until entries.length()).associate { index ->
                val entry = entries.getJSONObject(index)
                entry.getString("key") to entry.getString("type")
            }
            assertEquals("boolean", types["k_bool"])
            assertEquals("int", types["k_int"])
            assertEquals("long", types["k_long"])
            assertEquals("float", types["k_float"])
            assertEquals("string", types["k_string"])
            assertEquals("string_set", types["k_set"])
            assertNotNull(types["k_set"])
        }
    }
}
