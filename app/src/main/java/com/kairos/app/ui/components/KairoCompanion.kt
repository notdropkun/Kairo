package com.kairos.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kairos.app.data.preferences.KairoMood
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiMechanicalCompanion

/** Legacy entry point for the shared Titanium rig. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun KairoCompanionBot(
    moodColor: Color,
    mood: KairoMood = KairoMood.AUTO,
    isExcited: Boolean = false,
    isSpeaking: Boolean = false,
    speakingAmplitude: Float = 0f,
    pointBiasX: Float = 0f,
    size: Dp = 196.dp,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    KaiMechanicalCompanion(
        modifier = modifier, size = size,
        expression = if (isExcited) KaiExpression.HAPPY else KaiExpression.NEUTRAL,
        isSpeaking = isSpeaking, speakingAmplitude = speakingAmplitude, gazeBiasX = pointBiasX,
        onTapReaction = onTap?.let { callback -> { _ -> callback() } }
    )
}
