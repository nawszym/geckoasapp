package com.anyweb.gecko.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddonManagerUrlTest {

    @Test
    fun extractAmoSlug_matchesLocalizedAndAndroidUrls() {
        assertEquals(
            "control-panel-for-twitter",
            AddonManager.extractAmoSlug("https://addons.mozilla.org/en-US/firefox/addon/control-panel-for-twitter/"),
        )
        assertEquals(
            "ublock-origin",
            AddonManager.extractAmoSlug("https://addons.mozilla.org/pl/android/addon/ublock-origin/?utm_source=test"),
        )
        assertEquals(
            "darkreader",
            AddonManager.extractAmoSlug("https://addons.mozilla.org/firefox/addon/darkreader"),
        )
    }

    @Test
    fun extractAmoSlug_returnsNullForDirectXpiLinks() {
        assertNull(
            AddonManager.extractAmoSlug(
                "https://addons.mozilla.org/firefox/downloads/file/5374060/control_panel_for_twitter-4.99.8.xpi",
            ),
        )
        assertNull(AddonManager.extractAmoSlug("https://example.com/my-addon.xpi"))
    }
}
