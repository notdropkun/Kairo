package com.kairos.app.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.util.Log
import androidx.annotation.RawRes
import com.kairos.app.R

/**
 * Approved Kairos 2.0 UI and event sound triggers.
 * Each event maps strictly to its approved React Bits Sound Lab effect (or SILENT).
 */
enum class KairosSfxEvent {
    GENERAL_TAP,
    NAVIGATION,
    ROTARY_TICK,
    FOCUS_START,
    FOCUS_COMPLETE,
    FOLDER_OPEN,
    SETTINGS_OPEN,
    SETTINGS_CLOSE,
    KAI_AWAKENING,
    EXAM_REMINDER
}

enum class ReactBitsEffect(val effectName: String) {
    FELT("Felt"),
    NOTCH("Notch"),
    CREST("Crest"),
    SUMMIT("Summit"),
    DRAWER("Drawer"),
    ADVANCE("Advance"),
    DAWN("Dawn"),
    LANTERN("Lantern")
}

object SoundEffectPolicy {

    fun effectFor(event: KairosSfxEvent): ReactBitsEffect? = when (event) {
        KairosSfxEvent.GENERAL_TAP -> ReactBitsEffect.FELT
        KairosSfxEvent.NAVIGATION -> null // Spec §11: global tab navigation is SILENT
        KairosSfxEvent.ROTARY_TICK -> ReactBitsEffect.NOTCH
        KairosSfxEvent.FOCUS_START -> ReactBitsEffect.CREST
        KairosSfxEvent.FOCUS_COMPLETE -> ReactBitsEffect.SUMMIT
        KairosSfxEvent.FOLDER_OPEN -> ReactBitsEffect.DRAWER
        KairosSfxEvent.SETTINGS_OPEN -> ReactBitsEffect.ADVANCE
        KairosSfxEvent.SETTINGS_CLOSE -> ReactBitsEffect.ADVANCE
        KairosSfxEvent.KAI_AWAKENING -> ReactBitsEffect.DAWN
        KairosSfxEvent.EXAM_REMINDER -> ReactBitsEffect.LANTERN
    }

    fun minIntervalMsFor(event: KairosSfxEvent): Long = when (event) {
        KairosSfxEvent.ROTARY_TICK -> 32L
        KairosSfxEvent.GENERAL_TAP -> 55L
        KairosSfxEvent.FOLDER_OPEN -> 120L
        KairosSfxEvent.SETTINGS_OPEN, KairosSfxEvent.SETTINGS_CLOSE -> 180L
        KairosSfxEvent.FOCUS_START, KairosSfxEvent.FOCUS_COMPLETE, KairosSfxEvent.KAI_AWAKENING -> 350L
        KairosSfxEvent.EXAM_REMINDER -> 500L
        KairosSfxEvent.NAVIGATION -> Long.MAX_VALUE
    }

    @RawRes
    fun rawResFor(effect: ReactBitsEffect): Int = when (effect) {
        ReactBitsEffect.FELT -> R.raw.sfx_felt
        ReactBitsEffect.NOTCH -> R.raw.sfx_notch
        ReactBitsEffect.CREST -> R.raw.sfx_crest
        ReactBitsEffect.SUMMIT -> R.raw.sfx_summit
        ReactBitsEffect.DRAWER -> R.raw.sfx_drawer
        ReactBitsEffect.ADVANCE -> R.raw.sfx_advance
        ReactBitsEffect.DAWN -> R.raw.sfx_dawn
        ReactBitsEffect.LANTERN -> R.raw.sfx_lantern
    }
}

class SoundRateLimiter {
    private val lastPlayedMs = mutableMapOf<KairosSfxEvent, Long>()

    @Synchronized
    fun shouldPlay(event: KairosSfxEvent, nowMs: Long): Boolean {
        if (SoundEffectPolicy.effectFor(event) == null) return false
        val last = lastPlayedMs[event] ?: Long.MIN_VALUE
        val minInterval = SoundEffectPolicy.minIntervalMsFor(event)
        if (last != Long.MIN_VALUE && (nowMs - last) < minInterval) return false
        lastPlayedMs[event] = nowMs
        return true
    }

    @Synchronized
    fun reset() {
        lastPlayedMs.clear()
    }
}

/**
 * Low-latency offline SoundPool playback for approved React Bits Sound Lab WAV assets.
 */
class KairosSoundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private val rateLimiter = SoundRateLimiter()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val soundIds = mutableMapOf<ReactBitsEffect, Int>()
    private val loadedSampleIds = mutableSetOf<Int>()

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loadedSampleIds) { loadedSampleIds.add(sampleId) }
            } else {
                Log.w("KairosSoundEngine", "SoundPool failed to load sample $sampleId (status $status)")
            }
        }
        ReactBitsEffect.entries.forEach { effect ->
            runCatching {
                val id = soundPool.load(appContext, SoundEffectPolicy.rawResFor(effect), 1)
                if (id != 0) soundIds[effect] = id
                else Log.w("KairosSoundEngine", "SoundPool rejected ${effect.effectName}")
            }.onFailure {
                Log.w("KairosSoundEngine", "Failed loading ${effect.effectName}", it)
            }
        }
    }

    fun play(event: KairosSfxEvent, sfxEnabled: Boolean = true, volumeScale: Float = 1f): Boolean {
        if (!sfxEnabled) return false
        val effect = SoundEffectPolicy.effectFor(event) ?: return false
        if (isSilencedByDeviceState()) return false
        val sampleId = soundIds[effect] ?: return false
        val ready = synchronized(loadedSampleIds) { loadedSampleIds.contains(sampleId) }
        if (!ready) return false
        val nowMs = android.os.SystemClock.elapsedRealtime()
        if (!rateLimiter.shouldPlay(event, nowMs)) return false
        val v = volumeScale.coerceIn(0f, 1f) * when (effect) {
            ReactBitsEffect.NOTCH -> 0.55f
            ReactBitsEffect.FELT -> 0.72f
            else -> 0.85f
        }
        return soundPool.play(sampleId, v, v, 1, 0, 1f) != 0
    }

    private fun isSilencedByDeviceState(): Boolean {
        val ringerMuted = audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT
        val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val dndMuted = filter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            filter == NotificationManager.INTERRUPTION_FILTER_ALARMS
        return ringerMuted || dndMuted
    }

    fun release() {
        soundPool.release()
        rateLimiter.reset()
        synchronized(loadedSampleIds) { loadedSampleIds.clear() }
    }
}
