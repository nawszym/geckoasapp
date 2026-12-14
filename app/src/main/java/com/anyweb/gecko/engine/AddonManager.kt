package com.anyweb.gecko.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Management of Firefox WebExtensions installed by the user (.xpi files and
 * addons.mozilla.org). The bundled CSS/JS injector is built in, so it is not
 * listed here.
 */
object AddonManager {

    data class Entry(
        val extension: WebExtension,
        val id: String,
        val name: String,
        val version: String,
        val description: String,
        val enabled: Boolean,
        val optionsPageUrl: String? = null,
    )

    private var promptsInstalled = false

    private val amoPageRegex = Regex(
        """^https?://addons\.mozilla\.org/(?:[^/]+/)?(?:firefox|android)/addon/([^/?#]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** Extracts the AMO add-on slug if [url] points to an addons.mozilla.org listing page. */
    fun extractAmoSlug(url: String): String? =
        amoPageRegex.find(url.trim())?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }

    /**
     * Resolves an addons.mozilla.org listing page URL to its direct signed `.xpi` download URL
     * via the public AMO v5 API. Direct `.xpi` URLs are returned unchanged.
     */
    suspend fun resolveInstallUrl(rawUrl: String): String? = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        val slug = extractAmoSlug(trimmed) ?: return@withContext trimmed

        runCatching {
            val apiUrl = "https://addons.mozilla.org/api/v5/addons/addon/$slug/"
            val request = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val json = JSONObject(response.body.string())
                val currentVersion = json.optJSONObject("current_version") ?: return@withContext null
                currentVersion.optJSONObject("file")?.optString("url")?.takeIf { it.isNotBlank() }
                    ?: currentVersion.optJSONArray("files")
                        ?.optJSONObject(0)
                        ?.optString("url")
                        ?.takeIf { it.isNotBlank() }
            }
        }.getOrNull()
    }

    /** The permission prompt delegate is shared by every install and asked only once. */
    fun ensurePromptDelegate(runtime: GeckoRuntime) {
        if (promptsInstalled) return
        promptsInstalled = true
        runtime.webExtensionController.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                AddonPrompts.offer(InstallRequest(
                    name = extension.metaData.name ?: extension.id,
                    permissions = permissions.toList(),
                    origins = origins.toList(),
                    result = result,
                ))
                return result
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.ALLOW)

            override fun onUpdatePrompt(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<AllowOrDeny> = GeckoResult.fromValue(AllowOrDeny.ALLOW)
        }
    }

    fun list(runtime: GeckoRuntime, onResult: (List<Entry>) -> Unit) {
        runtime.webExtensionController.list().accept(
            { extensions ->
                onResult(
                    extensions
                        ?.filterNot { it.isBuiltIn }
                        ?.map { extension ->
                            Entry(
                                extension = extension,
                                id = extension.id,
                                name = extension.metaData.name ?: extension.id,
                                version = extension.metaData.version.orEmpty(),
                                description = extension.metaData.description.orEmpty(),
                                enabled = extension.metaData.enabled,
                                optionsPageUrl = extension.metaData.optionsPageUrl?.takeIf { it.isNotBlank() },
                            )
                        }
                        ?.sortedBy { it.name.lowercase() }
                        ?: emptyList(),
                )
            },
            { onResult(emptyList()) },
        )
    }

    fun installFromFile(runtime: GeckoRuntime, file: File, onResult: (WebExtension?) -> Unit) {
        ensurePromptDelegate(runtime)
        runtime.webExtensionController
            .install(file.toURI().toString(), WebExtensionController.INSTALLATION_METHOD_FROM_FILE)
            .accept({ onResult(it) }, { onResult(null) })
    }

    fun installFromUrl(runtime: GeckoRuntime, url: String, onResult: (WebExtension?) -> Unit) {
        ensurePromptDelegate(runtime)
        runtime.webExtensionController
            .install(url, WebExtensionController.INSTALLATION_METHOD_MANAGER)
            .accept({ onResult(it) }, { onResult(null) })
    }

    fun uninstall(runtime: GeckoRuntime, extension: WebExtension, onResult: (Boolean) -> Unit) {
        runtime.webExtensionController.uninstall(extension)
            .accept({ onResult(true) }, { onResult(false) })
    }

    fun setEnabled(
        runtime: GeckoRuntime,
        extension: WebExtension,
        enabled: Boolean,
        onResult: (Boolean) -> Unit,
    ) {
        val controller = runtime.webExtensionController
        val request = if (enabled) {
            controller.enable(extension, WebExtensionController.EnableSource.USER)
        } else {
            controller.disable(extension, WebExtensionController.EnableSource.USER)
        }
        request.accept({ onResult(true) }, { onResult(false) })
    }
}

/** A pending install confirmation that the Compose UI resolves. */
class InstallRequest(
    val name: String,
    val permissions: List<String>,
    val origins: List<String>,
    val result: GeckoResult<WebExtension.PermissionPromptResponse>,
)

object AddonPrompts {

    var request by mutableStateOf<InstallRequest?>(null)
        private set

    fun offer(pending: InstallRequest) {
        request = pending
    }

    fun resolve(allow: Boolean) {
        val pending = request ?: return
        request = null
        pending.result.complete(
            WebExtension.PermissionPromptResponse(allow, allow, false),
        )
    }
}
