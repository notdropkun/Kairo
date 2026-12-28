package com.kairos.app

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.then
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.StudyPlanTaskEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.ui.KairosUiState
import com.kairos.app.ui.SubjectPaperSummary
import com.kairos.app.ui.kairos2.DailyAsciiArtCanvas
import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.screens.HomeScreen
import com.kairos.app.ui.theme.KairosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class HomeScreenUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val today: LocalDate get() = LocalDate.now()

    @Before
    fun disableSystemAnimations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
    }

    private class HomeCallbacks {
        val sfx = mutableListOf<KairosSfxEvent>()
        val cachedArtwork = AtomicReference<Pair<String, String>?>(null)
        var examsOpened = 0
        val openedPlanDates = mutableListOf<LocalDate>()
        val notifications = mutableListOf<String>()
    }

    private fun basePreferences() = UserPreferences(
        voiceEnabled = false,
        showContinueStudyingHome = false,
        hasSeenIntro = true,
        hasCompletedTour = true
    )

    private fun paperSummary(
        id: String,
        name: String,
        examDateTimeMs: Long,
        examGroupId: String = "group"
    ) = SubjectPaperSummary(
        paper = SubjectPaperEntity(
            id = id,
            examGroupId = examGroupId,
            name = name,
            examDateTimeMs = examDateTimeMs
        ),
        examGroupTitle = "Boards",
        totalTopics = 10,
        completedTopics = 2,
        studiedMinutes = 30L,
        daysRemaining = 10L
    )

    private fun futureExamMillis(daysAhead: Long): Long =
        today.plusDays(daysAhead).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun formatFullDate(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.getDefault()))

    @Composable
    private fun HomeContent(
        state: KairosUiState,
        callbacks: HomeCallbacks,
        artActive: Boolean = false,
        contentPadding: PaddingValues = PaddingValues(0.dp)
    ) {
        KairosTheme(
            themeMode = ThemeMode.DARK,
            darkAccent = DarkAccent.BLUE,
            lightAccent = LightAccent.INDIGO_INK
        ) {
            HomeScreen(
                state = state,
                contentPadding = contentPadding,
                onPlaySfx = { callbacks.sfx += it },
                onCacheDailyAscii = { dateIso, presetName -> callbacks.cachedArtwork.set(dateIso to presetName) },
                onOpenExamsTab = { callbacks.examsOpened++ },
                onOpenStudyPlan = { callbacks.openedPlanDates += it },
                onResumeStudy = { },
                onDismissContinueStudying = { },
                onNotify = { callbacks.notifications += it },
                artActive = artActive
            )
        }
    }

    @Test
    fun `home renders greeting upcoming exam study plan and daily ascii artwork`() {
        val callbacks = HomeCallbacks()
        val preset = DailyAsciiPreset.forDate(today)
        val state = KairosUiState(
            preferences = basePreferences(),
            examGroups = listOf(ExamGroupEntity(id = "group", title = "Boards")),
            subjectPapers = listOf(paperSummary("p1", "Physics", futureExamMillis(10))),
            studyPlanTasks = listOf(
                StudyPlanTaskEntity(
                    id = "task-1",
                    logicalDateIso = today.toString(),
                    title = "Integration by parts",
                    estimatedMinutes = 25,
                    orderIndex = 0
                )
            )
        )

        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 840.dp))) {
                HomeContent(state, callbacks)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ready when").assertExists()
        composeRule.onNodeWithText("you are.").assertExists()
        composeRule.onNodeWithText("EXAM").assertExists()
        composeRule.onNodeWithText("Physics").assertExists()
        composeRule.onNodeWithText("10").assertExists()
        composeRule.onNodeWithText("DAYS LEFT").assertExists()
        composeRule.onNodeWithText("study plan", substring = true, ignoreCase = true).assertExists()
        val artwork = composeRule.onNodeWithContentDescription("Daily ASCII artwork: ${preset.displayName}")
        val artworkBounds = artwork.getUnclippedBoundsInRoot()
        val artworkHeight = artworkBounds.bottom - artworkBounds.top
        assertTrue("Expected room for the full artwork, was $artworkHeight", artworkHeight in 185.dp..285.dp)
        composeRule.onNodeWithText("Integration by parts", substring = true).assertExists()
        artwork.assertIsDisplayed()

        composeRule.waitUntil(timeoutMillis = 5_000) { callbacks.cachedArtwork.get() != null }
        assertEquals(today.toString() to preset.name, callbacks.cachedArtwork.get())
    }

    @Test
    fun `home ignores archived deleted and past exams in the upcoming exam row`() {
        val callbacks = HomeCallbacks()
        val state = KairosUiState(
            preferences = basePreferences(),
            examGroups = listOf(
                ExamGroupEntity(id = "active", title = "Active"),
                ExamGroupEntity(id = "archived", title = "Archived", archivedAtMs = 100L)
            ),
            subjectPapers = listOf(
                paperSummary("p1", "Future archived exam", futureExamMillis(5), examGroupId = "archived"),
                paperSummary("p2", "Past exam", futureExamMillis(-1), examGroupId = "active"),
                paperSummary("p3", "Future exam", futureExamMillis(5), examGroupId = "active")
                    .copy(paper = SubjectPaperEntity(
                        id = "p3",
                        examGroupId = "active",
                        name = "Future exam",
                        examDateTimeMs = futureExamMillis(5),
                        isDeleted = true
                    ))
            )
        )

        composeRule.setContent { HomeContent(state, callbacks) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("No upcoming exam").assertExists()
        composeRule.onNodeWithText("View exams").assertExists()
    }

    @Test
    fun `clicking exam row plays tap sound and opens exams tab`() {
        val callbacks = HomeCallbacks()
        val state = KairosUiState(preferences = basePreferences())

        composeRule.setContent { HomeContent(state, callbacks) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("No upcoming exam").performClick()
        composeRule.waitForIdle()

        assertEquals(1, callbacks.examsOpened)
        assertEquals(listOf(KairosSfxEvent.GENERAL_TAP), callbacks.sfx)
    }

    @Test
    fun `selecting another day updates selection and opens study plan for that date`() {
        val callbacks = HomeCallbacks()
        val state = KairosUiState(preferences = basePreferences())
        val tomorrow = today.plusDays(1)

        composeRule.setContent { HomeContent(state, callbacks) }
        composeRule.waitForIdle()

        val tomorrowTab = composeRule.onNodeWithContentDescription(formatFullDate(tomorrow))
        tomorrowTab.performClick()
        composeRule.waitForIdle()
        tomorrowTab.assertIsSelected()

        composeRule.onNodeWithText("study plan", substring = true, ignoreCase = true)
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(tomorrow), callbacks.openedPlanDates)
    }

    @Test
    fun `selected day survives saved instance state restoration`() {
        val callbacks = HomeCallbacks()
        val state = KairosUiState(preferences = basePreferences())
        val tomorrow = today.plusDays(1)
        val restorationTester = StateRestorationTester(composeRule)

        restorationTester.setContent { HomeContent(state, callbacks) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(formatFullDate(tomorrow)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription(formatFullDate(tomorrow)).assertIsSelected()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(formatFullDate(tomorrow)).assertIsSelected()
    }

    @Test
    fun `home keeps actions reachable in compact window with large font scale`() {
        val callbacks = HomeCallbacks()
        val state = KairosUiState(
            preferences = basePreferences(),
            examGroups = listOf(ExamGroupEntity(id = "group", title = "Boards")),
            subjectPapers = listOf(paperSummary("p1", "Physics", futureExamMillis(10)))
        )

        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(400.dp, 500.dp)) then
                    DeviceConfigurationOverride.FontScale(1.5f)
            ) {
                HomeContent(state, callbacks)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ready when").assertExists()
        composeRule.onNodeWithText("Physics").assertExists()
        composeRule.onNodeWithText("Physics").performClick()
        composeRule.waitForIdle()
        assertEquals(1, callbacks.examsOpened)
    }

    @Test
    fun `home artwork can show through the dock and scroll fully clear of it`() {
        val dockInset = 88.dp
        val state = KairosUiState(preferences = basePreferences().copy(showContinueStudyingHome = true))
        val callbacks = HomeCallbacks()
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 560.dp))) {
                Box(Modifier.fillMaxSize().testTag("home viewport")) {
                    HomeContent(state, callbacks, contentPadding = PaddingValues(top = 104.dp, bottom = dockInset))
                }
            }
        }

        val scene = DailyAsciiPreset.forDate(today)
        val artwork = composeRule.onNodeWithContentDescription("Daily ASCII artwork: ${scene.displayName}")
        val dockTop = composeRule.onNodeWithTag("home viewport").getUnclippedBoundsInRoot().bottom - dockInset
        val card = composeRule.onNodeWithText("No study sessions yet").performScrollTo().assertIsDisplayed()
        val cardBeforeArtworkScroll = card.getUnclippedBoundsInRoot()

        artwork.performScrollTo().assertIsDisplayed()
        assertTrue(artwork.getUnclippedBoundsInRoot().bottom > dockTop)
        artwork.performTouchInput { swipeUp() }
        val artworkAtBottom = artwork.getUnclippedBoundsInRoot()
        assertTrue("Artwork ends at ${artworkAtBottom.bottom}, below dock top $dockTop", artworkAtBottom.bottom <= dockTop)
        assertTrue(card.getUnclippedBoundsInRoot().top < cardBeforeArtworkScroll.top)

        artwork.performTouchInput { swipeDown() }
        assertTrue(artwork.getUnclippedBoundsInRoot().top > artworkAtBottom.top)
    }

    @Test
    fun `daily ascii artwork exposes preset semantics for all bundled presets and accepts touch`() {
        composeRule.setContent {
            KairosTheme(
                themeMode = ThemeMode.DARK,
                darkAccent = DarkAccent.BLUE,
                lightAccent = LightAccent.INDIGO_INK
            ) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.width(360.dp)) {
                        DailyAsciiPreset.entries.forEach { preset ->
                            DailyAsciiArtCanvas(
                                preset = preset,
                                reducedMotion = true,
                                modifier = Modifier.size(320.dp, 120.dp).padding(4.dp)
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val presets = DailyAsciiPreset.entries
        assertEquals(12, presets.size)
        presets.forEach { preset ->
            val node = composeRule.onNodeWithContentDescription("Daily ASCII artwork: ${preset.displayName}")
            node.assertExists()
        }
        composeRule.onNodeWithContentDescription("Daily ASCII artwork: ${presets.first().displayName}")
            .performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        presets.forEach { preset ->
            composeRule.onNodeWithContentDescription("Daily ASCII artwork: ${preset.displayName}")
                .assertExists()
        }
        assertTrue(presets.all { it.displayName.isNotBlank() })
    }
}
