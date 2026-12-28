package com.kairos.app

import android.content.Context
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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.kairos.app.data.local.ExamGroupEntity
import com.kairos.app.data.local.SubjectPaperEntity
import com.kairos.app.notifications.StudyReminderScheduler
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * End-to-end journeys driving the real MainActivity with Hilt-provided in-memory storage.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class KairoEndToEndTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    @Inject
    lateinit var container: AppContainer

    private lateinit var context: Context
    private var originalAnimatorScale = 1f

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        originalAnimatorScale = InstrumentedAnimations.readAnimatorDurationScale(context)
        InstrumentedAnimations.setAnimatorDurationScale(0f)
        hiltRule.inject()
        runBlocking {
            container.preferencesRepository.setVoiceEnabled(false)
            container.preferencesRepository.setShowContinueStudyingHome(false)
        }
    }

    @After
    fun tearDown() {
        InstrumentedAnimations.setAnimatorDurationScale(originalAnimatorScale)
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
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitContentDescription(description: String) {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun dockTab(label: String) = composeRule.onNode(hasText(label) and isSelectable())

    @Test
    fun dismissingStudyReminderTimePickerLeavesReminderOff() {
        seedReturningUser()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val scenario = ActivityScenario.launch<MainActivity>(StudyReminderScheduler.openStudyMethods(context))
        try {
            awaitText("5 min start")
            composeRule.onNode(hasText("5 min start") and isSelectable()).assertIsSelected()
            awaitText("Set a daily reminder")
            dockTab("Focus").assertIsSelected()
            composeRule.onNodeWithText("Set a daily reminder").performSemanticsAction(SemanticsActions.OnClick)

            val cancelButton = By.res("android", "button2")
            val cancel = checkNotNull(device.wait(Until.findObject(cancelButton), 10_000))
            cancel.click()
            assertTrue(device.wait(Until.gone(cancelButton), 10_000))

            scenario.recreate()
            awaitText("Set a daily reminder")
            assertNull(runBlocking { container.preferencesRepository.preferencesFlow.first().studyReminderTime })
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitContentDescription("Hold 2 seconds to start focus")
            dockTab("Focus").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun firstLaunchOnboardingLeadsToHomeAndExamsTab() {
        seedFirstLaunch()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitContentDescription("Hello there.")
            composeRule.onNodeWithContentDescription("Next").performClick()
            awaitContentDescription("Write your name")
            composeRule.onNodeWithContentDescription("Write your name").performTextInput("Aarav")
            composeRule.onNodeWithContentDescription("Next").performClick()
            awaitText("Enter Kairo")
            composeRule.onNodeWithText("Enter Kairo").performClick()
            awaitText("Ready when")

            val prefs = runBlocking { container.preferencesRepository.preferencesFlow.first() }
            assertTrue(prefs.hasSeenIntro)
            assertTrue(prefs.hasCompletedTour)
            assertEquals("Aarav", prefs.studentName)

            dockTab("Exams").performClick()
            awaitText("EXAM FOLDERS")
            dockTab("Exams").assertIsSelected()

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            awaitText("Ready when")
            dockTab("Home").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun returningUserWithUpcomingExamNavigatesHomeExamsFocusAndCalendar() {
        seedReturningUser()
        val examMillis = LocalDate.now().plusDays(9).atTime(9, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runBlocking {
            container.dao.upsertExamGroup(ExamGroupEntity(id = "group", title = "Boards"))
            container.dao.upsertSubjectPaper(
                SubjectPaperEntity(
                    id = "paper",
                    examGroupId = "group",
                    name = "Physics",
                    examDateTimeMs = examMillis
                )
            )
        }
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitText("Ready when")
            awaitText("Physics")
            composeRule.onNodeWithText("EXAM").assertExists()

            composeRule.onNodeWithText("Physics").performClick()
            awaitText("EXAM FOLDERS")
            dockTab("Exams").assertIsSelected()

            dockTab("Focus").performClick()
            awaitContentDescription("Chronograph")
            dockTab("Focus").assertIsSelected()

            dockTab("Calendar").performClick()
            awaitText("Link Phone & Google Calendar")
            dockTab("Calendar").assertIsSelected()

            dockTab("Home").performClick()
            awaitText("Ready when")
            dockTab("Home").assertIsSelected()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun settingsOverlayOpensAppearanceSectionAndClosesBackToHome() {
        seedReturningUser()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitText("Ready when")
            awaitContentDescription("Settings")
            composeRule.onNodeWithContentDescription("Settings").performClick()

            awaitText("Theme & accent")
            composeRule.onNodeWithText("Voice, sound & reactions").assertExists()
            composeRule.onNodeWithText("Timers, goals & reset").assertExists()
            composeRule.onNodeWithText("Save or restore your data").assertExists()

            composeRule.onNodeWithText("Theme & accent").performClick()
            awaitText("Theme Mode")
            composeRule.onNodeWithText("Dark Palettes", substring = true).assertExists()

            composeRule.onNodeWithContentDescription("Close Settings").performClick()
            awaitText("Ready when")
            composeRule.waitUntil(timeoutMillis = 30_000) {
                composeRule.onAllNodesWithText("Theme & accent").fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithText("Theme & accent").assertDoesNotExist()
        } finally {
            scenario.close()
        }
    }

    @Test
    fun appSurvivesBackgroundingAndReturnsToForegroundWithState() {
        seedReturningUser()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            awaitText("Ready when")
            val packageName = context.packageName
            dockTab("Exams").performClick()
            awaitText("EXAM FOLDERS")
            dockTab("Exams").assertIsSelected()
            assertTrue(device.wait(Until.hasObject(By.pkg(packageName)), 10_000))

            device.pressHome()
            assertTrue(device.wait(Until.gone(By.pkg(packageName)), 10_000))

            context.startActivity(checkNotNull(context.packageManager.getLaunchIntentForPackage(packageName)))
            assertTrue(device.wait(Until.hasObject(By.pkg(packageName)), 10_000))
            awaitText("EXAM FOLDERS")
            dockTab("Exams").assertIsSelected()
        } finally {
            scenario.close()
        }
    }
}
