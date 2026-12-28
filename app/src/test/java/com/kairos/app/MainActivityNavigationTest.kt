package com.kairos.app

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.focus.FocusPhase
import com.kairos.app.notifications.StudyReminderScheduler
import com.kairos.app.widget.KairosWidgetUpdater
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, sdk = [35])
class MainActivityNavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var container: AppContainer

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        check(context is HiltTestApplication)
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
        hiltRule.inject()
        runBlocking {
            container.preferencesRepository.setVoiceEnabled(false)
            container.preferencesRepository.setShowContinueStudyingHome(false)
        }
    }

    private fun seedReturningUser() = runBlocking {
        container.preferencesRepository.setHasSeenIntro(true)
        container.preferencesRepository.setHasCompletedTour(true)
    }

    private fun seedFirstLaunch() = runBlocking {
        container.preferencesRepository.setHasSeenIntro(false)
        container.preferencesRepository.setHasCompletedTour(false)
    }

    private fun awaitText(text: String) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitContentDescription(description: String) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dockTab(label: String) = composeRule.onNode(hasText(label) and isSelectable())

    @Test
    fun `study reminder opens the start option without starting a session`() {
        seedReturningUser()
        val scenario = ActivityScenario.launch<MainActivity>(StudyReminderScheduler.openStudyMethods(context))
        try {
            awaitText("5 min start")
            composeRule.onNode(hasText("5 min start") and isSelectable()).assertIsSelected()
            dockTab("Focus").assertIsSelected()
            assertEquals(FocusPhase.IDLE, container.focusCoordinator.state.value.phase)
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitContentDescription("Hold 2 seconds to start focus")
            dockTab("Focus").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `presets are separate from the default focus dial`() {
        seedReturningUser()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitText("Ready when")
            dockTab("Focus").performClick()
            awaitContentDescription("Hold 2 seconds to start focus")
            composeRule.onNodeWithText("53/17").assertDoesNotExist()

            composeRule.onNodeWithText("Presets").performSemanticsAction(SemanticsActions.OnClick)
            awaitText("53/17")
            composeRule.onNode(hasText("53/17") and isSelectable()).performClick().assertIsSelected()
            composeRule.onNodeWithContentDescription("Hold 2 seconds to start focus").assertDoesNotExist()
            assertEquals(FocusPhase.IDLE, container.focusCoordinator.state.value.phase)
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `returning user navigates dock tabs and system back returns home`() {
        seedReturningUser()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitText("Ready when")
            dockTab("Home").assertIsSelected()

            dockTab("Exams").performClick()
            awaitText("EXAM FOLDERS")
            dockTab("Exams").assertIsSelected()

            dockTab("Focus").performClick()
            awaitContentDescription("Chronograph")
            dockTab("Focus").assertIsSelected()

            dockTab("Calendar").performClick()
            awaitText("Link Phone & Google Calendar")
            dockTab("Calendar").assertIsSelected()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitText("Ready when")
            composeRule.waitForIdle()
            dockTab("Home").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `first launch completes onboarding before landing on home`() {
        seedFirstLaunch()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitContentDescription("Hello there.")
            composeRule.onNodeWithContentDescription("Next").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Write your name").performTextInput("Aarav")
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Next").performClick()
            awaitText("Enter Kairo")
            composeRule.onNodeWithText("Enter Kairo").performClick()
            awaitText("Ready when")

            val prefs = runBlocking { container.preferencesRepository.preferencesFlow.first() }
            assertTrue(prefs.hasSeenIntro)
            assertTrue(prefs.hasCompletedTour)
            assertEquals("Aarav", prefs.studentName)
            assertEquals(45, prefs.defaultFocusMinutes)
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `shared text link intent opens the bookmark dialog on home`() {
        seedReturningUser()
        val sendIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Integration lecture")
            putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        }
        val scenario = ActivityScenario.launch<MainActivity>(sendIntent)
        try {
            awaitText("Save chapter bookmark")
            composeRule.onNodeWithText("Save chapter bookmark").assertExists()
            composeRule.onNodeWithText("Integration lecture").assertExists()
            composeRule.onNodeWithText("Cancel").performClick()
            composeRule.waitForIdle()
            assertTrue(
                composeRule.onAllNodesWithText("Save chapter bookmark").fetchSemanticsNodes().isEmpty()
            )
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `widget focus intent opens the focus tab and back exits to home`() {
        seedReturningUser()
        val widgetIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(KairosWidgetUpdater.EXTRA_WIDGET_ACTION, KairosWidgetUpdater.ACTION_OPEN_FOCUS)
        }
        val scenario = ActivityScenario.launch<MainActivity>(widgetIntent)
        try {
            awaitContentDescription("Chronograph")
            dockTab("Focus").assertIsSelected()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitText("Ready when")
            composeRule.waitForIdle()
            dockTab("Home").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun `widget calendar intent opens calendar tab for the requested date`() {
        seedReturningUser()
        val date = java.time.LocalDate.now().plusDays(3)
        val widgetIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(KairosWidgetUpdater.EXTRA_WIDGET_ACTION, KairosWidgetUpdater.ACTION_OPEN_CALENDAR)
            putExtra(KairosWidgetUpdater.EXTRA_CALENDAR_DATE, date.toString())
        }
        val scenario = ActivityScenario.launch<MainActivity>(widgetIntent)
        try {
            awaitText("Link Phone & Google Calendar")
            dockTab("Calendar").assertIsSelected()
            assertFalse(
                composeRule.onAllNodesWithText("Ready when").fetchSemanticsNodes().isNotEmpty()
            )
        } finally {
            scenario.close()
        }
    }
}
