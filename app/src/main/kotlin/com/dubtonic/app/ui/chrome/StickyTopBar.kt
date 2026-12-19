package com.dubtonic.app.ui.chrome

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Records the screen content behind a [StickyTopBar] into a display list.
 *
 * Put this on the full-size content root and keep the bar itself *outside* that subtree, or
 * the bar would draw into the layer it is sampling. hwui then sees the layer reference itself
 * and recurses in `prepareTreeImpl` until RenderThread's stack overflows. The layer is
 * re-recorded whenever the content draws, so the pinned bar always replays the current scroll
 * position. When the bar is not active the modifier is a no-op and nothing is captured.
 */
fun Modifier.captureStickyBackdrop(
    layer: GraphicsLayer,
    enabled: Boolean,
): Modifier = if (!enabled) {
    this
} else {
    drawWithContent {
        layer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(layer)
    }
}

@Composable
fun rememberStickyBackdropLayer(): GraphicsLayer = rememberGraphicsLayer()

/**
 * First-frame height for the pinned bar, used as scroll padding until the real bar is
 * measured. Without it the content visibly jumps up for one frame on screen entry.
 */
val StickyBarEstimate = 108.dp

/**
 * Pinned, frosted app bar.
 *
 * The captured content is replayed clipped to the bar and blurred with a RenderEffect
 * (API 31+), then a translucent scrim and the bar content are painted on top. On older APIs
 * the scrim turns almost opaque instead of falling back to a costly software blur.
 *
 * The gradient tail below the bar is part of this composable, so a caller that measures the
 * bar for scroll padding gets the full visual height, tail included.
 */
@Composable
fun StickyTopBar(
    backdrop: GraphicsLayer?,
    modifier: Modifier = Modifier,
    blurRadiusDp: Float = 28f,
    content: @Composable () -> Unit,
) {
    val chrome = LocalChrome.current
    val density = LocalDensity.current
    val radiusPx = with(density) { blurRadiusDp.dp.toPx() }
    // RenderEffect only exists from Android 12; below that the bar stays a dark glass plate.
    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        StickySurface(
            chrome = chrome,
            backdrop = backdrop,
            radiusPx = radiusPx,
            modifier = modifier,
            content = content,
        )
    } else {
        StickySurface(
            chrome = chrome,
            backdrop = null,
            radiusPx = 0f,
            modifier = modifier,
            content = content,
        )
    }
}

@Composable
private fun StickySurface(
    chrome: ChromePalette,
    backdrop: GraphicsLayer?,
    radiusPx: Float,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val blurred = backdrop != null
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            if (backdrop != null) {
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            clip = true
                            renderEffect = BlurEffect(radiusPx, radiusPx, TileMode.Clamp)
                        }
                        .drawWithContent { drawLayer(backdrop) },
                )
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(chrome.base.copy(alpha = if (blurred) 0.52f else 0.9f)),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                content()
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .background(
                    Brush.verticalGradient(
                        0f to chrome.base.copy(alpha = if (blurred) 0.42f else 0.65f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}
