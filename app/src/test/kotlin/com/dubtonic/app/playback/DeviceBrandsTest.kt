package com.dubtonic.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceBrandsTest {

    @Test
    fun `common earbud and speaker names map to their brand`() {
        assertEquals("JBL", DeviceBrands.detect("JBL Flip 6")?.label)
        assertEquals("Sony", DeviceBrands.detect("WH-1000XM5")?.label)
        assertEquals("Bose", DeviceBrands.detect("Bose QuietComfort Ultra")?.label)
        assertEquals("JLab", DeviceBrands.detect("JLab Go Air Pop")?.label)
        assertEquals("Apple", DeviceBrands.detect("AirPods Pro")?.label)
        assertEquals("Beats", DeviceBrands.detect("Beats Studio Pro")?.label)
        assertEquals("Samsung", DeviceBrands.detect("Galaxy Buds2 Pro")?.label)
        assertEquals("Soundcore", DeviceBrands.detect("Soundcore Liberty 4 NC")?.label)
        assertEquals("Marshall", DeviceBrands.detect("Marshall Emberton II")?.label)
        assertEquals("Sonos", DeviceBrands.detect("Sonos Roam")?.label)
        assertEquals("Xiaomi", DeviceBrands.detect("Redmi Buds 5")?.label)
    }

    @Test
    fun `car head units keep the make`() {
        assertEquals("BMW", DeviceBrands.detect("BMW 430i")?.label)
        assertEquals("Tesla", DeviceBrands.detect("Tesla Model 3")?.label)
        assertEquals("Uconnect", DeviceBrands.detect("Uconnect 5")?.label)
    }

    @Test
    fun `audio-technica is not mistaken for audi`() {
        assertEquals("Audio-Technica", DeviceBrands.detect("Audio-Technica ATH-M50x")?.label)
    }

    @Test
    fun `unknown devices fall back to no brand`() {
        assertNull(DeviceBrands.detect("Bluetooth audio"))
        assertNull(DeviceBrands.detect(""))
    }
}
