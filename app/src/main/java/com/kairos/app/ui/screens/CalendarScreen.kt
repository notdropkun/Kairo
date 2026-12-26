package com.kairos.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.CalendarEventOverrideEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.domain.CalendarRibbonLayout
import com.kairos.app.domain.StarTier
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.bits.GlideSelect
import com.kairos.app.ui.bits.SpringCheck
import com.kairos.app.ui.bits.SpecularActionButton
import com.kairos.app.ui.bits.SwipeActionRow
import com.kairos.app.ui.bits.kairosGlassCard
import com.kairos.app.ui.components.StudyStarBadge
import com.kairos.app.ui.components.buildSmoothMonotoneCurve
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.voice.KaiTourStop
import com.kairos.app.ui.voice.kaiTourAnchor
import com.kairos.app.ui.kairos2.rememberReducedMotion
import com.kairos.app.ui.theme.LocalKairosColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Calendar V1.1 grid & priority glow helpers (Spec §9).
 */
object CalendarGridMath {
    fun mondayFirstLeadingBlanks(month: YearMonth): Int =
        (month.atDay(1).dayOfWeek.value - 1).coerceIn(0, 6)

    fun priorityColor(priority: Int): Color = when (priority.coerceIn(1, 3)) {
        3 -> Kairos2Tokens.Amethyst     // High (#C4A9FF)
        2 -> Kairos2Tokens.Sapphire     // Important (#A4C7FF)
        else -> Kairos2Tokens.SubtleSlate // Normal (#8393A7)
    }

    fun priorityLabel(priority: Int): String = when (priority.coerceIn(1, 3)) {
        3 -> "High"
        2 -> "Important"
        else -> "Normal"
    }

    fun highestPriority(priorities: List<Int>): Int =
        priorities.maxOfOrNull { it.coerceIn(1, 3) } ?: 0
}

private data class DayColorMarkers(
    val examColor: Color? = null,
    val eventColors: List<Color> = emptyList(),
    val revisionColor: Color? = null,
    val winner: Color? = null
)

private data class AgendaEntry(
    val key: String,
    val startMs: Long,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val time: String,
    val title: String,
    val detail: String,
    val color: Color,
    val priority: Int,
    val exam: Boolean = false,
    val revision: Boolean = false,
    val completed: Boolean = false,
    val onAction: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    state: KairosUiState,
    contentPadding: PaddingValues,
    onPlaySfx: (KairosSfxEvent) -> Unit,
    onRequestCalendarPermission: () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onAddLocalOrSyncedEvent: (
        title: String,
        desc: String,
        startMs: Long,
        endMs: Long,
        priority: Int,
        syncToCalId: Long?
    ) -> Unit,
    onSetCalendarPriority: (String, Int) -> Unit,
    onSetEventPriorityOverride: (
        externalEventId: Long?,
        existingOverrideId: String?,
        title: String,
        desc: String,
        startMs: Long,
        endMs: Long,
        calendarId: Long?,
        priority: Int
    ) -> Unit,
    onDeleteCalendarEvent: (Long) -> Unit,
    onDeleteLocalCalendarEvent: (String) -> Unit,
    onToggleRevision: (RevisionBlockEntity) -> Unit,
    onOpenStudyPlan: (LocalDate) -> Unit,
    onSelectExamCalendar: (Long) -> Unit = {},
    onSyncAllExamsToCalendar: () -> Unit = {},
    openAddEventRequest: Boolean = false,
    onConsumeAddEventRequest: () -> Unit = {},
    tourCalendarStop: Boolean = false
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val zone = ZoneId.systemDefault()
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dayTitleFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM dd") }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }

    var showCalendarPriorities by remember { mutableStateOf(false) }
    var showAddEventDialog by remember { mutableStateOf(false) }
    var monthNavDirection by remember { mutableIntStateOf(1) }

    LaunchedEffect(openAddEventRequest) {
        if (openAddEventRequest) {
            showAddEventDialog = true
            onConsumeAddEventRequest()
        }
    }

    val paperColors = remember(state.subjectPapers) {
        state.subjectPapers.associate { it.paper.id to Color(it.examColorHex) }
    }
    val overrideByExternalId = remember(state.calendarOverrides) {
        state.calendarOverrides.filter { it.externalEventId != null }.associateBy { it.externalEventId!! }
    }
    val localOnlyEvents = remember(state.calendarOverrides) {
        state.calendarOverrides.filter { it.isLocalOnly }
    }

    fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun time(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(timeFormatter)
    val calendarsById = remember(state.writableCalendars) { state.writableCalendars.associateBy { it.id } }
    fun rank(id: Long): Int = calendarsById[id]?.let { state.preferences.calendarPriorities[it.priorityKey] }
        ?: state.preferences.calendarPriorityDefault
    val agenda = remember(
        state.subjectPapers,
        state.revisionBlocks,
        localOnlyEvents,
        state.calendarEvents,
        calendarsById,
        state.preferences.calendarPriorities,
        state.preferences.calendarPriorityDefault,
        overrideByExternalId,
        paperColors,
        colors.gold,
        colors.accent,
        zone
    ) {
        val paperNames = state.subjectPapers.map { it.paper.name }.toSet()
        val revisionEventIds = state.revisionBlocks.mapNotNull { it.calendarEventId }.toSet()
        buildList {
            state.subjectPapers.filter { it.paper.examDateTimeMs > 0L }.forEach { exam ->
                val start = exam.paper.examDateTimeMs
                val day = date(start)
                val isDateOnly = Instant.ofEpochMilli(start).atZone(zone).toLocalTime() == java.time.LocalTime.MIDNIGHT
                add(AgendaEntry("exam_${exam.paper.id}", start, day, day, if (isDateOnly) "Exam" else time(start),
                    exam.paper.name, exam.examGroupTitle, Color(exam.examColorHex), exam.paper.priority, exam = true))
            }
            state.revisionBlocks.forEach { rev ->
                val day = date(rev.scheduledAtMs)
                add(AgendaEntry("revision_${rev.id}", rev.scheduledAtMs, day, day, time(rev.scheduledAtMs),
                    rev.topicTitle, "Scheduled revision", paperColors[rev.subjectPaperId] ?: colors.gold, 2,
                    revision = true, completed = rev.isCompleted, onAction = { onToggleRevision(rev) }))
            }
            localOnlyEvents.forEach { ev ->
                val last = (ev.endMs - 1).coerceAtLeast(ev.startMs)
                add(AgendaEntry("local_${ev.id}", ev.startMs, date(ev.startMs), date(last), time(ev.startMs),
                    ev.localEventTitle, time(ev.endMs), CalendarGridMath.priorityColor(ev.priority), ev.priority,
                    onDelete = { onDeleteLocalCalendarEvent(ev.id) }))
            }
            val externalDeduplicated = state.calendarEvents
                .filterNot { ev ->
                    ev.eventId in revisionEventIds || (
                        ev.description.startsWith("CBSE main theory examination") &&
                            ev.title.removePrefix("Exam: ") in paperNames
                        )
                }
                .sortedWith(
                    compareByDescending<com.kairos.app.data.calendar.SystemCalendarEvent> {
                        calendarsById[it.calendarId]?.isWritable == true
                    }.thenByDescending { ev ->
                        overrideByExternalId[ev.eventId]?.priority ?: rank(ev.calendarId)
                    }.thenBy { it.startMs }.thenBy { it.eventId }
                )
                .distinctBy { ev ->
                    listOf(
                        ev.title.trim().lowercase(Locale.US),
                        ev.startDateIn(zone).toString(),
                        ev.endDateInclusiveIn(zone).toString(),
                        ev.allDay.toString()
                    ).joinToString("|")
                }
            externalDeduplicated.forEach { ev ->
                val override = overrideByExternalId[ev.eventId]
                val priority = override?.priority ?: rank(ev.calendarId)
                add(AgendaEntry("external_${ev.eventId}_${ev.startMs}", ev.startMs, ev.startDateIn(zone),
                    ev.endDateInclusiveIn(zone), if (ev.allDay) "All day" else time(ev.startMs), ev.title,
                    ev.calendarName, if (ev.displayColor != 0) Color(ev.displayColor) else colors.accent, priority,
                    onAction = {
                        onSetEventPriorityOverride(ev.eventId, override?.id, ev.title, ev.description,
                            ev.startMs, ev.endMs, ev.calendarId, priority % 3 + 1)
                    },
                    onDelete = { onDeleteCalendarEvent(ev.eventId) }.takeIf { calendarsById[ev.calendarId]?.isWritable == true }))
            }
        }.sortedWith(compareBy(AgendaEntry::startMs, AgendaEntry::key))
    }
    val selectedAgenda = remember(agenda, state.selectedDate) {
        agenda.filter { state.selectedDate in it.startDate..it.endDate }
    }
    val markersByDate = remember(agenda, state.visibleMonth) {
        buildMap {
            val monthStart = state.visibleMonth.atDay(1)
            val monthEnd = state.visibleMonth.atEndOfMonth()
            agenda.filterNot { it.completed }.sortedByDescending { it.priority }.forEach { row ->
                var day = maxOf(row.startDate, monthStart)
                val end = minOf(row.endDate, monthEnd)
                while (day <= end) {
                    val markers = get(day) ?: DayColorMarkers()
                    put(day, markers.copy(
                        examColor = markers.examColor ?: row.color.takeIf { row.exam },
                        revisionColor = markers.revisionColor ?: row.color.takeIf { row.revision },
                        eventColors = if (!row.exam && !row.revision && row.color !in markers.eventColors &&
                            markers.eventColors.size < 3) markers.eventColors + row.color else markers.eventColors,
                        winner = markers.winner ?: row.color
                    ))
                    day = day.plusDays(1)
                }
            }
        }
    }


    val civilToday = LocalDate.now(zone)
    val currentCivilMonth = YearMonth.from(civilToday)
    val showTodayJump = state.visibleMonth != currentCivilMonth || state.selectedDate != civilToday

    val monthList = rememberLazyListState()
    LaunchedEffect(tourCalendarStop) {
        if (tourCalendarStop) monthList.scrollToItem(0)
    }
    LazyColumn(
        state = monthList,
        contentPadding = PaddingValues(
            start = 10.dp,
            end = 10.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .consumeWindowInsets(contentPadding)
    ) {
        if (!state.hasCalendarPermission) {
            item(key = "calendar_perm", contentType = "perm") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .kairosGlassCard(cornerRadius = 18.dp, tintColor = colors.accent)
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link Phone & Google Calendar",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Syncs PC & Google Calendar colors automatically.",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    SpecularActionButton(
                        text = "Link",
                        icon = Icons.Rounded.Sync,
                        height = 38.dp,
                        cornerRadius = 999.dp,
                        fontSize = 12.sp,
                        onClick = onRequestCalendarPermission
                    )
                }
            }
        }

        // Swipeable Apple Translucent Month Grid with Color Ribbon Event Indicators (no boring dots!)
        item(key = "month_grid", contentType = "calendar_grid") {
            var swipeAccum by remember { mutableFloatStateOf(0f) }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .kairosGlassCard(cornerRadius = 24.dp)
                    .pointerInput(state.visibleMonth) {
                        detectHorizontalDragGestures(
                            onDragStart = { swipeAccum = 0f },
                            onDragEnd = {
                                if (swipeAccum < -72f) {
                                    monthNavDirection = 1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMonth(state.visibleMonth.plusMonths(1))
                                } else if (swipeAccum > 72f) {
                                    monthNavDirection = -1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectMonth(state.visibleMonth.minusMonths(1))
                                }
                                swipeAccum = 0f
                            },
                            onDragCancel = { swipeAccum = 0f }
                        ) { _, dragAmount ->
                            swipeAccum += dragAmount
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).kaiTourAnchor(KaiTourStop.CALENDAR)
                ) {
                    IconButton(onClick = {
                        monthNavDirection = -1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMonth(state.visibleMonth.minusMonths(1))
                    }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", tint = colors.textPrimary)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedContent(
                            targetState = state.visibleMonth,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInVertically { if (monthNavDirection >= 0) 12 else -12 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutVertically { if (monthNavDirection >= 0) -12 else 12 })
                            },
                            label = "monthTitleFlip"
                        ) { m ->
                            Text(
                                text = m.format(monthFormatter),
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        AnimatedVisibility(
                            visible = showTodayJump,
                            enter = scaleIn(spring(dampingRatio = 0.65f)) + fadeIn(),
                            exit = scaleOut() + fadeOut()
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.accentSoft)
                                    .border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        monthNavDirection = if (state.visibleMonth > currentCivilMonth) -1 else 1
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectMonth(currentCivilMonth)
                                        onSelectDate(civilToday)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Today", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    IconButton(onClick = {
                        monthNavDirection = 1
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMonth(state.visibleMonth.plusMonths(1))
                    }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", tint = colors.textPrimary)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                        Text(
                            text = d,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedContent(
                    targetState = state.visibleMonth,
                    transitionSpec = {
                        val enterDir = if (monthNavDirection >= 0) 1 else -1
                        (slideInHorizontally(tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)) { it / 5 * enterDir } +
                            fadeIn(tween(if (reducedMotion) 0 else 180))) togetherWith
                            (slideOutHorizontally(tween(if (reducedMotion) 0 else 160, easing = FastOutSlowInEasing)) { -it / 6 * enterDir } +
                                fadeOut(tween(if (reducedMotion) 0 else 120)))
                    },
                    label = "monthGridSlide"
                ) { month ->
                    val weekData = remember(month, agenda) {
                        val leadingBlanks = CalendarGridMath.mondayFirstLeadingBlanks(month)
                        val daysInMonth = month.lengthOfMonth()
                        val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                        val gridStart = month.atDay(1).minusDays(leadingBlanks.toLong())
                        val gridEnd = gridStart.plusDays((totalCells - 1).toLong())
                        val ribbonEvents = agenda.filterNot { it.completed }.map {
                            CalendarRibbonLayout.Event(it, it.key, it.startDate, it.endDate, it.priority, it.startMs)
                        }
                        (0 until totalCells step 7).map { rowStart ->
                            val weekStart = gridStart.plusDays(rowStart.toLong())
                            val weekEnd = weekStart.plusDays(6)
                            val ribbons = CalendarRibbonLayout.layout(
                                weekStart, ribbonEvents, 4, gridStart, gridEnd
                            )
                            val weekDates = (0 until 7).map { offset -> weekStart.plusDays(offset.toLong()) }
                            Triple(weekStart to weekEnd, weekDates, ribbons)
                        }
                    }
                    val weekLineColor = if (colors.isDark) Color.White.copy(alpha = 0.11f) else colors.border.copy(alpha = 0.45f)
                    val colLineColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.border.copy(alpha = 0.30f)
                    val ribbonBaseBg = if (colors.isDark) Color(0xFF131722) else colors.surface
                    Column(modifier = Modifier.fillMaxWidth()) {
                        weekData.forEach { (bounds, weekDates, ribbons) ->
                            val (weekStart, weekEnd) = bounds
                            val nonEmptyLanes = ribbons.lanes.filter { it.isNotEmpty() }
                            val hasOverflow = ribbons.overflowByColumn.any { it > 0 }
                            val minRowHeight = if (nonEmptyLanes.isEmpty() && !hasOverflow) 38.dp else 44.dp
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = minRowHeight)
                                    .drawBehind {
                                        val strokePx = 0.7.dp.toPx()
                                        val colW = size.width / 7f
                                        weekDates.forEachIndexed { colIdx, d ->
                                            val isSel = d == state.selectedDate
                                            val isTdy = d == civilToday
                                            if (isSel || isTdy) {
                                                drawRect(
                                                    color = colors.accent.copy(alpha = if (isSel) 0.09f else 0.05f),
                                                    topLeft = Offset(colIdx * colW, 0f),
                                                    size = Size(colW, size.height)
                                                )
                                            }
                                        }
                                        // Top horizontal divider cleanly separating header and every week row
                                        drawLine(
                                            color = weekLineColor,
                                            start = Offset(0f, 0f),
                                            end = Offset(size.width, 0f),
                                            strokeWidth = strokePx
                                        )
                                        // Crisp Google-Calendar-style vertical column dividers
                                        for (col in 1..6) {
                                            val x = col * colW
                                            drawLine(
                                                color = colLineColor,
                                                start = Offset(x, 0f),
                                                end = Offset(x, size.height),
                                                strokeWidth = strokePx
                                            )
                                        }
                                    }
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        weekDates.forEach { date ->
                                            val inCurrentMonth = YearMonth.from(date) == month
                                            val agg = state.dailyAggregates[date]
                                            val starTier = if (inCurrentMonth) (agg?.starTier ?: StarTier.NONE) else StarTier.NONE
                                            val markers = markersByDate[date] ?: DayColorMarkers()

                                            CalendarDayCell(
                                                dayNum = date.dayOfMonth,
                                                inCurrentMonth = inCurrentMonth,
                                                isSelected = date == state.selectedDate,
                                                isToday = date == civilToday,
                                                starTier = starTier,
                                                markers = markers,
                                                reducedMotion = reducedMotion,
                                                onClick = {
                                                    onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    if (!inCurrentMonth) {
                                                        monthNavDirection = if (date.isAfter(month.atDay(1))) 1 else -1
                                                        onSelectMonth(YearMonth.from(date))
                                                    }
                                                    onSelectDate(date)
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    nonEmptyLanes.forEach { lane ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(17.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (lane.isNotEmpty()) {
                                                Row(modifier = Modifier.fillMaxSize()) {
                                                    var cursor = 0
                                                    lane.forEach { segment ->
                                                        val entry = segment.event.value
                                                        if (segment.firstColumn > cursor) {
                                                            for (emptyCol in cursor until segment.firstColumn) {
                                                                val colDate = weekStart.plusDays(emptyCol.toLong())
                                                                Box(
                                                                    modifier = Modifier
                                                                        .weight(1f)
                                                                        .fillMaxHeight()
                                                                        .clickable {
                                                                            if (YearMonth.from(colDate) != month) onSelectMonth(YearMonth.from(colDate))
                                                                            onSelectDate(colDate)
                                                                        }
                                                                )
                                                            }
                                                        }
                                                        val continuesLeft = entry.startDate < weekStart
                                                        val continuesRight = entry.endDate > weekEnd
                                                        val startRadius = if (continuesLeft) 0.dp else 4.dp
                                                        val endRadius = if (continuesRight) 0.dp else 4.dp
                                                        val ribbonShape = RoundedCornerShape(
                                                            topStart = startRadius,
                                                            bottomStart = startRadius,
                                                            topEnd = endRadius,
                                                            bottomEnd = endRadius
                                                        )
                                                        val pillFill = entry.color
                                                            .copy(alpha = if (colors.isDark) 0.72f else 0.85f)
                                                            .compositeOver(ribbonBaseBg)
                                                        val targetDate = weekStart.plusDays(segment.firstColumn.toLong())
                                                        Box(
                                                            contentAlignment = Alignment.CenterStart,
                                                            modifier = Modifier
                                                                .weight((segment.lastColumn - segment.firstColumn + 1).toFloat())
                                                                .fillMaxHeight()
                                                                .padding(
                                                                    start = if (continuesLeft) 0.dp else 1.5.dp,
                                                                    end = if (continuesRight) 0.dp else 1.5.dp,
                                                                    top = 1.dp,
                                                                    bottom = 1.dp
                                                                )
                                                                .clip(ribbonShape)
                                                                .background(pillFill)
                                                                .clickable {
                                                                    if (YearMonth.from(targetDate) != month) onSelectMonth(YearMonth.from(targetDate))
                                                                    onSelectDate(targetDate)
                                                                }
                                                        ) {
                                                            Text(
                                                                text = entry.title,
                                                                color = Color(0xFFF6F8FC),
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                letterSpacing = (-0.2).sp,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                overflow = TextOverflow.Clip,
                                                                modifier = Modifier.padding(horizontal = 3.dp)
                                                            )
                                                        }
                                                        cursor = segment.lastColumn + 1
                                                    }
                                                    if (cursor < 7) {
                                                        for (emptyCol in cursor until 7) {
                                                            val colDate = weekStart.plusDays(emptyCol.toLong())
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .fillMaxHeight()
                                                                    .clickable {
                                                                        if (YearMonth.from(colDate) != month) onSelectMonth(YearMonth.from(colDate))
                                                                        onSelectDate(colDate)
                                                                    }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (ribbons.overflowByColumn.any { it > 0 }) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(14.dp)
                                        ) {
                                            ribbons.overflowByColumn.forEachIndexed { column, hidden ->
                                                val colDate = weekStart.plusDays(column.toLong())
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .clickable {
                                                            if (YearMonth.from(colDate) != month) onSelectMonth(YearMonth.from(colDate))
                                                            onSelectDate(colDate)
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (hidden > 0) {
                                                        Text(
                                                            text = "+$hidden",
                                                            color = colors.textSecondary,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Selected Day Summary Header
        item(key = "day_header", contentType = "header") {
            AnimatedContent(
                targetState = state.selectedDate,
                transitionSpec = {
                    (fadeIn(tween(200)) + slideInVertically { 10 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically { -10 })
                },
                label = "daySummarySlide"
            ) { date ->
                val dayAgg = state.dailyAggregates[date]
                val studied = dayAgg?.totalMinutes ?: 0L
                val tier = dayAgg?.starTier ?: StarTier.NONE
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (tier != StarTier.NONE) {
                            StudyStarBadge(tier = tier, size = 22.dp)
                        }
                        Column {
                            Text(
                                text = date.format(dayTitleFormatter),
                                color = colors.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val cutoffStr = "%02d:%02d".format(
                                Locale.US,
                                state.preferences.studyDayCutoffHour,
                                state.preferences.studyDayCutoffMinute
                            )
                            Text(
                                text = if (studied > 0L) {
                                    "Studied ${StudyDayCalculator.formatMinutesCompact(studied)} • Resets $cutoffStr"
                                } else {
                                    "No focus logged • Resets $cutoffStr"
                                },
                                color = if (studied > 0L) colors.accent else colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    SpecularActionButton(
                        text = "Event",
                        icon = Icons.Rounded.Add,
                        height = 36.dp,
                        cornerRadius = 999.dp,
                        fontSize = 12.sp,
                        onClick = {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            showAddEventDialog = true
                        }
                    )
                }
            }
        }

        item(key = "calendar_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable {
                            onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                            onOpenStudyPlan(state.selectedDate)
                        }
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = "Study plan for this day",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (state.writableCalendars.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            .clickable {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                showCalendarPriorities = true
                            }
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(
                            text = "Calendar priorities",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
        if (selectedAgenda.isEmpty()) {
            item(key = "agenda_empty") { Text("No events scheduled", color = colors.textSecondary, fontSize = 13.sp) }
        }
        items(selectedAgenda, key = AgendaEntry::key, contentType = { "agenda_row" }) { entry ->
            val row: @Composable () -> Unit = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(entry.time, modifier = Modifier.width(53.dp), color = colors.textSecondary, fontSize = 11.sp)
                    Box(Modifier.width(3.dp).height(29.dp).clip(CircleShape).background(entry.color))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, color = colors.textPrimary, fontSize = 13.sp,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(entry.detail, color = colors.textSecondary, fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (entry.revision && entry.onAction != null) {
                        SpringCheck(checked = entry.completed, accentColor = entry.color, onToggle = entry.onAction)
                    } else if (entry.onAction != null) {
                        TextButton(onClick = entry.onAction) {
                            Text(CalendarGridMath.priorityLabel(entry.priority), color = entry.color, fontSize = 11.sp)
                        }
                    }
                }
            }
            if (entry.onDelete != null) SwipeActionRow(onSwipeDelete = entry.onDelete) { row() } else row()
        }

        // Calm 7-Day Midnight-Safe Smooth Study Line Graph (2nd of max 2 graphs app-wide)
        item(key = "midnight_analytics", contentType = "analytics") {
            MidnightSafeSevenDayLineCard(
                state = state,
                onSelectDay = onSelectDate
            )
        }
    }

    if (showCalendarPriorities) {
        AlertDialog(
            onDismissRequest = { showCalendarPriorities = false },
            title = { Text("Calendars & exam sync") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                ) {
                    if (state.writableCalendars.isNotEmpty()) {
                        Text(
                            "Tap a calendar's priority to cycle, or tap ☆/★ to make it the default for exam dates.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                        val selectedExamCalId = if (state.writableCalendars.size == 1) {
                            state.writableCalendars.first().id
                        } else {
                            state.preferences.examCalendarId
                        }
                        state.writableCalendars.sortedWith(
                            compareByDescending<com.kairos.app.data.calendar.SystemCalendarAccount> { rank(it.id) }
                                .thenBy { it.displayName }.thenBy { it.priorityKey }
                        ).forEach { calendar ->
                            val priority = rank(calendar.id)
                            val isExamTarget = calendar.id == selectedExamCalId
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onSelectExamCalendar(calendar.id) }) {
                                    Text(if (isExamTarget) "★" else "☆", color = if (isExamTarget) colors.accent else colors.textSecondary, fontSize = 16.sp)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(calendar.displayName, fontSize = 13.sp)
                                    if (calendar.accountName.isNotBlank()) Text(calendar.accountName, fontSize = 11.sp, color = colors.textSecondary)
                                }
                                TextButton(onClick = { onSetCalendarPriority(calendar.priorityKey, priority % 3 + 1) }) {
                                    Text(CalendarGridMath.priorityLabel(priority), color = Color(calendar.color).takeIf { calendar.color != 0 }
                                        ?: colors.accent)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onPlaySfx(KairosSfxEvent.GENERAL_TAP)
                                onSyncAllExamsToCalendar()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add all exam dates to calendar") }
                    } else {
                        Text("No writable calendars found. Grant Calendar permission first.", color = colors.textSecondary, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCalendarPriorities = false }) { Text("Done") } }
        )
    }

    if (showAddEventDialog) {
        val writableCals = state.writableCalendars.filter { it.isWritable }
        var selectedCalId by remember(writableCals, state.preferences.examCalendarId) {
            mutableLongStateOf(
                writableCals.firstOrNull { it.id == state.preferences.examCalendarId }?.id
                    ?: writableCals.firstOrNull()?.id ?: -1L
            )
        }
        val defaultCal = writableCals.firstOrNull { it.id == selectedCalId } ?: writableCals.firstOrNull()
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var hourText by remember { mutableStateOf("18") }
        var priority by remember { mutableIntStateOf(state.preferences.calendarPriorityDefault) }
        var syncToOs by remember {
            mutableStateOf(state.preferences.calendarTwoWaySyncEnabled && defaultCal != null)
        }

        AlertDialog(
            containerColor = Kairos2Tokens.GraphiteElevated,
            onDismissRequest = { showAddEventDialog = false },
            title = { Text("Add Study Event (${state.selectedDate})", color = Kairos2Tokens.OffWhite) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hourText,
                        onValueChange = { hourText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = { Text("Start Hour (0–23)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GlideSelect(
                        options = listOf("Normal", "Important", "High"),
                        selectedIndex = (priority - 1).coerceIn(0, 2),
                        onSelect = { priority = it + 1 }
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Notes (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (defaultCal != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { syncToOs = !syncToOs }
                        ) {
                            androidx.compose.material3.Checkbox(checked = syncToOs, onCheckedChange = { syncToOs = it })
                            Text(
                                text = "Sync to ${defaultCal.displayName}",
                                color = Color(defaultCal.color),
                                fontSize = 11.sp
                            )
                        }
                        if (syncToOs && writableCals.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                writableCals.forEach { cal ->
                                    FilterChip(
                                        selected = cal.id == selectedCalId,
                                        onClick = { selectedCalId = cal.id },
                                        label = { Text(cal.displayName, maxLines = 1, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        val h = (hourText.toIntOrNull() ?: 18).coerceIn(0, 23)
                        val startMs = state.selectedDate.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
                        onAddLocalOrSyncedEvent(
                            title,
                            desc,
                            startMs,
                            startMs + 3600_000L,
                            priority,
                            if (syncToOs && defaultCal != null) defaultCal.id else null
                        )
                        showAddEventDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddEventDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CalendarDayCell(
    dayNum: Int,
    inCurrentMonth: Boolean,
    isSelected: Boolean,
    isToday: Boolean,
    starTier: StarTier,
    markers: DayColorMarkers,
    reducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    val highlightColor = markers.winner

    val cellScale by animateFloatAsState(
        targetValue = if (isSelected && !reducedMotion) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "dayPop"
    )
    val badgeBg by animateColorAsState(
        targetValue = when {
            isToday -> colors.accent
            isSelected -> colors.accentSoft
            else -> Color.Transparent
        },
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "dayBadgeBg"
    )
    val badgeBorder by animateColorAsState(
        targetValue = when {
            isSelected && isToday -> colors.onAccent.copy(alpha = 0.72f)
            isSelected -> colors.accent
            else -> Color.Transparent
        },
        animationSpec = tween(if (reducedMotion) 0 else 200),
        label = "dayBadgeBorder"
    )

    Box(
        modifier = modifier
            .height(26.dp)
            .clickable(onClick = onClick)
            .padding(top = 3.dp, bottom = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer {
                    scaleX = cellScale
                    scaleY = cellScale
                }
                .clip(CircleShape)
                .background(badgeBg)
                .border(
                    width = if (isSelected) 1.1.dp else 0.dp,
                    color = badgeBorder,
                    shape = CircleShape
                )
        ) {
            Text(
                text = dayNum.toString(),
                color = when {
                    isToday -> Color(0xFF0A0D14)
                    isSelected -> colors.accent
                    !inCurrentMonth -> colors.textSecondary.copy(alpha = 0.50f)
                    highlightColor != null -> highlightColor
                    else -> colors.textPrimary
                },
                fontSize = 11.5.sp,
                fontWeight = if (isToday || isSelected || markers.examColor != null) FontWeight.Bold else FontWeight.Medium
            )
        }

        if (starTier != StarTier.NONE) {
            StudyStarBadge(
                tier = starTier,
                size = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 3.dp)
            )
        }
    }
}

@Composable
private fun MidnightSafeSevenDayLineCard(
    state: KairosUiState,
    onSelectDay: (LocalDate) -> Unit
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val cutoff = state.preferences.studyDayCutoffHour
    val dayShortFormatter = remember { DateTimeFormatter.ofPattern("EEEEE") }

    val days = remember(state.todayLogicalDate) {
        (6 downTo 0).map { state.todayLogicalDate.minusDays(it.toLong()) }
    }
    val dailyGoalMin = state.preferences.dailyGoalMinutes.coerceAtLeast(30)
    val maxMinutes = remember(state.dailyAggregates, days, dailyGoalMin) {
        val peak = days.maxOf { state.dailyAggregates[it]?.totalMinutes ?: 0L }
        val rawPeak = maxOf(peak, dailyGoalMin.toLong(), 60L)
        val step = 60L
        ((rawPeak + step - 1) / step) * step
    }

    val reveal = remember { Animatable(0f) }
    LaunchedEffect(state.todayLogicalDate, state.weeklyStudyMinutes) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .kairosGlassCard(cornerRadius = 22.dp)
            .padding(16.dp)
    ) {
        Text(
            text = "7-Day Study Line (Midnight-Safe)",
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Resets at $cutoff:00 AM • Tap line to jump to a day",
            color = colors.textSecondary,
            fontSize = 11.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(118.dp)
                    .pointerInput(days) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            val idx = (frac * (days.size - 1)).roundToInt().coerceIn(0, days.lastIndex)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDay(days[idx])
                        }
                    }
                    .pointerInput(days) {
                        detectDragGestures { change, _ ->
                            val frac = (change.position.x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            val idx = (frac * (days.size - 1)).roundToInt().coerceIn(0, days.lastIndex)
                            if (days[idx] != state.selectedDate) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDay(days[idx])
                            }
                        }
                    }
                    .drawWithCache {
                        val padV = 10.dp.toPx()
                        val padH = 8.dp.toPx()
                        val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                        val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
                        val maxF = maxMinutes.toFloat().coerceAtLeast(1f)

                        val coords = days.mapIndexed { idx, day ->
                            val mins = state.dailyAggregates[day]?.totalMinutes ?: 0L
                            val x = padH + (idx.toFloat() / (days.size - 1).toFloat()) * plotW
                            val y = padV + plotH * (1f - (mins.toFloat() / maxF).coerceIn(0f, 1f))
                            Offset(x, y)
                        }

                        val linePath = Path()
                        val areaPath = Path()
                        buildSmoothMonotoneCurve(coords, linePath, areaPath, bottomY = padV + plotH)

                        val areaBrush = Brush.verticalGradient(
                            colors = listOf(colors.accent.copy(alpha = 0.24f), Color.Transparent),
                            startY = padV,
                            endY = padV + plotH
                        )
                        val goalY = padV + plotH * (1f - (dailyGoalMin.toFloat() / maxF).coerceIn(0f, 1f))
                        val dashGoal = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                        onDrawBehind {
                            for (step in 0..2) {
                                val gy = padV + plotH * step / 2f
                                drawLine(
                                    color = colors.border.copy(alpha = 0.34f),
                                    start = Offset(padH, gy),
                                    end = Offset(size.width - padH, gy),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            drawLine(
                                color = colors.emerald.copy(alpha = 0.55f),
                                start = Offset(padH, goalY),
                                end = Offset(size.width - padH, goalY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = dashGoal
                            )

                            clipRect(right = padH + plotW * reveal.value + 12.dp.toPx()) {
                                drawPath(path = areaPath, brush = areaBrush)
                                drawPath(
                                    path = linePath,
                                    color = colors.accent,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            coords.forEachIndexed { idx, pt ->
                                val day = days[idx]
                                val isSel = day == state.selectedDate
                                val mins = state.dailyAggregates[day]?.totalMinutes ?: 0L
                                drawCircle(
                                    color = when {
                                        isSel -> colors.gold
                                        mins > 0L -> colors.accent
                                        else -> colors.border
                                    },
                                    radius = if (isSel) 4.4.dp.toPx() else if (mins > 0L) 3.dp.toPx() else 2.2.dp.toPx(),
                                    center = pt
                                )
                            }
                        }
                    }
            )

            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .width(38.dp)
                    .height(112.dp)
                    .padding(vertical = 4.dp)
            ) {
                Text(StudyDayCalculator.formatMinutesCompact(maxMinutes), color = colors.textSecondary, fontSize = 10.sp)
                Text(StudyDayCalculator.formatMinutesCompact(maxMinutes / 2L), color = colors.textSecondary, fontSize = 10.sp)
                Text("0m", color = colors.textSecondary, fontSize = 10.sp)
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 38.dp, start = 4.dp)
        ) {
            days.forEach { day ->
                val isSel = day == state.selectedDate
                val lbl = if (day == state.todayLogicalDate) "Today" else day.format(dayShortFormatter)
                Text(
                    text = lbl,
                    color = if (isSel) colors.gold else colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                )
            }
        }

        // Midnight-safe 24h day strip
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated.copy(alpha = 0.65f))
            ) {
                state.selectedDayTimelineBlocks.forEach { block ->
                    val startX = (block.startOffsetMinutes / 1440f) * size.width
                    val widthPx = (((block.endOffsetMinutes - block.startOffsetMinutes) / 1440f) * size.width)
                        .coerceAtLeast(6f)
                    drawRoundRect(
                        color = colors.accent,
                        topLeft = Offset(startX, 0f),
                        size = Size(widthPx, size.height),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("$cutoff:00 AM", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("Midnight", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("$cutoff:00 AM", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}
