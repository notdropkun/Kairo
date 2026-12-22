package com.kairos.app.ui.bits

import android.os.SystemClock
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** One preference-aware gate around native Compose haptics. No custom vibration per frame. */
class HapticManager(
    private val system: HapticFeedback,
    private val enabled: () -> Boolean
) : HapticFeedback {
    private var lastAt = -1L
    private var lastType: HapticFeedbackType? = null

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (!enabled()) return
        val now = SystemClock.elapsedRealtime()
        if (lastType == hapticFeedbackType && lastAt >= 0 && now - lastAt < 35L) return
        lastAt = now
        lastType = hapticFeedbackType
        system.performHapticFeedback(hapticFeedbackType)
    }
}
