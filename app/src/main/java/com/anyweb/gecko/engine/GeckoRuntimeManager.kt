package com.anyweb.gecko.engine

import android.content.Context
import com.anyweb.gecko.BuildConfig
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/**
 * Owns the single GeckoRuntime instance for the whole process.
 *
 * A second runtime cannot be created while one is alive, so every session
 * (dashboard preview, web app window, popup) must be opened against this one.
 */
object GeckoRuntimeManager {

    private var runtime: GeckoRuntime? = null

    fun get(context: Context): GeckoRuntime {
        runtime?.let { return it }
        return synchronized(this) {
            runtime ?: create(context.applicationContext).also { runtime = it }
        }
    }

    private fun create(appContext: Context): GeckoRuntime {
        val settings = GeckoRuntimeSettings.Builder()
            .javaScriptEnabled(true)
            .webFontsEnabled(true)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .consoleOutput(BuildConfig.DEBUG)
            .remoteDebuggingEnabled(BuildConfig.DEBUG)
            .aboutConfigEnabled(BuildConfig.DEBUG)
            .build()

        return GeckoRuntime.create(appContext, settings).also { runtime ->
            AddonManager.ensurePromptDelegate(runtime)
            runtime.webExtensionController.setExtensionProcessDelegate(
                object : org.mozilla.geckoview.WebExtensionController.ExtensionProcessDelegate {
                    override fun onDisabledProcessSpawning() {
                        runtime.webExtensionController.enableExtensionProcessSpawning()
                    }
                },
            )
        }
    }

    /** Removes cookies, caches and site storage bound to a Gecko session contextId. */
    fun clearContextData(context: Context, contextId: String) {
        if (contextId.isBlank()) return
        runCatching {
            get(context).storageController.clearDataForSessionContext(contextId)
        }
    }
}
