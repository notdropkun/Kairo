package com.kairos.app

import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.kairos2.DailyAsciiArtGenerator
import com.kairos.app.ui.kairos2.FocusRotaryMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseBPrototypesTest {

    @Test
    fun `saved scene identifiers still resolve to distinct printable ASCII drawings`() {
        val savedNames = listOf("SATURN", "SPIRAL_GALAXY", "LUNAR_SURFACE", "LIGHTHOUSE", "JELLYFISH")
        val scenes = savedNames.map(DailyAsciiPreset::valueOf)
        val grids = scenes.map(DailyAsciiArtGenerator::getCached)
        assertEquals(scenes.size, grids.map { it.chars.concatToString() }.toSet().size)
        grids.forEach { grid ->
            assertEquals(84 * 32, grid.chars.size)
            assertTrue(grid.chars.count { it != ' ' } > 100)
            assertTrue(grid.chars.all { it in ' '..'~' })
        }
    }

    @Test
    fun `daily ascii art rotates deterministically through all drawings`() {
        val presets = DailyAsciiPreset.entries
        assertEquals(12, presets.size)

        val seen = mutableSetOf<DailyAsciiPreset>()
        for (day in 0L until presets.size.toLong()) {
            seen += DailyAsciiPreset.forDayOfYear(day)
        }
        assertEquals(presets.size, seen.size)
        assertEquals(DailyAsciiPreset.forDayOfYear(42L), DailyAsciiPreset.forDayOfYear(42L))
        assertEquals(DailyAsciiPreset.forDayOfYear(0L), DailyAsciiPreset.forDayOfYear(presets.size.toLong()))
        assertEquals(DailyAsciiPreset.forDayOfYear(11L), DailyAsciiPreset.forDayOfYear(-1L))
        assertEquals(DailyAsciiPreset.TOPOLOGY_TORUS, DailyAsciiPreset.forDate(java.time.LocalDate.of(2026, 12, 28)))
    }

    @Test
    fun `focus rotary math unwraps wrap-around angles and maps 120 to 180 scale`() {
        // Crossing -175 -> +175 is -10 degrees counterclockwise, not +350
        assertEquals(-10f, FocusRotaryMath.unwrapDeltaDeg(175f, -175f), 0.01f)
        // Crossing +175 -> -175 is +10 degrees clockwise
        assertEquals(10f, FocusRotaryMath.unwrapDeltaDeg(-175f, 175f), 0.01f)

        // Retaining 120m when expanding to 3h (180m) maps to 2/3 arc
        assertEquals(1.0f, FocusRotaryMath.arcFractionForMinutes(120, 120), 0.001f)
        assertEquals(2f / 3f, FocusRotaryMath.arcFractionForMinutes(120, 180), 0.001f)
        assertEquals("00:00", FocusRotaryMath.formatDialTime(0))
        assertEquals("45:00", FocusRotaryMath.formatDialTime(45))
        assertEquals("2:00:00", FocusRotaryMath.formatDialTime(120))
        assertEquals("3:00:00", FocusRotaryMath.formatDialTime(180))
    }
}
