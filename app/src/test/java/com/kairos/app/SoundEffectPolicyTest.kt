package com.kairos.app

import com.kairos.app.audio.KairosSfxEvent
import com.kairos.app.audio.ReactBitsEffect
import com.kairos.app.audio.SoundEffectPolicy
import com.kairos.app.audio.SoundRateLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundEffectPolicyTest {

    @Test
    fun `spec event mapping matches approved React Bits effects and silent navigation`() {
        assertEquals(ReactBitsEffect.FELT, SoundEffectPolicy.effectFor(KairosSfxEvent.GENERAL_TAP))
        assertNull(SoundEffectPolicy.effectFor(KairosSfxEvent.NAVIGATION))
        assertEquals(ReactBitsEffect.NOTCH, SoundEffectPolicy.effectFor(KairosSfxEvent.ROTARY_TICK))
        assertEquals(ReactBitsEffect.CREST, SoundEffectPolicy.effectFor(KairosSfxEvent.FOCUS_START))
        assertEquals(ReactBitsEffect.SUMMIT, SoundEffectPolicy.effectFor(KairosSfxEvent.FOCUS_COMPLETE))
        assertEquals(ReactBitsEffect.DRAWER, SoundEffectPolicy.effectFor(KairosSfxEvent.FOLDER_OPEN))
        assertEquals(ReactBitsEffect.ADVANCE, SoundEffectPolicy.effectFor(KairosSfxEvent.SETTINGS_OPEN))
        assertEquals(ReactBitsEffect.ADVANCE, SoundEffectPolicy.effectFor(KairosSfxEvent.SETTINGS_CLOSE))
        assertEquals(ReactBitsEffect.DAWN, SoundEffectPolicy.effectFor(KairosSfxEvent.KAI_AWAKENING))
        assertEquals(ReactBitsEffect.LANTERN, SoundEffectPolicy.effectFor(KairosSfxEvent.EXAM_REMINDER))
    }

    @Test
    fun `rate limiter throttles rapid rotary ticks and suppresses silent navigation`() {
        val limiter = SoundRateLimiter()
        assertFalse(limiter.shouldPlay(KairosSfxEvent.NAVIGATION, 1000L))
        assertTrue(limiter.shouldPlay(KairosSfxEvent.ROTARY_TICK, 1000L))
        assertFalse(limiter.shouldPlay(KairosSfxEvent.ROTARY_TICK, 1015L))
        assertTrue(limiter.shouldPlay(KairosSfxEvent.ROTARY_TICK, 1035L))
    }
}
