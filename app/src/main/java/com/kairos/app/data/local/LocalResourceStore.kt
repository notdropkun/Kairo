package com.kairos.app.data.local

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.util.UUID

data class ImportedLocalFile(
    val relativePath: String,
    val originalFileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String
)

/**
 * Copies user-picked SAF documents into app-controlled storage (`filesDir/local_resources/`)
 * so resources remain accessible offline and survive complete-state Backup & Restore without stale URIs.
 */
object LocalResourceStore {

    const val DIR_NAME = "local_resources"

    fun rootDir(context: Context): File =
        File(context.applicationContext.filesDir, DIR_NAME).apply { mkdirs() }

    fun resolveFile(context: Context, relativePath: String): File? {
        if (relativePath.isBlank()) return null
        val root = rootDir(context).canonicalFile
        val target = File(root, relativePath).canonicalFile
        if (!target.path.startsWith(root.path + File.separator)) return null
        return target
    }

    fun exists(context: Context, relativePath: String): Boolean {
        val file = resolveFile(context, relativePath) ?: return false
        return file.exists() && file.isFile
    }

    fun importFromUri(context: Context, uri: Uri): ImportedLocalFile? {
        val cr = context.contentResolver
        val originalName = queryDisplayName(context, uri) ?: "resource_${System.currentTimeMillis()}"
        val safeName = originalName.replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(80).ifBlank { "resource" }
        val mime = cr.getType(uri) ?: "application/octet-stream"
        val relPath = "${UUID.randomUUID()}_$safeName"
        val target = resolveFile(context, relPath) ?: return null

        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            cr.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        totalBytes += read
                    }
                }
            } ?: return null

            val hashHex = digest.digest().joinToString("") { "%02x".format(it) }
            ImportedLocalFile(
                relativePath = relPath,
                originalFileName = originalName,
                mimeType = mime,
                sizeBytes = totalBytes,
                sha256 = hashHex
            )
        }.onFailure {
            runCatching { target.delete() }
        }.getOrNull()
    }

    fun deleteFile(context: Context, relativePath: String): Boolean {
        val file = resolveFile(context, relativePath) ?: return false
        return if (file.exists()) file.delete() else true
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
    }
}
