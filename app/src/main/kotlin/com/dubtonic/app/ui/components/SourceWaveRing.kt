package com.dubtonic.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.ui.chrome.BrandGold
import com.dubtonic.app.ui.chrome.BrandYellow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Blue for on-device files, the brand yellow for Subsonic, the YouTube red for YT Music. */
fun sourceRingColor(source: PlaybackSource?): Color = when (source) {
    PlaybackSource.LOCAL -> LocalRingBlue
    PlaybackSource.SUBSONIC -> BrandGold
    PlaybackSource.YT_MUSIC -> YtMusicRingRed
    null -> BrandGold
}

val LocalRingBlue: Color = Color(0xFF4C6BFF)
val YtMusicRingRed: Color = Color(0xFFE50914)

/**
 * The "this source is playing" glyph: a ring of short radial dashes with bursts shooting
 * outward, coloured by the source (yellow Subsonic, blue local, red YT Music).
 *
 * The bar count and width follow the glyph's own size, so the same composable reads as a
 * dense dashed ring at 54 dp on the continue card and as a legible badge at 24 dp in the
 * mini player. Every animated value is read in the draw phase; the surfaces that host it
 * never recompose while it moves.
 */
@Composable
fun SourceWaveRing(
    playing: Boolean,
    source: PlaybackSource?,
    animate: Boolean,
    modifier: Modifier = Modifier,
    fallbackColor: Color = BrandGold,
    onClick: (() -> Unit)? = null,
) {
    val accent = if (source == null) fallbackColor else sourceRingColor(source)
    val clickModifier = if (onClick != null) {
        Modifier
            .semantics { contentDescription = "Open equalizer" }
            // Consume the whole gesture so a host mini player's own tap recognizer does
            // not also fire and open Now Playing.
            .pointerInput(onClick) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            change.consume()
                            break
                        }
                        change.consume()
                    }
                    if (released) onClick.invoke()
                }
            }
    } else {
        Modifier
    }
    val phase: State<Float>? = if (animate && playing) {
        rememberInfiniteTransition(label = "sourceRing").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_800, easing = LinearEasing),
            ),
            label = "sourceRingPhase",
        )
    } else {
        null
    }

    Canvas(modifier.then(clickModifier)) {
        val animatedPhase = phase?.value ?: 0f
        val extent = size.minDimension
        if (extent <= 0f) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val innerRadius = extent * 0.275f
        val baseLength = extent * 0.016f
        val maxLength = extent * 0.115f
        val fullTurn = (2f * PI).toFloat()

        // Size the comb to the glyph: ~1.2 dashes per dp, capped so a big ring stays airy.
        val extentDp = extent / density
        val bars = (extentDp * 1.2f).roundToInt().coerceIn(24, 64)
        val spacing = fullTurn * innerRadius / bars
        val barWidth = (spacing * 0.42f).coerceIn(0.65.dp.toPx(), 2.2.dp.toPx())

        // Calm phases with only dots, loud phases with tall crowns.
        val energy = if (playing) {
            0.55f + 0.45f * (0.5f + 0.5f * sin(animatedPhase * 2f))
        } else {
            0.30f
        }

        fun pow10(value: Float): Float {
            val squared = value * value
            val fourth = squared * squared
            val eighth = fourth * fourth
            return eighth * squared
        }

        for (index in 0 until bars) {
            val angle = index * fullTurn / bars - (PI / 2f).toFloat()
            // Three wide groups plus seven narrow ones, orbiting the rim at different rates.
            val wide = pow10(0.5f + 0.5f * cos(3f * angle + animatedPhase * 2f))
            val narrow = pow10(0.5f + 0.5f * cos(7f * angle - animatedPhase * 3f + 1.1f))
            val flicker = 0.5f + 0.5f * sin(index * 2.39f + animatedPhase * 5f)
            val crest = (wide * 0.95f + narrow * 0.55f + flicker * 0.12f).coerceIn(0f, 1f)
            val length = baseLength + maxLength * crest * energy

            val direction = Offset(cos(angle), sin(angle))
            val start = center + direction * innerRadius
            val end = center + direction * (innerRadius + length)

            // The rim colour drifts around the circle: source colour through its hot end.
            val shimmer = 0.5f + 0.5f * cos(angle - animatedPhase * 2f)
            val tint = lerp(accent, Color.White, 0.10f + 0.30f * shimmer)

            drawLine(
                color = accent.copy(alpha = if (playing) 0.16f else 0.10f),
                start = start,
                end = end,
                strokeWidth = barWidth * 2.6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = start,
                end = end,
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
