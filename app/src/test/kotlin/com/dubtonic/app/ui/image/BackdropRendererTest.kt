package com.dubtonic.app.ui.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropRendererTest {

    @Test
    fun wideSourceCropsTheSidesEvenly() {
        // 2000x1000 art shown in a 1000x1000 box: keep the middle square.
        val crop = centerCropRect(2000, 1000, 1000, 1000)

        assertEquals(500f, crop.left, 0.01f)
        assertEquals(1500f, crop.right, 0.01f)
        assertEquals(0f, crop.top, 0.01f)
        assertEquals(1000f, crop.bottom, 0.01f)
        assertEquals(1000f, crop.width, 0.01f)
    }

    @Test
    fun tallTargetCropsTheSides() {
        // Square art on a 1080x2400 wallpaper fills the height, so the sides are cropped.
        val crop = centerCropRect(1000, 1000, 1080, 2400)

        assertEquals(275f, crop.left, 0.01f)
        assertEquals(725f, crop.right, 0.01f)
        assertEquals(0f, crop.top, 0.01f)
        assertEquals(1000f, crop.bottom, 0.01f)
        assertEquals(1000f, crop.height, 0.01f)
    }

    @Test
    fun tallSourceCropsTopAndBottom() {
        // 1000x2000 art in a square box: the middle band survives.
        val crop = centerCropRect(1000, 2000, 1000, 1000)

        assertEquals(0f, crop.left, 0.01f)
        assertEquals(1000f, crop.right, 0.01f)
        assertEquals(500f, crop.top, 0.01f)
        assertEquals(1500f, crop.bottom, 0.01f)
        assertEquals(1000f, crop.width, 0.01f)
    }

    @Test
    fun degenerateSizesProduceAnEmptyCrop() {
        assertEquals(0f, centerCropRect(0, 100, 100, 100).width, 0f)
        assertEquals(0f, centerCropRect(100, 100, 100, 0).height, 0f)
    }

    @Test
    fun blurRadiusScalesDownToTheWorkingBitmap() {
        // 100 px blur at 1080 wide, blurred on a 420 wide copy, is ~39 px there.
        assertEquals(39, blurRadiusForWorkWidth(100f, 420, 1080))
    }

    @Test
    fun zeroBlurStaysZero() {
        assertEquals(0, blurRadiusForWorkWidth(0f, 420, 1080))
        assertEquals(0, blurRadiusForWorkWidth(-4f, 420, 1080))
    }

    @Test
    fun blurWithoutRadiusIsIdentity() {
        val pixels = IntArray(9) { 0xFF336699.toInt() }
        assertTrue(blurPixels(pixels, 3, 3, 0, 3) === pixels)
    }

    @Test
    fun blurKeepsAUniformImageUniformAndOpaque() {
        val pixels = IntArray(25) { 0x00326496 } // no alpha in the source
        val blurred = blurPixels(pixels, 5, 5, 2, 3)

        assertEquals(0xFF326496.toInt(), blurred[12])
        assertEquals(0xFF326496.toInt(), blurred[0])
        assertTrue(blurred.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun blurSpreadsAnImpulse() {
        val width = 9
        val height = 9
        val pixels = IntArray(width * height)
        pixels[4 * width + 4] = 0xFFFFFFFF.toInt()

        val blurred = blurPixels(pixels, width, height, 2, 3)

        val centre = blurred[4 * width + 4] and 0xFF
        val neighbour = blurred[4 * width + 5] and 0xFF
        assertTrue("Centre should soften, was $centre", centre in 1..254)
        assertTrue("Blur should spread, was $neighbour", neighbour > 0)
    }

    @Test
    fun fileNameStripsCharactersFilesystemsReject() {
        val name = backdropFileName(
            title = "Song: Part 1/2?",
            artist = "AC/DC",
            timestampMillis = 0L,
        )

        assertTrue(name.startsWith("DubTonic_"))
        assertTrue(name.contains("AC_DC"))
        assertTrue(name.contains("Song"))
        assertFalse(name.contains("/"))
        assertFalse(name.contains(":"))
        assertFalse(name.contains("?"))
    }

    @Test
    fun blankMetadataFallsBackToTheAppName() {
        val name = backdropFileName(title = " ", artist = " ", timestampMillis = 0L)

        assertTrue(name.startsWith("DubTonic_"))
        assertTrue(name.endsWith("DubTonic"))
    }

    @Test
    fun scrimStopsRiseFromTopToBottom() {
        val stops = BackdropLook.SCRIM_STOPS
        assertEquals(0f, stops.first().first, 0f)
        assertEquals(1f, stops.last().first, 0f)
        assertTrue(stops.zipWithNext().all { (a, b) -> b.first > a.first })
        assertTrue(stops.all { (_, alpha) -> alpha in 0f..1f })
        assertTrue(stops.zipWithNext().all { (a, b) -> b.second >= a.second })
    }
}
