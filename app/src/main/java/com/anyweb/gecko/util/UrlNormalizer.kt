package com.anyweb.gecko.util

import android.net.Uri

object UrlNormalizer {

    private val schemePattern = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")
    private val nonAuthoritySchemePattern = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:(?!//|\\d+(/|$))")

    /**
     * Accepts "example.com", "example.com/app", "https://example.com" and returns a
     * normalized http(s) URL, or null when the input cannot be used as a web app start URL.
     */
    fun normalize(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (nonAuthoritySchemePattern.containsMatchIn(trimmed)) return null
        val candidate = if (schemePattern.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return uri.toString()
    }

    fun host(url: String): String? =
        runCatching { Uri.parse(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()

    /** True when both URLs belong to the same host or a parent/child subdomain pair. */
    fun sameSite(first: String, second: String): Boolean {
        val a = host(first) ?: return false
        val b = host(second) ?: return false
        return a == b || a.endsWith(".$b") || b.endsWith(".$a")
    }
}
