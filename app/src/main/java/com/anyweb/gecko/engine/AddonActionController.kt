package com.anyweb.gecko.engine

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import java.util.concurrent.ConcurrentHashMap

/**
 * UI-ready snapshot of an enabled user add-on for a specific [GeckoSession].
 */
data class AddonActionItem(
    val extensionId: String,
    val extension: WebExtension,
    val name: String,
    val title: String,
    val action: WebExtension.Action?,
    val badgeText: String?,
    val badgeBackgroundColor: Int?,
    val badgeTextColor: Int?,
    val icon: Bitmap?,
    val optionsPageUrl: String?,
)

/**
 * Callbacks implemented by the foreground [WebAppScreen] so add-ons can open
 * browser-action popups, options pages or new tabs inside the web app overlay.
 */
interface AddonUiHost {
    fun openAddonPopup(title: String): GeckoSession
    fun openAddonUrl(url: String, title: String)
}

/**
 * Tracks default (extension-wide) WebExtension actions and routes popup / tab / options
 * requests from GeckoView to the currently visible [AddonUiHost].
 */
object AddonActionBridge {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val defaultBrowserActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val defaultPageActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val wiredExtensionIds = ConcurrentHashMap.newKeySet<String>()
    private val listeners = ConcurrentHashMap.newKeySet<() -> Unit>()

    @Volatile
    private var activeHost: AddonUiHost? = null

    fun setActiveHost(host: AddonUiHost?) {
        activeHost = host
    }

    fun clearActiveHost(host: AddonUiHost) {
        if (activeHost === host) {
            activeHost = null
        }
    }

    fun defaultBrowserAction(extensionId: String): WebExtension.Action? =
        defaultBrowserActions[extensionId]

    fun defaultPageAction(extensionId: String): WebExtension.Action? =
        defaultPageActions[extensionId]

    fun ensureExtensionDelegates(extension: WebExtension) {
        if (!wiredExtensionIds.add(extension.id)) return

        extension.setActionDelegate(object : WebExtension.ActionDelegate {
            override fun onBrowserAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action,
            ) {
                if (session == null) {
                    defaultBrowserActions[ext.id] = action
                    notifyListeners()
                }
            }

            override fun onPageAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action,
            ) {
                if (session == null) {
                    defaultPageActions[ext.id] = action
                    notifyListeners()
                }
            }

            override fun onTogglePopup(
                ext: WebExtension,
                action: WebExtension.Action,
            ): GeckoResult<GeckoSession> = openPopupSession(ext, action)

            override fun onOpenPopup(
                ext: WebExtension,
                action: WebExtension.Action,
            ): GeckoResult<GeckoSession> = openPopupSession(ext, action)
        })

        extension.setTabDelegate(object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails,
            ): GeckoResult<GeckoSession> {
                val host = activeHost ?: return GeckoResult.fromValue(null)
                val result = GeckoResult<GeckoSession>()
                mainHandler.post {
                    val title = source.metaData.name ?: source.id
                    result.complete(host.openAddonPopup(title))
                }
                return result
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                val url = source.metaData.optionsPageUrl?.takeIf { it.isNotBlank() } ?: return
                val host = activeHost ?: return
                mainHandler.post {
                    host.openAddonUrl(url, source.metaData.name ?: source.id)
                }
            }
        })
    }

    fun addDefaultChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeDefaultChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun openPopupSession(
        extension: WebExtension,
        action: WebExtension.Action,
    ): GeckoResult<GeckoSession> {
        val host = activeHost ?: return GeckoResult.fromValue(null)
        val result = GeckoResult<GeckoSession>()
        mainHandler.post {
            val title = action.title?.takeIf { it.isNotBlank() }
                ?: extension.metaData.name
                ?: extension.id
            result.complete(host.openAddonPopup(title))
        }
        return result
    }

    private fun notifyListeners() {
        mainHandler.post {
            listeners.forEach { it.invoke() }
        }
    }
}

/**
 * Binds enabled user WebExtensions to a single [GeckoSession] and exposes a reactive list
 * of [AddonActionItem]s with live badge counts and icons for that tab.
 */
class SessionAddonController(
    private val runtime: GeckoRuntime,
    private val session: GeckoSession,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _items = MutableStateFlow<List<AddonActionItem>>(emptyList())
    val items: StateFlow<List<AddonActionItem>> = _items.asStateFlow()

    private val entries = LinkedHashMap<String, AddonManager.Entry>()
    private val sessionBrowserActions = HashMap<String, WebExtension.Action>()
    private val sessionPageActions = HashMap<String, WebExtension.Action>()
    private val icons = HashMap<String, Bitmap>()
    private val iconRequestsInFlight = HashSet<String>()

    private var disposed = false
    private val defaultListener: () -> Unit = { rebuildList() }

    init {
        AddonActionBridge.addDefaultChangeListener(defaultListener)
        refresh()
    }

    fun refresh() {
        if (disposed) return
        AddonManager.list(runtime) { list ->
            mainHandler.post {
                if (disposed) return@post
                val enabled = list.filter { it.enabled }
                val activeIds = enabled.mapTo(mutableSetOf()) { it.id }

                // Clean up stale entries from uninstalled/disabled add-ons.
                entries.keys.retainAll(activeIds)
                sessionBrowserActions.keys.retainAll(activeIds)
                sessionPageActions.keys.retainAll(activeIds)

                enabled.forEach { entry ->
                    entries[entry.id] = entry
                    val ext = entry.extension
                    AddonActionBridge.ensureExtensionDelegates(ext)

                    session.webExtensionController.setActionDelegate(
                        ext,
                        object : WebExtension.ActionDelegate {
                            override fun onBrowserAction(
                                extension: WebExtension,
                                targetSession: GeckoSession?,
                                action: WebExtension.Action,
                            ) {
                                if (disposed) return
                                mainHandler.post {
                                    if (disposed) return@post
                                    sessionBrowserActions[extension.id] = action
                                    loadIconIfNeeded(extension, action)
                                    rebuildList()
                                }
                            }

                            override fun onPageAction(
                                extension: WebExtension,
                                targetSession: GeckoSession?,
                                action: WebExtension.Action,
                            ) {
                                if (disposed) return
                                mainHandler.post {
                                    if (disposed) return@post
                                    sessionPageActions[extension.id] = action
                                    loadIconIfNeeded(extension, action)
                                    rebuildList()
                                }
                            }
                        },
                    )
                    loadIconIfNeeded(ext, resolvedAction(ext.id))
                }
                rebuildList()
            }
        }
    }

    fun dispose() {
        disposed = true
        AddonActionBridge.removeDefaultChangeListener(defaultListener)
        entries.values.forEach { entry ->
            runCatching {
                session.webExtensionController.setActionDelegate(entry.extension, null)
            }
        }
        entries.clear()
        sessionBrowserActions.clear()
        sessionPageActions.clear()
    }

    private fun resolvedAction(extensionId: String): WebExtension.Action? {
        val browser = mergeAction(
            sessionBrowserActions[extensionId],
            AddonActionBridge.defaultBrowserAction(extensionId),
        )
        if (browser != null) return browser
        return mergeAction(
            sessionPageActions[extensionId],
            AddonActionBridge.defaultPageAction(extensionId),
        )
    }

    private fun mergeAction(
        sessionAction: WebExtension.Action?,
        defaultAction: WebExtension.Action?,
    ): WebExtension.Action? = when {
        sessionAction != null && defaultAction != null -> sessionAction.withDefault(defaultAction)
        sessionAction != null -> sessionAction
        else -> defaultAction
    }

    private fun loadIconIfNeeded(extension: WebExtension, action: WebExtension.Action?) {
        if (icons.containsKey(extension.id) || !iconRequestsInFlight.add(extension.id)) return
        val image = action?.icon ?: extension.metaData.icon
        image.getBitmap(96).accept(
            { bitmap ->
                mainHandler.post {
                    iconRequestsInFlight.remove(extension.id)
                    if (!disposed && bitmap != null) {
                        icons[extension.id] = bitmap
                        rebuildList()
                    }
                }
            },
            {
                mainHandler.post { iconRequestsInFlight.remove(extension.id) }
            },
        )
    }

    private fun rebuildList() {
        if (disposed) return
        _items.value = entries.values
            .map { entry ->
                val action = resolvedAction(entry.id)
                AddonActionItem(
                    extensionId = entry.id,
                    extension = entry.extension,
                    name = entry.name,
                    title = action?.title?.takeIf { it.isNotBlank() } ?: entry.name,
                    action = action,
                    badgeText = action?.badgeText?.takeIf { it.isNotBlank() },
                    badgeBackgroundColor = action?.badgeBackgroundColor,
                    badgeTextColor = action?.badgeTextColor,
                    icon = icons[entry.id],
                    optionsPageUrl = entry.optionsPageUrl,
                )
            }
            .sortedBy { it.name.lowercase() }
    }
}
