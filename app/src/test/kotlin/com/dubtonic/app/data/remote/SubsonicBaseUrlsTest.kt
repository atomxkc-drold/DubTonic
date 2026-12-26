package com.dubtonic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsonicBaseUrlsTest {

    @Test
    fun lanIpDefaultsToHttp() {
        assertEquals("http://192.168.1.10:4533", SubsonicBaseUrls.normalize("192.168.1.10:4533"))
    }

    @Test
    fun publicHostDefaultsToHttps() {
        assertEquals("https://music.example.com", SubsonicBaseUrls.normalize("music.example.com"))
    }

    @Test
    fun explicitSchemeIsKept() {
        assertEquals("http://music.example.com", SubsonicBaseUrls.normalize("http://music.example.com/"))
        assertEquals("https://192.168.1.10", SubsonicBaseUrls.normalize("https://192.168.1.10"))
    }

    @Test
    fun localSuffixesAreLan() {
        assertTrue(SubsonicBaseUrls.isLocalHost("navidrome.local"))
        assertTrue(SubsonicBaseUrls.isLocalHost("nas.lan:4533"))
        assertFalse(SubsonicBaseUrls.isLocalHost("demo.navidrome.org"))
    }

    @Test
    fun validityAcceptsRealServerUrlsOnly() {
        assertTrue(SubsonicBaseUrls.isValid("music.example.com"))
        assertTrue(SubsonicBaseUrls.isValid("http://192.168.1.10:4533"))
        assertFalse(SubsonicBaseUrls.isValid(""))
        assertFalse(SubsonicBaseUrls.isValid("   "))
        assertFalse(SubsonicBaseUrls.isValid("http://"))
        assertFalse(SubsonicBaseUrls.isValid("not a url"))
    }
}
