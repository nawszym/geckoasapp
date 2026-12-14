package com.anyweb.gecko.util

import com.anyweb.gecko.data.db.WebAppEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExternalLinkRouterTest {

    private fun sampleApp(
        startUrl: String = "https://x.com",
        allowExternalLinks: Boolean = true,
    ) = WebAppEntity(
        id = 1L,
        name = "Sample",
        startUrl = startUrl,
        containerId = "default",
        allowExternalLinks = allowExternalLinks,
    )

    @Test
    fun nonWebCustomSchemesAlwaysOpenExternally() {
        val app = sampleApp(allowExternalLinks = false)
        assertTrue(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "mailto:test@example.com",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
        assertTrue(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "intent://scan/#Intent;scheme=zxing;end",
                isRedirect = false,
                hasUserGesture = false,
            ),
        )
    }

    @Test
    fun inAppInternalSchemesStayInGecko() {
        val app = sampleApp()
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "about:blank",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "blob:https://x.com/123",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
    }

    @Test
    fun sameServiceGroupStaysInApp() {
        val app = sampleApp(startUrl = "https://x.com")
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://twitter.com/someuser",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://t.co/abcdef",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
    }

    @Test
    fun authHostsAndOAuthPathsStayInApp() {
        val app = sampleApp(startUrl = "https://example.com")
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://accounts.google.com/o/oauth2/auth",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://github.com/login/oauth/authorize",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
    }

    @Test
    fun externalUserClickOpensExternallyOnlyWhenAllowed() {
        val allowed = sampleApp(startUrl = "https://example.com", allowExternalLinks = true)
        val blocked = sampleApp(startUrl = "https://example.com", allowExternalLinks = false)

        assertTrue(
            ExternalLinkRouter.shouldOpenExternally(
                app = allowed,
                url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = blocked,
                url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                isRedirect = false,
                hasUserGesture = true,
            ),
        )
    }

    @Test
    fun redirectsOnlyLeaveForKnownServices() {
        val app = sampleApp(startUrl = "https://x.com")
        assertTrue(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://youtu.be/dQw4w9WgXcQ",
                isRedirect = true,
                hasUserGesture = false,
            ),
        )
        assertFalse(
            ExternalLinkRouter.shouldOpenExternally(
                app = app,
                url = "https://random-payment-gateway.example.org/checkout",
                isRedirect = true,
                hasUserGesture = false,
            ),
        )
    }
}
