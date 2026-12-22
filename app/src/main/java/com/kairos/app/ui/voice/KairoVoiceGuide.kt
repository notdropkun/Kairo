package com.kairos.app.ui.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.kairos.app.data.preferences.KaiVoicePack
import com.kairos.app.data.preferences.KairoMood
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap

data class ElevenLabsVoicePreset(
    val voiceId: String,
    val label: String,
    val tone: String
)

data class KairoVoiceLine(
    val clipId: String,
    val mood: KairoMood,
    val script: String
)

enum class KaiVoiceEvent {
    HOME_READY,
    WELCOME_BACK,
    FOCUS_STARTED,
    SESSION_PAUSED,
    SESSION_RESUMING,
    FOCUS_COMPLETED,
    LECTURE_TRACKING,
    TIMESTAMP_SAVED,
    SOLVING_MODE,
    EXAM_REMINDER,
    RECORDS_UPDATED,
    EVERYTHING_IN_ORDER,
    REST_REMINDER,
    GOODBYE
}

/**
 * Offline supplied Kai voice catalog backed by the approved MP3 recordings
 * under `app/src/main/assets/voice/audio/...` with manifest provenance preserved.
 */
object KairoVoiceLinesCatalog {

    const val ASSET_DIR = "voice"
    const val DUPLICATE_REACTION_ASSET = "audio/reactions/07_very_well_duplicate.mp3"

    // Onboarding & Awakening lines (`audio/onboarding/...`)
    val awakeningLine = KairoVoiceLine(
        clipId = "audio/onboarding/01_systems_online_and_awakening.mp3",
        mood = KairoMood.CALM,
        script = "Systems online. Ah, there we are."
    )
    val introduceKaiLine = KairoVoiceLine(
        clipId = "audio/onboarding/03_introduce_kai.mp3",
        mood = KairoMood.CALM,
        script = "Hello. I'm Kai, your personal study assistant."
    )
    val setupReadyLine = KairoVoiceLine(
        clipId = "audio/onboarding/10_setup_ready.mp3",
        mood = KairoMood.CALM,
        script = "Excellent. Everything is ready."
    )
    val welcomeToKairoLine = KairoVoiceLine(
        clipId = "audio/onboarding/11_welcome_to_kairo.mp3",
        mood = KairoMood.CALM,
        script = "Welcome to Kairo."
    )

    // Backwards-compatible alias kept for any legacy caller
    val introLine = introduceKaiLine

    val tourLines: Map<String, KairoVoiceLine> = mapOf(
        "home" to KairoVoiceLine(
            clipId = "audio/onboarding/04_tour_begin.mp3",
            mood = KairoMood.CALM,
            script = "Allow me to show you around."
        ),
        "focus" to KairoVoiceLine(
            clipId = "audio/onboarding/05_tour_focus.mp3",
            mood = KairoMood.CALM,
            script = "This is Focus. A little less distraction, a little more progress."
        ),
        "youtube" to KairoVoiceLine(
            clipId = "audio/onboarding/06_tour_lecture.mp3",
            mood = KairoMood.CALM,
            script = "Lecture mode keeps track of your videos and saves important moments for later."
        ),
        "exams" to KairoVoiceLine(
            clipId = "audio/onboarding/07_tour_exams.mp3",
            mood = KairoMood.CALM,
            script = "Here are your exams. Everything you need to prepare, neatly organized."
        ),
        "calendar" to KairoVoiceLine(
            clipId = "audio/onboarding/08_tour_calendar.mp3",
            mood = KairoMood.CALM,
            script = "And this is your calendar. Consider it your academic timeline."
        ),
        "chronograph" to KairoVoiceLine(
            clipId = "audio/onboarding/12_tour_chronograph.mp3",
            mood = KairoMood.CALM,
            script = "And this is Chronograph. Your study sessions and saved lecture moments, all connected in one timeline."
        ),
        "settings" to KairoVoiceLine(
            clipId = "audio/onboarding/09_tour_settings.mp3",
            mood = KairoMood.CALM,
            script = "You can customize my behavior and your workspace in Settings."
        )
    )

    // 14 unique Kai tap reaction recordings (duplicate `07_very_well_duplicate.mp3` preserved on disk, excluded here)
    val reactionLines: List<KairoVoiceLine> = listOf(
        KairoVoiceLine("audio/reactions/01_hmm.mp3", KairoMood.CALM, "Hmm?"),
        KairoVoiceLine("audio/reactions/02_oh.mp3", KairoMood.CALM, "Oh!"),
        KairoVoiceLine("audio/reactions/03_interesting.mp3", KairoMood.CALM, "Interesting."),
        KairoVoiceLine("audio/reactions/04_indeed.mp3", KairoMood.CALM, "Indeed."),
        KairoVoiceLine("audio/reactions/05_processing.mp3", KairoMood.CALM, "Processing."),
        KairoVoiceLine("audio/reactions/06_curious.mp3", KairoMood.CALM, "Curious."),
        KairoVoiceLine("audio/reactions/07_very_well_take01.mp3", KairoMood.CALM, "Very well."),
        KairoVoiceLine("audio/reactions/08_precisely.mp3", KairoMood.CALM, "Precisely."),
        KairoVoiceLine("audio/reactions/09_impressive.mp3", KairoMood.CALM, "Impressive."),
        KairoVoiceLine("audio/reactions/10_excellent.mp3", KairoMood.CALM, "Excellent."),
        KairoVoiceLine("audio/reactions/11_naturally.mp3", KairoMood.CALM, "Naturally."),
        KairoVoiceLine("audio/reactions/12_oh_hello_there.mp3", KairoMood.CALM, "Oh, hello there."),
        KairoVoiceLine("audio/reactions/13_aha.mp3", KairoMood.CALM, "Aha!"),
        KairoVoiceLine("audio/reactions/14_quite_remarkable.mp3", KairoMood.CALM, "Quite remarkable."),
        KairoVoiceLine("audio/reactions/15_at_your_service.mp3", KairoMood.CALM, "At your service.")
    )

    private val calmPack: Map<KaiVoiceEvent, KairoVoiceLine> = mapOf(
        KaiVoiceEvent.HOME_READY to KairoVoiceLine("audio/calm/01_ready_when_you_are.mp3", KairoMood.CALM, "Ready when you are."),
        KaiVoiceEvent.WELCOME_BACK to KairoVoiceLine("audio/calm/02_welcome_back_take01.mp3", KairoMood.CALM, "Welcome back."),
        KaiVoiceEvent.FOCUS_STARTED to KairoVoiceLine("audio/calm/03_focus_started.mp3", KairoMood.CALM, "Focus initiated."),
        KaiVoiceEvent.SESSION_PAUSED to KairoVoiceLine("audio/calm/04_session_paused.mp3", KairoMood.CALM, "Session paused."),
        KaiVoiceEvent.SESSION_RESUMING to KairoVoiceLine("audio/calm/05_session_resuming.mp3", KairoMood.CALM, "Resuming your session."),
        KaiVoiceEvent.FOCUS_COMPLETED to KairoVoiceLine("audio/calm/06_focus_completed.mp3", KairoMood.CALM, "Excellent work. Progress recorded."),
        KaiVoiceEvent.LECTURE_TRACKING to KairoVoiceLine("audio/calm/07_lecture_tracking.mp3", KairoMood.CALM, "Lecture tracking is active."),
        KaiVoiceEvent.TIMESTAMP_SAVED to KairoVoiceLine("audio/calm/08_timestamp_saved.mp3", KairoMood.CALM, "Timestamp saved."),
        KaiVoiceEvent.SOLVING_MODE to KairoVoiceLine("audio/calm/09_solving_mode.mp3", KairoMood.CALM, "Take your time. Resume whenever you're ready."),
        KaiVoiceEvent.EXAM_REMINDER to KairoVoiceLine("audio/calm/10_exam_reminder.mp3", KairoMood.CALM, "Your next exam is approaching."),
        KaiVoiceEvent.RECORDS_UPDATED to KairoVoiceLine("audio/calm/11_records_updated.mp3", KairoMood.CALM, "Your study records are up to date."),
        KaiVoiceEvent.EVERYTHING_IN_ORDER to KairoVoiceLine("audio/calm/13_everything_in_order.mp3", KairoMood.CALM, "Everything is in order."),
        KaiVoiceEvent.REST_REMINDER to KairoVoiceLine("audio/calm/14_rest_reminder.mp3", KairoMood.CALM, "Rest is important, too."),
        KaiVoiceEvent.GOODBYE to KairoVoiceLine("audio/calm/15_goodbye.mp3", KairoMood.CALM, "See you next time.")
    )

    private val chillPack: Map<KaiVoiceEvent, KairoVoiceLine> = mapOf(
        KaiVoiceEvent.HOME_READY to KairoVoiceLine("audio/chill/02_start_day.mp3", KairoMood.COCKY, "Shall we get something done today?"),
        KaiVoiceEvent.WELCOME_BACK to KairoVoiceLine("audio/chill/01_welcome_back.mp3", KairoMood.COCKY, "Ah, you're back."),
        KaiVoiceEvent.FOCUS_STARTED to KairoVoiceLine("audio/chill/03_focus_started.mp3", KairoMood.COCKY, "Focus mode online. Side quests can wait."),
        KaiVoiceEvent.SESSION_PAUSED to KairoVoiceLine("audio/chill/04_distractions_dismissed.mp3", KairoMood.COCKY, "Distractions dismissed."),
        KaiVoiceEvent.SESSION_RESUMING to KairoVoiceLine("audio/chill/05_session_resuming.mp3", KairoMood.COCKY, "And we're back."),
        KaiVoiceEvent.FOCUS_COMPLETED to KairoVoiceLine("audio/chill/06_focus_completed.mp3", KairoMood.COCKY, "Mission accomplished. Nicely done."),
        KaiVoiceEvent.LECTURE_TRACKING to KairoVoiceLine("audio/chill/07_lecture_tracking.mp3", KairoMood.COCKY, "I'll handle the timestamps. You handle the physics."),
        KaiVoiceEvent.TIMESTAMP_SAVED to KairoVoiceLine("audio/chill/08_timestamp_saved.mp3", KairoMood.COCKY, "Another important moment saved."),
        KaiVoiceEvent.SOLVING_MODE to KairoVoiceLine("audio/chill/09_solving_mode.mp3", KairoMood.COCKY, "Ah, a worthy opponent. Take your time."),
        KaiVoiceEvent.EXAM_REMINDER to KairoVoiceLine("audio/chill/10_exam_reminder.mp3", KairoMood.COCKY, "A new exam approaches. Rather dramatic, isn't it?"),
        KaiVoiceEvent.RECORDS_UPDATED to KairoVoiceLine("audio/chill/13_productivity.mp3", KairoMood.COCKY, "Productivity looks good on this system."),
        KaiVoiceEvent.REST_REMINDER to KairoVoiceLine("audio/chill/14_rest_reminder.mp3", KairoMood.COCKY, "Even efficient systems need downtime."),
        KaiVoiceEvent.GOODBYE to KairoVoiceLine("audio/chill/15_goodbye.mp3", KairoMood.COCKY, "Until our next mission.")
    )

    fun clipForEvent(
        event: KaiVoiceEvent,
        pack: KaiVoicePack,
        subjectName: String = ""
    ): KairoVoiceLine {
        // Spec §11: Only play the Chill "handle the physics" quip when subject context actually matches Physics
        if (event == KaiVoiceEvent.LECTURE_TRACKING &&
            pack == KaiVoicePack.CHILL &&
            !subjectName.contains("physics", ignoreCase = true)
        ) {
            return calmPack.getValue(KaiVoiceEvent.LECTURE_TRACKING)
        }
        val map = if (pack == KaiVoicePack.CHILL) chillPack else calmPack
        return map[event] ?: calmPack.getValue(event)
    }

    fun reactionForIndex(index: Int): KairoVoiceLine =
        reactionLines[index.mod(reactionLines.size)]

    fun linesForMood(mood: KairoMood): List<KairoVoiceLine> = when (mood) {
        KairoMood.CALM -> listOf(
            calmPack.getValue(KaiVoiceEvent.HOME_READY),
            calmPack.getValue(KaiVoiceEvent.WELCOME_BACK),
            calmPack.getValue(KaiVoiceEvent.EVERYTHING_IN_ORDER)
        )
        else -> listOf(
            chillPack.getValue(KaiVoiceEvent.WELCOME_BACK),
            chillPack.getValue(KaiVoiceEvent.HOME_READY),
            chillPack.getValue(KaiVoiceEvent.RECORDS_UPDATED)
        )
    }
}

/**
 * Offline voice playback engine for Kai backed by bundled MP3 clips in `assets/voice/`.
 * Strictly enforces single-speaker coordination and safe lifecycle teardown.
 */
class KairoVoiceGuide(context: Context) : TextToSpeech.OnInitListener {

    companion object {
        const val DEFAULT_ELEVENLABS_VOICE_ID = "CwhRBWXzGAHq8TQ4Fs17"

        val ELEVENLABS_VOICES = listOf(
            ElevenLabsVoicePreset("CwhRBWXzGAHq8TQ4Fs17", "Mike Mills", "Calm & Chill")
        )

        private val activeGuides: MutableSet<KairoVoiceGuide> =
            Collections.newSetFromMap(WeakHashMap<KairoVoiceGuide, Boolean>())
    }

    init {
        synchronized(activeGuides) { activeGuides.add(this) }
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var mediaPlayer: MediaPlayer? = null

    private var isTtsReady = false
    private var activeToken = 0L
    private var pendingTtsText: String? = null
    private var pendingCallback: (() -> Unit)? = null
    private var activeCallback: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    fun configureElevenLabs(@Suppress("UNUSED_PARAMETER") apiKey: String, @Suppress("UNUSED_PARAMETER") voiceId: String) {
        // Offline-first invariant: runtime network calls and external API keys remain permanently disabled.
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.language = Locale.US
            val preferredVoice = engine.voices
                ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                ?.sortedWith(
                    compareByDescending<android.speech.tts.Voice> {
                        it.quality >= android.speech.tts.Voice.QUALITY_HIGH
                    }.thenByDescending {
                        it.name.contains("neural", ignoreCase = true) ||
                            it.name.contains("enhanced", ignoreCase = true)
                    }
                )
                ?.firstOrNull()
            if (preferredVoice != null) {
                engine.voice = preferredVoice
            }
            engine.setPitch(1.0f)
            engine.setSpeechRate(1.0f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    mainHandler.post {
                        activeCallback?.invoke()
                        activeCallback = null
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    mainHandler.post {
                        activeCallback?.invoke()
                        activeCallback = null
                    }
                }
            })
            isTtsReady = true
            pendingTtsText?.let { queued ->
                val cb = pendingCallback
                pendingTtsText = null
                pendingCallback = null
                speakViaAndroidTts(queued, cb)
            }
        }
    }

    fun speakLine(line: KairoVoiceLine, onFinished: (() -> Unit)? = null) {
        speakWithOptionalClip(line.clipId, line.script, onFinished)
    }

    fun playBundledLine(line: KairoVoiceLine, onFinished: () -> Unit) {
        stopOtherGuides()
        stopInternal(clearToken = true)
        if (!tryPlayBundledAsset(line.clipId, activeToken, onFinished)) onFinished()
    }

    fun speak(text: String, onFinished: (() -> Unit)? = null) {
        speakWithOptionalClip(null, text, onFinished)
    }

    fun speakWithOptionalClip(clipId: String?, text: String, onFinished: (() -> Unit)? = null) {
        stopOtherGuides()
        val clean = text.trim()
        stopInternal(clearToken = false)
        val token = ++activeToken
        pendingCallback = null
        pendingTtsText = null

        if (!clipId.isNullOrBlank()) {
            val normalizedFile = if (clipId.endsWith(".mp3", ignoreCase = true)) clipId else "$clipId.mp3"
            if (tryPlayBundledAsset(normalizedFile, token, onFinished)) {
                return
            }
        }

        if (clean.isEmpty()) {
            onFinished?.invoke()
            return
        }

        speakViaAndroidTts(clean, onFinished)
    }

    private fun tryPlayBundledAsset(fileName: String, token: Long, onFinished: (() -> Unit)?): Boolean {
        val assetPath = "${KairoVoiceLinesCatalog.ASSET_DIR}/$fileName"
        val afd = runCatching { appContext.assets.openFd(assetPath) }.getOrNull() ?: return false
        releaseMediaPlayer()
        val player = MediaPlayer()
        return runCatching {
            player.apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setOnCompletionListener {
                    if (token == activeToken && mediaPlayer === it) {
                        releaseMediaPlayer()
                        _isSpeaking.value = false
                        onFinished?.invoke()
                    }
                }
                setOnErrorListener { failedPlayer, _, _ ->
                    if (token == activeToken && mediaPlayer === failedPlayer) {
                        releaseMediaPlayer()
                        _isSpeaking.value = false
                        onFinished?.invoke()
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            _isSpeaking.value = true
            true
        }.getOrElse {
            runCatching { afd.close() }
            runCatching { player.release() }
            false
        }
    }

    private fun speakViaAndroidTts(clean: String, onFinished: (() -> Unit)?) {
        activeCallback = onFinished
        if (!isTtsReady) {
            pendingTtsText = clean
            pendingCallback = onFinished
            return
        }
        val engine = tts ?: run {
            _isSpeaking.value = false
            onFinished?.invoke()
            return
        }
        _isSpeaking.value = true
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stop() {
        stopInternal(clearToken = true)
    }

    private fun stopInternal(clearToken: Boolean) {
        if (clearToken) activeToken++
        pendingTtsText = null
        pendingCallback = null
        activeCallback = null
        releaseMediaPlayer()
        _isSpeaking.value = false
        runCatching { tts?.stop() }
    }

    private fun releaseMediaPlayer() {
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) player.stop()
                player.reset()
                player.release()
            }
        }
    }

    fun shutdown() {
        synchronized(activeGuides) { activeGuides.remove(this) }
        stopInternal(clearToken = true)
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun stopOtherGuides() {
        val others = synchronized(activeGuides) { activeGuides.filter { it !== this } }
        others.forEach { guide -> runCatching { guide.stop() } }
    }
}
