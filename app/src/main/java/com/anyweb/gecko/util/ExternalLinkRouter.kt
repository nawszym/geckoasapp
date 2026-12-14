package com.anyweb.gecko.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import com.anyweb.gecko.R
import com.anyweb.gecko.data.db.WebAppEntity

/**
 * Decides what happens to links that leave the current site.
 *
 * Policy (smart routing): a link to another site first goes to an installed app that
 * handles that URL (YouTube, Twitch, ...). When several apps qualify the system chooser
 * is shown, and when none does the link opens in the browser.
 */
object ExternalLinkRouter {

    private val WEB_SCHEMES = setOf("http", "https")

    /** Schemes GeckoView can render itself; everything else belongs to the system. */
    private val IN_APP_SCHEMES = WEB_SCHEMES + setOf(
        "about",
        "moz-extension",
        "data",
        "blob",
        "file",
        "resource",
    )

    /**
     * Identity providers that always stay in the app: sign-in must never leave the
     * Gecko session, otherwise the OAuth callback has nowhere to return to.
     */
    private val AUTH_HOSTS = setOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "login.microsoftonline.com",
        "login.live.com",
        "appleid.apple.com",
    )

    /** Sites where only OAuth-style paths (not every link) stay in the app. */
    private val AUTH_PATH_HOSTS = setOf(
        "discord.com",
        "slack.com",
        "github.com",
        "facebook.com",
        "x.com",
        "twitter.com",
    )

    private val AUTH_PATH_MARKERS = listOf(
        "/oauth",
        "/authorize",
        "/login",
        "/signin",
        "/sign_in",
        "/sso",
        "/session",
    )

    /** Domains that belong to the same service, so links between them stay in the app. */
    private val SERVICE_GROUPS: List<Set<String>> = listOf(
        setOf("x.com", "twitter.com", "t.co"),
        setOf("youtube.com", "youtu.be", "youtube-nocookie.com"),
        setOf("reddit.com", "redd.it", "redditmedia.com"),
        setOf("discord.com", "discord.gg", "discordapp.com", "discord.media"),
        setOf("twitch.tv", "ttvnw.net"),
        setOf("instagram.com", "instagr.am"),
        setOf("spotify.com", "spotify.link", "scdn.co"),
        setOf("facebook.com", "fb.com", "fb.me", "messenger.com"),
        setOf("wikipedia.org", "wikimedia.org", "wikipedia.com"),
        setOf("tiktok.com", "vm.tiktok.com"),
        setOf("github.com", "github.io", "githubusercontent.com"),
        setOf("linkedin.com", "lnkd.in"),
        setOf("telegram.org", "t.me", "telegram.me"),
        setOf("whatsapp.com", "wa.me"),
        setOf("google.com", "gstatic.com", "googleusercontent.com", "googleapis.com"),
        setOf("amazon.com", "amazon.co.uk", "amazon.de", "amazon.pl", "amzn.to", "media-amazon.com"),
        setOf("netflix.com", "nflxvideo.net"),
        setOf("microsoft.com", "microsoftonline.com", "live.com", "office.com", "sharepoint.com", "outlook.com"),
        setOf("apple.com", "icloud.com"),
    )

    /**
     * Well-known services that are worth promoting out of the app when a redirect lands
     * on them (Twitter wraps outbound links in t.co, Google search wraps results in
     * google.com/url). Unknown redirect targets stay in the app to keep logins working.
     */
    private val KNOWN_SERVICES = listOf(
        "youtube.com",
        "youtu.be",
        "twitch.tv",
        "instagram.com",
        "tiktok.com",
        "spotify.com",
        "discord.com",
        "reddit.com",
        "x.com",
        "twitter.com",
        "facebook.com",
        "wikipedia.org",
        "github.com",
        "netflix.com",
        "linkedin.com",
        "telegram.org",
        "whatsapp.com",
        "amazon.com",
        "amzn.to",
    )

    /**
     * Known service domains and the apps that should open them. Android's package
     * visibility rules do not expose host-specific link handlers to a scheme-only
     * `<queries>` filter, so these packages are declared explicitly in the manifest
     * and resolved here first.
     */
    private val SERVICE_APPS: List<ServiceApp> = listOf(
        ServiceApp(
            hosts = listOf("youtube.com", "youtu.be", "youtube-nocookie.com"),
            packages = listOf("com.google.android.youtube", "app.morphe.android.youtube"),
        ),
        ServiceApp(listOf("twitch.tv"), listOf("tv.twitch.android.app")),
        ServiceApp(listOf("x.com", "twitter.com"), listOf("com.twitter.android")),
        ServiceApp(
            listOf("instagram.com"),
            listOf("com.instagram.android"),
        ),
        ServiceApp(listOf("threads.net"), listOf("com.instagram.barcelona")),
        ServiceApp(
            listOf("tiktok.com", "vm.tiktok.com"),
            listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        ),
        ServiceApp(listOf("spotify.com"), listOf("com.spotify.music")),
        ServiceApp(listOf("discord.com", "discord.gg"), listOf("com.discord")),
        ServiceApp(listOf("reddit.com", "redd.it"), listOf("com.reddit.frontpage")),
        ServiceApp(listOf("facebook.com", "fb.com"), listOf("com.facebook.katana")),
        ServiceApp(listOf("messenger.com"), listOf("com.facebook.orca")),
        ServiceApp(listOf("wikipedia.org"), listOf("org.wikipedia")),
        ServiceApp(listOf("netflix.com"), listOf("com.netflix.mediaclient")),
        ServiceApp(listOf("linkedin.com"), listOf("com.linkedin.android")),
        ServiceApp(
            listOf("telegram.org", "t.me"),
            listOf("org.telegram.messenger", "org.telegram.plus", "org.thunderdog.challegram"),
        ),
        ServiceApp(
            listOf("whatsapp.com", "wa.me"),
            listOf("com.whatsapp", "com.whatsapp.w4b"),
        ),
        ServiceApp(listOf("amazon.com", "amazon.pl"), listOf("com.amazon.mShop.android.shopping")),
        ServiceApp(listOf("soundcloud.com"), listOf("com.soundcloud.android")),
        ServiceApp(listOf("pinterest.com"), listOf("com.pinterest")),
        ServiceApp(listOf("snapchat.com"), listOf("com.snapchat.android")),
        ServiceApp(listOf("vimeo.com"), listOf("com.vimeo.android.videoapp")),
        ServiceApp(listOf("bsky.app"), listOf("xyz.blueskyweb.app")),
        ServiceApp(listOf("steampowered.com", "steamcommunity.com"), listOf("com.valvesoftware.android.steam.community")),
        ServiceApp(listOf("ebay.com"), listOf("com.ebay.mobile")),
        ServiceApp(listOf("aliexpress.com"), listOf("com.alibaba.aliexpresshd")),
    )

    /** Packages that only browse the web; they never win over a real app. */
    private val BROWSER_PACKAGES = setOf(
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.chromium.chrome",
        "com.microsoft.emmx",
        "com.brave.browser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.sec.android.app.sbrowser",
        "com.huawei.browser",
        "com.android.browser",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.yandex.browser",
        "com.qwant.liberty",
        "com.ecosia.android",
        "com.UCMobile.intl",
        "com.uc.browser.en",
        "com.mi.globalbrowser",
        "com.heytap.browser",
        "com.oppo.browser",
        "com.transsion.phoenix",
        // Search assistants, not link targets.
        "com.google.android.googlequicksearchbox",
    )

    fun schemeOf(url: String): String? =
        runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull()

    /**
     * True when the link must be handed to the system instead of being loaded by Gecko.
     *
     * @param isRedirect server redirect of an already accepted navigation
     * @param hasUserGesture the load was triggered by a tap
     */
    fun shouldOpenExternally(
        app: WebAppEntity,
        url: String,
        isRedirect: Boolean,
        hasUserGesture: Boolean,
    ): Boolean {
        val scheme = schemeOf(url) ?: return false
        if (scheme !in IN_APP_SCHEMES) return true
        if (scheme !in WEB_SCHEMES) return false
        if (!app.allowExternalLinks) return false

        val host = UrlNormalizer.host(url) ?: return false
        if (isAuthUrl(url, host)) return false
        if (sameService(app.startUrl, url)) return false

        // Redirects only leave the app for services we recognize; everything else
        // (OAuth, payment, tracking hops) keeps the current browsing session intact.
        return if (isRedirect) isKnownService(host) else hasUserGesture
    }

    /**
     * Opens [url] outside AnyWeb: the single matching app, the system chooser when more
     * than one app matches, or the browser when no app handles the URL.
     */
    fun openExternally(context: Context, url: String) {
        val intent = systemIntent(url)
        if (intent == null) {
            Toast.makeText(context, context.getString(R.string.link_cannot_open), Toast.LENGTH_SHORT).show()
            return
        }

        val data = intent.data
        if (data == null || data.scheme?.lowercase() !in WEB_SCHEMES) {
            if (!launch(context, intent)) {
                Toast.makeText(context, context.getString(R.string.link_no_app), Toast.LENGTH_SHORT).show()
            }
            return
        }

        val host = data.host?.removePrefix("www.")?.lowercase().orEmpty()
        val handlers = handlersFor(context, data)
        val apps = (
            mappedPackages(context, intent, host) +
                handlers
                    .filter { it.packageName != context.packageName && !it.isBrowser }
                    .map { it.packageName }
            ).distinct()

        when {
            apps.size == 1 -> {
                if (!launch(context, Intent(intent).setPackage(apps[0]))) {
                    launchBrowser(context, intent, handlers)
                }
            }

            apps.size > 1 -> launchAppChooser(context, intent, apps)

            else -> launchBrowser(context, intent, handlers)
        }
    }

    /** Opens [url] in the browser, skipping installed apps (toolbar "Open in browser"). */
    fun openInBrowser(context: Context, url: String) {
        val intent = systemIntent(url)
        if (intent == null) {
            Toast.makeText(context, context.getString(R.string.link_cannot_open), Toast.LENGTH_SHORT).show()
            return
        }
        val data = intent.data
        if (data == null || data.scheme?.lowercase() !in WEB_SCHEMES) {
            launch(context, intent)
            return
        }
        launchBrowser(context, intent, handlersFor(context, data))
    }

    private data class ServiceApp(val hosts: List<String>, val packages: List<String>)

    private data class Handler(val packageName: String, val isBrowser: Boolean)

    /** Packages from [SERVICE_APPS] that are installed and accept this exact URL. */
    private fun mappedPackages(context: Context, base: Intent, host: String): List<String> {
        if (host.isEmpty()) return emptyList()
        val service = SERVICE_APPS.firstOrNull { service ->
            service.hosts.any { serviceHost -> host == serviceHost || host.endsWith(".$serviceHost") }
        } ?: return emptyList()
        val pm = context.packageManager
        return service.packages.filter { pkg ->
            runCatching { pm.resolveActivity(Intent(base).setPackage(pkg), 0) != null }
                .getOrDefault(false)
        }
    }

    private fun handlersFor(context: Context, data: Uri): List<Handler> {
        val pm = context.packageManager
        val resolved = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, data), PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
        val browsers = defaultBrowserPackages(pm)
        return resolved
            .map { it.activityInfo.packageName }
            .distinct()
            .map { pkg -> Handler(pkg, pkg in browsers || pkg in BROWSER_PACKAGES) }
    }

    private fun defaultBrowserPackages(pm: PackageManager): Set<String> = runCatching {
        pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
            0,
        ).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())

    private fun launchBrowser(context: Context, intent: Intent, handlers: List<Handler>) {
        val defaultBrowser = defaultBrowserPackages(context.packageManager)
        val target = handlers.firstOrNull { it.packageName in defaultBrowser }
            ?: handlers.firstOrNull { it.isBrowser }
        if (target != null && launch(context, Intent(intent).setPackage(target.packageName))) return
        if (!launch(context, intent)) {
            Toast.makeText(context, context.getString(R.string.link_no_app), Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchChooser(context: Context, intent: Intent) {
        val chooser = Intent.createChooser(intent, context.getString(R.string.link_open_with))
        if (!launch(context, chooser)) {
            Toast.makeText(context, context.getString(R.string.link_no_app), Toast.LENGTH_SHORT).show()
        }
    }

    /** System chooser restricted to the apps that can actually open this link. */
    private fun launchAppChooser(context: Context, intent: Intent, packages: List<String>) {
        val explicit = packages.map { Intent(intent).setPackage(it) }
        val chooser = Intent.createChooser(explicit.first(), context.getString(R.string.link_open_with)).apply {
            putExtra(Intent.EXTRA_INITIAL_INTENTS, explicit.drop(1).toTypedArray())
        }
        if (!launch(context, chooser)) launchChooser(context, intent)
    }

    private fun launch(context: Context, intent: Intent): Boolean = runCatching {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess

    private fun systemIntent(url: String): Intent? {
        if (url.startsWith("intent:", ignoreCase = true)) {
            val parsed = runCatching {
                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
            }.getOrNull() ?: return null
            // Never let a page choose an explicit component inside another app.
            parsed.component = null
            parsed.selector = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            return parsed
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (uri.scheme.isNullOrBlank()) return null
        return Intent(Intent.ACTION_VIEW, uri)
    }

    private fun sameService(firstUrl: String, secondUrl: String): Boolean {
        val a = UrlNormalizer.host(firstUrl) ?: return false
        val b = UrlNormalizer.host(secondUrl) ?: return false
        if (a == b || a.endsWith(".$b") || b.endsWith(".$a")) return true
        return SERVICE_GROUPS.any { group ->
            group.matches(a) && group.matches(b)
        }
    }

    private fun isKnownService(host: String): Boolean =
        KNOWN_SERVICES.any { host == it || host.endsWith(".$it") }

    private fun isAuthUrl(url: String, host: String): Boolean {
        if (AUTH_HOSTS.any { host == it || host.endsWith(".$it") }) return true
        if (AUTH_PATH_HOSTS.none { host == it || host.endsWith(".$it") }) return false
        val path = runCatching { Uri.parse(url).path?.lowercase() }.getOrNull() ?: return false
        return AUTH_PATH_MARKERS.any { path.contains(it) }
    }

    private fun Set<String>.matches(host: String): Boolean =
        any { host == it || host.endsWith(".$it") }
}
