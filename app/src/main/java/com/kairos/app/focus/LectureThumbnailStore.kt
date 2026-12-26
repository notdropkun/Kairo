package com.kairos.app.focus

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.net.Uri
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Saves crisp 16:9 lecture banners (720x405) AND captured YouTube deep links / video IDs
 * extracted from MediaMetadata into `filesDir/lecture_thumbs/`. Provides off-main-thread
 * LruCache decoding plus one-tap deep link launch back to the lecture at any timestamp.
 */
object LectureThumbnailStore {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bitmapCache = object : LruCache<String, ImageBitmap>(24) {}
    private val youtubeIdRegex = Regex("^[A-Za-z0-9_-]{11}$")

    private fun hashKey(lectureKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(lectureKey.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun fileForLectureKey(context: Context, lectureKey: String): File {
        val dir = File(context.filesDir, "lecture_thumbs")
        return File(dir, "${hashKey(lectureKey)}.jpg")
    }

    private fun urlFileForLectureKey(context: Context, lectureKey: String): File {
        val dir = File(context.filesDir, "lecture_thumbs")
        return File(dir, "${hashKey(lectureKey)}.url")
    }

    fun resolveExistingPath(context: Context, lectureKey: String): String {
        val file = fileForLectureKey(context, lectureKey)
        return if (file.exists() && file.length() > 128L) file.absolutePath else ""
    }

    fun resolveSavedWatchUrl(context: Context, lectureKey: String): String {
        val file = urlFileForLectureKey(context, lectureKey)
        if (!file.exists()) return ""
        return runCatching { file.readText().trim() }.getOrDefault("")
    }

    fun buildOpenUrl(
        context: Context,
        lectureKey: String,
        title: String,
        channelName: String,
        timestampMs: Long = 0L
    ): Pair<String, Boolean> {
        val sec = (timestampMs / 1000L).coerceAtLeast(0L)
        val saved = resolveSavedWatchUrl(context, lectureKey)
        val videoId = youtubeVideoId(saved)
            ?: lectureKey.removePrefix("youtube:").takeIf { lectureKey.startsWith("youtube:") && youtubeIdRegex.matches(it) }
        if (videoId != null) return watchUri(videoId, sec).toString() to true
        val query = Uri.encode("${title.trim()} ${channelName.trim()}".trim())
        return "https://www.youtube.com/results?search_query=$query" to false
    }

    fun openLectureInYoutube(
        context: Context,
        lectureKey: String,
        title: String,
        channelName: String,
        timestampMs: Long = 0L
    ) {
        val (url, _) = buildOpenUrl(context, lectureKey, title, channelName, timestampMs)
        val uri = Uri.parse(url)
        val preferredClients = KairosMediaListenerService.KNOWN_YOUTUBE_PACKAGES
        for (pkg in preferredClients) {
            val appIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (appIntent.resolveActivity(context.packageManager) != null) {
                runCatching {
                    context.startActivity(appIntent)
                    return
                }
            }
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun saveFromMetadataIfMissing(
        context: Context,
        lectureKey: String,
        metadata: MediaMetadata
    ) {
        val target = fileForLectureKey(context, lectureKey)
        if (target.exists() && target.length() > 128L) return

        val rawBitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return

        if (rawBitmap.isRecycled || rawBitmap.width <= 0 || rawBitmap.height <= 0) return

        // Copy safely before handing off to IO thread so system MediaMetadata reuse can't recycle it
        val copy = runCatching {
            val config = rawBitmap.config ?: Bitmap.Config.ARGB_8888
            rawBitmap.copy(config, false)
        }.getOrNull() ?: return

        ioScope.launch {
            synchronized(this@LectureThumbnailStore) {
                try {
                    if (!target.exists() || target.length() <= 128L) {
                        val scaled = scaleToBannerSize(copy, maxW = 720, maxH = 405)
                        try {
                            writeAtomically(target) { check(scaled.compress(Bitmap.CompressFormat.JPEG, 86, it)) }
                        } finally {
                            if (scaled !== copy) scaled.recycle()
                        }
                    }
                } finally {
                    copy.recycle()
                }
            }
        }
    }

    fun youtubeVideoId(text: String): String? {
        val uri = Uri.parse(text.trim())
        if (uri.scheme !in setOf("https", "http") || uri.userInfo != null || uri.port != -1) return null
        val parts = uri.pathSegments
        val id = when (uri.host?.lowercase()) {
            "youtu.be" -> parts.singleOrNull()
            "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com" -> when {
                uri.path == "/watch" -> uri.getQueryParameters("v").singleOrNull()
                parts.size == 2 && parts.first() in setOf("shorts", "live", "embed") -> parts[1]
                else -> null
            }
            else -> null
        }
        return id?.takeIf(youtubeIdRegex::matches)
    }

    fun videoIdFromMetadata(metadata: MediaMetadata): String? =
        metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_URI)?.let(::youtubeVideoId)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.takeIf(youtubeIdRegex::matches)

    private fun watchUri(id: String, seconds: Long = 0): Uri = Uri.Builder()
        .scheme("https").authority("www.youtube.com").path("watch")
        .appendQueryParameter("v", id)
        .apply { if (seconds > 0) appendQueryParameter("t", "${seconds}s") }
        .build()

    suspend fun associateLink(context: Context, lectureKey: String, videoId: String): Boolean = withContext(Dispatchers.IO) {
        if (!youtubeIdRegex.matches(videoId)) return@withContext false
        synchronized(this@LectureThumbnailStore) {
            val existing = youtubeVideoId(resolveSavedWatchUrl(context, lectureKey))
            val identified = lectureKey.removePrefix("youtube:").takeIf { lectureKey.startsWith("youtube:") }
            if ((existing != null && existing != videoId) || (identified != null && identified != videoId)) {
                return@synchronized false
            }
            writeAtomically(urlFileForLectureKey(context, lectureKey)) {
                it.write(watchUri(videoId).toString().toByteArray())
            }
        }
    }

    private fun writeAtomically(target: File, write: (java.io.FileOutputStream) -> Unit): Boolean = runCatching {
        target.parentFile?.mkdirs()
        val file = AtomicFile(target)
        val output = file.startWrite()
        try {
            write(output)
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }.isSuccess

    private fun scaleToBannerSize(src: Bitmap, maxW: Int, maxH: Int): Bitmap {
        if (src.width <= maxW && src.height <= maxH) return src
        val ratio = minOf(maxW.toFloat() / src.width, maxH.toFloat() / src.height)
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    fun peekCached(path: String): ImageBitmap? {
        if (path.isBlank()) return null
        return bitmapCache.get(path)
    }

    fun loadCachedOrDecode(path: String): ImageBitmap? {
        if (path.isBlank()) return null
        bitmapCache.get(path)?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > 360 || bounds.outHeight / sample > 220) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(path, opts)?.asImageBitmap() ?: return null
        bitmapCache.put(path, decoded)
        return decoded
    }
}

@Composable
fun rememberLectureThumbnail(path: String): ImageBitmap? {
    val cached = if (path.isNotBlank()) LectureThumbnailStore.peekCached(path) else null
    val image by produceState(initialValue = cached, key1 = path) {
        if (path.isBlank()) {
            value = null
        } else if (value == null) {
            value = withContext(Dispatchers.IO) {
                LectureThumbnailStore.loadCachedOrDecode(path)
            }
        }
    }
    return image
}
