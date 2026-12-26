package com.kairos.app.domain

import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.data.preferences.KaiVoicePack
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class DueExamReminder(
    val examGroupId: String,
    val title: String,
    val nearestPaperName: String,
    val daysRemaining: Long,
    val examDate: LocalDate
)

data class GroupedExamReminderPlan(
    val date: LocalDate,
    val dueExams: List<DueExamReminder>,
    val dedupeKey: String,
    val title: String,
    val body: String
)

data class InactivityReminderDecision(
    val shouldNotify: Boolean,
    val episodeDateIso: String,
    val title: String,
    val body: String
)

/**
 * Spec §7 & §12:
 * - Adaptive Exam Reminders:
 *   - > 60 days remaining -> every 10 days (daysRemaining % 10 == 0)
 *   - 1..60 days remaining -> every 5 days (daysRemaining % 5 == 0, covering 61->60 boundary)
 *   - 0 days remaining -> final exam-day reminder
 *   - < 0 or all topics completed -> no post-exam / completed reminder
 *   - Grouped per civil day into ONE notification and deduplicated.
 * - Gentle 2-day Inactivity Reminder (replacement for removed Weak Topic Intelligence):
 *   - Fires once per episode after >= 2 consecutive civil days without opening Kairos.
 *   - Resets on foreground app open; calm/chill non-guilt copy.
 */
object ExamReminderCalculator {

    fun isExamDayDue(daysRemaining: Long): Boolean = when {
        daysRemaining < 0L -> false
        daysRemaining == 0L -> true
        daysRemaining <= 60L -> daysRemaining % 5L == 0L
        else -> daysRemaining % 10L == 0L
    }

    fun evaluateExamRemindersForDate(
        targetDate: LocalDate,
        examGroups: List<ExamGroupEntity>,
        papers: List<SubjectPaperEntity>,
        topicsByPaper: Map<String, List<SyllabusTopicEntity>>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        voicePack: KaiVoicePack = KaiVoicePack.CALM
    ): GroupedExamReminderPlan? {
        val activeGroups = examGroups.filter { !it.isDeleted && it.archivedAtMs == null }
        val papersByGroup = papers.filter { !it.isDeleted }.groupBy { it.examGroupId }

        val dueList = mutableListOf<DueExamReminder>()
        for (group in activeGroups) {
            val groupPapers = papersByGroup[group.id].orEmpty()
            // Nearest upcoming (today or future) paper that isn't 100% confident/completed
            val upcomingIncomplete = groupPapers
                .map { paper ->
                    val examDate = Instant.ofEpochMilli(paper.examDateTimeMs).atZone(zoneId).toLocalDate()
                    val days = ChronoUnit.DAYS.between(targetDate, examDate)
                    val topics = topicsByPaper[paper.id].orEmpty().filter { !it.isDeleted }
                    val allDone = topics.isNotEmpty() && topics.all { it.status == TopicStatus.CONFIDENT }
                    Triple(paper, examDate, days to allDone)
                }
                .filter { (_, _, pair) -> pair.first >= 0L && !pair.second }
                .minByOrNull { (_, _, pair) -> pair.first } ?: continue

            val (paper, examDate, pair) = upcomingIncomplete
            val daysRemaining = pair.first
            if (isExamDayDue(daysRemaining)) {
                dueList += DueExamReminder(
                    examGroupId = group.id,
                    title = group.title,
                    nearestPaperName = paper.name,
                    daysRemaining = daysRemaining,
                    examDate = examDate
                )
            }
        }

        if (dueList.isEmpty()) return null

        val sortedDue = dueList.sortedWith(compareBy<DueExamReminder> { it.daysRemaining }.thenBy { it.title })
        val dedupeKey = "${targetDate}_${sortedDue.joinToString("|") { "${it.examGroupId}:${it.daysRemaining}" }}"
        val isCocky = voicePack == KaiVoicePack.CHILL
        val title = if (sortedDue.size == 1) {
            val item = sortedDue.first()
            if (isCocky) {
                when {
                    item.daysRemaining == 0L -> "Kai: Showtime — ${item.title} is TODAY"
                    item.daysRemaining <= 3L -> "Kai: ${item.daysRemaining}d left. Panic later, study now."
                    else -> "Kai: ${item.title} in ${item.daysRemaining}d — still scrolling?"
                }
            } else {
                if (item.daysRemaining == 0L) "Exam day: ${item.title}" else "${item.title} in ${item.daysRemaining}d"
            }
        } else {
            if (isCocky) "Kai: ${sortedDue.size} exams closing in. Bold strategy." else "${sortedDue.size} upcoming exams"
        }
        val listSummary = sortedDue.joinToString(" • ") { item ->
            val whenText = if (item.daysRemaining == 0L) "Today" else "${item.daysRemaining}d"
            "${item.title} (${item.nearestPaperName}: $whenText)"
        }
        val body = if (isCocky) {
            val tag = listOf(
                "No amount of staring at memes converts into marks.",
                "Pick one chapter before I start charging rent.",
                "Your future self is taking notes on this decision."
            )[Math.floorMod(targetDate.dayOfYear, 3)]
            "$listSummary — $tag"
        } else {
            listSummary
        }

        return GroupedExamReminderPlan(
            date = targetDate,
            dueExams = sortedDue,
            dedupeKey = dedupeKey,
            title = title,
            body = body
        )
    }

    fun evaluateInactivityReminder(
        todayCivilDate: LocalDate,
        lastForegroundOpenDateIso: String,
        lastEpisodeDateIso: String,
        inactivityEnabled: Boolean,
        voicePack: KaiVoicePack
    ): InactivityReminderDecision {
        if (!inactivityEnabled || lastForegroundOpenDateIso.isBlank()) {
            return InactivityReminderDecision(false, "", "", "")
        }
        val lastOpen = runCatching { LocalDate.parse(lastForegroundOpenDateIso) }.getOrNull()
            ?: return InactivityReminderDecision(false, "", "", "")

        val daysAway = ChronoUnit.DAYS.between(lastOpen, todayCivilDate)
        if (daysAway < 2L) {
            return InactivityReminderDecision(false, "", "", "")
        }
        // Single episode until the user opens the app again (which clears lastEpisodeDateIso)
        if (lastEpisodeDateIso.isNotBlank()) {
            return InactivityReminderDecision(false, "", "", "")
        }

        val (title, body) = when (voicePack) {
            KaiVoicePack.CALM -> "Kai" to "It's been a couple days. Zero guilt — let's do one easy block today."
            KaiVoicePack.CHILL -> {
                val roasts = listOf(
                    "Oh, you're still alive?" to "$daysAway days off the grid. Those chapters aren't going to study themselves, champ.",
                    "Bold strategy, ignoring your syllabus." to "$daysAway days MIA. Even my titanium chassis is judging the procrastination.",
                    "Plot twist: exams didn't pause." to "$daysAway days away. Come back before future-you files a formal complaint.",
                    "I'm starting to think you broke up with your desk." to "$daysAway days silent. Drop in for 20 minutes — prove me wrong.",
                    "World record for longest '5-minute break'?" to "Day $daysAway of pretending the syllabus doesn't exist. Clock's waiting."
                )
                roasts[Math.floorMod(todayCivilDate.dayOfYear, roasts.size)]
            }
        }
        return InactivityReminderDecision(
            shouldNotify = true,
            episodeDateIso = todayCivilDate.toString(),
            title = title,
            body = body
        )
    }
}
