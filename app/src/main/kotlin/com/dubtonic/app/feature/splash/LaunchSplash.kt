package com.dubtonic.app.feature.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.LocalChrome
import kotlinx.coroutines.delay

/**
 * Launch mark: the brand art fades in softly in the middle of the canvas, holds for a beat,
 * then fades out while the backdrop clears to the app. The header's own mark is already in
 * the top-left corner underneath, so the hand-off is a plain cross-fade with no travel.
 */
@Composable
fun LaunchSplash(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    onFinished: () -> Unit = {},
) {
    val chrome = LocalChrome.current
    val arrive = remember { Animatable(0f) }
    val leave = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            arrive.snapTo(1f)
            delay(240)
            leave.snapTo(1f)
            finished = true
            onFinished()
            return@LaunchedEffect
        }
        arrive.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = LinearOutSlowInEasing),
        )
        delay(200)
        leave.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 300, easing = LinearOutSlowInEasing),
        )
        finished = true
        onFinished()
    }

    if (finished) return

    val shown = arrive.value
    val gone = leave.value
    val iconAlpha = shown * (1f - gone)
    val backdropAlpha = 1f - gone

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.base.copy(alpha = backdropAlpha)),
    ) {
        val size = 96.dp
        // Soft halo behind the mark: the "glimpse" before it settles.
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(size * 2.3f)
                .graphicsLayer { alpha = 0.35f * shown * (1f - gone) }
                .background(
                    Brush.radialGradient(
                        listOf(
                            chrome.accent.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_brand),
            contentDescription = "DubTonic",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.Center)
                .size(size)
                .graphicsLayer {
                    alpha = iconAlpha
                    val pop = 0.94f + 0.06f * shown
                    scaleX = pop
                    scaleY = pop
                }
                .clip(RoundedCornerShape(size * 0.18f)),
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
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_brand),
            contentDescription = "DubTonic",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(96.dp * 0.18f)),
        )
    }
}
