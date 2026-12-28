package com.kairos.app.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.kairos.app.AppContainer
import com.kairos.app.MainActivity
import com.kairos.app.R
import com.kairos.app.data.preferences.UserPreferencesRepository
import com.kairos.app.focus.FocusPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

internal fun nextStudyReminderAt(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
    val today = now.toLocalDate()
    val todayAtTime = today.atTime(time).atZone(now.zone)
    return if (todayAtTime.isAfter(now)) todayAtTime else today.plusDays(1).atTime(time).atZone(now.zone)
}

internal object StudyReminderScheduler {
    const val ACTION_DAILY_STUDY_REMINDER = "com.kairos.app.action.DAILY_STUDY_REMINDER"
    const val ACTION_OPEN_STUDY_METHODS = "com.kairos.app.action.OPEN_STUDY_METHODS"

    private const val CHANNEL = "kairos_daily_study_reminder"
    private const val NOTIFICATION_ID = 4105
    private const val ALARM_REQUEST = 4205
    private const val EXTRA_TRIGGER_MS = "trigger_ms"
    private const val EXTRA_TIME = "time"
    private const val EXTRA_ZONE = "zone"
    private const val LAST_SHOWN_DATE = "last_shown_date"
    private const val ALARM_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
    private val lock = Mutex()

    fun openStudyMethods(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_STUDY_METHODS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    suspend fun reschedule(context: Context, preferences: UserPreferencesRepository, onlyIfMissing: Boolean = false) {
        lock.withLock {
            val time = preferences.preferencesFlow.first().studyReminderTime
            val existing = PendingIntent.getBroadcast(context, ALARM_REQUEST, alarmBroadcast(context),
                ALARM_FLAGS or PendingIntent.FLAG_NO_CREATE)
            if (onlyIfMissing && existing != null && time != null) return@withLock
            if (time == null) {
                if (existing != null) {
                    context.getSystemService(AlarmManager::class.java)?.cancel(existing)
                    existing.cancel()
                }
                context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            } else {
                schedule(context, time, localNow())
            }
        }
    }

    suspend fun onAlarm(context: Context, intent: Intent, container: AppContainer, now: ZonedDateTime = localNow()) {
        lock.withLock {
            val time = container.preferencesRepository.preferencesFlow.first().studyReminderTime ?: return@withLock
            if (intent.getStringExtra(EXTRA_TIME) != time.toString() || intent.getStringExtra(EXTRA_ZONE) != now.zone.id) {
                return@withLock
            }
            schedule(context, time, now)

            val due = Instant.ofEpochMilli(intent.getLongExtra(EXTRA_TRIGGER_MS, 0L)).atZone(now.zone)
            if (due.toLocalDate() != now.toLocalDate() || now.isBefore(due)) return@withLock
            if (container.focusCoordinator.state.value.phase != FocusPhase.IDLE) return@withLock
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return@withLock

            val ledger = context.getSharedPreferences(CHANNEL, Context.MODE_PRIVATE)
            val today = now.toLocalDate().toString()
            if (ledger.getString(LAST_SHOWN_DATE, null) == today) return@withLock

            val manager = context.getSystemService(NotificationManager::class.java) ?: return@withLock
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Daily study reminder", NotificationManager.IMPORTANCE_DEFAULT))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return@withLock

            val open = PendingIntent.getActivity(context, NOTIFICATION_ID, openStudyMethods(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_kairos_notif)
                .setContentTitle("Have five minutes to study?")
                .setContentText("Pick one small task. You can stop when the timer ends.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(NOTIFICATION_ID, notification)
                ledger.edit().putString(LAST_SHOWN_DATE, today).apply()
            } catch (_: SecurityException) {
                // Notification access can change after the permission check.
            }
        }
    }

    private fun schedule(context: Context, time: LocalTime, now: ZonedDateTime) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val trigger = nextStudyReminderAt(now, time)
        val triggerMs = trigger.toInstant().toEpochMilli()
        val intent = alarmBroadcast(context)
            .putExtra(EXTRA_TRIGGER_MS, triggerMs)
            .putExtra(EXTRA_TIME, time.toString())
            .putExtra(EXTRA_ZONE, trigger.zone.id)
        val alarm = PendingIntent.getBroadcast(context, ALARM_REQUEST, intent, ALARM_FLAGS or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, alarm)
    }

    private fun alarmBroadcast(context: Context) =
        Intent(context, KairosReminderReceiver::class.java).setAction(ACTION_DAILY_STUDY_REMINDER)

    private fun localNow(): ZonedDateTime = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(ZoneId.systemDefault())
}
