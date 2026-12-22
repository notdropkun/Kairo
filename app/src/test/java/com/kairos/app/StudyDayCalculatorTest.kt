package com.kairos.app

import com.kairos.app.domain.StarTier
import com.kairos.app.domain.StudyDayCalculator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class StudyDayCalculatorTest {

    @Test
    fun `late night study before 4am cutoff stays on previous logical day`() {
        val zone = ZoneOffset.UTC
        val elevenPm = LocalDateTime.of(2026, 12, 9, 23, 0).atZone(zone).toInstant().toEpochMilli()
        val oneThirtyAm = LocalDateTime.of(2026, 12, 10, 1, 30).atZone(zone).toInstant().toEpochMilli()

        val dayA = StudyDayCalculator.logicalDateFor(elevenPm, cutoffHour = 4, zoneId = zone)
        val dayB = StudyDayCalculator.logicalDateFor(oneThirtyAm, cutoffHour = 4, zoneId = zone)

        assertEquals(LocalDate.of(2026, 12, 9), dayA)
        assertEquals(LocalDate.of(2026, 12, 9), dayB)
    }

    @Test
    fun `continuous block across midnight renders unbroken`() {
        val zone = ZoneOffset.UTC
        val startMs = LocalDateTime.of(2026, 12, 9, 23, 0).atZone(zone).toInstant().toEpochMilli()
        val endMs = LocalDateTime.of(2026, 12, 10, 1, 30).atZone(zone).toInstant().toEpochMilli()

        val block = StudyDayCalculator.toContinuousBlock(
            startedAtMs = startMs,
            endedAtMs = endMs,
            activeStudyMs = 150 * 60_000L,
            cutoffHour = 4,
            zoneId = zone
        )

        assertEquals(LocalDate.of(2026, 12, 9), block.logicalDate)
        // 4:00 AM -> 11:00 PM is 19 hours = 1140 minutes; + 2.5h = 1290 minutes
        assertEquals(1140, block.startOffsetMinutes)
        assertEquals(1290, block.endOffsetMinutes)
        assertEquals(150, block.activeMinutes)
    }

    @Test
    fun `star tiers scale cleanly with study minutes`() {
        assertEquals(StarTier.NONE, StudyDayCalculator.starTierForMinutes(0))
        assertEquals(StarTier.SPARK, StudyDayCalculator.starTierForMinutes(30))
        assertEquals(StarTier.ONE_STAR, StudyDayCalculator.starTierForMinutes(75))
        assertEquals(StarTier.TWO_STARS, StudyDayCalculator.starTierForMinutes(180))
        assertEquals(StarTier.GOLD_GLOW, StudyDayCalculator.starTierForMinutes(320))
    }

    @Test
    fun `bulk syllabus parser strips numbering and bullets`() {
        val raw = """
            1. Kinematics
            - Newton's Laws
            • Work, Energy & Power
            * Rotational Motion
            1. Kinematics
            
        """.trimIndent()

        val parsed = StudyDayCalculator.parseBulkSyllabus(raw)
        assertEquals(
            listOf("Kinematics", "Newton's Laws", "Work, Energy & Power", "Rotational Motion"),
            parsed
        )
    }

    @Test
    fun `duration formatting uses clean hms and compact strings`() {
        assertEquals("45:00", StudyDayCalculator.formatDurationHms(45 * 60_000L))
        assertEquals("1:05:09", StudyDayCalculator.formatDurationHms((3600 + 300 + 9) * 1000L))
        assertEquals("2h 15m", StudyDayCalculator.formatMinutesCompact(135))
        assertEquals("40m", StudyDayCalculator.formatMinutesCompact(40))
    }
}
