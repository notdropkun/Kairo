package com.kairos.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Pure week layout, shared between the month screen and launcher widget. */
object CalendarRibbonLayout {
    data class Event<T>(
        val value: T, val key: String, val start: LocalDate, val endInclusive: LocalDate,
        val priority: Int, val startMs: Long
    )
    data class Segment<T>(val event: Event<T>, val firstColumn: Int, val lastColumn: Int)
    data class Week<T>(val lanes: List<List<Segment<T>>>, val overflowByColumn: List<Int>)

    fun <T> layout(
        weekStart: LocalDate, events: List<Event<T>>, laneCount: Int,
        visibleStart: LocalDate = weekStart, visibleEnd: LocalDate = weekStart.plusDays(6)
    ): Week<T> {
        require(laneCount >= 1)
        val start = maxOf(weekStart, visibleStart)
        val end = minOf(weekStart.plusDays(6), visibleEnd)
        val lanes = List(laneCount) { mutableListOf<Segment<T>>() }
        val overflow = MutableList(7) { 0 }
        if (start > end) return Week(lanes, overflow)
        val sorted = events.filter { it.start <= it.endInclusive && it.start <= end && it.endInclusive >= start }
            .sortedWith(compareByDescending<Event<T>> { it.priority }
                .thenBy { it.start }.thenBy { it.startMs }.thenBy { it.key })
        for (event in sorted) {
            val first = ChronoUnit.DAYS.between(weekStart, maxOf(event.start, start)).toInt()
            val last = ChronoUnit.DAYS.between(weekStart, minOf(event.endInclusive, end)).toInt()
            val segment = Segment(event, first, last)
            val lane = lanes.firstOrNull { row ->
                row.none { it.firstColumn <= last && first <= it.lastColumn }
            }
            if (lane != null) lane.add(segment)
            else for (col in first..last) overflow[col]++
        }
        return Week(lanes.map { it.sortedBy { segment -> segment.firstColumn } }, overflow)
    }
}
