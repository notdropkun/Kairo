package com.kairos.app.ui.kairos2

import java.time.LocalDate

enum class DailyAsciiPreset(val displayName: String) {
    SATURN("Saturn"),
    EVENT_HORIZON("Event Horizon"),
    SPIRAL_GALAXY("Spiral Galaxy"),
    LUNAR_SURFACE("Lunar Surface"),
    ALPINE_RANGE("Alpine Range"),
    JELLYFISH("Jellyfish"),
    BUTTERFLY("Butterfly"),
    BONSAI("Bonsai"),
    RETRO_TERMINAL("Retro Terminal"),
    HOURGLASS("Hourglass"),
    LIGHTHOUSE("Lighthouse"),
    TOPOLOGY_TORUS("Topology Torus");

    companion object {
        fun forDayOfYear(epochDay: Long): DailyAsciiPreset {
            val idx = (((epochDay * 5L) % entries.size) + entries.size).toInt() % entries.size
            return entries[idx]
        }

        fun forDate(date: LocalDate = LocalDate.now()): DailyAsciiPreset =
            forDayOfYear(date.toEpochDay())
    }
}
