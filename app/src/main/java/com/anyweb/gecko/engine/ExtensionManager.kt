package com.anyweb.gecko.engine

import android.os.Handler
import android.os.Looper
import com.anyweb.gecko.data.db.WebAppEntity
import org.json.JSONObject
import org.mozilla.gecko.util.GeckoBundle
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import java.util.Collections
import java.util.WeakHashMap

/**
 * Installs the bundled "AnyWeb Site Tweaks" extension and answers its native
 * messages with the CSS/JS configured for the web app behind a session.
 *
 * The extension is a normal WebExtension, so it survives GeckoView updates and
 * works in every container. Messages are matched to the right database entry via
 * the session that sent them.
 */
object ExtensionManager {

    private const val INJECTOR_ID = "injector@anyweb.gecko"
    private const val INJECTOR_ASSET_PATH = "resource://android/assets/extensions/injector/"
    private const val NATIVE_APP = "browser"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val sessions: MutableMap<GeckoSession, WebAppEntity> =
        Collections.synchronizedMap(WeakHashMap())
    private val ports: MutableMap<GeckoSession, WebExtension.Port> =
        Collections.synchronizedMap(WeakHashMap())

    private var injector: WebExtension? = null
    private var installing = false
    private val waiting = mutableListOf<(WebExtension?) -> Unit>()

    /** Remembers which web app a session shows so its tweaks can be served. */
    fun registerSession(session: GeckoSession, app: WebAppEntity) {
        sessions[session] = app
        injector?.let { bindSession(it, session) }
    }

    fun forgetSession(session: GeckoSession) {
        sessions.remove(session)
        ports.remove(session)?.let { runCatching { it.disconnect() } }
    }

    /** Applies a new zoom percentage immediately to the active page without reloading. */
    fun applyZoom(session: GeckoSession, zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(50, 200)
        sessions[session]?.let { current ->
            sessions[session] = current.copy(pageZoomPercent = clamped)
        }
        val port = ports[session] ?: return
        val payload = JSONObject().apply {
            put("zoom", clamped)
        }
        runCatching { port.postMessage(payload) }
    }

    /**
     * Makes sure the built-in injector is installed. [onReady] always runs on the
     * main thread, also when installation fails (with `null`), so callers can
     * continue opening their session either way.
     */
    fun ensureInjector(runtime: GeckoRuntime, onReady: (WebExtension?) -> Unit = {}) {
        var ready: WebExtension? = null
        var shouldStart = false
        synchronized(lock) {
            val current = injector
            if (current != null) {
                ready = current
            } else {
                waiting += onReady
                if (!installing) {
                    installing = true
                    shouldStart = true
                }
            }
        }
        ready?.let {
            onReady(it)
            return
        }
        if (shouldStart) {
            runtime.webExtensionController
                .ensureBuiltIn(INJECTOR_ASSET_PATH, INJECTOR_ID)
                .accept(
                    { extension -> finishInstall(extension) },
                    { finishInstall(null) },
                )
        }
    }

    private fun finishInstall(extension: WebExtension?) {
        mainHandler.post {
            val callbacks: List<(WebExtension?) -> Unit>
            val knownSessions: List<GeckoSession>
            synchronized(lock) {
                injector = extension
                installing = false
                callbacks = waiting.toList()
                waiting.clear()
                knownSessions = synchronized(sessions) { sessions.keys.toList() }
            }
            if (extension != null) {
                extension.setMessageDelegate(rulesDelegate, NATIVE_APP)
                knownSessions.forEach { bindSession(extension, it) }
            }
            callbacks.forEach { it(extension) }
        }
    }

    private fun bindSession(extension: WebExtension, session: GeckoSession) {
        session.webExtensionController.setMessageDelegate(extension, rulesDelegate, NATIVE_APP)
    }

    private val rulesDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            val session = port.sender.session ?: return
            ports[session] = port
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onDisconnect(disconnected: WebExtension.Port) {
                    synchronized(ports) {
                        if (ports[session] === disconnected) {
                            ports.remove(session)
                        }
                    }
                }
            })
        }

        override fun onMessage(
            nativeApp: String,
            message: Any,
            sender: WebExtension.MessageSender,
        ): GeckoResult<Any>? {
            val session = sender.session ?: return null
            val app = sessions[session] ?: return null
            val rules = GeckoBundle(3)
            rules.putString("css", app.customCss)
            rules.putString("js", app.customJs)
            rules.putInt("zoom", app.pageZoomPercent)
            return GeckoResult.fromValue<Any>(rules)
        }
    }
}
