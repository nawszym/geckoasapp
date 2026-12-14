package com.anyweb.gecko.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.WebResponse
import java.net.URLDecoder
import java.util.UUID

/**
 * Writes a GeckoView [WebResponse] body into the shared Downloads collection.
 */
object Downloader {

    suspend fun save(context: Context, response: WebResponse): String = withContext(Dispatchers.IO) {
        val body = response.body ?: error("The response has no body")
        val mimeType = response.headers.entries
            .firstOrNull { it.key.equals("content-type", ignoreCase = true) }
            ?.value
            ?.substringBefore(';')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "application/octet-stream"

        val fileName = fileNameFor(response, mimeType)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Cannot create a downloads entry")

        try {
            resolver.openOutputStream(target)?.use { output ->
                body.use { input -> input.copyTo(output) }
            } ?: error("Cannot open the downloads entry")

            resolver.update(
                target,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            fileName
        } catch (error: Throwable) {
            runCatching { resolver.delete(target, null, null) }
            throw error
        }
    }

    private fun fileNameFor(response: WebResponse, mimeType: String): String {
        val disposition = response.headers.entries
            .firstOrNull { it.key.equals("content-disposition", ignoreCase = true) }
            ?.value

        val fromHeader = disposition?.let { value ->
            Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
                .find(value)
                ?.groupValues
                ?.getOrNull(1)
                ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
                ?: Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
                    .find(value)
                    ?.groupValues
                    ?.getOrNull(1)
        }

        val raw = fromHeader
            ?: Uri.parse(response.uri).lastPathSegment
            ?: "download"

        val sanitized = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
            .take(120)
            .ifBlank { "download" }

        if (sanitized.contains('.')) return sanitized

        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
        return if (extension.isNullOrBlank()) {
            "${sanitized}-${UUID.randomUUID().toString().take(8)}"
        } else {
            "$sanitized.$extension"
        }
    }
}
