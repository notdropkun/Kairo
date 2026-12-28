package com.kairos.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.kairos.app.data.calendar.SystemCalendarEvent
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.domain.StudyPlanPreview
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.kairos2.DailyAsciiArtCanvas
import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.screens.CalendarScreen
import com.kairos.app.ui.screens.ExamsScreen
import com.kairos.app.ui.screens.StudyPresetsScreen
import com.kairos.app.ui.theme.KairosTheme
import com.kairos.app.ui.theme.LocalKairosColors
import java.time.YearMonth
import java.time.ZoneOffset

@Preview(name = "400x400", widthDp = 400, heightDp = 400)
@Preview(name = "400x500", widthDp = 400, heightDp = 500)
@Preview(name = "400x1000", widthDp = 400, heightDp = 1000)
@Preview(name = "610x400", widthDp = 610, heightDp = 400)
@Preview(name = "610x500", widthDp = 610, heightDp = 500)
@Preview(name = "610x1000", widthDp = 610, heightDp = 1000)
@Preview(name = "900x400", widthDp = 900, heightDp = 400)
@Preview(name = "900x500", widthDp = 900, heightDp = 500)
@Preview(name = "900x1000", widthDp = 900, heightDp = 1000)
annotation class ScreenSizes

private val previewState = KairosUiState(
    preferences = UserPreferences(
        hasSeenIntro = true,
        hasCompletedTour = true,
        studentName = "Aarav"
    )
)

@Composable
private fun PreviewTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    darkAccent: DarkAccent = DarkAccent.BLUE,
    lightAccent: LightAccent = LightAccent.INDIGO_INK,
    content: @Composable () -> Unit
) {
    KairosTheme(
        themeMode = themeMode,
        darkAccent = darkAccent,
        lightAccent = lightAccent
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalKairosColors.current.background)
        ) {
            content()
        }
    }
}

@Composable
private fun ExamsPreviewContent() {
    ExamsScreen(
        state = previewState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        onResumeStudy = {},
        onSaveBookmark = { _, _, _, _, _, _ -> },
        onPlaySfx = {},
        onAddExamWithSubject = { _, _, _, _, _, _, _, _, _ -> },
        onAddExamFromTemplate = { _, _, _, _, _, _ -> },
        onQuickExamPreset = {},
        onDismissExamPreset = {},
        onApplyOfficialCbseDates = {},
        onImportExamsFromAi = { _, _, _ -> },
        onUpdateSubjectPaperDetails = { _, _, _, _, _, _, _, _ -> },
        onReorderExamGroup = { _, _ -> },
        onDeleteExamGroup = {},
        onRestoreExamGroup = {},
        onSetExamArchived = { _, _ -> },
        onToggleTopicDone = {},
        onUpdatePaperRating = { _, _ -> },
        onDeleteTopic = {},
        onDeleteSubjectPaper = {},
        onScheduleRevision = { _, _, _ -> },
        onRescheduleRevision = { _, _ -> },
        onSkipRevision = {},
        previewStudyPlan = { _, _ ->
            StudyPlanPreview(
                recommendations = emptyList(),
                moves = emptyList(),
                unresolved = emptyList(),
                deviceCalendarAvailable = false,
                canUndo = false
            )
        },
        onAddRecommendation = { _, _, _ -> },
        onApplyReplan = { _, _, _ -> },
        onUndoReplan = {},
        onAddStudyPlanTask = { _, _, _, _ -> },
        onTogglePlanTaskDone = {},
        onMovePlanTask = { _, _ -> },
        onRemovePlanTask = {},
        onReschedulePendingToToday = {},
        onDismissPlanTask = {},
        onLogQuestionPractice = { _, _, _, _, _, _, _ -> },
        onDeletePracticeLog = {},
        onAddMockAttempt = { _, _, _, _, _, _, _ -> },
        onDeleteMockAttempt = {},
        onImportLocalResource = { _, _, _, _ -> },
        onDeleteLocalResource = {},
        onAssignLectureNoteTopic = { _, _, _ -> },
        onDeleteLectureNote = {}
    )
}

@PreviewTest
@ScreenSizes
@Composable
fun ExamsScreenEmptySizeMatrixPreview() {
    PreviewTheme {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "dark-blue-400x500", widthDp = 400, heightDp = 500)
@Composable
fun ExamsScreenDarkBluePreview() {
    PreviewTheme(themeMode = ThemeMode.DARK, darkAccent = DarkAccent.BLUE) {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "light-indigo-400x500", widthDp = 400, heightDp = 500)
@Composable
fun ExamsScreenLightIndigoPreview() {
    PreviewTheme(themeMode = ThemeMode.LIGHT, lightAccent = LightAccent.INDIGO_INK) {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "dark-amber-400x500", widthDp = 400, heightDp = 500)
@Composable
fun ExamsScreenDarkAmberPreview() {
    PreviewTheme(themeMode = ThemeMode.DARK, darkAccent = DarkAccent.AMBER) {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "light-terracotta-400x500", widthDp = 400, heightDp = 500)
@Composable
fun ExamsScreenLightTerracottaPreview() {
    PreviewTheme(themeMode = ThemeMode.LIGHT, lightAccent = LightAccent.TERRACOTTA) {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "large-font-400x500", widthDp = 400, heightDp = 500, fontScale = 1.5f)
@Composable
fun ExamsScreenLargeFontPreview() {
    PreviewTheme {
        ExamsPreviewContent()
    }
}

@PreviewTest
@Preview(name = "calendar-month-400x480", widthDp = 400, heightDp = 480)
@Composable
fun CalendarMonthPreview() {
    val month = YearMonth.of(2030, 12)
    fun dayMillis(day: Int) = month.atDay(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    PreviewTheme {
        CalendarScreen(
            state = previewState.copy(
                visibleMonth = month,
                selectedDate = month.atDay(23),
                hasCalendarPermission = true,
                calendarEvents = listOf(
                    SystemCalendarEvent(1, 1, "Winter break", "", dayMillis(20), dayMillis(26), true, 0xFF4F83DA.toInt(), "School"),
                    SystemCalendarEvent(2, 1, "Physics revision", "", dayMillis(23), dayMillis(24), true, 0xFF895BCB.toInt(), "School"),
                    SystemCalendarEvent(3, 1, "Read", "", dayMillis(24), dayMillis(25), true, 0xFF25855E.toInt(), "School")
                )
            ),
            contentPadding = PaddingValues(0.dp),
            onPlaySfx = {},
            onRequestCalendarPermission = {},
            onSelectMonth = {},
            onSelectDate = {},
            onAddLocalOrSyncedEvent = { _, _, _, _, _, _ -> },
            onSetCalendarPriority = { _, _ -> },
            onSetEventPriorityOverride = { _, _, _, _, _, _, _, _ -> },
            onDeleteCalendarEvent = {},
            onDeleteLocalCalendarEvent = {},
            onToggleRevision = {},
            onOpenStudyPlan = {}
        )
    }
}

@PreviewTest
@Preview(name = "saturn-400x225", widthDp = 400, heightDp = 225)
@Composable
fun DailyAsciiSaturnPreview() {
    DailyAsciiPresetPreview(DailyAsciiPreset.entries.first { it.displayName == "Saturn" })
}

@PreviewTest
@Preview(name = "spiral-galaxy-400x225", widthDp = 400, heightDp = 225)
@Composable
fun DailyAsciiSpiralGalaxyPreview() {
    DailyAsciiPresetPreview(DailyAsciiPreset.entries.first { it.displayName.contains("Spiral") })
}

@PreviewTest
@Preview(name = "lunar-surface-400x225", widthDp = 400, heightDp = 225)
@Composable
fun DailyAsciiLunarSurfacePreview() {
    DailyAsciiPresetPreview(DailyAsciiPreset.entries.first { it.displayName.contains("Lunar") })
}

@PreviewTest
@Preview(name = "lighthouse-400x225", widthDp = 400, heightDp = 225)
@Composable
fun DailyAsciiLighthousePreview() {
    DailyAsciiPresetPreview(DailyAsciiPreset.entries.first { it.displayName.contains("Lighthouse") })
}

@PreviewTest
@Preview(name = "lighthouse-light-320x185", widthDp = 320, heightDp = 185)
@Composable
fun DailyAsciiNarrowLightPreview() {
    PreviewTheme(themeMode = ThemeMode.LIGHT) {
        DailyAsciiArtCanvas(DailyAsciiPreset.LIGHTHOUSE, Modifier.fillMaxSize(), reducedMotion = true)
    }
}

@PreviewTest
@Preview(name = "presets-320x500-large-font", widthDp = 320, heightDp = 500, fontScale = 1.5f)
@Composable
fun StudyPresetsNarrowPreview() {
    PreviewTheme {
        StudyPresetsScreen(
            contentPadding = PaddingValues(),
            reminderTime = null,
            onBack = {},
            onReminderTimeChanged = {},
            onStart = {}
        )
    }
}

@PreviewTest
@Preview(name = "jellyfish-400x225", widthDp = 400, heightDp = 225)
@Composable
fun DailyAsciiJellyfishPreview() {
    DailyAsciiPresetPreview(DailyAsciiPreset.entries.first { it.displayName.contains("Jellyfish") })
}

@PreviewTest
@Preview(name = "gallery-400x1000", widthDp = 400, heightDp = 1000)
@Composable
fun DailyAsciiGalleryPreview() {
    PreviewTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DailyAsciiPreset.entries.forEach { preset ->
                DailyAsciiArtCanvas(
                    preset = preset,
                    reducedMotion = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DailyAsciiPresetPreview(preset: DailyAsciiPreset) {
    PreviewTheme {
        DailyAsciiArtCanvas(
            preset = preset,
            reducedMotion = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        )
    }
}
