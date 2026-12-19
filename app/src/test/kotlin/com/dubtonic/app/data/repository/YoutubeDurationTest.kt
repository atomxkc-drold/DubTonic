package com.dubtonic.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YoutubeDurationTest {

    @Test
    fun `parses minutes and seconds`() {
        assertEquals(225_000L, parseIsoDurationMillis("PT3M45S"))
    }

    @Test
    fun `parses hours`() {
        assertEquals(3_723_000L, parseIsoDurationMillis("PT1H2M3S"))
    }

    @Test
    fun `parses days`() {
        assertEquals(90_061_000L, parseIsoDurationMillis("P1DT1H1M1S"))
    }

    @Test
    fun `parses the zero-length marker as null`() {
        assertNull(parseIsoDurationMillis("PT0S"))
    }

    @Test
    fun `rejects junk`() {
        assertNull(parseIsoDurationMillis(null))
        assertNull(parseIsoDurationMillis(""))
        assertNull(parseIsoDurationMillis("3:45"))
    }
}
