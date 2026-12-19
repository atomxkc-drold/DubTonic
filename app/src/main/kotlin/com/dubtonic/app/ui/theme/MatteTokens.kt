package com.dubtonic.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Matte Frost design tokens: geometry, frosted surface tints and the source pill palettes.
 *
 * The palette is deliberately matte: no white gloss, no specular rim, low-alpha neutral tint
 * over a heavy backdrop blur. Existing brand colours and badges keep their current values;
 * these tokens only drive the frosted surfaces built on top of them.
 */
object MatteTokens {
    /** Hero cards, Now Playing panels, modal sheets. */
    val CardLarge: Shape = RoundedCornerShape(32.dp)

    /** Track group containers and settings cards. */
    val CardMedium: Shape = RoundedCornerShape(24.dp)

    /** Badges, source selectors, action buttons, floating nav. */
    val PillShape: Shape = CircleShape

    /** Primary floating cards, bottom sheets, mini-player. */
    val BackdropBlurHeavy = 36.dp

    /** Nested elevated pills where a second heavy live blur is wasteful. */
    val BackdropBlurSubtle = 16.dp

    /** Keeps flat translucent fills from banding into a glossy plastic look. */
    const val MatteNoiseFactor = 0.04f

    val FrostedSurfaceDark = Color(0xFF1C1D21).copy(alpha = 0.68f)
    val FrostedSurfaceLight = Color(0xFFF4F5F7).copy(alpha = 0.62f)
    val NestedPillTintDark = Color(0xFF2A2C32).copy(alpha = 0.72f)
    val NestedPillTintLight = Color(0xFFFFFFFF).copy(alpha = 0.55f)

    val DiffusedShadowAmbient = Color.Black.copy(alpha = 0.14f)

    // Matte vertical gradients. Each pair stays close in luminance so the pill reads flat,
    // not lacquered.
    val LocalBlueTop = Color(0xFF2835D8)
    val LocalBlueBottom = Color(0xFF3E4CE8)
    val YtMusicRedTop = Color(0xFFD62828)
    val YtMusicRedBottom = Color(0xFFE63939)
    val SubsonicAmberTop = Color(0xFFFFC125)
    val SubsonicAmberBottom = Color(0xFFFFD147)

    fun sourceShadow(top: Color): Color = top.copy(alpha = 0.32f)

    /** Non-glossy hairline: white 14% on dark glass, 25% on light glass. */
    fun hairline(dark: Boolean): Color =
        Color.White.copy(alpha = if (dark) 0.14f else 0.25f)

    fun frostedSurface(dark: Boolean): Color =
        if (dark) FrostedSurfaceDark else FrostedSurfaceLight

    fun nestedPillTint(dark: Boolean): Color =
        if (dark) NestedPillTintDark else NestedPillTintLight
}
