package com.anyweb.gecko.webapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.di.AppGraph
import com.anyweb.gecko.engine.GeckoRuntimeManager
import com.anyweb.gecko.ui.theme.AnyWebTheme
import kotlinx.coroutines.flow.combine
import org.mozilla.geckoview.GeckoSession

class WebAppActivity : ComponentActivity() {

    private var pendingPermissionCallback: GeckoSession.PermissionDelegate.Callback? = null
    private var keyHandler: ((KeyEvent) -> Boolean)? = null
    private var sessionProvider: (() -> GeckoSession?)? = null
    private var resumeListener: (() -> Unit)? = null
    private var pendingRestore: GeckoSession.SessionState? = null
    private var latestSessionState: GeckoSession.SessionState? = null

    private val geckoPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val callback = pendingPermissionCallback
        pendingPermissionCallback = null
        if (callback == null) return@registerForActivityResult
        if (results.isNotEmpty() && results.values.all { it }) {
            callback.grant()
        } else {
            callback.reject()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        pendingRestore = savedInstanceState
            ?.getString(KEY_SESSION_STATE)
            ?.let { GeckoSession.SessionState.fromString(it) }
        latestSessionState = pendingRestore

        val appId = resolveAppId(intent)
        if (appId == null) {
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            AnyWebTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    WebAppRoute(appId)
                }
            }
        }
    }

    /**
     * Asked by GeckoView before a site can use camera, microphone or location.
     * The Android runtime dialog result is forwarded back through
     * [geckoPermissionLauncher].
     */
    fun requestGeckoPermissions(
        permissions: List<String>,
        callback: GeckoSession.PermissionDelegate.Callback,
    ) {
        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            callback.grant()
            return
        }
        if (pendingPermissionCallback != null) {
            callback.reject()
            return
        }
        pendingPermissionCallback = callback
        geckoPermissionLauncher.launch(missing.toTypedArray())
    }

    /**
     * Physical keyboard shortcuts are routed here so they work even when
     * GeckoView itself owns the focus.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val handled = keyHandler?.invoke(event) ?: false
            if (handled) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        latestSessionState?.toString()?.let { outState.putString(KEY_SESSION_STATE, it) }
        super.onSaveInstanceState(outState)
    }

    fun setShortcutHandler(handler: ((KeyEvent) -> Boolean)?) {
        keyHandler = handler
    }

    fun setSessionProvider(provider: (() -> GeckoSession?)?) {
        sessionProvider = provider
    }

    fun setResumeListener(listener: (() -> Unit)?) {
        resumeListener = listener
    }

    override fun onPause() {
        super.onPause()
        sessionProvider?.invoke()?.takeIf { it.isOpen }?.let { session ->
            session.setActive(false)
            runCatching {
                GeckoRuntimeManager.get(this).webExtensionController.setTabActive(session, false)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sessionProvider?.invoke()?.takeIf { it.isOpen }?.let { session ->
            session.setActive(true)
            runCatching {
                GeckoRuntimeManager.get(this).webExtensionController.setTabActive(session, true)
            }
        }
        resumeListener?.invoke()
    }

    fun consumePendingSessionState(): GeckoSession.SessionState? =
        pendingRestore.also { pendingRestore = null }

    fun rememberSessionState(state: GeckoSession.SessionState) {
        latestSessionState = state
    }

    private fun resolveAppId(intent: Intent?): Long? {
        intent?.getLongExtra(EXTRA_APP_ID, -1L)?.takeIf { it > 0 }?.let { return it }
        return intent?.data?.lastPathSegment?.toLongOrNull()?.takeIf { it > 0 }
    }

    companion object {
        private const val EXTRA_APP_ID = "com.anyweb.gecko.extra.APP_ID"
        private const val KEY_SESSION_STATE = "com.anyweb.gecko.extra.SESSION_STATE"

        fun intent(context: Context, appId: Long): Intent =
            Intent(context, WebAppActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse("anyweb://app/$appId")
                putExtra(EXTRA_APP_ID, appId)
            }
    }
}

private sealed interface WebAppLoadState {
    data object Loading : WebAppLoadState
    data object Missing : WebAppLoadState
    data class Ready(val app: WebAppEntity, val container: ContainerEntity?) : WebAppLoadState
}

@Composable
private fun WebAppRoute(appId: Long) {
    val context = LocalContext.current
    val repository = remember { AppGraph.repository(context) }

    LaunchedEffect(appId) {
        repository.markLaunched(appId)
    }

    val stateFlow = remember(appId) {
        combine(
            repository.observeWebApp(appId),
            repository.containers,
        ) { app, containers ->
            if (app == null) {
                WebAppLoadState.Missing
            } else {
                WebAppLoadState.Ready(app, containers.firstOrNull { it.id == app.containerId })
            }
        }
    }

    val state by stateFlow.collectAsStateWithLifecycle(initialValue = WebAppLoadState.Loading)

    when (val current = state) {
        WebAppLoadState.Loading -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        WebAppLoadState.Missing -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.webapp_missing))
        }

        is WebAppLoadState.Ready -> WebAppScreen(app = current.app, container = current.container)
    }
}
