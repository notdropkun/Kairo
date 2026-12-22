package com.kairos.app

import com.kairos.app.domain.CalendarRibbonLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalendarRibbonLayoutTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private fun event(key: String, first: Int, last: Int, priority: Int = 1) =
        CalendarRibbonLayout.Event(key, key, monday.plusDays(first.toLong()),
            monday.plusDays(last.toLong()), priority, 0L)

    @Test fun clipsAcrossWeekBoundaryWithoutBreakingRibbon() {
        val result = CalendarRibbonLayout.layout(monday, listOf(event("vacation", 4, 10)), 2)
        val segment = result.lanes[0].single()
        assertEquals(4, segment.firstColumn)
        assertEquals(6, segment.lastColumn)
        val next = CalendarRibbonLayout.layout(monday.plusDays(7), listOf(event("vacation", 4, 10)), 2)
        assertEquals(0, next.lanes[0].single().firstColumn)
        assertEquals(3, next.lanes[0].single().lastColumn)
    }

    @Test fun highestPriorityGetsFirstLaneAndOverflowIsPerDay() {
        val events = listOf(event("low", 1, 3), event("high", 1, 2, 3), event("mid", 2, 4, 2))
        val result = CalendarRibbonLayout.layout(monday, events, 2)
        assertEquals("high", result.lanes[0].single().event.key)
        assertEquals("mid", result.lanes[1].single().event.key)
        assertEquals(listOf(0, 1, 1, 1, 0, 0, 0), result.overflowByColumn)
        assertEquals(result, CalendarRibbonLayout.layout(monday, events.reversed(), 2))
    }

    @Test fun clipsToVisibleMonthAndReusesLaneForDisjointEvents() {
        val result = CalendarRibbonLayout.layout(monday,
            listOf(event("previous", -2, 2), event("later", 4, 8)), 1,
            monday.plusDays(1), monday.plusDays(5))
        assertEquals(listOf(1 to 2, 4 to 5), result.lanes[0].map { it.firstColumn to it.lastColumn })
    }
}
