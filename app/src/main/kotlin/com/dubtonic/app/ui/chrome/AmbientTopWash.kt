package com.dubtonic.app.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * The app-wide default ambient wall: a dark charcoal canvas lit by soft lime, violet,
 * teal and ember clouds. It is the default look before any music plays and stays on every
 * screen behind the matte glass cards, using cached radial gradients only (no blur, no
 * animation), so it costs almost nothing to draw.
 */
@Composable
fun AmbientTopWash(
    primary: Color? = null,
    secondary: Color? = null,
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val chrome = LocalChrome.current
    val dark = chrome.dark
    val strength = intensity.coerceIn(0f, 1.5f)
    // Brand default palette matching the reference wash; artwork colours only nudge it.
    val warmBase = Color(0xFFD6F25B)
    val coolBase = Color(0xFF7568FF)
    val tealBase = Color(0xFF3ED6C4)
    val emberBase = Color(0xFFFF7A45)
    val warm = if (primary != null) lerp(warmBase, primary, 0.22f) else warmBase
    val cool = if (secondary != null) lerp(coolBase, secondary, 0.22f) else coolBase
    val teal = if (secondary != null) lerp(tealBase, secondary, 0.26f) else tealBase
    val ember = if (primary != null) lerp(emberBase, primary, 0.18f) else emberBase
    val topBand = if (dark) Color(0xFF1A1C21) else Color(0xFFF3F4F7)
    val bottomFade = if (dark) Color(0xFF0B0C0F) else chrome.base

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topFade = Brush.verticalGradient(
                    colors = listOf(
                        topBand.copy(alpha = if (dark) 0.48f else 0.58f),
                        topBand.copy(alpha = if (dark) 0.18f else 0.22f),
                        topBand.copy(alpha = 0f),
                    ),
                    startY = 0f,
                    endY = h * 0.52f,
                )
                val limeGlow = Brush.radialGradient(
                    colors = listOf(
                        warm.copy(alpha = (if (dark) 0.27f else 0.13f) * strength),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.88f, h * 0.02f),
                    radius = w * 0.86f,
                )
                val violetGlow = Brush.radialGradient(
                    colors = listOf(
                        cool.copy(alpha = (if (dark) 0.25f else 0.12f) * strength),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.02f, h * 0.34f),
                    radius = w * 0.82f,
                )
                val tealGlow = Brush.radialGradient(
                    colors = listOf(
                        teal.copy(alpha = (if (dark) 0.18f else 0.09f) * strength),
                        Color.Transparent,
                    ),
                    center = Offset(w * 1.0f, h * 0.56f),
                    radius = w * 0.72f,
                )
                val emberGlow = Brush.radialGradient(
                    colors = listOf(
                        ember.copy(alpha = (if (dark) 0.14f else 0.07f) * strength),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.86f, h * 0.96f),
                    radius = w * 0.62f,
                )
                val bottomShade = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        bottomFade.copy(alpha = if (dark) 0.44f else 0.05f),
                    ),
                    startY = h * 0.56f,
                    endY = h,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(topFade)
                    drawRect(limeGlow)
                    drawRect(violetGlow)
                    drawRect(tealGlow)
                    drawRect(emberGlow)
                    drawRect(bottomShade)
                }
            },
    )
}
