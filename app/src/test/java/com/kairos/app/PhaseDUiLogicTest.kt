package com.kairos.app

import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.local.SyllabusTopicEntity
import com.kairos.app.data.local.TopicStatus
import com.kairos.app.domain.HistoryLectureItem
import com.kairos.app.ui.kairos2.FocusRotaryMath
import com.kairos.app.ui.kairos2.Kairos2Tokens
import com.kairos.app.ui.screens.CalendarGridMath
import com.kairos.app.ui.screens.ChronographNaming
import com.kairos.app.ui.screens.ExamFolderAppearance
import com.kairos.app.ui.screens.ExamFolderMath
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class PhaseDUiLogicTest {

    @Test
    fun calendarGridMath_mondayFirstAndPriorityColors() {
        // March 2027 starts on Monday -> 0 leading blanks
        assertEquals(0, CalendarGridMath.mondayFirstLeadingBlanks(YearMonth.of(2027, 3)))
        // February 2026 starts on Sunday -> 6 leading blanks in Monday-first layout
        assertEquals(6, CalendarGridMath.mondayFirstLeadingBlanks(YearMonth.of(2026, 2)))

        assertEquals(Kairos2Tokens.SubtleSlate, CalendarGridMath.priorityColor(1))
        assertEquals(Kairos2Tokens.Sapphire, CalendarGridMath.priorityColor(2))
        assertEquals(Kairos2Tokens.Amethyst, CalendarGridMath.priorityColor(3))
        assertEquals(3, CalendarGridMath.highestPriority(listOf(1, 3, 2)))
        assertEquals(0, CalendarGridMath.highestPriority(emptyList()))
    }

    @Test
    fun examFolderMath_handlesTodayNoDateEndedAndFuture() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 18)

        assertEquals("No date", ExamFolderMath.countdownBadge(listOf(0L, -1L), today, zone))

        val yesterdayMs = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("Ended", ExamFolderMath.countdownBadge(listOf(yesterdayMs), today, zone))

        val todayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val futureMs = today.plusDays(12).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("Today", ExamFolderMath.countdownBadge(listOf(yesterdayMs, todayMs, futureMs), today, zone))

        val farMs = today.plusDays(30).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals("12d left", ExamFolderMath.countdownBadge(listOf(farMs, futureMs), today, zone))
    }

    @Test
    fun examFolderAppearance_distinguishesSubjectsAcrossExamFolders() {
        val physics = SubjectPaperEntity(id = "phy", examGroupId = "jee", name = "Physics", examDateTimeMs = 0)
        val maths = physics.copy(id = "math", name = "Mathematics")
        val sameMaths = maths.copy(id = "school-math", examGroupId = "school", name = " Maths (School) ")
        val customPapers = (1..28).map { index ->
            physics.copy(id = "custom-$index", name = "Custom subject $index", createdAtMs = index.toLong())
        }
        val papers = listOf(physics, maths, sameMaths) + customPapers

        val colors = ExamFolderAppearance.colorsByPaper(papers)

        assertEquals(colors.getValue(maths.id), colors.getValue(sameMaths.id))
        assertEquals(papers.size - 1, colors.values.toSet().size)
        assertEquals(colors, ExamFolderAppearance.colorsByPaper(papers.reversed()))
        val extended = ExamFolderAppearance.colorsByPaper(papers + customPapers.last().copy(
            id = "later", name = "Another subject", createdAtMs = 29
        ))
        assertEquals(colors, extended - "later")
    }

    @Test
    fun examFolderAppearance_numbersVisibleChaptersInSyllabusOrder() {
        val first = SyllabusTopicEntity(id = "first", subjectPaperId = "physics", title = "Vectors", orderIndex = 3, createdAtMs = 1)
        val second = first.copy(id = "second", title = "Optics", createdAtMs = 2, status = TopicStatus.REVISED)
        val third = first.copy(id = "third", title = "Waves", orderIndex = 8)
        val deleted = first.copy(id = "deleted", orderIndex = 0, isDeleted = true)

        val chapters = ExamFolderAppearance.numberedChapters(listOf(third, deleted, second, first))

        assertEquals(listOf(first, second, third), chapters.map { it.topic })
        assertEquals(listOf("Chapter 01", "Chapter 02", "Chapter 03"), chapters.map { it.label })
        assertEquals("Chapter 01", ExamFolderAppearance.numberedChapters(listOf(third.copy(subjectPaperId = "maths"))).single().label)

        val numbered = listOf(first.copy(title = "Unit 16: Optics"), second.copy(title = "Chapter 1 - Wave Motion"), third)
        val mixed = ExamFolderAppearance.numberedChapters(numbered)
        assertEquals(listOf("Unit 16", "Chapter 01", "Chapter 02"), mixed.map { it.label })
        assertEquals(listOf("Optics", "Wave Motion", "Waves"), mixed.map { it.title })
        assertEquals(numbered, mixed.map { it.topic })
    }

    @Test
    fun chronographNaming_usesSubjectOnlyAndMixedSession() {
        assertEquals("Physics Session 01", ChronographNaming.formatSessionTitle("Physics", emptyList(), 1))
        assertEquals("Study Session 02", ChronographNaming.formatSessionTitle("General Study", emptyList(), 2))

        val mixedLectures = listOf(
            HistoryLectureItem(
                id = "1",
                lectureKey = "k1",
                title = "Electrostatics",
                channelName = "Ch1",
                subjectName = "Physics",
                watchedMs = 1000L,
                durationMs = 2000L,
                lastPositionMs = 1000L,
                startedAtMs = 100L,
                endedAtMs = 1100L,
                thumbnailPath = "",
                stamps = emptyList()
            ),
            HistoryLectureItem(
                id = "2",
                lectureKey = "k2",
                title = "Polymers",
                channelName = "Ch2",
                subjectName = "Chemistry",
                watchedMs = 1000L,
                durationMs = 2000L,
                lastPositionMs = 1000L,
                startedAtMs = 1200L,
                endedAtMs = 2200L,
                thumbnailPath = "",
                stamps = emptyList()
            )
        )
        assertEquals("Mixed Session 01", ChronographNaming.formatSessionTitle("Physics", mixedLectures, 1))
    }

    @Test
    fun focusRotaryMath_zeroAnd3HourScaleBounds() {
        assertEquals(0, FocusRotaryMath.minutesForArcFraction(0f, 120))
        assertEquals(180, FocusRotaryMath.minutesForArcFraction(1f, 180))
        assertEquals("1:30:00", FocusRotaryMath.formatDialTime(90))
        assertEquals("25:00", FocusRotaryMath.formatDialTime(25))
    }
}
