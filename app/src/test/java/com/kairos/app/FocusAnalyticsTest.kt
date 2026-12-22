package com.kairos.app

import com.kairos.app.data.local.ConfidenceRating
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.LectureNoteEntity
import com.kairos.app.data.local.LectureSegmentEntity
import com.kairos.app.domain.Cbse12Stream
import com.kairos.app.domain.ExamAiImporterParser
import com.kairos.app.domain.ExamTemplateId
import com.kairos.app.domain.ExamTemplatesCatalog
import com.kairos.app.domain.FocusAnalyticsCalculator
import com.kairos.app.domain.FocusRangeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class FocusAnalyticsTest {

    @Test
    fun `7-day summary aggregates normal and youtube modes cleanly across cutoff`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 10)

        // Late-night study at 1:00 AM Dec 10 belongs to Dec 9 under 4 AM cutoff
        val lateNightDec9 = LocalDateTime.of(2026, 12, 10, 1, 0).atZone(zone).toInstant().toEpochMilli()
        val morningDec10 = LocalDateTime.of(2026, 12, 10, 10, 0).atZone(zone).toInstant().toEpochMilli()

        val sessions = listOf(
            FocusSessionEntity(
                id = "s1",
                mode = FocusMode.NORMAL,
                logicalDateIso = "2026-12-09",
                startedAtMs = lateNightDec9,
                endedAtMs = lateNightDec9 + 60 * 60_000L,
                activeStudyMs = 60 * 60_000L,
                reflectionConfidence = ConfidenceRating.SOLID
            ),
            FocusSessionEntity(
                id = "s2",
                mode = FocusMode.YOUTUBE,
                logicalDateIso = "2026-12-10",
                startedAtMs = morningDec10,
                endedAtMs = morningDec10 + 45 * 60_000L,
                activeStudyMs = 45 * 60_000L,
                reflectionConfidence = ConfidenceRating.OKAY
            )
        )

        val summary = FocusAnalyticsCalculator.compute(
            sessions = sessions,
            subjectPapers = emptyList(),
            todayLogicalDate = today,
            cutoffHour = 4,
            dailyGoalMinutes = 60,
            zoneId = zone
        )

        val week = summary.byRange.getValue(FocusRangeOption.WEEK)
        assertEquals(7, week.days.size)
        assertEquals(105L, week.totalMinutes)
        assertEquals(60L, week.normalMinutes)
        assertEquals(45L, week.youtubeMinutes)
        assertEquals(2, week.activeDays)
        assertEquals(2, summary.currentStreakDays)
        assertEquals(1, week.confidence.solid)
        assertEquals(1, week.confidence.okay)
        assertEquals(60L, week.days[5].normalMinutes) // Dec 9 slot
        assertEquals(45L, week.days[6].youtubeMinutes) // Dec 10 (Today) slot
    }

    @Test
    fun `history bundle connects multi-lecture journey and saved timestamps cleanly`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 10)
        val t0 = LocalDateTime.of(2026, 12, 10, 18, 0).atZone(zone).toInstant().toEpochMilli()

        val sessions = listOf(
            FocusSessionEntity(
                id = "sess_1",
                mode = FocusMode.YOUTUBE,
                logicalDateIso = "2026-12-10",
                startedAtMs = t0,
                endedAtMs = t0 + 40 * 60_000L,
                activeStudyMs = 40 * 60_000L
            )
        )

        val segments = listOf(
            LectureSegmentEntity(
                id = "seg_a",
                focusSessionId = "sess_1",
                lectureKey = "electrostatics|physics wallah",
                title = "Electrostatics L1",
                channelName = "Physics Wallah",
                durationMs = 3600_000L,
                startedAtMs = t0,
                endedAtMs = t0 + 15 * 60_000L,
                watchedMs = 15 * 60_000L,
                lastPositionMs = 900_000L
            ),
            LectureSegmentEntity(
                id = "seg_b",
                focusSessionId = "sess_1",
                lectureKey = "gauss law|physics galaxy",
                title = "Gauss Law Deep Dive",
                channelName = "Physics Galaxy",
                durationMs = 2400_000L,
                startedAtMs = t0 + 16 * 60_000L,
                endedAtMs = t0 + 40 * 60_000L,
                watchedMs = 24 * 60_000L,
                lastPositionMs = 1440_000L
            )
        )

        val notes = listOf(
            LectureNoteEntity(
                id = "note_1",
                lectureKey = "electrostatics|physics wallah",
                lectureTitle = "Electrostatics L1",
                channelName = "Physics Wallah",
                timestampMs = 720_000L,
                noteText = "Flux integral shortcut",
                createdAtMs = t0 + 12 * 60_000L
            ),
            LectureNoteEntity(
                id = "note_orphan",
                lectureKey = "matrices|3b1b",
                lectureTitle = "Essence of Linear Algebra",
                channelName = "3Blue1Brown",
                timestampMs = 300_000L,
                noteText = "Determinant area scaling",
                createdAtMs = t0 + 45 * 60_000L
            )
        )

        val bundle = FocusAnalyticsCalculator.buildHistoryBundle(
            sessions = sessions,
            segments = segments,
            notes = notes,
            subjectPapers = emptyList(),
            cutoffHour = 4,
            todayLogicalDate = today,
            thumbnailPathResolver = { "" },
            zoneId = zone
        )

        assertEquals(2, bundle.timeline.size)
        val mainSession = bundle.timeline.first { !it.isSyntheticNoteGroup }
        assertEquals(2, mainSession.lectures.size)
        assertEquals("Electrostatics L1", mainSession.lectures[0].title)
        assertEquals(1, mainSession.lectures[0].stamps.size)
        assertEquals(0.2f, mainSession.lectures[0].stamps[0].fractionOfVideo ?: -1f, 0.01f)
        assertEquals("Gauss Law Deep Dive", mainSession.lectures[1].title)

        // Orphan note preserved so no saved timestamp is ever lost
        assertTrue(bundle.timeline.any { it.isSyntheticNoteGroup && it.lectures.first().stamps.first().noteText == "Determinant area scaling" })
        assertEquals(3, bundle.deckCards.size)
        assertEquals(2, bundle.totalStampsCount)
    }

    @Test
    fun `official exam templates cover NEET JEE CBSE 10 and CBSE 12 with subjects and chapters`() {
        val ids = ExamTemplatesCatalog.all.map { it.id }.toSet()
        assertEquals(
            setOf(
                ExamTemplateId.NEET_UG,
                ExamTemplateId.JEE_MAIN,
                ExamTemplateId.CBSE_CLASS_10,
                ExamTemplateId.CBSE_CLASS_12
            ),
            ids
        )

        ExamTemplatesCatalog.all.forEach { tmpl ->
            assertTrue(tmpl.updatedRoutine.isNotBlank())
            assertTrue(tmpl.subjects.isNotEmpty())
            tmpl.subjects.forEach { subj ->
                assertTrue("${tmpl.id} -> ${subj.name} empty chapters", subj.chapters.isNotEmpty())
            }
        }

        val cbse12 = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.CBSE_CLASS_12 }
        assertEquals(4, cbse12.subjectsFor(Cbse12Stream.PCM).count { it.isCoreDefault })
        assertEquals(4, cbse12.subjectsFor(Cbse12Stream.PCB).count { it.isCoreDefault })
        assertEquals(5, cbse12.subjectsFor(Cbse12Stream.PCMB).count { it.isCoreDefault })
        assertTrue(cbse12.subjectsFor(Cbse12Stream.COMMERCE).isNotEmpty())
        assertTrue(cbse12.subjectsFor(Cbse12Stream.HUMANITIES).isNotEmpty())
        assertEquals("cbse-class12-2026-27-datesheet-20261106", cbse12.datasetVersion)

        val cbse10 = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.CBSE_CLASS_10 }
        assertEquals("cbse-class10-2026-27-datesheet-20261106", cbse10.datasetVersion)
        assertTrue(cbse10.subjects.any { it.subjectCode == "041" })
        assertTrue(cbse10.subjects.any { it.subjectCode == "241" })

        val jee = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.JEE_MAIN }
        assertEquals(LocalDate.of(2027, 1, 20), jee.primaryExamDate)
        assertEquals(LocalDate.of(2027, 4, 2), jee.secondaryExamDate)
        assertTrue(jee.isOfficialDateConfirmed)
        assertEquals("nta-jee-main-2027-s1-v1", jee.datasetVersion)

        val neet = ExamTemplatesCatalog.all.first { it.id == ExamTemplateId.NEET_UG }
        assertEquals(LocalDate.of(2027, 5, 2), neet.primaryExamDate)
        assertEquals(false, neet.isOfficialDateConfirmed)
        assertTrue(neet.scheduleStatusBadge.contains("2026 Baseline"))
    }

    @Test
    fun `ai exam importer parses markdown fenced ChatGPT JSON and pipe fallback`() {
        val chatGptJson = """
            Here is your extracted schedule:
            ```json
            [
              {
                "exam": "Pre-Boards",
                "subject": "Physics",
                "date": "2027-02-16",
                "marks": 70,
                "priority": "High",
                "hours": 42,
                "chapters": ["Electrostatics", "Ray Optics"]
              },
              {
                "exam": "Pre-Boards",
                "subject": "English Core",
                "date": "20/02/2027",
                "marks": 80,
                "priority": "Low",
                "chapters": ["Reading", "Writing"]
              }
            ]
            ```
        """.trimIndent()

        val items = ExamAiImporterParser.parse(chatGptJson)
        assertEquals(2, items.size)
        assertEquals("Physics", items[0].subjectName)
        assertEquals(70, items[0].maxMarks)
        assertEquals(3, items[0].priority)
        assertEquals(LocalDate.of(2027, 2, 16), items[0].examDate)
        assertEquals(2, items[0].chapters.size)
        assertEquals(1, items[1].priority)
        assertEquals(LocalDate.of(2027, 2, 20), items[1].examDate)

        val pipeItems = ExamAiImporterParser.parse("Chemistry | 2027-02-24 | 70 | Medium | Solutions, Kinetics")
        assertEquals(1, pipeItems.size)
        assertEquals("Chemistry", pipeItems[0].subjectName)
        assertEquals(2, pipeItems[0].priority)
        assertEquals(listOf("Solutions", "Kinetics"), pipeItems[0].chapters)

        // Wrapped {"exams": [...]} object + blank/corrupt fallback checks
        val wrappedJson = """
            {"exams":[{"exam":"Boards","subject":"Maths","date":"2027-03-02","marks":80,"priority":"High","chapters":["Calculus","Vectors"]}]}
        """.trimIndent()
        val wrappedItems = ExamAiImporterParser.parse(wrappedJson)
        assertEquals(1, wrappedItems.size)
        assertEquals("Boards", wrappedItems[0].examGroup)
        assertEquals("Maths", wrappedItems[0].subjectName)
        assertEquals(80, wrappedItems[0].maxMarks)
        assertEquals(3, wrappedItems[0].priority)
        assertEquals(emptyList<String>(), ExamAiImporterParser.parse("   "))
    }

    @Test
    fun `streak continues from yesterday when today has no logged sessions yet`() {
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 10)
        val yest = LocalDateTime.of(2026, 12, 9, 14, 0).atZone(zone).toInstant().toEpochMilli()
        val twoDaysAgo = LocalDateTime.of(2026, 12, 8, 16, 0).atZone(zone).toInstant().toEpochMilli()

        val summary = FocusAnalyticsCalculator.compute(
            sessions = listOf(
                FocusSessionEntity(id = "a", mode = FocusMode.NORMAL, logicalDateIso = "2026-12-08", startedAtMs = twoDaysAgo, endedAtMs = twoDaysAgo + 30 * 60_000L, activeStudyMs = 30 * 60_000L),
                FocusSessionEntity(id = "b", mode = FocusMode.YOUTUBE, logicalDateIso = "2026-12-09", startedAtMs = yest, endedAtMs = yest + 45 * 60_000L, activeStudyMs = 45 * 60_000L)
            ),
            subjectPapers = emptyList(),
            todayLogicalDate = today,
            cutoffHour = 4,
            dailyGoalMinutes = 60,
            zoneId = zone
        )
        assertEquals(2, summary.currentStreakDays)
        assertEquals(2, summary.bestStreakDays)
    }
}
