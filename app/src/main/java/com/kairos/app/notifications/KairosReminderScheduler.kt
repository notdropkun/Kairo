package com.kairos.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kairos.app.KairosApplication
import com.kairos.app.MainActivity
import com.kairos.app.R
import com.kairos.app.domain.ExamReminderCalculator
import com.kairos.app.domain.RevisionReadiness
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.widget.KairosWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object KairosReminderScheduler {

    const val ACTION_DAILY_CHECK = "com.kairos.app.action.DAILY_CHECK"
    const val CHANNEL_REMINDERS = "kairos_exam_reminders"
    const val CHANNEL_INACTIVITY = "kairos_inactivity_gentle"
    private const val CHANNEL_REVISION = "kairos_revision_reminders"
    private const val PREFS_NAME = "kairos_reminder_state"
    private const val KEY_LAST_EXAM_DEDUPE = "last_exam_dedupe"
    private const val NOTIF_ID_EXAM = 4101
    private const val NOTIF_ID_INACTIVITY = 4102
    private const val NOTIF_ID_REVISION = 4103
    private const val KEY_LAST_REVISION_DAY = "last_revision_day"
    private const val REQ_DAILY_ALARM = 4200

    fun ensureNotificationChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val lanternUri = Uri.parse(
            "${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.sfx_lantern}"
        )
        val audioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (nm.getNotificationChannel(CHANNEL_REMINDERS) == null) {
            val ch = NotificationChannel(
                CHANNEL_REMINDERS,
                "Exam Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Adaptive grouped reminders for upcoming exams"
                setSound(lanternUri, audioAttr)
            }
            nm.createNotificationChannel(ch)
        }

        if (nm.getNotificationChannel(CHANNEL_INACTIVITY) == null) {
            val ch = NotificationChannel(
                CHANNEL_INACTIVITY,
                "Study Check-ins",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Optional gentle check-in after two days away"
            }
            nm.createNotificationChannel(ch)
        }
        if (nm.getNotificationChannel(CHANNEL_REVISION) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_REVISION, "Revision Reminders", NotificationManager.IMPORTANCE_LOW))
        }
    }

    fun scheduleDailyCheck(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQ_DAILY_ALARM,
            Intent(appContext, KairosReminderReceiver::class.java).setAction(ACTION_DAILY_CHECK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.now(zone)
        var nextTrigger = now.withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!nextTrigger.isAfter(now)) {
            nextTrigger = nextTrigger.plusDays(1)
        }

        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextTrigger.toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }

    fun cancelDailyCheck(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            appContext,
            REQ_DAILY_ALARM,
            Intent(appContext, KairosReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        am.cancel(pi)
    }

    suspend fun evaluateAndDispatchToday(context: Context) {
        val appContext = context.applicationContext
        ensureNotificationChannels(appContext)
        val app = appContext as? KairosApplication ?: return
        val container = app.container
        val prefs = container.preferencesRepository.preferencesFlow.first()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (prefs.revisionRemindersEnabled && prefs.remindersBellOn) {
            val logicalToday = StudyDayCalculator.logicalDateFor(System.currentTimeMillis(),
                prefs.studyDayCutoffHour, zone, prefs.studyDayCutoffMinute)
            val ledger = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (ledger.getString(KEY_LAST_REVISION_DAY, null) != logicalToday.toString()) {
                val topics = container.dao.observeAllTopics().first().map { it.id }.toSet()
                val due = RevisionReadiness.dueBlocks(container.dao.observeAllRevisionBlocks().first(),
                    logicalToday, zone, prefs.studyDayCutoffHour, prefs.studyDayCutoffMinute)
                    .filter { it.topicId in topics }.distinctBy { it.topicId }
                if (due.isNotEmpty()) {
                    val openCalendar = PendingIntent.getActivity(appContext, NOTIF_ID_REVISION,
                        Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(KairosWidgetUpdater.EXTRA_WIDGET_ACTION, KairosWidgetUpdater.ACTION_OPEN_CALENDAR)
                        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    runCatching {
                        nm.notify(NOTIF_ID_REVISION, NotificationCompat.Builder(appContext, CHANNEL_REVISION)
                            .setSmallIcon(R.drawable.ic_kairos_notif)
                            .setContentTitle(if (due.size == 1) "One chapter to revise" else "${due.size} chapters to revise")
                            .setContentText(due.take(3).joinToString(", ") { it.topicTitle })
                            .setContentIntent(openCalendar)
                            .setAutoCancel(true)
                            .build())
                    }.onSuccess {
                        ledger.edit().putString(KEY_LAST_REVISION_DAY, logicalToday.toString()).apply()
                    }
                }
            }
        } else nm.cancel(NOTIF_ID_REVISION)

        // 1. Adaptive Exam Reminders (grouped + deduplicated)
        if (prefs.examRemindersEnabled && prefs.remindersBellOn) {
            val groups = container.dao.observeExamGroups().first()
            val papers = container.dao.observeAllSubjectPapers().first()
            val topicsByPaper = container.dao.observeAllTopics().first().groupBy { it.subjectPaperId }

            val plan = ExamReminderCalculator.evaluateExamRemindersForDate(
                targetDate = today,
                examGroups = groups,
                papers = papers,
                topicsByPaper = topicsByPaper,
                zoneId = zone
            )

            if (plan != null) {
                val sp = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastKey = sp.getString(KEY_LAST_EXAM_DEDUPE, "")
                if (lastKey != plan.dedupeKey) {
                    val launchPi = PendingIntent.getActivity(
                        appContext,
                        NOTIF_ID_EXAM,
                        Intent(appContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val notif = NotificationCompat.Builder(appContext, CHANNEL_REMINDERS)
                        .setSmallIcon(R.drawable.ic_kairos_notif)
                        .setContentTitle(plan.title)
                        .setContentText(plan.body)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(plan.body))
                        .setAutoCancel(true)
                        .setContentIntent(launchPi)
                        .build()
                    try {
                        nm.notify(NOTIF_ID_EXAM, notif)
                        sp.edit().putString(KEY_LAST_EXAM_DEDUPE, plan.dedupeKey).apply()
                    } catch (_: SecurityException) {
                        // Permission revoked concurrently
                    }
                }
            }
        }

        // 2. Gentle 2-day inactivity check-in (once per episode, resets on app open)
        val inactivity = ExamReminderCalculator.evaluateInactivityReminder(
            todayCivilDate = today,
            lastForegroundOpenDateIso = prefs.lastForegroundOpenDateIso,
            lastEpisodeDateIso = prefs.lastInactivityEpisodeDateIso,
            inactivityEnabled = prefs.inactivityReminderEnabled,
            voicePack = prefs.kaiVoicePack
        )
        if (inactivity.shouldNotify) {
            val launchPi = PendingIntent.getActivity(
                appContext,
                NOTIF_ID_INACTIVITY,
                Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(appContext, CHANNEL_INACTIVITY)
                .setSmallIcon(R.drawable.ic_kairos_notif)
                .setContentTitle(inactivity.title)
                .setContentText(inactivity.body)
                .setAutoCancel(true)
                .setContentIntent(launchPi)
                .build()
            try {
                nm.notify(NOTIF_ID_INACTIVITY, notif)
                container.preferencesRepository.recordInactivityEpisodeShown(inactivity.episodeDateIso)
            } catch (_: SecurityException) {
                // Permission revoked concurrently
            }
        }
    }

    fun cancelRevisionNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        manager?.cancel(NOTIF_ID_REVISION)
    }

    fun markLastExamDedupeOnRestore(context: Context, today: LocalDate = LocalDate.now()) {
        // Prevent immediately firing past/duplicate notifications on restore
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_EXAM_DEDUPE, "restored_$today")
            .apply()
    }
}

class KairosReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                KairosReminderScheduler.scheduleDailyCheck(context)
                KairosReminderScheduler.evaluateAndDispatchToday(context)
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        val ALLOWED_ACTIONS = setOf(
            KairosReminderScheduler.ACTION_DAILY_CHECK,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
