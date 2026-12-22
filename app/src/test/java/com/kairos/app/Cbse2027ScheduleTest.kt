package com.kairos.app

import com.kairos.app.domain.Cbse2027Schedule
import com.kairos.app.domain.Cbse12Stream
import com.kairos.app.domain.ExamTemplateId
import com.kairos.app.domain.ExamTemplatesCatalog
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class Cbse2027ScheduleTest {
    @Test fun completeUniqueOfficialMainSchedule() {
        val papers = Cbse2027Schedule.papers
        assertEquals(83, papers.count { it.classNumber == 10 })
        assertEquals(121, papers.count { it.classNumber == 12 })
        assertEquals(papers.size, papers.map { it.classNumber to it.code }.distinct().size)
        assertTrue(papers.all { it.code.matches(Regex("[0-9]{3}")) && it.date.year == 2027 })
        assertNull(Cbse2027Schedule.find(ExamTemplateId.JEE_MAIN, "042"))
    }
    @Test fun subjectSpecificCountdowns() {
        val today = LocalDate.of(2026, 12, 19)
        val codes = mapOf("042" to 59L, "043" to 70L, "301" to 76L, "041" to 80L, "044" to 96L)
        codes.forEach { (code, days) ->
            val paper = requireNotNull(Cbse2027Schedule.find(ExamTemplateId.CBSE_CLASS_12, code))
            assertEquals(days, ChronoUnit.DAYS.between(today, paper.date))
        }
        assertEquals(LocalDate.of(2027, 2, 17), Cbse2027Schedule.find(ExamTemplateId.CBSE_CLASS_10, "041")?.date)
    }
    @Test fun streamIsSortingNotRestrictionAndSyllabusIsPreserved() {
        val xii = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.CBSE_CLASS_12 }
        val x = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.CBSE_CLASS_10 }
        listOf(Cbse12Stream.SCIENCE, Cbse12Stream.COMMERCE, Cbse12Stream.HUMANITIES).forEach { stream ->
            val subjects = xii.selectableSubjects(stream)
            assertEquals(121, subjects.size)
            assertTrue(subjects.first { it.subjectCode == "042" }.chapters.isNotEmpty())
            assertTrue(subjects.any { it.subjectCode == "048" })
        }
        assertEquals(83, x.selectableSubjects(Cbse12Stream.SCIENCE).size)
    }
}
