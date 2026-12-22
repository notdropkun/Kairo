package com.kairos.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class StarTier {
    NONE,
    SPARK,      // > 0 and < 60m
    ONE_STAR,   // 60m .. 149m (1h - 2.5h)
    TWO_STARS,  // 150m .. 299m (2.5h - 5h)
    GOLD_GLOW   // >= 300m (5h+)
}

data class ContinuousBlock(
    val logicalDate: LocalDate,
    val startOffsetMinutes: Int, // 0 = cutoff on logicalDate, up to 1440
    val endOffsetMinutes: Int,
    val activeMinutes: Int
)

object StudyDayCalculator {

    /**
     * Maps any epoch timestamp to its Logical Study Day with minute precision.
     * At exact cutoff (e.g. 04:00:00), belongs to current civil date; 03:59:59 belongs to previous date.
     * Safe across DST gaps/overlaps because comparison uses local wall time.
     */
    fun logicalDateFor(
        epochMs: Long,
        cutoffHour: Int = 4,
        zoneId: ZoneId = ZoneId.systemDefault(),
        cutoffMinute: Int = 0
    ): LocalDate {
        val safeHour = cutoffHour.coerceIn(0, 23)
        val safeMinute = cutoffMinute.coerceIn(0, 59)
        val zoned = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val localDate = zoned.toLocalDate()
        val cutoffTime = LocalTime.of(safeHour, safeMinute)
        return if (zoned.toLocalTime().isBefore(cutoffTime)) localDate.minusDays(1) else localDate
    }

    /**
     * Converts a raw session window into a continuous offset inside its Logical Study Day
     * so late-night blocks render unbroken across midnight.
     */
    fun toContinuousBlock(
        startedAtMs: Long,
        endedAtMs: Long,
        activeStudyMs: Long,
        cutoffHour: Int = 4,
        zoneId: ZoneId = ZoneId.systemDefault(),
        cutoffMinute: Int = 0
    ): ContinuousBlock {
        val safeHour = cutoffHour.coerceIn(0, 23)
        val safeMinute = cutoffMinute.coerceIn(0, 59)
        val logicalDay = logicalDateFor(startedAtMs, safeHour, zoneId, safeMinute)
        val dayStartMs = logicalDay.atTime(safeHour, safeMinute).atZone(zoneId).toInstant().toEpochMilli()
        val startMin = ((startedAtMs - dayStartMs) / 60_000L).toInt().coerceIn(0, 1440)
        val rawEndMin = ((endedAtMs - dayStartMs) / 60_000L).toInt()
        val endMin = rawEndMin.coerceIn(startMin.coerceAtMost(1440), 1440)
        return ContinuousBlock(
            logicalDate = logicalDay,
            startOffsetMinutes = startMin,
            endOffsetMinutes = endMin,
            activeMinutes = (activeStudyMs / 60_000L).toInt().coerceAtLeast(0)
        )
    }

    fun starTierForMinutes(totalMinutes: Long, dailyGoalMinutes: Int = 240): StarTier {
        if (totalMinutes <= 0L) return StarTier.NONE
        val scale = (dailyGoalMinutes.coerceAtLeast(60)) / 240f
        val oneStar = (60f * scale).toLong().coerceAtLeast(30L)
        val twoStars = (150f * scale).toLong().coerceAtLeast(90L)
        val goldGlow = (300f * scale).toLong().coerceAtLeast(180L)
        return when {
            totalMinutes >= goldGlow -> StarTier.GOLD_GLOW
            totalMinutes >= twoStars -> StarTier.TWO_STARS
            totalMinutes >= oneStar -> StarTier.ONE_STAR
            else -> StarTier.SPARK
        }
    }

    fun daysUntil(
        targetEpochMs: Long,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val target = Instant.ofEpochMilli(targetEpochMs).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(today, target)
    }

    fun formatDurationHms(millis: Long): String {
        val totalSec = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatMinutesCompact(minutes: Long): String {
        val safe = minutes.coerceAtLeast(0L)
        val h = safe / 60L
        val m = safe % 60L
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun parseBulkSyllabus(rawText: String): List<String> {
        val prefixRegex = Regex("""^\s*(?:[-*•]+|\d+[.)]|[a-zA-Z][.)])\s*""")
        return rawText.lineSequence()
            .map { line -> line.replace(prefixRegex, "").trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }
}
