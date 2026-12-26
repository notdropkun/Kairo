package com.kairos.app.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kairos.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

internal sealed interface UpdateCheckOutcome {
    data class UpToDate(val version: String) : UpdateCheckOutcome
    data class UpdateAvailable(
        val version: String,
        val notes: String,
        val asset: ApkAsset
    ) : UpdateCheckOutcome
    data class Error(val message: String) : UpdateCheckOutcome
}

internal sealed interface UpdateDownloadOutcome {
    data class ReadyToInstall(val version: String, val apkFile: File) : UpdateDownloadOutcome
    data class Error(val message: String) : UpdateDownloadOutcome
}

internal sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object NeedsUnknownSourcePermission : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

internal data class ApkAsset(val name: String, val downloadUrl: String, val sizeBytes: Long = 0L)

/**
 * User-initiated GitHub Releases in-app updater (adapted from IRL's AppUpdater).
 * Never falls back to opening a web browser or GitHub webpage.
 */
internal object AppUpdater {
    const val GITHUB_RELEASE_URL = "https://github.com/notdropkun/Kairo/releases/latest"
    private const val UPDATES_DIR = "updates"
    private const val APK_FILE_NAME = "kairo-update.apk"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 30_000

    @Volatile
    private var pendingCleanupAfterInstall: File? = null

    fun apiUrlFromReleaseUrl(releaseUrl: String = GITHUB_RELEASE_URL): String? {
        val clean = releaseUrl.trim()
        val match = Regex("^https://github\\.com/([^/]+)/([^/]+)/releases(?:/latest)?/?$").find(clean)
            ?: return null
        val (owner, repo) = match.destructured
        return "https://api.github.com/repos/$owner/$repo/releases/latest"
    }

    fun parseVersionParts(raw: String): List<Int>? {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        if (trimmed.isEmpty()) return null
        val segments = trimmed.split('.')
        val numbers = segments.map { it.toIntOrNull() ?: return null }
        return numbers.ifEmpty { null }
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val left = parseVersionParts(candidate) ?: return false
        val right = parseVersionParts(current) ?: return false
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return l > r
        }
        return false
    }

    fun selectApkAsset(assets: List<ApkAsset>): ApkAsset? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) &&
                it.downloadUrl.startsWith("https://") &&
                !it.name.contains("androidTest", ignoreCase = true) &&
                !it.name.contains("debug", ignoreCase = true) &&
                !it.name.contains("unsigned", ignoreCase = true)
        }
        if (apks.isEmpty()) return null
        return apks.firstOrNull { it.name.contains("Kairo-v", ignoreCase = true) }
            ?: apks.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apks.first()
    }

    suspend fun checkLatestRelease(
        releaseUrl: String = GITHUB_RELEASE_URL,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val apiUrl = apiUrlFromReleaseUrl(releaseUrl)
            ?: return@withContext UpdateCheckOutcome.Error("No GitHub repository is configured for updates.")

        val releaseJson = try {
            fetchText(apiUrl)
        } catch (error: Exception) {
            return@withContext UpdateCheckOutcome.Error(
                error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Could not reach GitHub Releases."
            )
        }

        val root = runCatching { JSONObject(releaseJson) }.getOrNull()
            ?: return@withContext UpdateCheckOutcome.Error("Invalid release metadata returned by GitHub.")
        val tagName = root.optString("tag_name").trim()
        val displayVersion = tagName.removePrefix("v").removePrefix("V").ifBlank { currentVersion }
        if (!isNewerVersion(tagName, currentVersion)) {
            return@withContext UpdateCheckOutcome.UpToDate(currentVersion)
        }

        val assetsArray = root.optJSONArray("assets")
        val assets = buildList {
            if (assetsArray != null) {
                for (i in 0 until assetsArray.length()) {
                    val obj = assetsArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name")
                    val url = obj.optString("browser_download_url")
                    val size = obj.optLong("size", 0L)
                    if (name.isNotBlank() && url.isNotBlank()) {
                        add(ApkAsset(name, url, size))
                    }
                }
            }
        }
        val selected = selectApkAsset(assets)
            ?: return@withContext UpdateCheckOutcome.Error("Release v$displayVersion has no signed APK attached yet.")

        val notes = root.optString("body").trim().take(600)
        UpdateCheckOutcome.UpdateAvailable(displayVersion, notes, selected)
    }

    suspend fun downloadApk(
        context: Context,
        version: String,
        asset: ApkAsset,
        onProgress: (fraction: Float, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): UpdateDownloadOutcome = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
        cleanupStaleUpdates(context)
        val apkFile = File(updatesDir, APK_FILE_NAME)
        val tempFile = File(updatesDir, "$APK_FILE_NAME.part")
        return@withContext try {
            downloadFile(asset.downloadUrl, tempFile, asset.sizeBytes, onProgress)
            if (apkFile.exists()) apkFile.delete()
            if (!tempFile.renameTo(apkFile)) {
                tempFile.copyTo(apkFile, overwrite = true)
                tempFile.delete()
            }
            if (!apkFile.isFile || apkFile.length() == 0L) {
                UpdateDownloadOutcome.Error("Downloaded update file was empty.")
            } else {
                UpdateDownloadOutcome.ReadyToInstall(version, apkFile)
            }
        } catch (error: Exception) {
            tempFile.delete()
            UpdateDownloadOutcome.Error(
                error.localizedMessage?.takeIf { it.isNotBlank() } ?: "APK download failed."
            )
        }
    }

    fun launchInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                context.startActivity(permissionIntent)
                InstallLaunchResult.NeedsUnknownSourcePermission
            }.getOrElse {
                InstallLaunchResult.Failed("Open Android Settings and allow Kairo to install unknown apps.")
            }
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(installIntent)
            // Defer deletion until the app resumes from the system package installer so the
            // installer finishes reading the FileProvider stream without a parse error.
            pendingCleanupAfterInstall = apkFile
            InstallLaunchResult.Launched
        }.getOrElse {
            InstallLaunchResult.Failed("Could not open Android's package installer.")
        }
    }

    /** Called from MainActivity.onResume() once the user returns from the installer or settings. */
    fun consumePendingCleanup(context: Context) {
        val file = pendingCleanupAfterInstall ?: return
        pendingCleanupAfterInstall = null
        runCatching { file.delete() }
        cleanupStaleUpdates(context)
    }

    fun cleanupStaleUpdates(context: Context) {
        val dir = File(context.cacheDir, UPDATES_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { f ->
            if (f != pendingCleanupAfterInstall && f.isFile) {
                runCatching { f.delete() }
            }
        }
    }

    private fun fetchText(urlString: String): String {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Kairo-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("GitHub returned HTTP $code.")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadFile(
        urlString: String,
        target: File,
        expectedBytes: Long,
        onProgress: (Float, Long, Long) -> Unit
    ) {
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Kairo-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("Download failed with HTTP $code.")
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: expectedBytes
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val frac = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                        onProgress(frac, downloaded, total)
                    }
                }
            }
            onProgress(1f, downloaded, maxOf(total, downloaded))
        } finally {
            connection.disconnect()
        }
    }
}
