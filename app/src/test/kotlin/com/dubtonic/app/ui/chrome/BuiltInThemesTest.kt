package com.dubtonic.app.ui.chrome

import androidx.compose.ui.graphics.Color
import com.dubtonic.app.domain.settings.BuiltInTheme
import com.dubtonic.app.domain.settings.StoredPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInThemesTest {

    @Test
    fun `every fixed theme has a complete spec`() {
        BuiltInTheme.entries
            .filter { it != BuiltInTheme.MATTE_FROST }
            .forEach { theme ->
                val spec = BuiltInThemes.fixed(theme)
                assertNotNull("Missing spec for $theme", spec)
                spec!!
                assertEquals(theme, spec.theme)
                assertTrue(spec.name.isNotBlank())
                assertTrue(spec.tagline.isNotBlank())
                assertEquals(4, spec.swatches.size)
                assertEquals(5, spec.albumPalette.accents.size)
            }
        assertNull(BuiltInThemes.fixed(BuiltInTheme.MATTE_FROST))
    }

    @Test
    fun `theme ids are unique and fixed palettes resolve on their own side of light and dark`() {
        assertEquals(
            BuiltInTheme.entries.size - 1,
            BuiltInThemes.All.size,
        )
        assertEquals(
            BuiltInThemes.All.size,
            BuiltInThemes.All.map { it.theme }.distinct().size,
        )
        BuiltInThemes.All.forEach { spec ->
            assertEquals(spec.chrome, BuiltInThemes.paletteFor(spec.theme, spec.dark))
            val otherSide = BuiltInThemes.paletteFor(spec.theme, !spec.dark)
            assertEquals(mattePalette(!spec.dark), otherSide)
        }
    }

    @Test
    fun `paper tiger mirrors its Tessera token bundle`() {
        val spec = BuiltInThemes.fixed(BuiltInTheme.PAPER_TIGER)!!
        assertEquals("Paper Tiger", spec.name)
        assertEquals(false, spec.dark)
        assertEquals(Color(0xFFEFEBDD), spec.chrome.base)
        assertEquals(Color(0xFF1F1D18), spec.chrome.ink)
        assertEquals(Color(0xFF1B1B1B), spec.chrome.accent)
        assertEquals(Color(0xFFFFFFFF), spec.chrome.accentInk)
        assertEquals(Color(0xFF3C3214), spec.shadowTint)
        assertEquals(0.16f, spec.shadowStrength)
        assertEquals(
            StoredPalette(
                primary = 0xFF1B1B1BL,
                secondary = 0xFFD9A800L,
                background = 0xFFEFEBDDL,
                onPrimary = 0xFFFFFFFFL,
                accents = listOf(
                    0xFFD9A800L,
                    0xFFBF2626L,
                    0xFF1B1B1BL,
                    0xFFF0BF1AL,
                    0xFFD63A3AL,
                ),
            ),
            spec.albumPalette,
        )
    }
}
