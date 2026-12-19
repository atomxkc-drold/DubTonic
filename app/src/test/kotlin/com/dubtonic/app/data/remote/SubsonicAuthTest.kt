package com.dubtonic.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SubsonicAuthTest {

    @Test
    fun deriveTokenIsMd5OfPasswordPlusSalt() {
        // md5("sesame" + "abc")
        assertEquals("ab3c35d2e29e863dbdd0df5bf3ec081f", SubsonicAuth.deriveToken("sesame", "abc"))
    }

    @Test
    fun md5HexMatchesKnownVector() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", SubsonicAuth.md5Hex("hello"))
    }

    @Test
    fun newSaltIsUnique() {
        assertNotEquals(SubsonicAuth.newSalt(), SubsonicAuth.newSalt())
    }

    @Test
    fun negotiatePicksServerWhenOlderThanClient() {
        assertEquals("1.15.0", SubsonicAuth.negotiate("1.16.1", "1.15.0"))
    }

    @Test
    fun negotiateCapsAtClientVersion() {
        assertEquals("1.16.1", SubsonicAuth.negotiate("1.16.1", "1.99.0"))
    }

    @Test
    fun negotiateFallsBackWhenServerOmitsVersion() {
        assertEquals("1.13.0", SubsonicAuth.negotiate("1.16.1", null))
    }
}
