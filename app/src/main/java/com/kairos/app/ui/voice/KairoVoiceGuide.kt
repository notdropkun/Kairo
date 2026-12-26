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
import com.kairos.app.ui.kairos2.KaiExpression
import com.kairos.app.ui.kairos2.KaiTapReaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import kotlin.random.Random

data class KaiOpenVoicePreset(
    val id: String,
    val label: String,
    val model: String,
    val license: String
)

data class KairoVoiceLine(
    val clipId: String,
    val mood: KairoMood,
    val script: String,
    val expression: KaiExpression = KaiExpression.NEUTRAL,
    val eventKey: String = "",
    val contextGuard: String? = null,
    val rare: Boolean = false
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

enum class KaiSituationalEvent {
    LATE_NIGHT,
    MORNING_FRESH,
    EXAM_TOMORROW,
    STREAK_MILESTONE,
    MISSED_DAY_RETURN,
    LONG_SESSION_BREAK
}

/**
 * Offline open-model Kai voice catalog backed by 228 compact 24 kHz mono OGG Opus recordings
 * generated with `Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice` (Apache-2.0, speaker: Ryan)
 * under `app/src/main/assets/voice/audio/...` with manifest provenance and amplitude envelopes.
 */
object KairoVoiceLinesCatalog {

    const val ASSET_DIR = "voice"
    const val MODEL_ID = "Qwen/Qwen3-TTS-12Hz-1.7B-CustomVoice"
    const val SPEAKER_NAME = "Ryan"
    const val LICENSE = "Apache-2.0"

    val OPEN_VOICE_PRESETS = listOf(
        KaiOpenVoicePreset(
            id = "qwen3_ryan",
            label = "Ryan — Warm Titanium Mentor",
            model = MODEL_ID,
            license = LICENSE
        )
    )

    val allLines: List<KairoVoiceLine> = KairoVoiceCatalogData.allLines

    private val byEvent: Map<String, List<KairoVoiceLine>> = allLines.groupBy { it.eventKey }
    private val lastClipByKey: MutableMap<String, String> = mutableMapOf()

    private fun firstForEvent(eventKey: String): KairoVoiceLine =
        byEvent[eventKey]?.firstOrNull()
            ?: error("Missing voice catalog line for eventKey=$eventKey")

    // Onboarding & Awakening lines
    val awakeningLine: KairoVoiceLine = firstForEvent("ONBOARDING_AWAKENING")
    val introduceKaiLine: KairoVoiceLine = firstForEvent("ONBOARDING_INTRO")
    val setupReadyLine: KairoVoiceLine = firstForEvent("ONBOARDING_SETUP_READY")
    val welcomeToKairoLine: KairoVoiceLine = firstForEvent("TOUR_HOME")
    val permissionsOverlayLine: KairoVoiceLine = firstForEvent("ONBOARDING_PERM_OVERLAY")
    val permissionsNotifLine: KairoVoiceLine = firstForEvent("ONBOARDING_PERM_NOTIF")
    val permissionsSkipLine: KairoVoiceLine = firstForEvent("ONBOARDING_PERM_SKIP")
    val focusDefaultLine: KairoVoiceLine = firstForEvent("ONBOARDING_FOCUS_DEFAULT")
    val tourReplayHintLine: KairoVoiceLine = firstForEvent("ONBOARDING_TOUR_REPLAY")

    // Backwards-compatible alias kept for any legacy caller
    val introLine: KairoVoiceLine = introduceKaiLine

    val tourLines: Map<String, KairoVoiceLine> = mapOf(
        "home" to firstForEvent("TOUR_HOME_BEGIN"),
        "focus" to firstForEvent("TOUR_FOCUS"),
        "youtube" to firstForEvent("TOUR_YOUTUBE"),
        "exams" to firstForEvent("TOUR_EXAMS"),
        "calendar" to firstForEvent("TOUR_CALENDAR"),
        "chronograph" to firstForEvent("TOUR_CHRONOGRAPH"),
        "settings" to firstForEvent("TOUR_SETTINGS")
    )

    val standardReactionLines: List<KairoVoiceLine> =
        allLines.filter { it.clipId.startsWith("audio/reactions/") && !it.rare }

    val rareReactionLines: List<KairoVoiceLine> =
        allLines.filter { it.clipId.startsWith("audio/reactions/") && it.rare }

    val reactionLines: List<KairoVoiceLine> = standardReactionLines + rareReactionLines

    private val reactionsByTap: Map<KaiTapReaction, List<KairoVoiceLine>> = mapOf(
        KaiTapReaction.HI to byEvent["TAP_HI"].orEmpty(),
        KaiTapReaction.HMM to byEvent["TAP_HMM"].orEmpty(),
        KaiTapReaction.OH to byEvent["TAP_OH"].orEmpty(),
        KaiTapReaction.SMILE to byEvent["TAP_SMILE"].orEmpty(),
        KaiTapReaction.PROCESSING to byEvent["TAP_PROCESSING"].orEmpty()
    )

    private val calmPack: Map<KaiVoiceEvent, List<KairoVoiceLine>> =
        KaiVoiceEvent.entries.associateWith { event ->
            allLines.filter { it.clipId.startsWith("audio/calm/") && it.eventKey == event.name }
        }

    private val chillPack: Map<KaiVoiceEvent, List<KairoVoiceLine>> =
        KaiVoiceEvent.entries.associateWith { event ->
            allLines.filter { it.clipId.startsWith("audio/chill/") && it.eventKey == event.name }
        }

    private val situationalMap: Map<KaiSituationalEvent, List<KairoVoiceLine>> =
        KaiSituationalEvent.entries.associateWith { event ->
            byEvent[event.name].orEmpty()
        }

    fun candidatesForEvent(
        event: KaiVoiceEvent,
        pack: KaiVoicePack,
        subjectName: String = ""
    ): List<KairoVoiceLine> {
        val base = if (pack == KaiVoicePack.CHILL) {
            chillPack[event].orEmpty().ifEmpty { calmPack.getValue(event) }
        } else {
            calmPack.getValue(event)
        }
        if (event == KaiVoiceEvent.LECTURE_TRACKING && pack == KaiVoicePack.CHILL) {
            val isPhysics = subjectName.contains("physics", ignoreCase = true)
            return if (isPhysics) {
                base.filter { it.contextGuard.equals("physics", ignoreCase = true) }
                    .ifEmpty { base }
            } else {
                base.filter { !it.contextGuard.equals("physics", ignoreCase = true) }
                    .ifEmpty { calmPack.getValue(KaiVoiceEvent.LECTURE_TRACKING) }
            }
        }
        return base
    }

    fun clipForEvent(
        event: KaiVoiceEvent,
        pack: KaiVoicePack,
        subjectName: String = "",
        random: Random = Random.Default
    ): KairoVoiceLine {
        val pool = candidatesForEvent(event, pack, subjectName)
        val isPhysics = subjectName.contains("physics", ignoreCase = true)
        val key = "event:${pack.name}:${event.name}:${if (event == KaiVoiceEvent.LECTURE_TRACKING) isPhysics else ""}"
        return pickWithoutImmediateRepeat(key, pool, random)
    }

    fun nextReactionLine(
        reaction: KaiTapReaction? = null,
        rareChance: Float = 0.12f,
        random: Random = Random.Default
    ): KairoVoiceLine {
        val pickRare = rareReactionLines.isNotEmpty() && rareChance > 0f && random.nextFloat() < rareChance
        if (pickRare) {
            return pickWithoutImmediateRepeat("reaction:rare", rareReactionLines, random)
        }
        val pool = if (reaction != null) {
            reactionsByTap[reaction].orEmpty().ifEmpty { standardReactionLines }
        } else {
            standardReactionLines
        }
        val key = "reaction:${reaction?.name ?: "any"}"
        return pickWithoutImmediateRepeat(key, pool, random)
    }

    fun situationalLine(
        event: KaiSituationalEvent,
        pack: KaiVoicePack = KaiVoicePack.CALM,
        random: Random = Random.Default
    ): KairoVoiceLine {
        val allForEvent = situationalMap[event].orEmpty()
        val preferredMood = if (pack == KaiVoicePack.CHILL) KairoMood.COCKY else KairoMood.CALM
        val pool = allForEvent.filter { it.mood == preferredMood }.ifEmpty { allForEvent }
        return pickWithoutImmediateRepeat("situational:${pack.name}:${event.name}", pool, random)
    }

    fun reactionForIndex(index: Int): KairoVoiceLine =
        reactionLines[index.mod(reactionLines.size)]

    fun linesForMood(mood: KairoMood): List<KairoVoiceLine> = when (mood) {
        KairoMood.CALM -> listOf(
            calmPack.getValue(KaiVoiceEvent.HOME_READY).first(),
            calmPack.getValue(KaiVoiceEvent.WELCOME_BACK).first(),
            calmPack.getValue(KaiVoiceEvent.EVERYTHING_IN_ORDER).first()
        )
        else -> listOf(
            chillPack.getValue(KaiVoiceEvent.WELCOME_BACK).first(),
            chillPack.getValue(KaiVoiceEvent.HOME_READY).first(),
            chillPack.getValue(KaiVoiceEvent.RECORDS_UPDATED).first()
        )
    }

    internal fun resetRotationHistory() {
        synchronized(lastClipByKey) { lastClipByKey.clear() }
    }

    private fun pickWithoutImmediateRepeat(
        key: String,
        pool: List<KairoVoiceLine>,
        random: Random
    ): KairoVoiceLine {
        require(pool.isNotEmpty()) { "Voice pool empty for key=$key" }
        synchronized(lastClipByKey) {
            val previous = lastClipByKey[key]
            val choices = if (pool.size > 1 && previous != null) {
                pool.filter { it.clipId != previous }.ifEmpty { pool }
            } else {
                pool
            }
            val picked = choices[random.nextInt(choices.size)]
            lastClipByKey[key] = picked.clipId
            return picked
        }
    }
}

private data class VoiceEnvelope(val frameMs: Int, val levels: FloatArray)

/**
 * Offline voice playback engine for Kai backed by bundled 24 kHz OGG Opus clips in `assets/voice/`.
 * Streams quantized amplitude envelopes from `manifest.json` so Kai visibly animates in sync.
 */
class KairoVoiceGuide(context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private val activeGuides: MutableSet<KairoVoiceGuide> =
            Collections.newSetFromMap(WeakHashMap<KairoVoiceGuide, Boolean>())

        @Volatile
        private var cachedEnvelopes: Map<String, VoiceEnvelope>? = null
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
    private var activeEnvelope: VoiceEnvelope? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingAmplitude = MutableStateFlow(0f)
    val speakingAmplitude: StateFlow<Float> = _speakingAmplitude.asStateFlow()

    private val ampTicker = object : Runnable {
        override fun run() {
            val player = mediaPlayer
            val env = activeEnvelope
            if (player == null || !_isSpeaking.value) {
                _speakingAmplitude.value = 0f
                return
            }
            if (env != null && env.levels.isNotEmpty()) {
                val posMs = runCatching { player.currentPosition }.getOrDefault(0).coerceAtLeast(0)
                val idx = (posMs / env.frameMs.coerceAtLeast(1)).coerceIn(0, env.levels.lastIndex)
                _speakingAmplitude.value = env.levels[idx]
            } else {
                _speakingAmplitude.value = 0.45f
            }
            mainHandler.postDelayed(this, 60L)
        }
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
                    _speakingAmplitude.value = 0.5f
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    _speakingAmplitude.value = 0f
                    mainHandler.post {
                        activeCallback?.invoke()
                        activeCallback = null
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    _speakingAmplitude.value = 0f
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
            val normalizedFile = when {
                clipId.endsWith(".ogg", ignoreCase = true) ||
                    clipId.endsWith(".mp3", ignoreCase = true) ||
                    clipId.endsWith(".wav", ignoreCase = true) -> clipId
                else -> "$clipId.ogg"
            }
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
                        _speakingAmplitude.value = 0f
                        onFinished?.invoke()
                    }
                }
                setOnErrorListener { failedPlayer, _, _ ->
                    if (token == activeToken && mediaPlayer === failedPlayer) {
                        releaseMediaPlayer()
                        _isSpeaking.value = false
                        _speakingAmplitude.value = 0f
                        onFinished?.invoke()
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
            activeEnvelope = loadEnvelopes()[fileName]
            _isSpeaking.value = true
            mainHandler.removeCallbacks(ampTicker)
            mainHandler.post(ampTicker)
            true
        }.getOrElse {
            runCatching { afd.close() }
            runCatching { player.release() }
            false
        }
    }

    private fun loadEnvelopes(): Map<String, VoiceEnvelope> {
        cachedEnvelopes?.let { return it }
        synchronized(Companion::class.java) {
            cachedEnvelopes?.let { return it }
            val parsed = runCatching {
                val raw = appContext.assets.open("${KairoVoiceLinesCatalog.ASSET_DIR}/manifest.json")
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val files = JSONObject(raw).optJSONArray("files") ?: return@runCatching emptyMap()
                buildMap<String, VoiceEnvelope>(files.length()) {
                    for (i in 0 until files.length()) {
                        val obj = files.getJSONObject(i)
                        val file = obj.optString("file", "")
                        val frameMs = obj.optInt("frame_ms", 80).coerceAtLeast(16)
                        val arr = obj.optJSONArray("envelope") ?: continue
                        if (file.isBlank() || arr.length() == 0) continue
                        val floats = FloatArray(arr.length()) { idx ->
                            (arr.optInt(idx, 0).coerceIn(0, 15)) / 15f
                        }
                        put(file, VoiceEnvelope(frameMs, floats))
                    }
                }
            }.getOrDefault(emptyMap())
            cachedEnvelopes = parsed
            return parsed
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
            _speakingAmplitude.value = 0f
            onFinished?.invoke()
            return
        }
        _isSpeaking.value = true
        _speakingAmplitude.value = 0.45f
        engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stop() {
        stopInternal(clearToken = true)
    }

    private fun stopInternal(clearToken: Boolean) {
        if (clearToken) activeToken++
        mainHandler.removeCallbacks(ampTicker)
        activeEnvelope = null
        pendingTtsText = null
        pendingCallback = null
        activeCallback = null
        releaseMediaPlayer()
        _isSpeaking.value = false
        _speakingAmplitude.value = 0f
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
