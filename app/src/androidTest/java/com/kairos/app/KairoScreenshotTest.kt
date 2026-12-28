package com.kairos.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dropbox.dropshots.Dropshots
import com.kairos.app.data.preferences.DarkAccent
import com.kairos.app.data.preferences.LightAccent
import com.kairos.app.data.preferences.ThemeMode
import com.kairos.app.ui.kairos2.DailyAsciiArtCanvas
import com.kairos.app.ui.kairos2.DailyAsciiPreset
import com.kairos.app.ui.theme.KairosTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device screenshot tests recorded/validated with Dropshots.
 * Record references with `recordDebugAndroidTestScreenshots` on a connected device.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class KairoScreenshotTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @get:Rule(order = 2)
    val dropshots = Dropshots()

    private var originalAnimatorScale = 1f

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        originalAnimatorScale = InstrumentedAnimations.readAnimatorDurationScale(context)
        InstrumentedAnimations.setAnimatorDurationScale(0f)
        hiltRule.inject()
    }

    @After
    fun tearDown() {
        InstrumentedAnimations.setAnimatorDurationScale(originalAnimatorScale)
    }

    private fun showDailyAsciiGallery(themeMode: ThemeMode) {
        composeRule.setContent {
            KairosTheme(
                themeMode = themeMode,
                darkAccent = DarkAccent.BLUE,
                lightAccent = LightAccent.INDIGO_INK
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (themeMode == ThemeMode.DARK) Color(0xFF0B0F14) else Color(0xFFF4F1EA))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Daily ASCII",
                        color = if (themeMode == ThemeMode.DARK) Color(0xFFF2F5F8) else Color(0xFF161A20),
                        fontSize = 18.sp
                    )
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
        composeRule.waitForIdle()
    }

    @Test
    fun dailyAsciiGalleryDark() {
        showDailyAsciiGallery(ThemeMode.DARK)
        dropshots.assertSnapshot(composeRule.activity, name = "daily_ascii_gallery_dark")
    }

    @Test
    fun dailyAsciiGalleryLight() {
        showDailyAsciiGallery(ThemeMode.LIGHT)
        dropshots.assertSnapshot(composeRule.activity, name = "daily_ascii_gallery_light")
    }
}
