package com.kairos.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import java.util.UUID

private val Context.dataStore by preferencesDataStore(name = "kairos_prefs")

enum class ThemeMode { DARK, LIGHT }
enum class DarkAccent(val label: String) {
    BLUE("Sapphire"),
    PURPLE("Amethyst"),
    MERCURY("Liquid Mercury"),
    EMERALD("Emerald Alloy"),
    CYAN("Glacier Cyan"),
    AMBER("Solar Amber"),
    CORAL("Ember Coral"),
    ROSE("Crimson Quartz"),
    MINT("Acid Mint")
}
enum class LightAccent(val label: String) {
    INDIGO_INK("Indigo Ink"),
    FOREST_SAGE("Forest Sage"),
    SLATE_TEAL("Slate Teal"),
    ROYAL_PLUM("Royal Plum"),
    TERRACOTTA("Terracotta"),
    CRIMSON_BERRY("Crimson Berry")
}
enum class AutoBackupFrequency(val label: String, val intervalMs: Long) {
    OFF("Off", 0L),
    DAILY("Daily", 24L * 3600_000L),
    WEEKLY("Weekly", 7L * 24L * 3600_000L),
    MONTHLY("Monthly", 30L * 24L * 3600_000L)
}
enum class AmbientShaderStyle { HEAT_WAVE, TOPOGRAPHY, LASER_FLOW }

enum class KaiVoicePack(val label: String) {
    CALM("Calm"),
    CHILL("Chill")
}

enum class KairoMood(val label: String, val subtitle: String) {
    AUTO("Auto (Natural)", "Cycles calmly, cocky & witty"),
    CALM("Calm", "Chill, steady pace"),
    COCKY("Cocky", "Zero doubts, own it"),
    ROASTY("Roasty", "Call me out if I slack"),
    HYPE("Hype", "High focus momentum")
}

data class StudyVaultItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val tag: String = "Formula",
    val colorHex: Long = 0xFF4F8CFF,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dismissedExamPresets: Set<String> = emptySet(),
    val darkAccent: DarkAccent = DarkAccent.BLUE,
    val lightAccent: LightAccent = LightAccent.INDIGO_INK,
    val ambientShader: AmbientShaderStyle = AmbientShaderStyle.HEAT_WAVE,
    val hasSeenIntro: Boolean = false,
    val hasCompletedTour: Boolean = false,
    val voiceEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val kaiReactionsEnabled: Boolean = true,
    val kaiAutoAppearEnabled: Boolean = true,
    val subtitlesEnabled: Boolean = true,
    val kaiVoicePack: KaiVoicePack = KaiVoicePack.CALM,
    val kairoMood: KairoMood = KairoMood.AUTO,
    val studentName: String = "",
    val profileBio: String = "",
    val profilePhotoPath: String = "",
    val strictLockPin: String = "",
    val remindersBellOn: Boolean = true,
    val revisionRemindersEnabled: Boolean = false,
    val examRemindersEnabled: Boolean = true,
    val inactivityReminderEnabled: Boolean = true,
    val studyReminderTime: LocalTime? = null,
    val lastForegroundOpenDateIso: String = "",
    val lastInactivityEpisodeDateIso: String = "",
    val studyDayCutoffHour: Int = 4,          // 4:00 AM midnight-safe boundary
    val studyDayCutoffMinute: Int = 0,        // minute-precision cutoff (0..59)
    val defaultFocusMinutes: Int = 45,        // 0..180 min focus block
    val defaultRestMinutes: Int = 10,         // 5..30 min rest cycle
    val normalModeStopwatch: Boolean = false,
    val waitPromptMinutes: Int = 5,
    val showContinueStudyingHome: Boolean = true,
    val dailyGoalMinutes: Int = 240,
    val weeklyGoalMinutes: Int = 1500,
    val calendarPriorityDefault: Int = 1,
    val calendarPriorities: Map<String, Int> = emptyMap(),
    val calendarTwoWaySyncEnabled: Boolean = false,
    val examCalendarId: Long = -1L,
    val autoBackupUri: String = "",
    val autoBackupFrequency: AutoBackupFrequency = AutoBackupFrequency.OFF,
    val lastAutoBackupMs: Long = 0L,
    val lastAutoBackupStatus: String = "",
    val dailyAsciiCachedDateIso: String = "",
    val dailyAsciiCachedPreset: String = "",
    val activeSessionSnapshotJson: String = "",
    val pillXFraction: Float = 0.5f,
    val pillYDp: Float = 48f,
    val deviceId: String = "",
    val vaultItems: List<StudyVaultItem> = emptyList(),
    val hapticsEnabled: Boolean = true
)

class UserPreferencesRepository(
    context: Context,
    private val store: DataStore<Preferences> = context.dataStore
) {

    internal object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DARK_ACCENT = stringPreferencesKey("dark_accent")
        val LIGHT_ACCENT = stringPreferencesKey("light_accent")
        val AMBIENT_SHADER = stringPreferencesKey("ambient_shader")
        val HAS_SEEN_INTRO = booleanPreferencesKey("has_seen_intro")
        val STUDENT_NAME = stringPreferencesKey("student_name")
        val PROFILE_BIO = stringPreferencesKey("profile_bio")
        val PROFILE_PHOTO_PATH = stringPreferencesKey("profile_photo_path")
        val STRICT_LOCK_PIN = stringPreferencesKey("strict_lock_pin")
        val REMINDERS_BELL_ON = booleanPreferencesKey("reminders_bell_on")
        val EXAM_REMINDERS_ENABLED = booleanPreferencesKey("exam_reminders_enabled")
        val REVISION_REMINDERS_ENABLED = booleanPreferencesKey("revision_reminders_enabled")
        val INACTIVITY_REMINDER_ENABLED = booleanPreferencesKey("inactivity_reminder_enabled")
        val STUDY_REMINDER_MINUTE = intPreferencesKey("study_reminder_minute")
        val LAST_FOREGROUND_OPEN_DATE_ISO = stringPreferencesKey("last_foreground_open_date_iso")
        val LAST_INACTIVITY_EPISODE_DATE_ISO = stringPreferencesKey("last_inactivity_episode_date_iso")
        val CUTOFF_HOUR = intPreferencesKey("cutoff_hour")
        val CUTOFF_MINUTE = intPreferencesKey("cutoff_minute")
        val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
        val REST_MINUTES = intPreferencesKey("rest_minutes")
        val NORMAL_STOPWATCH = booleanPreferencesKey("normal_stopwatch")
        val WAIT_PROMPT_MINUTES = intPreferencesKey("wait_prompt_minutes")
        val SHOW_CONTINUE_STUDYING_HOME = booleanPreferencesKey("show_continue_studying_home")
        val DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        val WEEKLY_GOAL_MINUTES = intPreferencesKey("weekly_goal_minutes")
        val CALENDAR_PRIORITIES = stringPreferencesKey("calendar_priorities")
        val CALENDAR_PRIORITY_DEFAULT = intPreferencesKey("calendar_priority_default")
        val CALENDAR_TWO_WAY_SYNC = booleanPreferencesKey("calendar_two_way_sync")
        val EXAM_CALENDAR_ID = longPreferencesKey("exam_calendar_id")
        val AUTO_BACKUP_URI = stringPreferencesKey("auto_backup_uri")
        val AUTO_BACKUP_FREQUENCY = stringPreferencesKey("auto_backup_frequency")
        val LAST_AUTO_BACKUP_MS = longPreferencesKey("last_auto_backup_ms")
        val LAST_AUTO_BACKUP_STATUS = stringPreferencesKey("last_auto_backup_status")
        val DAILY_ASCII_DATE_ISO = stringPreferencesKey("daily_ascii_date_iso")
        val DAILY_ASCII_PRESET = stringPreferencesKey("daily_ascii_preset")
        val ACTIVE_SESSION_SNAPSHOT = stringPreferencesKey("active_session_snapshot_json")
        val PILL_X = floatPreferencesKey("pill_x")
        val PILL_Y = floatPreferencesKey("pill_y")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val HAS_COMPLETED_TOUR = booleanPreferencesKey("has_completed_tour")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val SFX_ENABLED = booleanPreferencesKey("sfx_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KAI_REACTIONS_ENABLED = booleanPreferencesKey("kai_reactions_enabled")
        val KAI_AUTO_APPEAR_ENABLED = booleanPreferencesKey("kai_auto_appear_enabled")
        val SUBTITLES_ENABLED = booleanPreferencesKey("subtitles_enabled")
        val KAI_VOICE_PACK = stringPreferencesKey("kai_voice_pack")
        val KAIRO_MOOD = stringPreferencesKey("kairo_mood")
        val VAULT_JSON = stringPreferencesKey("study_vault_json")
    }

    val preferencesFlow: Flow<UserPreferences> = store.data.map { prefs ->
        mapFromPreferences(prefs)
    }

    private fun mapFromPreferences(prefs: Preferences): UserPreferences = UserPreferences(
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
        dismissedExamPresets = prefs[stringPreferencesKey("dismissed_exam_presets")].orEmpty().split(',').filter { it.isNotEmpty() }.toSet(),
        darkAccent = prefs[Keys.DARK_ACCENT]?.let { runCatching { DarkAccent.valueOf(it) }.getOrNull() } ?: DarkAccent.BLUE,
        lightAccent = prefs[Keys.LIGHT_ACCENT]?.let { runCatching { LightAccent.valueOf(it) }.getOrNull() } ?: LightAccent.INDIGO_INK,
        ambientShader = prefs[Keys.AMBIENT_SHADER]?.let { runCatching { AmbientShaderStyle.valueOf(it) }.getOrNull() } ?: AmbientShaderStyle.HEAT_WAVE,
        hasSeenIntro = prefs[Keys.HAS_SEEN_INTRO] ?: false,
        hasCompletedTour = prefs[Keys.HAS_COMPLETED_TOUR] ?: false,
        voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
        sfxEnabled = prefs[Keys.SFX_ENABLED] ?: true,
        hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        kaiReactionsEnabled = prefs[Keys.KAI_REACTIONS_ENABLED] ?: true,
        kaiAutoAppearEnabled = prefs[Keys.KAI_AUTO_APPEAR_ENABLED] ?: true,
        subtitlesEnabled = prefs[Keys.SUBTITLES_ENABLED] ?: true,
        kaiVoicePack = prefs[Keys.KAI_VOICE_PACK]?.let { runCatching { KaiVoicePack.valueOf(it) }.getOrNull() } ?: KaiVoicePack.CALM,
        kairoMood = prefs[Keys.KAIRO_MOOD]?.let { runCatching { KairoMood.valueOf(it) }.getOrNull() } ?: KairoMood.AUTO,
        studentName = prefs[Keys.STUDENT_NAME] ?: "",
        profileBio = prefs[Keys.PROFILE_BIO] ?: "",
        profilePhotoPath = prefs[Keys.PROFILE_PHOTO_PATH] ?: "",
        strictLockPin = prefs[Keys.STRICT_LOCK_PIN] ?: "",
        remindersBellOn = prefs[Keys.REMINDERS_BELL_ON] ?: true,
        examRemindersEnabled = prefs[Keys.EXAM_REMINDERS_ENABLED] ?: true,
        revisionRemindersEnabled = prefs[Keys.REVISION_REMINDERS_ENABLED] ?: false,
        inactivityReminderEnabled = prefs[Keys.INACTIVITY_REMINDER_ENABLED] ?: true,
        studyReminderTime = prefs[Keys.STUDY_REMINDER_MINUTE]?.takeIf { it in 0..1439 }
            ?.let { LocalTime.of(it / 60, it % 60) },
        lastForegroundOpenDateIso = prefs[Keys.LAST_FOREGROUND_OPEN_DATE_ISO] ?: "",
        lastInactivityEpisodeDateIso = prefs[Keys.LAST_INACTIVITY_EPISODE_DATE_ISO] ?: "",
        studyDayCutoffHour = (prefs[Keys.CUTOFF_HOUR] ?: 4).coerceIn(0, 23),
        studyDayCutoffMinute = (prefs[Keys.CUTOFF_MINUTE] ?: 0).coerceIn(0, 59),
        defaultFocusMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 45).coerceIn(0, 180),
        defaultRestMinutes = (prefs[Keys.REST_MINUTES] ?: 10).coerceIn(5, 30),
        normalModeStopwatch = prefs[Keys.NORMAL_STOPWATCH] ?: false,
        waitPromptMinutes = (prefs[Keys.WAIT_PROMPT_MINUTES] ?: 5).coerceIn(3, 15),
        showContinueStudyingHome = prefs[Keys.SHOW_CONTINUE_STUDYING_HOME] ?: true,
        dailyGoalMinutes = (prefs[Keys.DAILY_GOAL_MINUTES] ?: 240).coerceIn(30, 720),
        weeklyGoalMinutes = (prefs[Keys.WEEKLY_GOAL_MINUTES] ?: 1500).coerceIn(180, 5040),
        calendarPriorities = decodeCalendarPriorities(prefs[Keys.CALENDAR_PRIORITIES]),
        calendarPriorityDefault = (prefs[Keys.CALENDAR_PRIORITY_DEFAULT] ?: 1).coerceIn(1, 3),
        calendarTwoWaySyncEnabled = prefs[Keys.CALENDAR_TWO_WAY_SYNC] ?: false,
        examCalendarId = prefs[Keys.EXAM_CALENDAR_ID] ?: -1L,
        autoBackupUri = prefs[Keys.AUTO_BACKUP_URI] ?: "",
        autoBackupFrequency = prefs[Keys.AUTO_BACKUP_FREQUENCY]?.let {
            runCatching { AutoBackupFrequency.valueOf(it) }.getOrNull()
        } ?: AutoBackupFrequency.OFF,
        lastAutoBackupMs = prefs[Keys.LAST_AUTO_BACKUP_MS] ?: 0L,
        lastAutoBackupStatus = prefs[Keys.LAST_AUTO_BACKUP_STATUS] ?: "",
        dailyAsciiCachedDateIso = prefs[Keys.DAILY_ASCII_DATE_ISO] ?: "",
        dailyAsciiCachedPreset = prefs[Keys.DAILY_ASCII_PRESET] ?: "",
        activeSessionSnapshotJson = prefs[Keys.ACTIVE_SESSION_SNAPSHOT] ?: "",
        pillXFraction = prefs[Keys.PILL_X] ?: 0.5f,
        pillYDp = prefs[Keys.PILL_Y] ?: 48f,
        deviceId = prefs[Keys.DEVICE_ID] ?: "",
        vaultItems = decodeVault(prefs[Keys.VAULT_JSON])
    )

    suspend fun ensureDeviceId(): String {
        val current = store.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val created = UUID.randomUUID().toString()
        store.edit { it[Keys.DEVICE_ID] = created }
        return created
    }

    suspend fun setHasSeenIntro(seen: Boolean) {
        store.edit { it[Keys.HAS_SEEN_INTRO] = seen }
    }

    suspend fun setHasCompletedTour(completed: Boolean) {
        store.edit { it[Keys.HAS_COMPLETED_TOUR] = completed }
    }

    suspend fun setVoiceEnabled(enabled: Boolean) {
        store.edit { it[Keys.VOICE_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        store.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSfxEnabled(enabled: Boolean) {
        store.edit { it[Keys.SFX_ENABLED] = enabled }
    }

    suspend fun setKaiReactionsEnabled(enabled: Boolean) {
        store.edit { it[Keys.KAI_REACTIONS_ENABLED] = enabled }
    }

    suspend fun setKaiAutoAppearEnabled(enabled: Boolean) {
        store.edit { it[Keys.KAI_AUTO_APPEAR_ENABLED] = enabled }
    }

    suspend fun setSubtitlesEnabled(enabled: Boolean) {
        store.edit { it[Keys.SUBTITLES_ENABLED] = enabled }
    }

    suspend fun setShowContinueStudyingHome(show: Boolean) {
        store.edit { it[Keys.SHOW_CONTINUE_STUDYING_HOME] = show }
    }

    suspend fun setKaiVoicePack(pack: KaiVoicePack) {
        store.edit { it[Keys.KAI_VOICE_PACK] = pack.name }
    }

    suspend fun setKairoMood(mood: KairoMood) {
        store.edit { it[Keys.KAIRO_MOOD] = mood.name }
    }

    suspend fun addVaultItem(title: String, detail: String, tag: String, colorHex: Long) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        store.edit { prefs ->
            val current = decodeVault(prefs[Keys.VAULT_JSON]).toMutableList()
            current.add(0, StudyVaultItem(title = cleanTitle, detail = detail.trim(), tag = tag, colorHex = colorHex))
            prefs[Keys.VAULT_JSON] = encodeVault(current.take(60))
        }
    }

    suspend fun removeVaultItem(id: String) {
        store.edit { prefs ->
            val filtered = decodeVault(prefs[Keys.VAULT_JSON]).filterNot { it.id == id }
            prefs[Keys.VAULT_JSON] = encodeVault(filtered)
        }
    }

    private fun decodeVault(raw: String?): List<StudyVaultItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                StudyVaultItem(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", ""),
                    detail = obj.optString("detail", ""),
                    tag = obj.optString("tag", "Formula"),
                    colorHex = obj.optLong("colorHex", 0xFF4F8CFF),
                    createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                )
            }.filter { it.title.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun encodeVault(items: List<StudyVaultItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("detail", item.detail)
                put("tag", item.tag)
                put("colorHex", item.colorHex)
                put("createdAtMs", item.createdAtMs)
            })
        }
        return arr.toString()
    }

    suspend fun setStudentName(name: String) {
        store.edit { it[Keys.STUDENT_NAME] = name.trim() }
    }

    suspend fun setProfileDetails(name: String, bio: String, photoPath: String) {
        store.edit {
            it[Keys.STUDENT_NAME] = name.trim()
            it[Keys.PROFILE_BIO] = bio.trim()
            it[Keys.PROFILE_PHOTO_PATH] = photoPath.trim()
        }
    }

    suspend fun setStrictLockPin(pin: String) {
        store.edit { it[Keys.STRICT_LOCK_PIN] = pin.trim() }
    }

    suspend fun setRemindersBellOn(enabled: Boolean) {
        store.edit { it[Keys.REMINDERS_BELL_ON] = enabled }
    }

    suspend fun setExamRemindersEnabled(enabled: Boolean) {
        store.edit { it[Keys.EXAM_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setRevisionRemindersEnabled(enabled: Boolean) {
        store.edit { it[Keys.REVISION_REMINDERS_ENABLED] = enabled }
    }

    suspend fun setInactivityReminderEnabled(enabled: Boolean) {
        store.edit { it[Keys.INACTIVITY_REMINDER_ENABLED] = enabled }
    }

    suspend fun setStudyReminderTime(time: LocalTime?) {
        store.edit { prefs ->
            if (time == null) prefs.remove(Keys.STUDY_REMINDER_MINUTE)
            else prefs[Keys.STUDY_REMINDER_MINUTE] = time.hour * 60 + time.minute
        }
    }

    suspend fun recordForegroundOpenDate(dateIso: String) {
        store.edit {
            it[Keys.LAST_FOREGROUND_OPEN_DATE_ISO] = dateIso
            it[Keys.LAST_INACTIVITY_EPISODE_DATE_ISO] = ""
        }
    }

    suspend fun recordInactivityEpisodeShown(episodeDateIso: String) {
        store.edit { it[Keys.LAST_INACTIVITY_EPISODE_DATE_ISO] = episodeDateIso }
    }

    suspend fun setAmbientShader(style: AmbientShaderStyle) {
        store.edit { it[Keys.AMBIENT_SHADER] = style.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun dismissExamPreset(id: String) {
        val key = stringPreferencesKey("dismissed_exam_presets")
        store.edit { it[key] = (it[key].orEmpty().split(',').filter(String::isNotEmpty).toSet() + id).joinToString(",") }
    }

    suspend fun setDarkAccent(accent: DarkAccent) {
        store.edit { it[Keys.DARK_ACCENT] = accent.name }
    }

    suspend fun setLightAccent(accent: LightAccent) {
        store.edit { it[Keys.LIGHT_ACCENT] = accent.name }
    }

    suspend fun setCutoffTime(hour: Int, minute: Int = 0) {
        store.edit {
            it[Keys.CUTOFF_HOUR] = hour.coerceIn(0, 23)
            it[Keys.CUTOFF_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setCutoffHour(hour: Int) = setCutoffTime(hour, 0)

    suspend fun setFocusCycle(focusMinutes: Int, restMinutes: Int) {
        store.edit {
            it[Keys.FOCUS_MINUTES] = focusMinutes.coerceIn(0, 180)
            it[Keys.REST_MINUTES] = restMinutes.coerceIn(5, 30)
        }
    }

    suspend fun setNormalModeStopwatch(stopwatch: Boolean) {
        store.edit { it[Keys.NORMAL_STOPWATCH] = stopwatch }
    }

    suspend fun setWaitPromptMinutes(minutes: Int) {
        store.edit { it[Keys.WAIT_PROMPT_MINUTES] = minutes.coerceIn(3, 15) }
    }

    suspend fun setGoals(dailyMinutes: Int, weeklyMinutes: Int) {
        store.edit {
            it[Keys.DAILY_GOAL_MINUTES] = dailyMinutes.coerceIn(30, 720)
            it[Keys.WEEKLY_GOAL_MINUTES] = weeklyMinutes.coerceIn(180, 5040)
        }
    }

    private fun decodeCalendarPriorities(raw: String?): Map<String, Int> {
        val priorities = runCatching { JSONObject(raw.orEmpty()) }.getOrElse { JSONObject() }
        return priorities.keys().asSequence().associateWith { priorities.optInt(it, 1).coerceIn(1, 3) }
    }

    suspend fun setCalendarPriority(key: String, priority: Int) {
        store.edit { prefs ->
            val ranks = decodeCalendarPriorities(prefs[Keys.CALENDAR_PRIORITIES]) + (key to priority.coerceIn(1, 3))
            prefs[Keys.CALENDAR_PRIORITIES] = JSONObject(ranks).toString()
        }
    }

    suspend fun setCalendarPreferences(defaultPriority: Int, twoWaySync: Boolean) {
        store.edit {
            it[Keys.CALENDAR_PRIORITY_DEFAULT] = defaultPriority.coerceIn(1, 3)
            it[Keys.CALENDAR_TWO_WAY_SYNC] = twoWaySync
        }
    }

    suspend fun setExamCalendarId(calendarId: Long) {
        store.edit { it[Keys.EXAM_CALENDAR_ID] = calendarId }
    }

    suspend fun setAutoBackupDestination(uri: String) {
        store.edit { it[Keys.AUTO_BACKUP_URI] = uri.trim() }
    }

    suspend fun setAutoBackupFrequency(frequency: AutoBackupFrequency) {
        store.edit { it[Keys.AUTO_BACKUP_FREQUENCY] = frequency.name }
    }

    suspend fun recordAutoBackupResult(timestampMs: Long, status: String) {
        store.edit {
            it[Keys.LAST_AUTO_BACKUP_MS] = timestampMs
            it[Keys.LAST_AUTO_BACKUP_STATUS] = status.take(140)
        }
    }

    suspend fun setDailyAsciiCache(dateIso: String, presetName: String) {
        store.edit {
            it[Keys.DAILY_ASCII_DATE_ISO] = dateIso
            it[Keys.DAILY_ASCII_PRESET] = presetName
        }
    }

    suspend fun setActiveSessionSnapshotJson(snapshotJson: String) {
        store.edit { it[Keys.ACTIVE_SESSION_SNAPSHOT] = snapshotJson }
    }

    suspend fun savePillPosition(xFraction: Float, yDp: Float) {
        store.edit {
            it[Keys.PILL_X] = xFraction.coerceIn(0f, 1f)
            it[Keys.PILL_Y] = yDp.coerceAtLeast(8f)
        }
    }

    /**
     * Complete typed DataStore snapshot for atomic Backup & Restore.
     * Preserves every key including false/0/empty distinctions; explicitly omits secrets (eleven_labs_api_key).
     */
    suspend fun exportTypedSnapshot(): JSONObject {
        val prefs = store.data.first()
        val root = JSONObject()
        val entries = JSONArray()
        prefs.asMap().forEach { (key, value) ->
            if (key.name == LEGACY_ELEVEN_LABS_KEY_NAME) return@forEach // Never export legacy secret keys
            val type = when (value) {
                is Boolean -> "boolean"
                is Int -> "int"
                is Long -> "long"
                is Float -> "float"
                is String -> "string"
                is Set<*> -> "string_set"
                else -> return@forEach
            }
            entries.put(JSONObject().apply {
                put("key", key.name)
                put("type", type)
                if (value is Set<*>) {
                    put("value", JSONArray(value.filterIsInstance<String>()))
                } else {
                    put("value", value)
                }
            })
        }
        root.put("entries", entries)
        return root
    }

    suspend fun restoreFromTypedSnapshot(snapshot: JSONObject) {
        val entries = snapshot.optJSONArray("entries") ?: JSONArray()
        store.edit { mutable ->
            mutable.clear()
            for (i in 0 until entries.length()) {
                val item = entries.getJSONObject(i)
                val keyName = item.getString("key")
                if (keyName == LEGACY_ELEVEN_LABS_KEY_NAME) continue
                when (item.getString("type")) {
                    "boolean" -> mutable[booleanPreferencesKey(keyName)] = item.getBoolean("value")
                    "int" -> mutable[intPreferencesKey(keyName)] = item.getInt("value")
                    "float" -> mutable[floatPreferencesKey(keyName)] = item.getDouble("value").toFloat()
                    "string" -> mutable[stringPreferencesKey(keyName)] = item.getString("value")
                }
            }
        }
    }

    companion object {
        private const val LEGACY_ELEVEN_LABS_KEY_NAME = "eleven_labs_api_key"
    }
}
