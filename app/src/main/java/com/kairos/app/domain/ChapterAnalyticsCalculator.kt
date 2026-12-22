package com.kairos.app.domain

import com.kairos.app.data.local.MockTestAttemptEntity
import com.kairos.app.data.local.QuestionPracticeLogEntity

data class ChapterPracticeSummary(
    val totalCorrect: Int,
    val totalIncorrect: Int,
    val totalSkipped: Int,
    val attempted: Int,
    val accuracyFraction: Double?, // null when attempted == 0 (never divide by zero)
    val logCount: Int
)

data class MockAttemptComputed(
    val attempt: MockTestAttemptEntity,
    val percentageScore: Double?, // null when maxMarks <= 0
    val accuracyFraction: Double? // null when correct/incorrect absent or attempted == 0
)

data class ChapterMockSummary(
    val attempts: List<MockAttemptComputed>,
    val latestPercentage: Double?,
    val bestPercentage: Double?,
    val averagePercentage: Double?
)

/**
 * Spec §12: Pure validated math for Chapter Library Question Practice Logger and Mock Test Analysis.
 * Keeps marks and question-accuracy strictly separate; handles zero denominators cleanly with null.
 */
object ChapterAnalyticsCalculator {

    fun validatePracticeLog(
        correctCount: Int,
        incorrectCount: Int,
        skippedCount: Int
    ): Triple<Int, Int, Int> {
        require(correctCount >= 0) { "correctCount must be >= 0" }
        require(incorrectCount >= 0) { "incorrectCount must be >= 0" }
        require(skippedCount >= 0) { "skippedCount must be >= 0" }
        return Triple(correctCount, incorrectCount, skippedCount)
    }

    fun computeAccuracy(correct: Int, incorrect: Int): Double? {
        if (correct < 0 || incorrect < 0) return null
        val attempted = correct + incorrect
        return if (attempted > 0) correct.toDouble() / attempted.toDouble() else null
    }

    fun summarizePracticeLogs(logs: List<QuestionPracticeLogEntity>): ChapterPracticeSummary {
        val active = logs.filter { !it.isDeleted }
        val correct = active.sumOf { it.correctCount.coerceAtLeast(0) }
        val incorrect = active.sumOf { it.incorrectCount.coerceAtLeast(0) }
        val skipped = active.sumOf { it.skippedCount.coerceAtLeast(0) }
        val attempted = correct + incorrect
        return ChapterPracticeSummary(
            totalCorrect = correct,
            totalIncorrect = incorrect,
            totalSkipped = skipped,
            attempted = attempted,
            accuracyFraction = computeAccuracy(correct, incorrect),
            logCount = active.size
        )
    }

    fun computeMockAttempt(attempt: MockTestAttemptEntity): MockAttemptComputed {
        val pct = if (attempt.maxMarks > 0.0) {
            (attempt.obtainedMarks / attempt.maxMarks) * 100.0
        } else null
        val acc = if (attempt.correctCount != null && attempt.incorrectCount != null) {
            computeAccuracy(attempt.correctCount, attempt.incorrectCount)
        } else null
        return MockAttemptComputed(
            attempt = attempt,
            percentageScore = pct,
            accuracyFraction = acc
        )
    }

    fun summarizeMocks(attempts: List<MockTestAttemptEntity>): ChapterMockSummary {
        val active = attempts
            .filter { !it.isDeleted }
            .sortedWith(compareBy<MockTestAttemptEntity> { it.testDateIso }.thenBy { it.createdAtMs })
        val computed = active.map { computeMockAttempt(it) }
        val validPercentages = computed.mapNotNull { it.percentageScore }
        return ChapterMockSummary(
            attempts = computed,
            latestPercentage = validPercentages.lastOrNull(),
            bestPercentage = validPercentages.maxOrNull(),
            averagePercentage = if (validPercentages.isNotEmpty()) validPercentages.average() else null
        )
    }
}
