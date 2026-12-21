package com.dubtonic.app.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dubtonic.app.ui.chrome.BrandMark
import com.dubtonic.app.ui.chrome.LocalChrome
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Launch mark: the app icon sits alone in the middle of the canvas, then flies to the
 * top-left slot where the brand header keeps it. The backdrop fades out just before the
 * icon hands over, so the header's own mark replaces it without a visible jump.
 */
@Composable
fun LaunchSplash(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    onFinished: () -> Unit = {},
) {
    val chrome = LocalChrome.current
    val progress = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            delay(180)
            finished = true
            onFinished()
            return@LaunchedEffect
        }
        delay(80)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
        )
        finished = true
        onFinished()
    }

    if (finished) return

    val p = progress.value
    val alphaIn = ((p - 0.90f) / 0.10f).coerceIn(0f, 1f)
    val backgroundAlpha = 1f - ((p - 0.82f) / 0.18f).coerceIn(0f, 1f)
    val size = 96.dp + (40.dp - 96.dp) * p

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.base.copy(alpha = backgroundAlpha)),
    ) {
        val density = LocalDensity.current
        val statusTop = WindowInsets.statusBars.getTop(density)
        val sizePx = with(density) { size.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val startX = widthPx / 2f - sizePx / 2f
        val startY = heightPx / 2f - sizePx / 2f - with(density) { 24.dp.toPx() }
        val endX = with(density) { 20.dp.toPx() }
        val endY = statusTop + with(density) { 6.dp.toPx() }
        val x = startX + (endX - startX) * p
        val y = startY + (endY - startY) * p

        BrandMark(
            size = size,
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .graphicsLayer { alpha = 1f - alphaIn },
        )
    }
}

/** Static pose used while the stored settings are still being read. */
@Composable
fun LaunchMark(modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.base),
    ) {
        val density = LocalDensity.current
        val sizePx = with(density) { 96.dp.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        BrandMark(
            size = 96.dp,
            modifier = Modifier.offset {
                IntOffset(
                    (widthPx / 2f - sizePx / 2f).roundToInt(),
                    (heightPx / 2f - sizePx / 2f).roundToInt() - with(density) { 24.dp.roundToPx() },
                )
            },
        )
    }
}
