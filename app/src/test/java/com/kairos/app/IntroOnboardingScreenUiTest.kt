package com.kairos.app

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.ui.screens.IntroOnboardingScreen
import com.kairos.app.ui.theme.KairosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class IntroOnboardingScreenUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class IntroResult(
        val name: String,
        val focusMinutes: Int,
        val startVoiceTour: Boolean,
        val origin: Rect?
    )

    @Before
    fun disableSystemAnimations() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            0f
        )
    }

    @Composable
    private fun IntroContent(
        onFinish: (IntroResult) -> Unit,
        sfx: MutableList<KairosSfxEvent>
    ) {
        KairosTheme(
            themeMode = ThemeMode.DARK,
            darkAccent = DarkAccent.BLUE,
            lightAccent = LightAccent.INDIGO_INK
        ) {
            IntroOnboardingScreen(
                initialName = "",
                initialFocusMinutes = 45,
                voiceEnabled = false,
                onPlaySfx = { sfx += it },
                onToggleVoice = { },
                onFinishIntro = { name, focusMinutes, startTour, origin ->
                    onFinish(IntroResult(name, focusMinutes, startTour, origin))
                }
            )
        }
    }

    @Test
    fun `greeting advances to name entry and rejects blank names`() {
        val sfx = mutableListOf<KairosSfxEvent>()
        val finished = mutableListOf<IntroResult>()
        composeRule.setContent { IntroContent({ finished += it }, sfx) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Hello there.").assertExists()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Write your name").assertExists()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Enter your name").assertExists()
        assertTrue(finished.isEmpty())
        assertTrue(sfx.contains(KairosSfxEvent.GENERAL_TAP))
    }

    @Test
    fun `entering a name advances to awakening and finishes without starting the tour`() {
        val sfx = mutableListOf<KairosSfxEvent>()
        val finished = mutableListOf<IntroResult>()
        composeRule.setContent { IntroContent({ finished += it }, sfx) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Write your name").performTextInput("  Aarav  ")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Systems online.").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Enter Kairo").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, finished.size)
        val result = finished.single()
        assertEquals("Aarav", result.name)
        assertEquals(45, result.focusMinutes)
        assertFalse(result.startVoiceTour)
        assertTrue(sfx.contains(KairosSfxEvent.KAI_AWAKENING))
    }

    @Test
    fun `system back during awakening returns to name entry`() {
        val sfx = mutableListOf<KairosSfxEvent>()
        val finished = mutableListOf<IntroResult>()
        composeRule.setContent { IntroContent({ finished += it }, sfx) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Write your name").performTextInput("Meera")
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Systems online.").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Write your name").assertExists()
        assertTrue(finished.isEmpty())
    }

    @Test
    fun `name draft survives saved instance state restoration`() {
        val sfx = mutableListOf<KairosSfxEvent>()
        val finished = mutableListOf<IntroResult>()
        val restoration = androidx.compose.ui.test.junit4.StateRestorationTester(composeRule)
        restoration.setContent { IntroContent({ finished += it }, sfx) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Write your name").performTextInput("Ananya")
        composeRule.waitForIdle()

        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Write your name")
            .assert(androidx.compose.ui.test.hasText("Ananya"))
    }
}
