package com.kairos.app.focus

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Listens to active MediaSessions on Android for stock YouTube AND patched/alternative clients
 * (Morphe YouTube, ReVanced, RVX, NewPipe, Vanced) to auto-capture lecture title, channel name,
 * duration, playback state, and live video position.
 */
class KairosMediaListenerService : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            emitCurrentControllerState()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            emitCurrentControllerState()
        }

        override fun onSessionDestroyed() {
            detachActiveController()
            MediaSessionBridge.publish(null)
            rescanSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = mgr
        MediaSessionBridge.refreshSessionsAction = { rescanSessions() }
        rescanSessions()
    }

    override fun onListenerDisconnected() {
        MediaSessionBridge.refreshSessionsAction = null
        detachActiveController()
        MediaSessionBridge.publish(null)
        super.onListenerDisconnected()
    }

    private fun rescanSessions() {
        if (!MediaSessionBridge.captureEnabled) {
            detachActiveController()
            clearFallbackIdentity()
            MediaSessionBridge.publish(null)
            return
        }
        val mgr = sessionManager ?: getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = mgr
        val component = ComponentName(this, KairosMediaListenerService::class.java)
        runCatching {
            val active = mgr.getActiveSessions(component)
            bindYoutubeController(active)
        }.onFailure { err ->
            android.util.Log.e("KairosMedia", "rescanSessions failed", err)
        }
    }

    private fun bindYoutubeController(controllers: List<MediaController>) {
        if (!MediaSessionBridge.captureEnabled) return
        val ytControllers = controllers.filter { isYoutubeClientPackage(it.packageName) }
        val preferred = ytControllers.firstOrNull { ctrl ->
            val st = ctrl.playbackState?.state
            st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
        } ?: ytControllers.firstOrNull()

        if (preferred == null) {
            detachActiveController()
            MediaSessionBridge.publish(null)
            return
        }

        if (activeController?.sessionToken == preferred.sessionToken) {
            emitCurrentControllerState()
            return
        }

        detachActiveController()
        activeController = preferred
        preferred.registerCallback(controllerCallback)
        MediaSessionBridge.pauseAction = { runCatching { preferred.transportControls.pause() } }
        MediaSessionBridge.resumeAction = { runCatching { preferred.transportControls.play() } }
        emitCurrentControllerState()
    }

    private fun detachActiveController() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        MediaSessionBridge.pauseAction = null
        MediaSessionBridge.resumeAction = null
    }

    private fun emitCurrentControllerState() {
        val controller = activeController ?: return
        MediaSessionBridge.publish(readSnapshot(this, controller))
    }

    companion object {
        val KNOWN_YOUTUBE_PACKAGES = listOf(
            "app.morphe.android.youtube",
            "app.revanced.android.youtube",
            "app.rvx.android.youtube",
            "com.google.android.youtube",
            "com.vanced.android.youtube",
            "org.schabi.newpipe"
        )

        fun isYoutubeClientPackage(pkg: String): Boolean = pkg in KNOWN_YOUTUBE_PACKAGES

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val component = ComponentName(context, KairosMediaListenerService::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == component }
        }

        /**
         * Direct poll usable from FocusCoordinator even if NotificationListenerService hasn't
         * re-triggered onListenerConnected() after an app update or process restart.
         */
        fun pollSnapshotDirectly(context: Context): YoutubeMediaSnapshot? {
            if (!MediaSessionBridge.captureEnabled || !isEnabled(context)) return null
            val mgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val component = ComponentName(context, KairosMediaListenerService::class.java)
            val controllers = runCatching { mgr.getActiveSessions(component) }.getOrNull().orEmpty()
            val ytControllers = controllers.filter { isYoutubeClientPackage(it.packageName) }
            val preferred = ytControllers.firstOrNull { ctrl ->
                val st = ctrl.playbackState?.state
                st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING
            } ?: ytControllers.firstOrNull() ?: return null

            MediaSessionBridge.pauseAction = { runCatching { preferred.transportControls.pause() } }
            MediaSessionBridge.resumeAction = { runCatching { preferred.transportControls.play() } }

            return readSnapshot(context, preferred)
        }

        private var lastFallbackController: MediaSession.Token? = null
        private var lastFallbackSource: FallbackLectureIdentity? = null
        private var lastFallbackKey: String = ""

        @Synchronized
        private fun clearFallbackIdentity() {
            lastFallbackController = null
            lastFallbackSource = null
            lastFallbackKey = ""
        }

        @Synchronized
        private fun readSnapshot(context: Context, controller: MediaController): YoutubeMediaSnapshot? {
            if (!MediaSessionBridge.captureEnabled) return null
            val metadata = controller.metadata ?: return null
            val title = (metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)).orEmpty().trim()
            if (title.isEmpty()) return null
            val channel = (metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_AUTHOR)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)).orEmpty().trim()
            val duration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
            val playback = controller.playbackState
            val isPlaying = playback?.state == PlaybackState.STATE_PLAYING
            val positionKnown = playback != null && playback.position >= 0L
            val position = playback?.position?.coerceAtLeast(0L) ?: 0L
            val speed = playback?.playbackSpeed ?: 0f
            val observedAt = SystemClock.elapsedRealtime()
            val sampledAt = playback?.lastPositionUpdateTime?.takeIf { it in 1..observedAt } ?: observedAt
            val videoId = LectureThumbnailStore.videoIdFromMetadata(metadata)
            val key = if (videoId != null) {
                clearFallbackIdentity()
                "youtube:$videoId"
            } else {
                val source = FallbackLectureIdentity(
                    title = title,
                    channel = channel.takeIf { it.isNotEmpty() },
                    mediaId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.trim()?.takeIf { it.isNotEmpty() },
                    queueItemId = playback?.activeQueueItemId?.takeIf { it >= 0L }
                )
                val refined = lastFallbackSource?.takeIf { lastFallbackController == controller.sessionToken }
                    ?.refineWith(source)
                if (refined == null) {
                    lastFallbackKey = "unidentified:${java.util.UUID.randomUUID()}"
                }
                lastFallbackController = controller.sessionToken
                lastFallbackSource = refined ?: source
                lastFallbackKey
            }
            LectureThumbnailStore.saveFromMetadataIfMissing(context, key, metadata)
            return YoutubeMediaSnapshot(
                packageName = controller.packageName, title = title,
                channelName = (if (videoId == null) lastFallbackSource?.channel else null) ?: channel,
                durationMs = duration, positionMs = if (duration > 0) position.coerceIn(0, duration) else position,
                isPlaying = isPlaying, lectureKey = key, positionKnown = positionKnown, playbackSpeed = speed,
                observedElapsedMs = sampledAt
            )
        }
    }
}
