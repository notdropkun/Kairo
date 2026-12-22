package com.kairos.app.domain

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class ChapterReadiness(
    val chosenCount: Int,
    val completedCount: Int,
    val reviewEligibleCount: Int,
    val reviewedCount: Int,
    val confidence: Map<ConfidenceRating, Int>,
    val incomplete: List<SyllabusTopicEntity>,
    val due: List<RevisionBlockEntity>
) {
    val answeredCount: Int get() = confidence.values.sum()
}

object RevisionReadiness {
    fun defaultDays(rating: ConfidenceRating): Int = when (rating) {
        ConfidenceRating.ROUGH -> 1
        ConfidenceRating.OKAY -> 3
        ConfidenceRating.SOLID -> 7
    }

    fun dueTime(date: LocalDate, zone: ZoneId, cutoffHour: Int, cutoffMinute: Int): Long {
        val evening = LocalTime.of(18, 0)
        val cutoff = LocalTime.of(cutoffHour.coerceIn(0, 23), cutoffMinute.coerceIn(0, 59))
        val civilDate = if (evening < cutoff) date.plusDays(1) else date
        return civilDate.atTime(evening).atZone(zone).toInstant().toEpochMilli()
    }

    fun dueBlocks(
        revisions: List<RevisionBlockEntity>,
        logicalDate: LocalDate,
        zone: ZoneId,
        cutoffHour: Int,
        cutoffMinute: Int
    ): List<RevisionBlockEntity> = revisions.filter {
        !it.isDeleted && !it.isCompleted && it.scheduledAtMs > 0 &&
            StudyDayCalculator.logicalDateFor(it.scheduledAtMs, cutoffHour, zone, cutoffMinute) <= logicalDate
    }.sortedWith(compareBy<RevisionBlockEntity> { it.scheduledAtMs }.thenBy { it.id })

    fun forSubject(
        syllabus: List<SyllabusTopicEntity>,
        sessions: List<FocusSessionEntity>,
        revisions: List<RevisionBlockEntity>,
        logicalDate: LocalDate,
        zone: ZoneId,
        cutoffHour: Int,
        cutoffMinute: Int
    ): ChapterReadiness {
        val topics = syllabus.filterNot { it.isDeleted }
        val ids = topics.map { it.id }.toSet()
        val subjectRevisions = revisions.filter { !it.isDeleted && it.topicId in ids }
        val completed = topics.filter { it.status == TopicStatus.REVISED || it.status == TopicStatus.CONFIDENT }
        val completedIds = completed.map { it.id }.toSet()
        val eligibleIds = completedIds + subjectRevisions.map { it.topicId }
        val reviewedIds = subjectRevisions.filter { it.isCompleted }.map { it.topicId }.toSet()
        val latestRatings = sessions.asSequence()
            .filter { !it.isDeleted && it.topicId in ids && it.reflectionConfidence != null }
            .sortedWith(compareBy<FocusSessionEntity> { it.endedAtMs }.thenBy { it.id })
            .associate { it.topicId to it.reflectionConfidence }
        val ratings = topics.mapNotNull { latestRatings[it.id] ?: it.confidence }
        return ChapterReadiness(
            chosenCount = topics.size,
            completedCount = completed.size,
            reviewEligibleCount = eligibleIds.size,
            reviewedCount = reviewedIds.size,
            confidence = ratings.groupingBy { it }.eachCount(),
            incomplete = topics.filterNot { it.id in completedIds },
            due = dueBlocks(subjectRevisions, logicalDate, zone, cutoffHour, cutoffMinute).distinctBy { it.topicId }
        )
    }
}
