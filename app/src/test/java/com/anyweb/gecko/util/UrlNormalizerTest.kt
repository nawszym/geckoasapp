package com.anyweb.gecko.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UrlNormalizerTest {

    @Test
    fun normalize_addsHttpsWhenSchemeMissing() {
        assertEquals("https://example.com", UrlNormalizer.normalize("example.com"))
        assertEquals("https://example.com/app", UrlNormalizer.normalize("  example.com/app  "))
    }

    @Test
    fun normalize_keepsValidHttpAndHttps() {
        assertEquals("http://localhost:8080/test", UrlNormalizer.normalize("http://localhost:8080/test"))
        assertEquals("https://sub.example.com/?a=1", UrlNormalizer.normalize("https://sub.example.com/?a=1"))
    }

    @Test
    fun normalize_rejectsBlankAndNonHttpSchemes() {
        assertNull(UrlNormalizer.normalize(""))
        assertNull(UrlNormalizer.normalize("   "))
        assertNull(UrlNormalizer.normalize("javascript:alert(1)"))
        assertNull(UrlNormalizer.normalize("file:///etc/passwd"))
        assertNull(UrlNormalizer.normalize("https://"))
    }

    @Test
    fun host_stripsWwwAndLowercases() {
        assertEquals("example.com", UrlNormalizer.host("https://WWW.Example.COM/path"))
        assertEquals("m.youtube.com", UrlNormalizer.host("https://m.youtube.com/watch?v=123"))
    }

    @Test
    fun sameSite_matchesExactAndSubdomains() {
        assertTrue(UrlNormalizer.sameSite("https://example.com", "https://www.example.com/a"))
        assertTrue(UrlNormalizer.sameSite("https://example.com", "https://app.example.com"))
        assertTrue(UrlNormalizer.sameSite("https://app.example.com", "https://example.com"))
        assertFalse(UrlNormalizer.sameSite("https://example.com", "https://notexample.com"))
    }
}
