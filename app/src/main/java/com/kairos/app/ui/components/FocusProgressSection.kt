package com.kairos.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.domain.DailyFocusPoint
import com.kairos.app.domain.FocusAnalyticsSummary
import com.kairos.app.domain.FocusRangeOption
import com.kairos.app.domain.FocusRangeSummary
import com.kairos.app.domain.StarTier
import com.kairos.app.domain.StudyDayCalculator
import com.kairos.app.ui.bits.kairosGlassCard
import com.kairos.app.ui.theme.LocalKairosColors
import kotlin.math.roundToInt

/**
 * Minimalist Focus Progress section: ONE calm 7-Day smooth study line graph + compact Recent
 * Sessions & History timeline entry (keeps app to max 2 graphs total without clutter).
 */
fun LazyListScope.focusProgressItems(
    analytics: FocusAnalyticsSummary,
    dailyGoalMinutes: Int,
    cutoffHour: Int,
    historyCountBadge: Int,
    selectedRange: FocusRangeOption,
    onSelectRange: (FocusRangeOption) -> Unit,
    onOpenHistory: () -> Unit
) {
    val summary = analytics.byRange[FocusRangeOption.WEEK] ?: FocusRangeSummary(range = FocusRangeOption.WEEK)

    item(key = "progress_line_card", contentType = "progress_chart") {
        FocusProgressLineCard(
            analytics = analytics,
            summary = summary,
            dailyGoalMinutes = dailyGoalMinutes
        )
    }

    item(key = "recent_and_history_card", contentType = "recent_history") {
        RecentSessionsAndHistoryCard(
            analytics = analytics,
            historyCountBadge = historyCountBadge,
            cutoffHour = cutoffHour,
            onOpenHistory = onOpenHistory
        )
    }
}

@Composable
private fun FocusProgressLineCard(
    analytics: FocusAnalyticsSummary,
    summary: FocusRangeSummary,
    dailyGoalMinutes: Int
) {
    val colors = LocalKairosColors.current
    val haptic = LocalHapticFeedback.current
    val points = summary.days
    val todayPoint = points.lastOrNull()
    val todayMin = todayPoint?.totalMinutes ?: 0L

    var selectedIdx by remember(points.size) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }
    val inspected = points.getOrNull(selectedIdx)

    val reveal = remember { Animatable(0f) }
    LaunchedEffect(summary.totalMinutes) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .kairosGlassCard(cornerRadius = 22.dp)
            .padding(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "7-Day Study Line",
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (summary.totalMinutes > 0L) {
                        "Weekly total ${StudyDayCalculator.formatMinutesCompact(summary.totalMinutes)} • ${summary.goalHitDays}/7 goal days"
                    } else {
                        "Your last 7 logical days appear here cleanly"
                    },
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (todayPoint != null && todayPoint.starTier != StarTier.NONE) {
                StudyStarBadge(tier = todayPoint.starTier, size = 20.dp)
            }
        }

        val goalPct = ((todayMin.toFloat() / dailyGoalMinutes.coerceAtLeast(1).toFloat()) * 100f).roundToInt()
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            MetricTile(
                label = "Today",
                value = StudyDayCalculator.formatMinutesCompact(todayMin),
                caption = if (goalPct >= 100) "Goal hit" else "$goalPct% of goal",
                captionColor = if (goalPct >= 100) colors.emerald else colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Daily Avg",
                value = StudyDayCalculator.formatMinutesCompact(summary.avgMinutesPerDay),
                caption = "${summary.activeDays}/7 active",
                captionColor = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Streak",
                value = "${analytics.currentStreakDays}d",
                caption = "Best ${analytics.bestStreakDays}d",
                captionColor = if (analytics.currentStreakDays > 0) colors.gold else colors.textSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        if (inspected != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "${inspected.fullLabel} • ${StudyDayCalculator.formatMinutesCompact(inspected.totalMinutes)}",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (inspected.totalMinutes > 0L) {
                        "Normal ${StudyDayCalculator.formatMinutesCompact(inspected.normalMinutes)} · YT ${StudyDayCalculator.formatMinutesCompact(inspected.youtubeMinutes)}"
                    } else {
                        "Tap line to inspect"
                    },
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        SmoothFocusLineChart(
            points = points,
            selectedIndex = selectedIdx,
            dailyGoalMinutes = dailyGoalMinutes,
            revealProgressProvider = { reveal.value },
            onSelectIndex = { idx ->
                if (idx != selectedIdx) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedIdx = idx
                }
            }
        )
    }
}

@Composable
private fun SmoothFocusLineChart(
    points: List<DailyFocusPoint>,
    selectedIndex: Int,
    dailyGoalMinutes: Int,
    revealProgressProvider: () -> Float,
    onSelectIndex: (Int) -> Unit
) {
    val colors = LocalKairosColors.current
    if (points.isEmpty()) return

    val maxMinutes = remember(points, dailyGoalMinutes) {
        val peakData = points.maxOfOrNull { it.totalMinutes } ?: 0L
        val rawPeak = maxOf(peakData, dailyGoalMinutes.toLong(), 60L)
        val step = 60L
        ((rawPeak + step - 1) / step) * step
    }

    val a11ySummary = remember(points) {
        "7-day study trend line. Latest day ${points.last().fullLabel}: ${points.last().totalMinutes} minutes."
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = a11ySummary }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            onSelectIndex(indexForTouchX(offset.x, size.width, points.size))
                        }
                    }
                    .pointerInput(points.size) {
                        detectDragGestures { change, _ ->
                            onSelectIndex(indexForTouchX(change.position.x, size.width, points.size))
                        }
                    }
                    .drawWithCache {
                        val padV = 12.dp.toPx()
                        val padH = 10.dp.toPx()
                        val plotW = (size.width - padH * 2f).coerceAtLeast(1f)
                        val plotH = (size.height - padV * 2f).coerceAtLeast(1f)
                        val maxF = maxMinutes.toFloat().coerceAtLeast(1f)

                        fun xAt(i: Int): Float {
                            return if (points.size == 1) padH + plotW * 0.5f
                            else padH + (i.toFloat() / (points.size - 1).toFloat()) * plotW
                        }

                        fun yAt(minutes: Long): Float {
                            val frac = (minutes.toFloat() / maxF).coerceIn(0f, 1f)
                            return padV + plotH * (1f - frac)
                        }

                        val totalCoords = points.mapIndexed { i, p -> Offset(xAt(i), yAt(p.totalMinutes)) }
                        val linePath = Path()
                        val areaPath = Path()
                        buildSmoothMonotoneCurve(totalCoords, linePath, areaPath, bottomY = padV + plotH)

                        val areaBrush = Brush.verticalGradient(
                            colors = listOf(
                                colors.accent.copy(alpha = 0.24f),
                                colors.accent.copy(alpha = 0.03f),
                                Color.Transparent
                            ),
                            startY = padV,
                            endY = padV + plotH
                        )
                        val dashGoal = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        val goalY = yAt(dailyGoalMinutes.toLong())

                        onDrawBehind {
                            val progress = revealProgressProvider().coerceIn(0f, 1f)

                            for (step in 0..2) {
                                val gy = padV + (plotH * step / 2f)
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

                            totalCoords.getOrNull(selectedIndex)?.let { selCoord ->
                                drawLine(
                                    color = colors.accent.copy(alpha = 0.28f),
                                    start = Offset(selCoord.x, padV),
                                    end = Offset(selCoord.x, padV + plotH),
                                    strokeWidth = 1.2.dp.toPx()
                                )
                            }

                            clipRect(right = padH + plotW * progress + 12.dp.toPx()) {
                                drawPath(path = areaPath, brush = areaBrush)
                                drawPath(
                                    path = linePath,
                                    color = colors.accent,
                                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            totalCoords.forEachIndexed { idx, pt ->
                                val isSel = idx == selectedIndex
                                val hasStudy = points[idx].totalMinutes > 0L
                                if (isSel) {
                                    drawCircle(
                                        color = colors.accent.copy(alpha = 0.22f),
                                        radius = 8.dp.toPx(),
                                        center = pt
                                    )
                                }
                                drawCircle(
                                    color = if (isSel) Color.White else if (hasStudy) colors.accent else colors.border,
                                    radius = if (isSel) 4.4.dp.toPx() else if (hasStudy) 3.dp.toPx() else 2.2.dp.toPx(),
                                    center = pt
                                )
                                if (isSel) {
                                    drawCircle(
                                        color = colors.accent,
                                        radius = 4.4.dp.toPx(),
                                        center = pt,
                                        style = Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
            )

            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .width(38.dp)
                    .height(140.dp)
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
            points.forEachIndexed { idx, pt ->
                Text(
                    text = pt.axisLabel,
                    color = if (idx == selectedIndex) colors.accent else colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun RecentSessionsAndHistoryCard(
    analytics: FocusAnalyticsSummary,
    historyCountBadge: Int,
    cutoffHour: Int,
    onOpenHistory: () -> Unit
) {
    val colors = LocalKairosColors.current
    var showAllRecent by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .kairosGlassCard(cornerRadius = 22.dp)
            .padding(18.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Recent & Lectures",
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (analytics.recentSessions.size > 3) {
                Text(
                    text = if (showAllRecent) "Less" else "All ${analytics.recentSessions.size}",
                    color = colors.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showAllRecent = !showAllRecent }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (analytics.recentSessions.isEmpty()) {
            Text(
                text = "Completed blocks & lecture watch journeys appear here (day rolls at $cutoffHour:00 AM).",
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        } else {
            val visibleRows = if (showAllRecent) analytics.recentSessions else analytics.recentSessions.take(3)
            visibleRows.forEach { row ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (row.mode == FocusMode.YOUTUBE) Icons.Rounded.SmartDisplay else Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = if (row.mode == FocusMode.YOUTUBE) colors.gold else colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = row.subjectName,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(row.timeLabel, color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                    val durLabel = if (row.durationMs < 60_000L) {
                        "${(row.durationMs / 1000L).coerceAtLeast(0L)}s"
                    } else {
                        StudyDayCalculator.formatMinutesCompact(row.durationMinutes)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = durLabel,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                        row.confidence?.let { conf ->
                            val col = when (conf) {
                                ConfidenceRating.SOLID -> colors.emerald
                                ConfidenceRating.OKAY -> colors.accent
                                ConfidenceRating.ROUGH -> colors.gold
                            }
                            Text(
                                text = conf.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = col,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenHistory,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (historyCountBadge > 0) "Lecture Timeline & Stamps ($historyCountBadge)" else "Open Lecture Timeline",
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    caption: String,
    captionColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalKairosColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated.copy(alpha = 0.65f))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(label, color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = caption,
            color = captionColor,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun indexForTouchX(x: Float, widthPx: Int, count: Int): Int {
    if (count <= 1 || widthPx <= 0) return 0
    val frac = (x / widthPx.toFloat()).coerceIn(0f, 1f)
    return (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
}

fun buildSmoothMonotoneCurve(
    coords: List<Offset>,
    outLinePath: Path,
    outAreaPath: Path?,
    bottomY: Float
) {
    outLinePath.rewind()
    outAreaPath?.rewind()
    if (coords.isEmpty()) return

    outLinePath.moveTo(coords[0].x, coords[0].y)
    outAreaPath?.moveTo(coords[0].x, bottomY)
    outAreaPath?.lineTo(coords[0].x, coords[0].y)

    if (coords.size == 1) {
        outAreaPath?.lineTo(coords[0].x, bottomY)
        outAreaPath?.close()
        return
    }

    for (i in 0 until coords.lastIndex) {
        val p0 = coords[i]
        val p1 = coords[i + 1]
        val midX = (p0.x + p1.x) * 0.5f
        outLinePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
        outAreaPath?.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
    }

    outAreaPath?.lineTo(coords.last().x, bottomY)
    outAreaPath?.close()
}
