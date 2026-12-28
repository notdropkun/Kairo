package com.kairos.app

import android.content.Context
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry

/**
 * Disables system animator durations on device during E2E and screenshot tests so Compose
 * idling is deterministic and the app's reduced-motion paths are exercised consistently.
 */
object InstrumentedAnimations {
    fun readAnimatorDurationScale(context: Context): Float =
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )

    fun setAnimatorDurationScale(scale: Float) {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("settings put global animator_duration_scale $scale")
        ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }
}
