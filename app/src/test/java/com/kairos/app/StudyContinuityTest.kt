package com.kairos.app

import com.kairos.app.domain.StudyBreak
import com.kairos.app.domain.StudyContinuity
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.local.FocusSessionEntity
import com.kairos.app.data.local.RevisionBlockEntity
import java.time.LocalDate
import java.time.ZoneOffset
import com.kairos.app.focus.YoutubeMediaSnapshot
import com.kairos.app.focus.FallbackLectureIdentity
import com.kairos.app.focus.isPlaybackDiscontinuity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyContinuityTest {
    @Test
    fun `duplicate reports and continuous playback keep one segment`() {
        val first = playback()
        assertFalse(isPlaybackDiscontinuity(first, first.copy(updatedAtMs = first.updatedAtMs + 5000)))
        assertFalse(isPlaybackDiscontinuity(first, first.copy(positionMs = 14_000, observedElapsedMs = 5000)))
    }

    @Test
    fun `a changed lecture or known seek splits the segment`() {
        val first = playback()
        assertTrue(isPlaybackDiscontinuity(first, first.copy(lectureKey = "B")))
        assertTrue(isPlaybackDiscontinuity(first, first.copy(positionMs = 30_000, observedElapsedMs = 2000)))
        assertFalse(isPlaybackDiscontinuity(first, first.copy(positionMs = 0, positionKnown = false)))
        assertFalse(isPlaybackDiscontinuity(first.copy(isPlaying = false), first.copy(positionMs = 0)))
    }

    @Test
    fun `incomplete metadata can be filled in without splitting the same lecture`() {
        val loading = FallbackLectureIdentity("Lecture B", null, null, null)
        val loaded = loading.copy(channel = "Example", mediaId = "provider-b", queueItemId = 5L)
        assertEquals(loaded, loading.refineWith(loaded))
        assertEquals(loaded, loaded.refineWith(loading))
        assertNull(loaded.refineWith(loaded.copy(title = "Lecture C")))
        assertNull(loaded.refineWith(loaded.copy(mediaId = "provider-c")))
        assertNull(loaded.refineWith(loaded.copy(queueItemId = 6L)))
        assertNull(loaded.refineWith(loaded.copy(channel = "Other")))
    }

    @Test
    fun `break history round trips while missing and invalid rows are skipped`() {
        val breaks = listOf(StudyBreak(1000, 2000), StudyBreak(3000, 5000))
        assertEquals(breaks, StudyContinuity.decodeBreaks(StudyContinuity.encodeBreaks(breaks)))
        assertEquals(emptyList<StudyBreak>(), StudyContinuity.decodeBreaks(null))
        assertEquals(listOf(StudyBreak(1, 2)), StudyContinuity.decodeBreaks("1,2;2,2;-1,9;unknown;8,7"))
    }

    @Test
    fun `only explicit web resources can be saved`() {
        assertEquals("https://example.org/notes?q=1#chapter", StudyContinuity.resourceUrl(" https://example.org/notes?q=1#chapter "))
        listOf("https://", "https://user@example.org", "//example.org", "intent://example.org", "file:///notes")
            .forEach { assertNull(StudyContinuity.resourceUrl(it)) }
    }

    @Test
    fun `shared resource is extracted without treating arbitrary text as a link`() {
        assertEquals("https://example.org/lecture", StudyContinuity.sharedResourceUrl("Physics notes\nhttps://example.org/lecture"))
        assertNull(StudyContinuity.sharedResourceUrl("file:///notes or https://a@example.org"))
    }

    @Test
    fun `resume chooses the last recorded session for the exact context`() {
        val first = FocusSessionEntity(id = "s1", mode = FocusMode.NORMAL, subjectPaperId = "p", topicId = "x",
            logicalDateIso = "2026-12-21", startedAtMs = 1, endedAtMs = 10, activeStudyMs = 9)
        val second = first.copy(id = "s2", mode = FocusMode.YOUTUBE, startedAtMs = 10, endedAtMs = 20)
        val other = second.copy(id = "other", topicId = "y", endedAtMs = 30)
        val deleted = other.copy(id = "deleted", endedAtMs = 40, isDeleted = true)
        val sessions = listOf(other, first, deleted, second)
        assertEquals(second, StudyContinuity.lastSession(sessions, paperId = "p", topicId = "x"))
        assertEquals(first, StudyContinuity.lastSession(sessions, "s2", "p", "x"))
        assertEquals(other, StudyContinuity.lastSession(sessions))
        assertNull(StudyContinuity.lastSession(sessions, paperId = "missing"))
    }

    private fun playback() = YoutubeMediaSnapshot(
        packageName = "example.player",
        title = "Lecture",
        channelName = "Example",
        durationMs = 60_000,
        positionMs = 10_000,
        isPlaying = true,
        lectureKey = "A",
        positionKnown = true,
        playbackSpeed = 1f,
        observedElapsedMs = 1000
    )

    @Test
    fun `weekly recap includes the seven stored days and explicit revisions`() {
        val end = LocalDate.of(2026, 12, 21)
        val start = end.minusDays(6)
        val reviewed = start.atTime(4, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val session = FocusSessionEntity(id = "start", mode = FocusMode.NORMAL, topicId = "a",
            logicalDateIso = start.toString(), startedAtMs = reviewed, endedAtMs = reviewed + 1000, activeStudyMs = 1000)
        val revision = RevisionBlockEntity(id = "r", topicId = "a", subjectPaperId = "p", topicTitle = "Optics",
            scheduledAtMs = reviewed, isCompleted = true, completedAtMs = reviewed)
        val recap = StudyContinuity.weeklyRecap(listOf(session, session.copy(id = "end", logicalDateIso = end.toString()),
            session.copy(id = "older", logicalDateIso = start.minusDays(1).toString()),
            session.copy(id = "live", logicalDateIso = end.toString())),
            listOf(revision, revision.copy(id = "early", completedAtMs = reviewed - 1)), end, ZoneOffset.UTC, 4, 0, "live")
        assertEquals(2000L, recap.studyMs)
        assertEquals(2, recap.sessions)
        assertEquals(1, recap.chapters)
        assertEquals(1, recap.reviews)
    }
}
