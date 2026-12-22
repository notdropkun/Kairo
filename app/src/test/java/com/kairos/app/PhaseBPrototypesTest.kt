package com.kairos.app

import com.kairos.app.ui.kairos2.ASCII_BRIGHTNESS_RAMP
import com.kairos.app.ui.kairos2.DailyAsciiArtGenerator
import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.kairos2.FocusRotaryMath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseBPrototypesTest {

    @Test
    fun `daily ascii art generates deterministic non-empty 84x32 grids for all 12 presets`() {
        val seen = mutableSetOf<DailyAsciiPreset>()
        for (day in 0L until 12L) {
            seen += DailyAsciiPreset.forDayOfYear(day)
        }
        assertEquals(12, seen.size)

        DailyAsciiPreset.entries.forEach { preset ->
            val a = DailyAsciiArtGenerator.generate(preset)
            val b = DailyAsciiArtGenerator.generate(preset)
            assertEquals(84, a.cols)
            assertEquals(32, a.rows)
            assertArrayEquals(a.chars, b.chars)
            assertTrue(a.chars.any { it != ' ' && ASCII_BRIGHTNESS_RAMP.contains(it) })
        }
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
