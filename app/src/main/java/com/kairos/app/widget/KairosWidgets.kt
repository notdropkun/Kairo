package com.kairos.app.widget

import android.content.res.Configuration
import android.view.View
import androidx.compose.ui.graphics.toArgb
import com.kairos.app.data.local.FocusMode
import com.kairos.app.ui.screens.CalendarGridMath
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.kairos.app.KairosApplication
import com.kairos.app.MainActivity
import com.kairos.app.R
import com.kairos.app.domain.CalendarRibbonLayout
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.focus.FocusPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object KairosWidgetUpdater {
    const val EXTRA_WIDGET_ACTION = "com.kairos.app.EXTRA_WIDGET_ACTION"
    const val EXTRA_CALENDAR_DATE = "com.kairos.app.EXTRA_CALENDAR_DATE"
    const val ACTION_OPEN_FOCUS = "open_focus"
    const val ACTION_RESUME_STUDY = "resume_study"
    const val ACTION_OPEN_CALENDAR = "open_calendar"
    const val ACTION_OPEN_CALENDAR_ADD = "open_calendar_add"
    const val ACTION_START_NORMAL_FOCUS = "start_normal_focus"
    const val ACTION_START_YOUTUBE_PILL = "start_youtube_pill"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appContext)
        listOf(
            FocusStatsWidgetProvider::class.java,
            BentoWidgetProvider::class.java,
            CalendarWidgetProvider::class.java,
            QuickNormalFocusWidgetProvider::class.java
        ).forEach { cls ->
            val ids = mgr.getAppWidgetIds(ComponentName(appContext, cls))
            if (ids.isNotEmpty()) {
                val intent = Intent(appContext, cls).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }
    }

    internal fun launchPendingIntent(context: Context, requestCode: Int, actionKey: String, date: LocalDate? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_ACTION, actionKey)
            if (date != null) putExtra(EXTRA_CALENDAR_DATE, date.toString())
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun withContainerAsync(
        provider: AppWidgetProvider,
        context: Context,
        block: suspend (KairosApplication) -> Unit
    ) {
        val pendingResult = provider.goAsync()
        scope.launch {
            try {
                val app = context.applicationContext as? KairosApplication
                if (app != null) {
                    block(app)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}


private fun Context.widgetSurface(key: Boolean = false): Int {
    val dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    return when {
        key && dark -> R.drawable.widget_command_glass
        key -> R.drawable.widget_command_graphite
        dark -> R.drawable.widget_titanium_glass
        else -> R.drawable.widget_titanium_graphite
    }
}

open class FocusStatsWidgetProvider : AppWidgetProvider() {
    protected open val bento = false

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        onUpdate(context, manager, intArrayOf(id))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KairosWidgetUpdater.withContainerAsync(this, context) { app ->
            val c = app.container
            val prefs = c.preferencesRepository.preferencesFlow.first()
            val focus = c.focusCoordinator.state.value
            val zone = ZoneId.systemDefault()
            fun logicalDay(epoch: Long) = StudyDayCalculator.logicalDateFor(
                epoch, prefs.studyDayCutoffHour, zone, prefs.studyDayCutoffMinute
            )
            val today = logicalDay(System.currentTimeMillis())
            val papers = c.dao.getAllSubjectPapersRaw().associate { it.id to it.name }
            val sessions = c.dao.observeAllSessions().first()
            val live = focus.sessionId != null && focus.activeStudyMs > 0 &&
                focus.phase != FocusPhase.IDLE && focus.phase != FocusPhase.REFLECTION_PENDING
            val todaySessions = sessions.filter { entry ->
                (!live || entry.id != focus.sessionId) &&
                    (runCatching { LocalDate.parse(entry.logicalDateIso) }.getOrNull() ?: logicalDay(entry.startedAtMs)) == today
            }
            val breakdown = todaySessions.map {
                (it.subjectPaperId?.let { id -> papers[id] ?: "Deleted subject" } ?: "General study") to it.activeStudyMs
            }.toMutableList()
            if (live && logicalDay(focus.sessionStartedAtMs) == today) {
                breakdown += focus.subjectName to focus.activeStudyMs
            }
            val totals = breakdown.groupingBy { it.first }.fold(0L) { sum, session -> sum + session.second }
                .entries.sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            val labels = intArrayOf(R.id.tv_subject_1, R.id.tv_subject_2, R.id.tv_subject_3)
            val launch = KairosWidgetUpdater.launchPendingIntent(context, 101, KairosWidgetUpdater.ACTION_OPEN_FOCUS)
            val canResume = bento && !live && StudyContinuity.lastSession(sessions, focus.sessionId)?.let {
                it.logicalDateIso >= today.minusDays(6).toString()
            } == true
            val resume = if (canResume) KairosWidgetUpdater.launchPendingIntent(context, 105, KairosWidgetUpdater.ACTION_RESUME_STUDY) else launch
            appWidgetIds.forEach { widgetId ->
                val size = appWidgetManager.getAppWidgetOptions(widgetId)
                val wide = size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 320 &&
                    size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= 154
                val layout = when {
                    !bento -> R.layout.widget_focus_stats
                    wide -> R.layout.widget_bento_wide
                    else -> R.layout.widget_bento
                }
                val views = RemoteViews(context.packageName, layout).apply {
                    setInt(R.id.widget_root, "setBackgroundResource", context.widgetSurface())
                    setTextViewText(R.id.tv_today_total, StudyDayCalculator.formatMinutesCompact(breakdown.sumOf { it.second } / 60_000))
                    setTextViewText(R.id.tv_today_sessions, context.resources.getQuantityString(
                        R.plurals.widget_focus_sessions, breakdown.size, breakdown.size
                    ))
                    setViewVisibility(R.id.widget_subjects, if (totals.isEmpty()) View.GONE else View.VISIBLE)
                    labels.forEachIndexed { index, id ->
                        val subject = totals.getOrNull(index)
                        setViewVisibility(id, if (subject == null) View.GONE else View.VISIBLE)
                        if (subject != null) {
                            val duration = StudyDayCalculator.formatMinutesCompact(subject.value / 60_000)
                            setTextViewText(id, "${subject.key}\n$duration")
                        }
                    }
                    setOnClickPendingIntent(R.id.widget_root, launch)
                    setOnClickPendingIntent(R.id.btn_widget_focus, launch)
                    if (bento) {
                        setViewVisibility(R.id.btn_widget_focus, View.GONE)
                        setViewVisibility(R.id.widget_subjects, View.GONE)
                        setInt(R.id.col_quick_focus, "setBackgroundResource", context.widgetSurface())
                        setInt(R.id.col_quick_yt, "setBackgroundResource", context.widgetSurface())
                        setTextViewText(R.id.tv_quick_focus_state, if (canResume) "Resume" else "Focus")
                        setTextViewText(R.id.tv_quick_yt_state, "Launch")
                        setOnClickPendingIntent(R.id.col_quick_focus, resume)
                        setOnClickPendingIntent(R.id.col_quick_yt, KairosWidgetUpdater.launchPendingIntent(
                            context, 104, KairosWidgetUpdater.ACTION_START_YOUTUBE_PILL
                        ))
                    }
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}

class BentoWidgetProvider : FocusStatsWidgetProvider() {
    override val bento = true
}

private data class WidgetAgendaEntry(
    val key: String, val title: String, val startMs: Long, val firstDay: LocalDate,
    val lastDay: LocalDate, val color: Int, val priority: Int
)

class CalendarWidgetProvider : AppWidgetProvider() {
    companion object {
        private const val ACTION_CAL_PREV_MONTH = "com.kairos.app.widget.CAL_PREV_MONTH"
        private const val ACTION_CAL_NEXT_MONTH = "com.kairos.app.widget.CAL_NEXT_MONTH"
        internal const val PREFS_NAME = "kairos_cal_widget"
        internal const val KEY_MONTH_OFFSET = "month_offset"

        private fun months(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        private fun offsetKey(id: Int) = "${KEY_MONTH_OFFSET}_$id"

        private fun navPendingIntent(context: Context, id: Int, actionStr: String): PendingIntent {
            val intent = Intent(context, CalendarWidgetProvider::class.java).apply {
                action = actionStr
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            }
            return PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val delta = when (intent.action) {
            ACTION_CAL_PREV_MONTH -> -1
            ACTION_CAL_NEXT_MONTH -> 1
            else -> return super.onReceive(context, intent)
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(context)
        if (id !in manager.getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))) return
        val prefs = months(context)
        val key = offsetKey(id)
        val offset = prefs.getInt(key, prefs.getInt(KEY_MONTH_OFFSET, 0))
        prefs.edit().putInt(key, (offset + delta).coerceIn(-24, 24)).apply()
        onUpdate(context, manager, intArrayOf(id))
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val edit = months(context).edit()
        appWidgetIds.forEach { edit.remove(offsetKey(it)) }
        edit.apply()
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val prefs = months(context)
        val offsets = oldWidgetIds.map { prefs.getInt(offsetKey(it), prefs.getInt(KEY_MONTH_OFFSET, 0)) }
        val edit = prefs.edit()
        oldWidgetIds.forEach { edit.remove(offsetKey(it)) }
        newWidgetIds.zip(offsets).forEach { (id, offset) -> edit.putInt(offsetKey(id), offset) }
        edit.apply()
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        onUpdate(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KairosWidgetUpdater.withContainerAsync(this, context) { app ->
            val c = app.container
            val prefs = c.preferencesRepository.preferencesFlow.first()
            val groups = c.dao.observeExamGroups().first().associate { it.id to it.colorHex.toInt() }
            val papers = c.dao.observeAllSubjectPapers().first().filter { it.examGroupId in groups }
            val revisions = c.dao.observeAllRevisionBlocks().first()
            val overrides = c.dao.observeAllCalendarOverrides().first()
            val overrideById = overrides.filter { it.externalEventId != null }.associateBy { it.externalEventId }
            val calendars = c.calendarRepository.getWritableCalendars().associateBy { it.id }
            val paperNames = papers.map { it.name }.toSet()
            val paperColors = papers.associate { it.id to groups.getValue(it.examGroupId) }
            val revisionEventIds = revisions.mapNotNull { it.calendarEventId }.toSet()
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val monthPrefs = months(context)
            fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val sapphire = 0xFFA4C7FF.toInt()

            val localAgenda = buildList {
                papers.filter { it.examDateTimeMs > 0 }.forEach { paper ->
                    val day = date(paper.examDateTimeMs)
                    add(WidgetAgendaEntry("exam_${paper.id}", paper.name, paper.examDateTimeMs, day, day,
                        paperColors.getValue(paper.id), paper.priority))
                }
                revisions.filterNot { it.isCompleted }.forEach { revision ->
                    val day = date(revision.scheduledAtMs)
                    add(WidgetAgendaEntry("revision_${revision.id}", revision.topicTitle, revision.scheduledAtMs, day, day,
                        paperColors[revision.subjectPaperId] ?: 0xFFD8B479.toInt(), 2))
                }
                overrides.filter { it.isLocalOnly }.forEach { event ->
                    add(WidgetAgendaEntry("local_${event.id}", event.localEventTitle, event.startMs, date(event.startMs),
                        date((event.endMs - 1).coerceAtLeast(event.startMs)),
                        CalendarGridMath.priorityColor(event.priority).toArgb(), event.priority))
                }
            }
            val next = papers.filter { it.examDateTimeMs > 0 && date(it.examDateTimeMs) >= today }
                .minWithOrNull(compareBy({ it.examDateTimeMs }, { it.id }))
            val nextDate = next?.let { date(it.examDateTimeMs) }
            val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy")
            val shortDate = DateTimeFormatter.ofPattern("d MMM")
            val spokenDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")
            appWidgetIds.groupBy { monthPrefs.getInt(offsetKey(it), monthPrefs.getInt(KEY_MONTH_OFFSET, 0)) }
                .forEach { (offset, ids) ->
                    val month = YearMonth.from(today).plusMonths(offset.toLong())
                    val first = month.atDay(1)
                    val leading = first.dayOfWeek.value - 1
                    val start = first.minusDays(leading.toLong())
                    val weeks = (leading + month.lengthOfMonth() + 6) / 7
                    val end = start.plusDays(weeks * 7L)
                    val external = c.calendarRepository.queryEventsInRange(
                        start.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
                        end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                    ).filterNot { event ->
                        event.eventId in revisionEventIds || (event.description.startsWith("CBSE main theory examination") &&
                            event.title.removePrefix("Exam: ") in paperNames)
                    }.map { event ->
                        val calendarRank = calendars[event.calendarId]?.let { prefs.calendarPriorities[it.priorityKey] }
                        WidgetAgendaEntry("external_${event.eventId}_${event.startMs}", event.title, event.startMs,
                            event.startDateIn(zone), event.endDateInclusiveIn(zone),
                            event.displayColor.takeIf { it != 0 } ?: sapphire,
                            overrideById[event.eventId]?.priority ?: calendarRank ?: prefs.calendarPriorityDefault)
                    }
                    val agenda = (localAgenda + external).sortedWith(
                        compareByDescending<WidgetAgendaEntry> { it.priority }.thenBy { it.startMs }.thenBy { it.key }
                    )
                    val ribbonEvents = agenda.map {
                        CalendarRibbonLayout.Event(it, it.key, it.firstDay, it.lastDay, it.priority, it.startMs)
                    }
                    ids.forEach { id ->
                        val widgetHeight = appWidgetManager.getAppWidgetOptions(id)
                            .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 210)
                        val weekHeight = (widgetHeight - 90) / weeks
                        val laneCount = when {
                            weekHeight >= 44 -> 2
                            weekHeight >= 31 -> 1
                            else -> 0
                        }
                        val views = RemoteViews(context.packageName, R.layout.widget_calendar).apply {
                            setInt(R.id.widget_cal_root, "setBackgroundResource", context.widgetSurface())
                            setTextViewText(R.id.tv_cal_month, month.format(monthTitle))
                            setOnClickPendingIntent(R.id.btn_cal_prev, navPendingIntent(context, id, ACTION_CAL_PREV_MONTH))
                            setOnClickPendingIntent(R.id.btn_cal_next, navPendingIntent(context, id, ACTION_CAL_NEXT_MONTH))
                            setOnClickPendingIntent(R.id.btn_cal_add, KairosWidgetUpdater.launchPendingIntent(
                                context, 105, KairosWidgetUpdater.ACTION_OPEN_CALENDAR_ADD
                            ))
                            setOnClickPendingIntent(R.id.tv_cal_month, KairosWidgetUpdater.launchPendingIntent(
                                context, 102, KairosWidgetUpdater.ACTION_OPEN_CALENDAR
                            ))
                            setTextViewText(R.id.tv_cal_exam_line, next?.name ?: if (papers.any { it.examDateTimeMs <= 0 })
                                "Exam date unknown" else "No upcoming exam")
                            setTextViewText(R.id.tv_cal_exam_date, nextDate?.let { "Next exam \u00B7 ${it.format(shortDate)}" }.orEmpty())
                            setViewVisibility(R.id.tv_cal_exam_date, if (nextDate == null) View.GONE else View.VISIBLE)
                            setTextViewText(R.id.tv_cal_countdown, nextDate?.let {
                                val days = ChronoUnit.DAYS.between(today, it)
                                if (days == 0L) "Today" else "${days}d"
                            }.orEmpty())
                            removeAllViews(R.id.cal_weeks)
                            repeat(weeks) { week ->
                                val row = RemoteViews(context.packageName, if (laneCount > 0)
                                    R.layout.widget_calendar_week_ribbons else R.layout.widget_calendar_week)
                                val weekStart = start.plusDays(week * 7L)
                                val ribbons = if (laneCount > 0) CalendarRibbonLayout.layout(weekStart, ribbonEvents, laneCount) else null
                                repeat(7) { weekday ->
                                    val day = start.plusDays(week * 7L + weekday)
                                    val winner = agenda.firstOrNull { day in it.firstDay..it.lastDay }
                                    val cell = RemoteViews(context.packageName, R.layout.widget_calendar_day).apply {
                                        val hidden = ribbons?.overflowByColumn?.get(weekday) ?: 0
                                        setTextViewText(R.id.cal_day, day.dayOfMonth.toString() + if (hidden > 0) " +$hidden" else "")
                                        setTextColor(R.id.cal_day, if (day.month != month.month) 0xFFACB9CB.toInt() else 0xFFF0F5FC.toInt())
                                        if (day == today) setInt(R.id.cal_day, "setBackgroundResource", R.drawable.widget_today_outline)
                                        if (winner == null || laneCount > 0) setViewVisibility(R.id.cal_day_mark, View.INVISIBLE)
                                        else setInt(R.id.cal_day_mark, "setBackgroundColor", winner.color)
                                        val titles = agenda.filter { day in it.firstDay..it.lastDay }.joinToString { it.title }
                                        setContentDescription(R.id.cal_day_target, day.format(spokenDate) +
                                            if (titles.isNotEmpty()) ", $titles" else "")
                                        setOnClickPendingIntent(R.id.cal_day_target, KairosWidgetUpdater.launchPendingIntent(
                                            context, day.toEpochDay().toInt(), KairosWidgetUpdater.ACTION_OPEN_CALENDAR, day
                                        ))
                                    }
                                    row.addView(if (laneCount > 0) R.id.cal_week_days else R.id.cal_week, cell)
                                }
                                ribbons?.lanes?.forEach { lane ->
                                    val ribbonRow = RemoteViews(context.packageName, R.layout.widget_calendar_ribbon_row)
                                    var cursor = 0
                                    fun addSpan(width: Int, segment: CalendarRibbonLayout.Segment<WidgetAgendaEntry>? = null) {
                                        if (width <= 0) return
                                        val layout = when (width) {
                                            1 -> R.layout.widget_calendar_span1
                                            2 -> R.layout.widget_calendar_span2
                                            3 -> R.layout.widget_calendar_span3
                                            4 -> R.layout.widget_calendar_span4
                                            5 -> R.layout.widget_calendar_span5
                                            6 -> R.layout.widget_calendar_span6
                                            else -> R.layout.widget_calendar_span7
                                        }
                                        val span = RemoteViews(context.packageName, layout).apply {
                                            if (segment != null) {
                                                val entry = segment.event.value
                                                val day = weekStart.plusDays(segment.firstColumn.toLong())
                                                setTextViewText(R.id.cal_ribbon, entry.title)
                                                setInt(R.id.cal_ribbon, "setBackgroundColor",
                                                    (entry.color and 0x00FFFFFF) or 0x66000000)
                                                setContentDescription(R.id.cal_ribbon, entry.title + ", " + day.format(spokenDate))
                                                setOnClickPendingIntent(R.id.cal_ribbon, KairosWidgetUpdater.launchPendingIntent(
                                                    context, day.toEpochDay().toInt(), KairosWidgetUpdater.ACTION_OPEN_CALENDAR, day
                                                ))
                                            }
                                        }
                                        ribbonRow.addView(R.id.cal_ribbon_row, span)
                                    }
                                    lane.forEach { segment ->
                                        addSpan(segment.firstColumn - cursor)
                                        addSpan(segment.lastColumn - segment.firstColumn + 1, segment)
                                        cursor = segment.lastColumn + 1
                                    }
                                    addSpan(7 - cursor)
                                    row.addView(R.id.cal_week_ribbons, ribbonRow)
                                }
                                addView(R.id.cal_weeks, row)
                            }
                        }
                        appWidgetManager.updateAppWidget(id, views)
                    }
                }
        }
    }
}

class QuickNormalFocusWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KairosWidgetUpdater.withContainerAsync(this, context) { app ->
            val focus = app.container.focusCoordinator.state.value
            val liveLabel = when (focus.phase) {
                FocusPhase.ARMED_WAIT_LECTURE -> "Armed"
                FocusPhase.PAUSED, FocusPhase.YOUTUBE_PAUSED_PROMPT -> "Paused"
                FocusPhase.STARTER_COMPLETE -> "Five minutes done"
                FocusPhase.FOCUSING, FocusPhase.WAITING_SOLVING, FocusPhase.STILL_STUDYING_CHECKIN -> "Running"
                FocusPhase.RESTING, FocusPhase.REST_OVER -> "On break"
                else -> null
            }
            val surface = context.widgetSurface(key = true)
            appWidgetIds.forEach { id ->
                val views = RemoteViews(context.packageName, R.layout.widget_quick_normal).apply {
                    setInt(R.id.col_quick_focus, "setBackgroundResource", surface)
                    setInt(R.id.col_quick_yt, "setBackgroundResource", surface)
                    setTextViewText(R.id.tv_quick_focus_state, liveLabel?.takeIf { focus.mode == FocusMode.NORMAL } ?: "Open timer")
                    setTextViewText(R.id.tv_quick_yt_state, liveLabel?.takeIf { focus.mode == FocusMode.YOUTUBE } ?: "Launch pill")
                    setOnClickPendingIntent(R.id.col_quick_focus, KairosWidgetUpdater.launchPendingIntent(
                        context, 103, KairosWidgetUpdater.ACTION_OPEN_FOCUS
                    ))
                    setOnClickPendingIntent(R.id.col_quick_yt, KairosWidgetUpdater.launchPendingIntent(
                        context, 104, KairosWidgetUpdater.ACTION_START_YOUTUBE_PILL
                    ))
                }
                appWidgetManager.updateAppWidget(id, views)
            }
        }
    }
}
