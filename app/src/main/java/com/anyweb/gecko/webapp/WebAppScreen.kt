package com.anyweb.gecko.webapp

import android.app.Activity
import android.app.ActivityManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.ContainerEntity
import com.anyweb.gecko.data.db.UserAgentMode
import com.anyweb.gecko.data.db.WebAppEntity
import com.anyweb.gecko.data.prefs.AppPreferences
import com.anyweb.gecko.data.repo.WebAppRepository
import com.anyweb.gecko.di.AppGraph
import com.anyweb.gecko.engine.AddonActionBridge
import com.anyweb.gecko.engine.AddonUiHost
import com.anyweb.gecko.engine.Downloader
import com.anyweb.gecko.engine.ExtensionManager
import com.anyweb.gecko.engine.GeckoRuntimeManager
import com.anyweb.gecko.engine.SessionAddonController
import com.anyweb.gecko.engine.ShortcutHelper
import com.anyweb.gecko.ui.editor.WebAppEditorSheet
import com.anyweb.gecko.util.ExternalLinkRouter
import com.anyweb.gecko.util.IconFetcher
import com.anyweb.gecko.util.UrlNormalizer
import kotlinx.coroutines.launch
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

@Suppress("DEPRECATION")
@Composable
fun WebAppScreen(app: WebAppEntity, container: ContainerEntity?) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val runtime = remember { GeckoRuntimeManager.get(context) }
    val scope = rememberCoroutineScope()
    val currentApp by rememberUpdatedState(app)

    var sessionGeneration by remember { mutableIntStateOf(0) }
    val session = remember(app.id, sessionGeneration) { createSession(app, container) }
    val restoredSessionState = remember(app.id) {
        (activity as? WebAppActivity)?.consumePendingSessionState()
    }

    // Keep the injector pointed at the latest CSS/JS/zoom while this screen is alive.
    LaunchedEffect(session, app.customCss, app.customJs, app.pageZoomPercent) {
        ExtensionManager.registerSession(session, app)
        ExtensionManager.applyZoom(session, app.pageZoomPercent)
    }

    var pageTitle by remember { mutableStateOf(app.name) }
    val urlState = remember(app.id) { PageUrlState(app.startUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var htmlFullscreen by remember { mutableStateOf(false) }
    var chromeVisible by remember { mutableStateOf(false) }
    var userAgentMode by remember { mutableStateOf(app.userAgentMode) }
    var pageZoomPercent by remember(app.id) { mutableIntStateOf(app.pageZoomPercent) }
    LaunchedEffect(app.pageZoomPercent) {
        pageZoomPercent = app.pageZoomPercent
    }
    var crashed by remember { mutableStateOf(false) }

    var permissionPrompt by remember { mutableStateOf<PermissionPrompt?>(null) }
    val promptDelegate = rememberGeckoPromptDelegate()

    var popupSession by remember { mutableStateOf<GeckoSession?>(null) }
    var popupTitle by remember { mutableStateOf("") }
    val popupUrlState = remember { PageUrlState("") }
    var popupProgress by remember { mutableIntStateOf(0) }

    var addonsSheetVisible by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var editorVisible by remember { mutableStateOf(false) }
    var findVisible by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findCurrent by remember { mutableIntStateOf(0) }
    var findTotal by remember { mutableIntStateOf(0) }

    val repository = remember { AppGraph.repository(context) }
    val allContainers by repository.containers.collectAsStateWithLifecycle(initialValue = emptyList())
    val addonController = remember(runtime, session) { SessionAddonController(runtime, session) }
    val addons by addonController.items.collectAsStateWithLifecycle()

    val updateZoom: (Int) -> Unit = { target ->
        val clamped = target.coerceIn(AppPreferences.MIN_ZOOM, AppPreferences.MAX_ZOOM)
        if (clamped != pageZoomPercent) {
            pageZoomPercent = clamped
            ExtensionManager.applyZoom(session, clamped)
            scope.launch {
                repository.save(currentApp.copy(pageZoomPercent = clamped))
            }
        }
    }

    val runFind: (String, Int) -> Unit = { query, flags ->
        if (query.isBlank()) {
            findCurrent = 0
            findTotal = 0
            runCatching { session.finder.clear() }
        } else {
            runCatching {
                session.finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
                session.finder.find(query, flags).accept(
                    { result ->
                        if (result != null && result.found) {
                            findCurrent = result.current
                            findTotal = result.total
                        } else {
                            findCurrent = 0
                            findTotal = 0
                        }
                    },
                    {
                        findCurrent = 0
                        findTotal = 0
                    },
                )
            }
        }
    }

    val closeFind: () -> Unit = {
        findVisible = false
        findQuery = ""
        findCurrent = 0
        findTotal = 0
        runCatching { session.finder.clear() }
    }

    val hideSystemBars = htmlFullscreen || (app.isFullscreen && !chromeVisible)

    val downloadResponse: (WebResponse) -> Unit = { response ->
        if (response.requestExternalApp) {
            ExternalLinkRouter.openExternally(context, response.uri)
        } else {
            scope.launch {
                runCatching { Downloader.save(context, response) }
                    .onSuccess { name ->
                        Toast.makeText(
                            context,
                            context.getString(R.string.webapp_download_saved, name),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                    .onFailure {
                        Toast.makeText(
                            context,
                            context.getString(R.string.webapp_download_failed),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
            }
        }
    }

    val permissionDelegate = remember(context, activity) {
        object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission,
            ): GeckoResult<Int> {
                when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    -> return GeckoResult.fromValue(
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW,
                    )

                    GeckoSession.PermissionDelegate.PERMISSION_TRACKING -> return GeckoResult.fromValue(
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY,
                    )
                }

                val result = GeckoResult<Int>()
                runCatching { perm.notifyShown() }
                val site = UrlNormalizer.host(perm.uri) ?: context.getString(R.string.webapp_perm_this_site)
                permissionPrompt = PermissionPrompt(
                    title = context.getString(R.string.webapp_perm_allow_title, site),
                    message = context.getString(
                        R.string.webapp_perm_wants_use,
                        permissionLabel(context, perm.permission),
                    ),
                    onAllow = {
                        result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                    },
                    onDeny = {
                        result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    },
                )
                return result
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback,
            ) {
                val requestVideo = video?.firstOrNull()
                val requestAudio = audio?.firstOrNull()
                if (requestVideo == null && requestAudio == null) {
                    callback.reject()
                    return
                }
                val requested = when {
                    requestVideo != null && requestAudio != null ->
                        context.getString(R.string.webapp_perm_camera_and_mic)
                    requestVideo != null -> context.getString(R.string.webapp_perm_camera)
                    requestAudio != null -> context.getString(R.string.webapp_perm_microphone)
                    else -> context.getString(R.string.webapp_perm_media_devices)
                }
                val site = UrlNormalizer.host(uri) ?: context.getString(R.string.webapp_perm_this_site)

                permissionPrompt = PermissionPrompt(
                    title = context.getString(R.string.webapp_perm_allow_title, site),
                    message = context.getString(R.string.webapp_perm_media_wants_use, requested),
                    onAllow = {
                        runCatching { callback.grant(requestVideo, requestAudio) }
                            .onFailure { callback.reject() }
                    },
                    onDeny = { callback.reject() },
                )
            }

            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<String>?,
                callback: GeckoSession.PermissionDelegate.Callback,
            ) {
                val webAppActivity = activity as? WebAppActivity
                if (webAppActivity != null && !permissions.isNullOrEmpty()) {
                    webAppActivity.requestGeckoPermissions(permissions.toList(), callback)
                } else {
                    callback.reject()
                }
            }
        }
    }

    val closePopup: (GeckoSession) -> Unit = { popup ->
        runCatching { popup.close() }
        if (popupSession === popup) {
            popupSession = null
        }
    }

    val openOverlaySession: (initialTitle: String, initialUrl: String, openImmediately: Boolean) -> GeckoSession =
        { initialTitle, initialUrl, openImmediately ->
            popupSession?.let(closePopup)

            val popup = createSession(currentApp, container)
            popup.contentDelegate = object : GeckoSession.ContentDelegate {
                override fun onTitleChange(session: GeckoSession, title: String?) {
                    if (session === popupSession && !title.isNullOrBlank()) popupTitle = title
                }

                override fun onCloseRequest(session: GeckoSession) {
                    closePopup(session)
                }

                override fun onCrash(session: GeckoSession) {
                    closePopup(session)
                }

                override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                    downloadResponse(response)
                }
            }
            popup.progressDelegate = object : GeckoSession.ProgressDelegate {
                override fun onPageStart(session: GeckoSession, url: String) {
                    popupUrlState.onPageStart(url)
                }

                override fun onProgressChange(session: GeckoSession, value: Int) {
                    popupProgress = value
                }

                override fun onPageStop(session: GeckoSession, success: Boolean) {
                    popupUrlState.onPageStop(success)
                    popupProgress = 100
                }
            }
            popup.navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onLocationChange(
                    session: GeckoSession,
                    url: String?,
                    perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                    hasUserGesture: Boolean,
                ) {
                    if (url != null) popupUrlState.onLocationChange(url)
                }

                override fun onLoadRequest(
                    session: GeckoSession,
                    request: GeckoSession.NavigationDelegate.LoadRequest,
                ): GeckoResult<AllowOrDeny> {
                    if (ExternalLinkRouter.shouldOpenExternally(
                            app = currentApp,
                            url = request.uri,
                            isRedirect = request.isRedirect,
                            hasUserGesture = request.hasUserGesture,
                        )
                    ) {
                        popupUrlState.onDenied(request.uri)
                        ExternalLinkRouter.openExternally(context, request.uri)
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
            }
            popup.promptDelegate = promptDelegate
            popup.permissionDelegate = permissionDelegate

            popupTitle = initialTitle
            popupUrlState.reset(initialUrl)
            popupProgress = 0
            if (openImmediately) {
                popup.open(runtime)
                if (initialUrl.isNotBlank()) {
                    popup.loadUri(initialUrl)
                }
            }
            popupSession = popup
            popup
        }

    val addonUiHost = remember(runtime, container) {
        object : AddonUiHost {
            override fun openAddonPopup(title: String): GeckoSession =
                openOverlaySession(title, "", false)

            override fun openAddonUrl(url: String, title: String) {
                openOverlaySession(title, url, true)
            }
        }
    }

    DisposableEffect(addonController, addonUiHost) {
        AddonActionBridge.setActiveHost(addonUiHost)
        onDispose {
            AddonActionBridge.clearActiveHost(addonUiHost)
            addonController.dispose()
        }
    }

    DisposableEffect(session, runtime) {
        val contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) pageTitle = title
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                htmlFullscreen = fullScreen
            }

            override fun onCrash(session: GeckoSession) {
                crashed = true
            }

            override fun onKill(session: GeckoSession) {
                crashed = true
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                downloadResponse(response)
            }
        }

        val progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(session: GeckoSession, value: Int) {
                progress = value
            }

            override fun onPageStart(session: GeckoSession, url: String) {
                urlState.onPageStart(url)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                urlState.onPageStop(success)
                progress = 100
            }

            override fun onSessionStateChange(
                session: GeckoSession,
                sessionState: GeckoSession.SessionState,
            ) {
                (activity as? WebAppActivity)?.rememberSessionState(sessionState)
            }
        }

        val navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
            }

            override fun onCanGoForward(session: GeckoSession, value: Boolean) {
                canGoForward = value
            }

            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean) {
                if (url != null) urlState.onLocationChange(url)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest,
            ): GeckoResult<AllowOrDeny> {
                if (ExternalLinkRouter.shouldOpenExternally(
                        app = currentApp,
                        url = request.uri,
                        isRedirect = request.isRedirect,
                        hasUserGesture = request.hasUserGesture,
                    )
                ) {
                    // The link was handed to another app; keep the header on the page
                    // that is still displayed (Gecko has already reported the target URL).
                    urlState.onDenied(request.uri)
                    ExternalLinkRouter.openExternally(context, request.uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String,
            ): GeckoResult<GeckoSession> {
                if (ExternalLinkRouter.shouldOpenExternally(
                        app = currentApp,
                        url = uri,
                        isRedirect = false,
                        hasUserGesture = true,
                    )
                ) {
                    ExternalLinkRouter.openExternally(context, uri)
                    return GeckoResult.fromValue(null)
                }

                val popup = openOverlaySession("", uri, false)
                return GeckoResult.fromValue(popup)
            }
        }

        session.contentDelegate = contentDelegate
        session.progressDelegate = progressDelegate
        session.navigationDelegate = navigationDelegate
        session.promptDelegate = promptDelegate
        session.permissionDelegate = permissionDelegate

        ExtensionManager.registerSession(session, app)

        var disposed = false
        if (session.isOpen) {
            session.loadUri(app.startUrl)
        } else {
            // Wait for the site-tweaks extension, otherwise the very first page
            // would load without the configured CSS/JS.
            ExtensionManager.ensureInjector(runtime) {
                if (!disposed && !session.isOpen) {
                    session.open(runtime)
                    runCatching { runtime.webExtensionController.setTabActive(session, true) }
                    if (restoredSessionState != null) {
                        session.restoreState(restoredSessionState)
                    } else {
                        session.loadUri(app.startUrl)
                    }
                }
            }
        }

        onDispose {
            disposed = true
            runCatching { runtime.webExtensionController.setTabActive(session, false) }
            ExtensionManager.forgetSession(session)
            session.contentDelegate = null
            session.progressDelegate = null
            session.navigationDelegate = null
            session.promptDelegate = null
            session.permissionDelegate = null
            if (session.isOpen) session.close()
        }
    }

    // Keep the activity informed about the session so it can flush navigation
    // state when the app goes to the background.
    DisposableEffect(session, activity, addonController, addonUiHost) {
        val host = activity as? WebAppActivity
        host?.setSessionProvider { session }
        host?.setResumeListener {
            AddonActionBridge.setActiveHost(addonUiHost)
            addonController.refresh()
        }
        onDispose {
            host?.setSessionProvider(null)
            host?.setResumeListener(null)
        }
    }

    // Hardware keyboard shortcuts, routed through the activity so they keep
    // working while GeckoView owns the focus.
    DisposableEffect(
        session,
        activity,
        crashed,
        htmlFullscreen,
        chromeVisible,
        findVisible,
        popupSession,
        canGoBack,
        canGoForward,
    ) {
        val host = activity as? WebAppActivity
        host?.setShortcutHandler { event ->
            val ctrl = event.isCtrlPressed
            val alt = event.isAltPressed
            val shift = event.isShiftPressed
            when {
                (ctrl && event.keyCode == KeyEvent.KEYCODE_R) ||
                    event.keyCode == KeyEvent.KEYCODE_F5 -> {
                    if (shift) {
                        session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
                    } else {
                        session.reload()
                    }
                    true
                }

                (alt && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) ||
                    (ctrl && event.keyCode == KeyEvent.KEYCODE_LEFT_BRACKET) -> {
                    if (canGoBack) session.goBack()
                    true
                }

                (alt && event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) ||
                    (ctrl && event.keyCode == KeyEvent.KEYCODE_RIGHT_BRACKET) -> {
                    if (canGoForward) session.goForward()
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_ESCAPE -> {
                    when {
                        findVisible -> closeFind()
                        popupSession != null -> closePopup(popupSession!!)
                        htmlFullscreen -> session.exitFullScreen()
                        else -> session.stop()
                    }
                    true
                }

                ctrl && !shift && event.keyCode == KeyEvent.KEYCODE_F -> {
                    if (!crashed) findVisible = true
                    true
                }

                ctrl && (event.keyCode == KeyEvent.KEYCODE_EQUALS || event.keyCode == KeyEvent.KEYCODE_NUMPAD_ADD) -> {
                    updateZoom(pageZoomPercent + AppPreferences.ZOOM_STEP)
                    true
                }

                ctrl && (event.keyCode == KeyEvent.KEYCODE_MINUS || event.keyCode == KeyEvent.KEYCODE_NUMPAD_SUBTRACT) -> {
                    updateZoom(pageZoomPercent - AppPreferences.ZOOM_STEP)
                    true
                }

                ctrl && (event.keyCode == KeyEvent.KEYCODE_0 || event.keyCode == KeyEvent.KEYCODE_NUMPAD_0) -> {
                    updateZoom(100)
                    true
                }

                event.keyCode == KeyEvent.KEYCODE_F11 ||
                    (ctrl && shift && event.keyCode == KeyEvent.KEYCODE_F) -> {
                    if (!crashed) chromeVisible = !chromeVisible
                    true
                }

                else -> false
            }
        }
        onDispose { host?.setShortcutHandler(null) }
    }

    BackHandler {
        when {
            findVisible -> closeFind()
            popupSession != null -> closePopup(popupSession!!)
            htmlFullscreen -> session.exitFullScreen()
            canGoBack -> session.goBack()
            else -> activity?.finish()
        }
    }

    LaunchedEffect(hideSystemBars) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (hideSystemBars) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.window?.let { window ->
                WindowCompat.getInsetsController(window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(app.keepScreenOn, view) {
        view.keepScreenOn = app.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(app.id, app.name, app.iconPath) {
        val icon = app.iconPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
        val description = if (icon != null) {
            ActivityManager.TaskDescription(app.name, icon)
        } else {
            ActivityManager.TaskDescription(app.name)
        }
        activity?.setTaskDescription(description)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext -> GeckoView(viewContext) },
            update = { geckoView ->
                if (geckoView.session !== session) {
                    geckoView.setSession(session)
                }
            },
        )

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .fillMaxWidth(),
            )
        }

        if (findVisible && !crashed) {
            FindInPageBar(
                query = findQuery,
                currentMatch = findCurrent,
                totalMatches = findTotal,
                onQueryChange = { newQuery ->
                    findQuery = newQuery
                    runFind(newQuery, 0)
                },
                onPrevious = {
                    runFind(findQuery, GeckoSession.FINDER_FIND_BACKWARDS)
                },
                onNext = {
                    runFind(findQuery, 0)
                },
                onClose = closeFind,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else if (chromeVisible && !crashed) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 3.dp,
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pageTitle,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = UrlNormalizer.host(urlState.current) ?: urlState.current,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = { chromeVisible = false }) {
                        Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.webapp_hide_toolbar))
                    }
                }
            }
        }

        if (findVisible && !crashed) {
            FindInPageBar(
                query = findQuery,
                currentMatch = findCurrent,
                totalMatches = findTotal,
                onQueryChange = { newQuery ->
                    findQuery = newQuery
                    runFind(newQuery, 0)
                },
                onPrevious = {
                    runFind(findQuery, GeckoSession.FINDER_FIND_BACKWARDS)
                },
                onNext = {
                    runFind(findQuery, 0)
                },
                onClose = closeFind,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else if (chromeVisible && !crashed) {
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                IconButton(onClick = { session.goBack() }, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                IconButton(onClick = { session.goForward() }, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.action_forward))
                }
                IconButton(onClick = { session.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_reload))
                }
                IconButton(
                    onClick = {
                        val next = nextUserAgentMode(userAgentMode, app)
                        applyUserAgentMode(session, app, next)
                        userAgentMode = next
                    },
                ) {
                    Icon(
                        imageVector = if (userAgentMode == UserAgentMode.MOBILE) {
                            Icons.Rounded.Smartphone
                        } else {
                            Icons.Rounded.DesktopWindows
                        },
                        contentDescription = stringResource(R.string.webapp_switch_ua),
                    )
                }
                IconButton(
                    onClick = { updateZoom(pageZoomPercent - AppPreferences.ZOOM_STEP) },
                    enabled = pageZoomPercent > AppPreferences.MIN_ZOOM,
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.webapp_zoom_out))
                }
                TextButton(
                    onClick = { updateZoom(100) },
                ) {
                    Text(
                        text = "$pageZoomPercent%",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                IconButton(
                    onClick = { updateZoom(pageZoomPercent + AppPreferences.ZOOM_STEP) },
                    enabled = pageZoomPercent < AppPreferences.MAX_ZOOM,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.webapp_zoom_in))
                }
                if (addons.isNotEmpty()) {
                    IconButton(onClick = { addonsSheetVisible = true }) {
                        Icon(Icons.Rounded.Extension, contentDescription = stringResource(R.string.manage_section_addons))
                    }
                }
                Box {
                    IconButton(onClick = { moreMenuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more_options))
                    }
                    DropdownMenu(
                        expanded = moreMenuExpanded,
                        onDismissRequest = { moreMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.webapp_find_in_page)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            onClick = {
                                moreMenuExpanded = false
                                findVisible = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.webapp_copy_link)) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = {
                                moreMenuExpanded = false
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("URL", urlState.current))
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.webapp_link_copied),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.webapp_share_link)) },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                            onClick = {
                                moreMenuExpanded = false
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, pageTitle)
                                    putExtra(Intent.EXTRA_TEXT, urlState.current)
                                }
                                runCatching {
                                    context.startActivity(
                                        Intent.createChooser(share, context.getString(R.string.webapp_share_link)),
                                    )
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.webapp_open_in_browser)) },
                            leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                            onClick = {
                                moreMenuExpanded = false
                                ExternalLinkRouter.openInBrowser(context, urlState.current)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.webapp_edit_app)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                moreMenuExpanded = false
                                editorVisible = true
                            },
                        )
                    }
                }
            }
        } else if (!crashed) {
            Surface(
                onClick = { chromeVisible = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .alpha(0.65f),
                shape = CircleShape,
                tonalElevation = 2.dp,
                shadowElevation = 2.dp,
            ) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(R.string.webapp_show_toolbar))
                }
            }
        }

        if (crashed) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.webapp_crashed_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.webapp_crashed_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(onClick = {
                        crashed = false
                        progress = 0
                        sessionGeneration += 1
                    }) {
                        Text(stringResource(R.string.action_reload))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = { activity?.finish() }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }

        popupSession?.let { popup ->
            PopupOverlay(
                popup = popup,
                title = popupTitle,
                url = popupUrlState.current,
                progress = popupProgress,
                onClose = { closePopup(popup) },
            )
        }
    }

    if (editorVisible) {
        WebAppEditorSheet(
            initial = currentApp,
            containers = allContainers.ifEmpty { listOfNotNull(container) },
            onDismiss = { editorVisible = false },
            onSave = { updated ->
                val oldIcon = currentApp.iconPath
                val tweaksChanged = currentApp.customCss != updated.customCss ||
                    currentApp.customJs != updated.customJs
                editorVisible = false
                scope.launch {
                    repository.save(updated)
                    if (oldIcon != null && oldIcon != updated.iconPath) {
                        IconFetcher.deleteIcon(context, oldIcon)
                    }
                    val color = repository.container(updated.containerId)?.colorArgb
                        ?: WebAppRepository.DEFAULT_CONTAINER_COLOR
                    ShortcutHelper.update(context, updated, color)
                    if (tweaksChanged) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.webapp_saved_reload_tweaks),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            },
        )
    }

    if (addonsSheetVisible && addons.isNotEmpty()) {
        AddonsBottomSheet(
            addons = addons,
            onDismiss = { addonsSheetVisible = false },
            onActionClick = { item ->
                runCatching {
                    runtime.webExtensionController.setTabActive(session, true)
                    item.action?.click()
                }
            },
            onOptionsClick = { item ->
                val url = item.optionsPageUrl ?: return@AddonsBottomSheet
                openOverlaySession(item.name, url, true)
            },
        )
    }

    permissionPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = {
                permissionPrompt = null
                prompt.onDeny()
            },
            title = { Text(prompt.title) },
            text = { Text(prompt.message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionPrompt = null
                        prompt.onAllow()
                    },
                ) {
                    Text(stringResource(R.string.action_allow))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        permissionPrompt = null
                        prompt.onDeny()
                    },
                ) {
                    Text(stringResource(R.string.action_block))
                }
            },
        )
    }
}

@Composable
private fun PopupOverlay(
    popup: GeckoSession,
    title: String,
    url: String,
    progress: Int,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { UrlNormalizer.host(url) ?: stringResource(R.string.webapp_popup_default_title) },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when {
                        url.isBlank() -> ""
                        url.startsWith("moz-extension://", ignoreCase = true) -> stringResource(R.string.webapp_popup_addon_subtitle)
                        else -> UrlNormalizer.host(url) ?: url
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.webapp_popup_close))
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                factory = { viewContext ->
                    GeckoView(viewContext).apply {
                        // Gecko opens the session returned from onNewSession itself; opening it
                        // here would trip "Must use an unopened GeckoSession instance".
                        setSession(popup)
                    }
                },
                update = { geckoView ->
                    if (geckoView.session !== popup) {
                        geckoView.setSession(popup)
                    }
                },
            )
        }
    }
}

private data class PermissionPrompt(
    val title: String,
    val message: String,
    val onAllow: () -> Unit,
    val onDeny: () -> Unit,
)

private fun permissionLabel(context: Context, permission: Int): String = context.getString(
    when (permission) {
        GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> R.string.webapp_perm_location
        GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> R.string.webapp_perm_notifications
        GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> R.string.webapp_perm_persistent_storage
        GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> R.string.webapp_perm_drm
        GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> R.string.webapp_perm_storage_access
        GeckoSession.PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS -> R.string.webapp_perm_local_device
        GeckoSession.PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS -> R.string.webapp_perm_local_network
        GeckoSession.PermissionDelegate.PERMISSION_XR -> R.string.webapp_perm_xr
        else -> R.string.webapp_perm_extra
    },
)

private fun createSession(app: WebAppEntity, container: ContainerEntity?): GeckoSession {
    val userAgentMode = when (app.userAgentMode) {
        UserAgentMode.DESKTOP, UserAgentMode.CUSTOM -> GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        UserAgentMode.MOBILE -> GeckoSessionSettings.USER_AGENT_MODE_MOBILE
    }
    val viewportMode = if (app.userAgentMode == UserAgentMode.MOBILE) {
        GeckoSessionSettings.VIEWPORT_MODE_MOBILE
    } else {
        GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
    }

    val builder = GeckoSessionSettings.Builder()
        .contextId(app.contextId)
        .usePrivateMode(container?.isPrivate ?: false)
        .useTrackingProtection(true)
        .suspendMediaWhenInactive(true)
        .userAgentMode(userAgentMode)
        .viewportMode(viewportMode)
        .displayMode(GeckoSessionSettings.DISPLAY_MODE_STANDALONE)

    if (app.userAgentMode == UserAgentMode.CUSTOM && !app.customUserAgent.isNullOrBlank()) {
        builder.userAgentOverride(app.customUserAgent)
    }

    return GeckoSession(builder.build())
}

private fun nextUserAgentMode(current: UserAgentMode, app: WebAppEntity): UserAgentMode = when (current) {
    UserAgentMode.DESKTOP -> UserAgentMode.MOBILE
    UserAgentMode.MOBILE -> if (app.customUserAgent.isNullOrBlank()) UserAgentMode.DESKTOP else UserAgentMode.CUSTOM
    UserAgentMode.CUSTOM -> UserAgentMode.DESKTOP
}

private fun applyUserAgentMode(session: GeckoSession, app: WebAppEntity, mode: UserAgentMode) {
    val settings = session.settings
    when (mode) {
        UserAgentMode.DESKTOP -> {
            settings.userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            settings.viewportMode = GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            settings.userAgentOverride = null
        }

        UserAgentMode.MOBILE -> {
            settings.userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            settings.viewportMode = GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            settings.userAgentOverride = null
        }

        UserAgentMode.CUSTOM -> {
            settings.userAgentMode = GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            settings.viewportMode = GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            settings.userAgentOverride = app.customUserAgent
        }
    }
    session.reload()
}

/**
 * Tracks the address shown in the header without being fooled by a navigation that we
 * hand off to another app: Gecko reports the target URL for such a load even though the
 * page never changes, so only completed page loads become the "stable" address.
 */
private class PageUrlState(initial: String) {
    var current by mutableStateOf(initial)
        private set

    private var stable by mutableStateOf(initial)
    private var pending by mutableStateOf(initial)
    private var suppressed by mutableStateOf<String?>(null)

    fun reset(url: String) {
        current = url
        stable = url
        pending = url
        suppressed = null
    }

    fun onPageStart(url: String) {
        suppressed = null
        pending = url
        current = url
    }

    fun onPageStop(success: Boolean) {
        if (success) stable = pending
    }

    fun onLocationChange(url: String) {
        if (url == suppressed) {
            suppressed = null
            return
        }
        current = url
        stable = url
    }

    fun onDenied(url: String) {
        suppressed = url
        current = stable
        pending = stable
    }
}
