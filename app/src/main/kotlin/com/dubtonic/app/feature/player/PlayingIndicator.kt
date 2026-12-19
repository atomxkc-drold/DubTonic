package com.dubtonic.app.feature.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.ui.chrome.LocalChrome
import kotlin.math.PI
import kotlin.math.sin

/**
 * The compact "this one is playing" glyph: four glowing bars that breathe with the track.
 *
 * It mirrors the wide bar visualiser on Now Playing at row scale, so the same language marks
 * the current track in every list. [active] freezes the bars into a readable static shape
 * instead of hiding the marker when playback is paused.
 */
@Composable
fun PlayingBars(
    modifier: Modifier = Modifier,
    color: Color = LocalChrome.current.accent,
    active: Boolean = true,
    barCount: Int = 4,
) {
    val phase: State<Float>? = if (active) {
        rememberInfiniteTransition(label = "playingBars").animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_500, easing = LinearEasing),
            ),
            label = "playingBarsPhase",
        )
    } else {
        null
    }

    // The core leans toward white so the bars read like lit filaments on dark glass; the
    // wider, dimmer pass underneath gives them the soft bloom of the reference visual.
    val core = lerp(color, Color.White, 0.55f)
    val bloom = color.copy(alpha = 0.22f)

    Canvas(
        modifier = modifier.size(width = 17.dp, height = 15.dp),
    ) {
        // Read the animated phase inside the draw lambda: the bars redraw each frame without
        // recomposing the row that hosts this glyph.
        val animatedPhase = phase?.value ?: 0f
        val gap = 2.dp.toPx()
        val barWidth = 2.dp.toPx()
        val totalWidth = barCount * barWidth + (barCount - 1) * gap
        val firstX = (size.width - totalWidth) / 2f + barWidth / 2f
        val floor = size.height

        repeat(barCount) { index ->
            val breathe = 0.5f + 0.5f * sin(animatedPhase + index * 1.7f)
            val counter = 0.22f * sin(2f * animatedPhase + index * 0.9f)
            val fraction = (0.24f + 0.56f * breathe + counter).coerceIn(0.16f, 1f)
            val top = floor - floor * fraction
            val x = firstX + index * (barWidth + gap)

            drawLine(
                color = bloom,
                start = Offset(x, floor),
                end = Offset(x, top),
                strokeWidth = barWidth * 2.7f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = core,
                start = Offset(x, floor),
                end = Offset(x, top),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
