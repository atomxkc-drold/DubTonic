package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.dubtonic.app.ui.chrome.LocalLightBackgroundWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed ambient wall for the home screen: the playing artwork blurred to
 * near-abstraction, three slowly drifting colour clouds sampled from the album palette,
 * a rotating sheen and a vignette. Every layer is a gradient, so it stays cheap on devices
 * where [blur] is a no-op (below API 31).
 *
 * Every animated value is read inside a `graphicsLayer` block instead of during composition,
 * and [parallax] is a lambda rather than a scroll value. The wall therefore re-records only
 * draw layers while the user scrolls or the clouds drift; it never recomposes the home screen
 * frame by frame.
 */
@Composable
fun HomeBackdrop(
    spec: AuroraSpec,
    artwork: Uri?,
    dark: Boolean,
    blurRadiusDp: Int,
    parallax: () -> Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Light theme only: lift the album-colour wash toward paper white. Dark mode ignores it.
    val lightWhite = LocalLightBackgroundWhite.current.coerceIn(0f, 1f)
    // The wall is blurred beyond recognition, so a 512 px decode is plenty. This keeps the
    // texture small and the GPU blur cheap instead of sampling a full-resolution cover.
    val backdropRequest = remember(artwork, context) {
        artwork?.let { uri ->
            ImageRequest.Builder(context)
                .data(uri)
                .size(512)
                .allowHardware(true)
                .build()
        }
    }
    val colors = remember(spec, dark, lightWhite) {
        val base = if (dark) {
            lerp(spec.shade, Color.Black, 0.30f)
        } else {
            // 0 keeps today's 88%-white wash; 1 lands on paper white.
            lerp(lerp(spec.shade, Color.White, 0.88f), Color.White, lightWhite)
        }
        val blobPull = if (dark) 0.22f else 0.35f * (1f - lightWhite * 0.85f)
        val floor = if (dark) 0.25f else 0.25f * (1f - lightWhite)
        BackdropColors(
            vertical = Brush.verticalGradient(
                listOf(
                    if (dark) lerp(spec.shade, spec.blobs[0], blobPull) else lerp(base, spec.blobs[0], blobPull),
                    base,
                    lerp(base, Color.Black, floor),
                ),
            ),
            vignette = Brush.radialGradient(
                listOf(
                    Color.Transparent,
                    lerp(base, Color.Black, if (dark) 0.42f else 0.10f * (1f - lightWhite)),
                ),
            ),
            sheen = Brush.sweepGradient(
                listOf(
                    Color.Transparent,
                    spec.glow.copy(alpha = 0.14f),
                    Color.Transparent,
                    Color.Transparent,
                ),
            ),
        )
    }
    val cloudAlpha = if (dark) 0.40f else 0.30f * (1f - lightWhite * 0.8f)
    val drift = spec.driftMillis > 0

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(colors.vertical),
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        if (backdropRequest != null) {
            AsyncImage(
                model = backdropRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.32f
                        scaleY = 1.32f
                        alpha = if (dark) 0.54f else 0.34f * (1f - lightWhite * 0.9f)
                        translationY = parallax() * 0.12f
                    }
                    // Keep the cover recognisable as a blur instead of washing it into
                    // the aurora; the mini player uses the same idea at full strength.
                    .blur((blurRadiusDp * 1.0f).dp),
            )
        }

        DriftingCloud(
            color = spec.blobs[0],
            sizeFraction = 0.95f,
            anchorX = -0.10f,
            anchorY = -0.06f,
            alpha = cloudAlpha,
            phase = 0f,
            driftMillis = spec.driftMillis,
            widthPx = widthPx,
            heightPx = heightPx,
            parallax = parallax,
        )
        DriftingCloud(
            color = spec.blobs[1],
            sizeFraction = 0.85f,
            anchorX = 0.55f,
            anchorY = 0.18f,
            alpha = cloudAlpha * 0.9f,
            phase = 2.1f,
            driftMillis = spec.driftMillis,
            widthPx = widthPx,
            heightPx = heightPx,
            parallax = parallax,
        )
        DriftingCloud(
            color = spec.blobs[2],
            sizeFraction = 1.1f,
            anchorX = 0.20f,
            anchorY = 0.55f,
            alpha = cloudAlpha * 0.75f,
            phase = 4.3f,
            driftMillis = spec.driftMillis,
            widthPx = widthPx,
            heightPx = heightPx,
            parallax = parallax,
        )

        if (drift) {
            val sweep = rememberInfiniteTransition(label = "sheen").animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 52_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "sheenRotation",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = sweep.value }
                    .background(colors.sheen),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.vignette),
        )
    }
}

private class BackdropColors(
    val vertical: Brush,
    val vignette: Brush,
    val sheen: Brush,
)

@Composable
private fun DriftingCloud(
    color: Color,
    sizeFraction: Float,
    anchorX: Float,
    anchorY: Float,
    alpha: Float,
    phase: Float,
    driftMillis: Int,
    widthPx: Float,
    heightPx: Float,
    parallax: () -> Float,
) {
    val drift = if (driftMillis > 0) {
        rememberInfiniteTransition(label = "cloud").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = driftMillis, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "cloudDrift",
        )
    } else {
        null
    }
    val brush = remember(color, alpha) {
        Brush.radialGradient(
            listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
        )
    }
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .size(with(density) { (widthPx * sizeFraction).toDp() })
            .graphicsLayer {
                val progress = drift?.value ?: 0.5f
                val angle = progress * 2f * PI.toFloat() + phase
                translationX = widthPx * (anchorX + cos(angle) * 0.055f)
                translationY = heightPx * (anchorY + sin(angle) * 0.035f) + parallax() * 0.16f
            }
            .background(brush),
    )
}

