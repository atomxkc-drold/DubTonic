package com.dubtonic.app.ui.chrome

import androidx.compose.ui.graphics.Color
import com.dubtonic.app.domain.settings.BuiltInTheme
import com.dubtonic.app.domain.settings.StoredPalette

/**
 * Palette and shadow tokens for one built-in theme. Values mirror the Tessera theme
 * bundles: Matte Frost stays the adaptive house look, and every other entry carries a fixed
 * light or dark palette. Layout, shapes and motion are untouched.
 */
data class BuiltInThemeSpec(
    val theme: BuiltInTheme,
    val name: String,
    val tagline: String,
    val dark: Boolean,
    val chrome: ChromePalette,
    /** Swatch strip for the Settings picker: canvas, primary, secondary, tertiary. */
    val swatches: List<Color>,
    val albumPalette: StoredPalette,
    val shadowTint: Color,
    val shadowStrength: Float,
)

object BuiltInThemes {

    val Phosphor: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.PHOSPHOR,
        name = "Phosphor",
        tagline = "Terminal phosphor, zero gloss.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFD9FFE9),
            muted = Color(0xFF849D8F),
            base = Color(0xFF050907),
            accent = Color(0xFF00B86B),
            accentInk = Color(0xFF03150C),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF050907),
            Color(0xFF00B86B),
            Color(0xFF00A0B8),
            Color(0xFF9BE82B),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF00B86BL,
            secondary = 0xFF00A0B8L,
            background = 0xFF050907L,
            onPrimary = 0xFF03150CL,
            accents = listOf(
                0xFF00A0B8L,
                0xFF9BE82BL,
                0xFF00B86BL,
                0xFF2BD6F0L,
                0xFFC9FF5EL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.45f,
    )


    val Glacier: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.GLACIER,
        name = "Glacier",
        tagline = "Deep ice, heavy blur, wide radii.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFEAF5FC),
            muted = Color(0xFF9099A0),
            base = Color(0xFF080F16),
            accent = Color(0xFF1C6FFF),
            accentInk = Color(0xFF15110C),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF080F16),
            Color(0xFF1C6FFF),
            Color(0xFF38C8E8),
            Color(0xFF5263FF),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF1C6FFFL,
            secondary = 0xFF38C8E8L,
            background = 0xFF080F16L,
            onPrimary = 0xFF15110CL,
            accents = listOf(
                0xFF38C8E8L,
                0xFF5263FFL,
                0xFF1C6FFFL,
                0xFF8CEBFFL,
                0xFF7A88FFL,
            ),
        ),
        shadowTint = Color(0xFF000A18),
        shadowStrength = 0.42f,
    )


    val LinenPress: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.LINEN_PRESS,
        name = "Linen Press",
        tagline = "Pressed linen, navy ink and rust.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF24282C),
            muted = Color(0xFF6F706F),
            base = Color(0xFFEAE6DC),
            accent = Color(0xFF2F4858),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFEAE6DC),
            Color(0xFF2F4858),
            Color(0xFFB5643A),
            Color(0xFF6F8F86),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF2F4858L,
            secondary = 0xFFB5643AL,
            background = 0xFFEAE6DCL,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFFB5643AL,
                0xFF6F8F86L,
                0xFF2F4858L,
                0xFFC9774AL,
                0xFF88A89EL,
            ),
        ),
        shadowTint = Color(0xFF3C3428),
        shadowStrength = 0.18f,
    )

    val HarborSlate: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.HARBOR_SLATE,
        name = "Harbor Slate",
        tagline = "Cool harbor morning on oyster white.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF1E272B),
            muted = Color(0xFF6A7174),
            base = Color(0xFFE7EBEA),
            accent = Color(0xFF0B5E5E),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFE7EBEA),
            Color(0xFF0B5E5E),
            Color(0xFFB8453B),
            Color(0xFF3F4DB0),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF0B5E5EL,
            secondary = 0xFFB8453BL,
            background = 0xFFE7EBEAL,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFFB8453BL,
                0xFF3F4DB0L,
                0xFF0B5E5EL,
                0xFFCC5A4EL,
                0xFF5160C8L,
            ),
        ),
        shadowTint = Color(0xFF143237),
        shadowStrength = 0.16f,
    )

    val MonochromeInk: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.MONOCHROME_INK,
        name = "Monochrome Ink",
        tagline = "Black ink, one red accent, nothing else.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF1B1B1B),
            muted = Color(0xFF6F6E6C),
            base = Color(0xFFECEAE5),
            accent = Color(0xFF1B1B1B),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFECEAE5),
            Color(0xFF1B1B1B),
            Color(0xFFB92323),
            Color(0xFF9A9A9A),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF1B1B1BL,
            secondary = 0xFFB92323L,
            background = 0xFFECEAE5L,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFFB92323L,
                0xFF9A9A9AL,
                0xFF1B1B1BL,
                0xFFCC3030L,
                0xFFBDBDBDL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.16f,
    )

    val PaperTiger: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.PAPER_TIGER,
        name = "Paper Tiger",
        tagline = "Warm paper, black ink and tiger yellow.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF1F1D18),
            muted = Color(0xFF6E6B63),
            base = Color(0xFFEFEBDD),
            accent = Color(0xFF1B1B1B),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFEFEBDD),
            Color(0xFF1B1B1B),
            Color(0xFFD9A800),
            Color(0xFFBF2626),
        ),
        albumPalette = StoredPalette(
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
        shadowTint = Color(0xFF3C3214),
        shadowStrength = 0.16f,
    )

    val PaperTigerDark: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.PAPER_TIGER_DARK,
        name = "Paper Tiger Dark",
        tagline = "Warm ink, ivory paper and tiger yellow after dark.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFF3EEE2),
            muted = Color(0xFFA39E95),
            base = Color(0xFF14110C),
            accent = Color(0xFFEDE6D5),
            accentInk = Color(0xFF17130D),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF14110C),
            Color(0xFFEDE6D5),
            Color(0xFFD9A800),
            Color(0xFFBF2626),
        ),
        albumPalette = StoredPalette(
            primary = 0xFFEDE6D5L,
            secondary = 0xFFD9A800L,
            background = 0xFF14110CL,
            onPrimary = 0xFF17130DL,
            accents = listOf(
                0xFFD9A800L,
                0xFFBF2626L,
                0xFFEDE6D5L,
                0xFFF0BF1AL,
                0xFFD63A3AL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.42f,
    )





    val Oled: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.OLED,
        name = "OLED",
        tagline = "True-black OLED surfaces with minimal glow and sharp hairlines.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFF5F5F5),
            muted = Color(0xFF8E8E8E),
            base = Color(0xFF000000),
            accent = Color(0xFF1D4ED8),
            accentInk = Color(0xFFFFFFFF),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF000000),
            Color(0xFF1D4ED8),
            Color(0xFF14B8A6),
            Color(0xFFD9A800),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF1D4ED8L,
            secondary = 0xFF14B8A6L,
            background = 0xFF000000L,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFF14B8A6L,
                0xFFD9A800L,
                0xFF1D4ED8L,
                0xFF2DD4BFL,
                0xFFF0BF1AL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.55f,
    )

    val Whiteout: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.WHITEOUT,
        name = "WhiteOut",
        tagline = "Maximum white light with ink text and crisp black, blue and red accents.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF09090B),
            muted = Color(0xFF666668),
            base = Color(0xFFFFFFFF),
            accent = Color(0xFF18181B),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFFFFFFF),
            Color(0xFF18181B),
            Color(0xFF1D4ED8),
            Color(0xFFBE123C),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF18181BL,
            secondary = 0xFF1D4ED8L,
            background = 0xFFFFFFFFL,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFF1D4ED8L,
                0xFFBE123CL,
                0xFF18181BL,
                0xFF2563EBL,
                0xFFE11D48L,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.10f,
    )


    val OldAndroid: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.OLD_ANDROID,
        name = "Old Android",
        tagline = "Holo-era dark slate with bright blue, green and orange accents.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFE6E8EB),
            muted = Color(0xFF95979B),
            base = Color(0xFF101418),
            accent = Color(0xFF0099CC),
            accentInk = Color(0xFF00131A),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF101418),
            Color(0xFF0099CC),
            Color(0xFF669900),
            Color(0xFFFF8800),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF0099CCL,
            secondary = 0xFF669900L,
            background = 0xFF101418L,
            onPrimary = 0xFF00131AL,
            accents = listOf(
                0xFF669900L,
                0xFFFF8800L,
                0xFF0099CCL,
                0xFF99CC00L,
                0xFFFFBB33L,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.45f,
    )


    val OledEmber: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.OLED_EMBER,
        name = "OLED Ember",
        tagline = "True black with ember orange and warm cream glow.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFFFF4E6),
            muted = Color(0xFF9E978F),
            base = Color(0xFF000000),
            accent = Color(0xFFCF4A0E),
            accentInk = Color(0xFF15110C),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF000000),
            Color(0xFFCF4A0E),
            Color(0xFFC25C0A),
            Color(0xFFB91C1C),
        ),
        albumPalette = StoredPalette(
            primary = 0xFFCF4A0EL,
            secondary = 0xFFC25C0AL,
            background = 0xFF000000L,
            onPrimary = 0xFF15110CL,
            accents = listOf(
                0xFFC25C0AL,
                0xFFB91C1CL,
                0xFFCF4A0EL,
                0xFFF59E0BL,
                0xFFD93A3AL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.60f,
    )




    val Windows95: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.WINDOWS_95,
        name = "Windows 95",
        tagline = "Classic teal desktop, silver bevels and navy title bars.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF0A0A0A),
            muted = Color(0xFF3D3D3D),
            base = Color(0xFFC0C0C0),
            accent = Color(0xFF000080),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFC0C0C0),
            Color(0xFF000080),
            Color(0xFF005252),
            Color(0xFF8B0000),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF000080L,
            secondary = 0xFF005252L,
            background = 0xFFC0C0C0L,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFF005252L,
                0xFF8B0000L,
                0xFF000080L,
                0xFF007070L,
                0xFFB22222L,
            ),
        ),
        shadowTint = Color(0xFF282828),
        shadowStrength = 0.32f,
    )


    val BrutalistPaper: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.BRUTALIST_PAPER,
        name = "Brutalist Paper",
        tagline = "Raw paper, heavy ink borders and loud primary blocks.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF0B0B0B),
            muted = Color(0xFF4D4B49),
            base = Color(0xFFF5F1E8),
            accent = Color(0xFF0B0B0B),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFF5F1E8),
            Color(0xFF0B0B0B),
            Color(0xFFB38A00),
            Color(0xFFB00014),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF0B0B0BL,
            secondary = 0xFFB38A00L,
            background = 0xFFF5F1E8L,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFFB38A00L,
                0xFFB00014L,
                0xFF0B0B0BL,
                0xFFD9A800L,
                0xFFD0021BL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.35f,
    )



    val TerminalAmber: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.TERMINAL_AMBER,
        name = "Terminal Amber",
        tagline = "Amber phosphor on soot black with mono rhythm.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFFFD28A),
            muted = Color(0xFF9C8053),
            base = Color(0xFF070500),
            accent = Color(0xFFB36B00),
            accentInk = Color(0xFF1A0F00),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF070500),
            Color(0xFFB36B00),
            Color(0xFFC25F00),
            Color(0xFF9A7500),
        ),
        albumPalette = StoredPalette(
            primary = 0xFFB36B00L,
            secondary = 0xFFC25F00L,
            background = 0xFF070500L,
            onPrimary = 0xFF1A0F00L,
            accents = listOf(
                0xFFC25F00L,
                0xFF9A7500L,
                0xFFB36B00L,
                0xFFFF7A00L,
                0xFFD9A800L,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.55f,
    )



    val SolarizedPaper: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.SOLARIZED_PAPER,
        name = "Solarized Paper",
        tagline = "Warm Solarized paper with blue, teal and ochre ink.",
        dark = false,
        chrome = ChromePalette(
            ink = Color(0xFF073642),
            muted = Color(0xFF5B7779),
            base = Color(0xFFFDF6E3),
            accent = Color(0xFF155E8A),
            accentInk = Color(0xFFFFFFFF),
            dark = false,
        ),
        swatches = listOf(
            Color(0xFFFDF6E3),
            Color(0xFF155E8A),
            Color(0xFF148E85),
            Color(0xFF9A6B00),
        ),
        albumPalette = StoredPalette(
            primary = 0xFF155E8AL,
            secondary = 0xFF148E85L,
            background = 0xFFFDF6E3L,
            onPrimary = 0xFFFFFFFFL,
            accents = listOf(
                0xFF148E85L,
                0xFF9A6B00L,
                0xFF155E8AL,
                0xFF2AA198L,
                0xFFB58900L,
            ),
        ),
        shadowTint = Color(0xFF586E75),
        shadowStrength = 0.20f,
    )

    val Gruvbox: BuiltInThemeSpec = BuiltInThemeSpec(
        theme = BuiltInTheme.GRUVBOX,
        name = "Gruvbox",
        tagline = "Retro warm charcoal with mustard, orange and moss.",
        dark = true,
        chrome = ChromePalette(
            ink = Color(0xFFFBF1C7),
            muted = Color(0xFFABA58B),
            base = Color(0xFF282828),
            accent = Color(0xFFD79921),
            accentInk = Color(0xFF1A1300),
            dark = true,
        ),
        swatches = listOf(
            Color(0xFF282828),
            Color(0xFFD79921),
            Color(0xFFC64E1A),
            Color(0xFF689D6A),
        ),
        albumPalette = StoredPalette(
            primary = 0xFFD79921L,
            secondary = 0xFFC64E1AL,
            background = 0xFF282828L,
            onPrimary = 0xFF1A1300L,
            accents = listOf(
                0xFFC64E1AL,
                0xFF689D6AL,
                0xFFD79921L,
                0xFFFE8019L,
                0xFF8EC07CL,
            ),
        ),
        shadowTint = Color(0xFF000000),
        shadowStrength = 0.42f,
    )

    /** Fixed-appearance built-in themes, in catalog order. */
    val All: List<BuiltInThemeSpec> = listOf(
        Phosphor,
        Glacier,
        LinenPress,
        HarborSlate,
        MonochromeInk,
        PaperTiger,
        PaperTigerDark,
        Oled,
        Whiteout,
        OldAndroid,
        OledEmber,
        Windows95,
        BrutalistPaper,
        TerminalAmber,
        SolarizedPaper,
        Gruvbox,
    )

    fun fixed(theme: BuiltInTheme): BuiltInThemeSpec? =
        All.firstOrNull { it.theme == theme }

    /** The palette to apply for [theme] given the resolved dark state. */
    fun paletteFor(theme: BuiltInTheme, dark: Boolean): ChromePalette {
        val spec = fixed(theme)?.takeIf { it.dark == dark }
        return spec?.chrome ?: mattePalette(dark)
    }

    /** Built-in theme colours take over the album palette slot while one is selected. */
    fun albumPalette(theme: BuiltInTheme): StoredPalette? = fixed(theme)?.albumPalette
}
