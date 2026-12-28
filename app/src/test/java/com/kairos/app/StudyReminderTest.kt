package com.kairos.app

import com.kairos.app.notifications.nextStudyReminderAt
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.ZonedDateTime

class StudyReminderTest {
    @Test
    fun `chosen local time schedules today or tomorrow`() {
        val now = ZonedDateTime.parse("2026-12-27T17:59:00+05:30[Asia/Kolkata]")
        val chosenTime = LocalTime.of(18, 0)
        assertEquals(now.plusMinutes(1), nextStudyReminderAt(now, chosenTime))
        assertEquals(now.plusMinutes(1).plusDays(1), nextStudyReminderAt(now.plusMinutes(1), chosenTime))
    }

    @Test
    fun `daylight saving shift keeps the chosen local time on subsequent days`() {
        val before = ZonedDateTime.parse("2026-03-08T01:00:00-05:00[America/New_York]")
        val chosenTime = LocalTime.of(2, 30)
        val springForward = nextStudyReminderAt(before, chosenTime)
        assertEquals(LocalTime.of(3, 30), springForward.toLocalTime())
        assertEquals(chosenTime, nextStudyReminderAt(springForward, chosenTime).toLocalTime())
    }
}
