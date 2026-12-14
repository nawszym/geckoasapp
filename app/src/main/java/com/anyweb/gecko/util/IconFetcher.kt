package com.anyweb.gecko.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.File
import java.net.URI
import java.util.UUID
import kotlin.math.min

/**
 * Resolves a site icon (apple-touch-icon / rel=icon / og:image / favicon.ico), downloads it,
 * crops it square and stores a 256px PNG under filesDir/icons.
 */
class IconFetcher(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun fetchIcon(pageUrl: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val html = loadPage(pageUrl) ?: return@withContext null
            val doc = Jsoup.parse(html, pageUrl)

            val candidates = buildList {
                doc.selectFirst("link[rel=apple-touch-icon]")?.absUrl("href")?.ifBlank { null }?.let(::add)
                doc.select("link[rel~=(?i)icon]").forEach { element ->
                    element.absUrl("href").ifBlank { null }?.let(::add)
                }
                doc.selectFirst("meta[property=og:image]")?.attr("content")?.ifBlank { null }?.let { content ->
                    resolve(pageUrl, content)?.let(::add)
                }
                resolve(pageUrl, "/favicon.ico")?.let(::add)
            }

            for (candidate in candidates.distinct()) {
                val bitmap = downloadBitmap(candidate) ?: continue
                return@withContext saveIcon(bitmap)
            }
            null
        }.getOrNull()
    }

    /** Imports a user-picked image URI, crops it square and stores a 256px PNG under filesDir/icons. */
    suspend fun importFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ICON_BYTES) return@withContext null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext null

            val bitmap = decodeSampledBitmap(bytes) ?: return@withContext null
            saveIcon(bitmap)
        }.getOrNull()
    }

    private fun loadPage(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            if (body.contentLength() > MAX_PAGE_BYTES) return null
            body.string()
        }
    }

    private fun downloadBitmap(url: String): Bitmap? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                if (body.contentLength() > MAX_ICON_BYTES) return null
                val bytes = body.bytes()
                decodeSampledBitmap(bytes)
            }
        }.getOrNull()
    }

    private fun decodeSampledBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > ICON_SIZE * 2 || bounds.outHeight / sample > ICON_SIZE * 2) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun saveIcon(bitmap: Bitmap): String {
        val side = min(bitmap.width, bitmap.height)
        val square = Bitmap.createBitmap(
            bitmap,
            (bitmap.width - side) / 2,
            (bitmap.height - side) / 2,
            side,
            side,
        )
        val scaled = Bitmap.createScaledBitmap(square, ICON_SIZE, ICON_SIZE, true)

        val directory = File(context.filesDir, ICONS_DIR).apply { mkdirs() }
        val file = File(directory, "icon-${UUID.randomUUID()}.png")
        file.outputStream().use { output ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        return file.absolutePath
    }

    private fun resolve(baseUrl: String, reference: String): String? =
        runCatching { URI(baseUrl).resolve(reference).toString() }.getOrNull()

    companion object {
        private const val ICONS_DIR = "icons"
        private const val ICON_SIZE = 256
        private const val MAX_PAGE_BYTES = 4L * 1024 * 1024
        private const val MAX_ICON_BYTES = 8L * 1024 * 1024
        private const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0"

        /** Deletes a single icon file if it lives inside the app's icons directory. */
        fun deleteIcon(context: Context, path: String?) {
            if (path.isNullOrBlank()) return
            runCatching {
                val iconsDir = File(context.filesDir, ICONS_DIR).canonicalFile
                val file = File(path).canonicalFile
                if (file.parentFile == iconsDir && file.isFile) {
                    file.delete()
                }
            }
        }

        /** Removes icon files under filesDir/icons that are no longer referenced by any app. */
        fun pruneUnusedIcons(context: Context, activePaths: Set<String>) {
            runCatching {
                val iconsDir = File(context.filesDir, ICONS_DIR)
                if (!iconsDir.isDirectory) return
                val keepCanonical = activePaths.mapNotNullTo(mutableSetOf()) { path ->
                    runCatching { File(path).canonicalPath }.getOrNull()
                }
                iconsDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.canonicalPath !in keepCanonical) {
                        file.delete()
                    }
                }
            }
        }
    }
}
