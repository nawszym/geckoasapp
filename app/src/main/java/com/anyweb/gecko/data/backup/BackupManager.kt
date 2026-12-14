package com.anyweb.gecko.data.backup

import android.content.Context
import android.util.Base64
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.ExtensionEntity
import com.anyweb.gecko.data.db.UserAgentMode
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.util.IconFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Exports every web app, container and extension record into a single JSON document.
 * Site icons are inlined as base64 so a backup is a self-contained file.
 */
class BackupManager(
    private val context: Context,
    private val repository: WebAppRepository,
) {

    data class ImportResult(val containers: Int, val apps: Int, val extensions: Int)

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val containers = repository.allContainers()
        val apps = repository.allWebApps()
        val extensions = repository.allExtensions()

        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("containers", JSONArray().apply {
                containers.forEach { container ->
                    put(JSONObject().apply {
                        put("id", container.id)
                        put("name", container.name)
                        put("colorArgb", container.colorArgb)
                        put("isPrivate", container.isPrivate)
                        put("createdAt", container.createdAt)
                    })
                }
            })
            put("webApps", JSONArray().apply {
                apps.forEach { app ->
                    put(JSONObject().apply {
                        put("id", app.id)
                        put("name", app.name)
                        put("startUrl", app.startUrl)
                        put("containerId", app.containerId)
                        put("useIsolatedContext", app.useIsolatedContext)
                        put("userAgentMode", app.userAgentMode.name)
                        put("customUserAgent", app.customUserAgent ?: JSONObject.NULL)
                        put("isFullscreen", app.isFullscreen)
                        put("keepScreenOn", app.keepScreenOn)
                        put("allowExternalLinks", app.allowExternalLinks)
                        put("pageZoomPercent", app.pageZoomPercent)
                        put("customCss", app.customCss)
                        put("customJs", app.customJs)
                        put("sortOrder", app.sortOrder)
                        put("createdAt", app.createdAt)
                        put("lastLaunchedAt", app.lastLaunchedAt ?: JSONObject.NULL)
                        put("iconBase64", readIconBase64(app.iconPath))
                    })
                }
            })
            put("extensions", JSONArray().apply {
                extensions.forEach { extension ->
                    put(JSONObject().apply {
                        put("extensionId", extension.extensionId)
                        put("name", extension.name)
                        put("version", extension.version)
                        put("sourceUri", extension.sourceUri ?: JSONObject.NULL)
                        put("enabled", extension.enabled)
                        put("installedAt", extension.installedAt)
                    })
                }
            })
        }
        root.toString(2)
    }

    suspend fun importJson(json: String): ImportResult = withContext(Dispatchers.IO) {
        val root = JSONObject(json)
        require(root.optString("format") in ACCEPTED_FORMATS) { "Not a GeckoAsApp backup" }
        require(root.optInt("version", 0) in 1..VERSION) { "Unsupported backup version" }

        val containers = root.optJSONArray("containers").orEmpty().mapObjects { item ->
            ContainerEntity(
                id = item.getString("id"),
                name = item.optString("name", "Container"),
                colorArgb = item.optInt("colorArgb", WebAppRepository.DEFAULT_CONTAINER_COLOR),
                isPrivate = item.optBoolean("isPrivate", false),
                createdAt = item.optLong("createdAt", System.currentTimeMillis()),
            )
        }

        val apps = root.optJSONArray("webApps").orEmpty().mapObjects { item ->
            WebAppEntity(
                id = item.optLong("id", 0L),
                name = item.getString("name"),
                startUrl = item.getString("startUrl"),
                iconPath = restoreIcon(item.optString("iconBase64", "")),
                containerId = item.optString("containerId", WebAppRepository.DEFAULT_CONTAINER_ID),
                useIsolatedContext = item.optBoolean("useIsolatedContext", false),
                userAgentMode = runCatching {
                    UserAgentMode.valueOf(item.optString("userAgentMode", UserAgentMode.DESKTOP.name))
                }.getOrDefault(UserAgentMode.DESKTOP),
                customUserAgent = item.optString("customUserAgent", "").ifBlank { null },
                isFullscreen = item.optBoolean("isFullscreen", false),
                keepScreenOn = item.optBoolean("keepScreenOn", false),
                allowExternalLinks = item.optBoolean("allowExternalLinks", true),
                pageZoomPercent = item.optInt("pageZoomPercent", 100).coerceIn(50, 200),
                customCss = item.optString("customCss", ""),
                customJs = item.optString("customJs", ""),
                sortOrder = item.optInt("sortOrder", 0),
                createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                lastLaunchedAt = item.optLong("lastLaunchedAt", 0L).takeIf { it > 0 },
            )
        }

        // Guarantee every app points at an existing container.
        val containerIds = containers.mapTo(mutableSetOf()) { it.id }
        val fallback = containers.firstOrNull()?.id ?: WebAppRepository.DEFAULT_CONTAINER_ID
        val finalContainers = containers.ifEmpty {
            listOf(
                ContainerEntity(
                    id = WebAppRepository.DEFAULT_CONTAINER_ID,
                    name = "Home",
                    colorArgb = WebAppRepository.DEFAULT_CONTAINER_COLOR,
                ),
            )
        }
        val finalApps = apps.map { app ->
            if (app.containerId in containerIds) app else app.copy(containerId = fallback)
        }

        val extensions = root.optJSONArray("extensions").orEmpty().mapObjects { item ->
            ExtensionEntity(
                extensionId = item.getString("extensionId"),
                name = item.optString("name", "Extension"),
                version = item.optString("version", "0"),
                sourceUri = item.optString("sourceUri", "").ifBlank { null },
                enabled = item.optBoolean("enabled", true),
                installedAt = item.optLong("installedAt", System.currentTimeMillis()),
            )
        }

        repository.replaceAll(finalContainers, finalApps, extensions)
        IconFetcher.pruneUnusedIcons(context, finalApps.mapNotNull { it.iconPath }.toSet())
        ImportResult(finalContainers.size, finalApps.size, extensions.size)
    }

    private fun readIconBase64(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.isFile || file.length() > MAX_ICON_BYTES) return null
        return runCatching {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun restoreIcon(base64: String): String? {
        if (base64.isBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty() || bytes.size > MAX_ICON_BYTES) return null
            val directory = File(context.filesDir, ICONS_DIR).apply { mkdirs() }
            val file = File(directory, "icon-${UUID.randomUUID()}.png")
            file.writeBytes(bytes)
            file.absolutePath
        }.getOrNull()
    }

    private fun JSONArray?.orEmpty(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { index -> optJSONObject(index) }
    }

    private fun <T> List<JSONObject>.mapObjects(transform: (JSONObject) -> T): List<T> =
        map(transform)

    companion object {
        private const val FORMAT = "geckoasapp.backup"
        private val ACCEPTED_FORMATS = setOf(FORMAT, "anyweb.backup")
        private const val VERSION = 1
        private const val ICONS_DIR = "icons"
        private const val MAX_ICON_BYTES = 2 * 1024 * 1024
    }
}
