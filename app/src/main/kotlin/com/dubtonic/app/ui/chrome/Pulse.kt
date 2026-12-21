package com.dubtonic.app.ui.chrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlinx.coroutines.flow.StateFlow

/**
 * Pulse: every elevation shadow in the app breathes with the beat of the playing track.
 *
 * The signal is one shared frame-rate value instead of an animation per surface. [matteShadow]
 * reads it inside its draw block, so a kick invalidates drawing only — no card, pill or mini
 * player recomposes eighteen times a second just to move a halo.
 */
class PulseSignal {

    internal val level = mutableFloatStateOf(0f)

    /** 0 is a still shadow, 1 is the hardest kick. Only read this from the draw phase. */
    val value: Float
        get() = level.floatValue
}

/** Null keeps shadows still, which is what previews and tests get. */
val LocalPulseSignal = staticCompositionLocalOf<PulseSignal?> { null }

/** Bands 0-7 of the analyser: roughly 40 Hz to 180 Hz, where the kick and the bass live. */
private const val PULSE_BANDS = 8

/**
 * Turns the analyser's spectrum into the shadow pulse.
 *
 * A kick is bass energy that arrives faster than a half-second follower can track, so the
 * follower works as a cheap transient detector without needing a tempo estimate. Sustained
 * bass still leaves a gentle swell, and the envelope falls in about 450 ms so the shadows
 * settle between hits instead of sticking at full brightness.
 */
@Composable
fun PulseDriver(
    signal: PulseSignal,
    levels: StateFlow<FloatArray>,
    playing: Boolean,
    enabled: Boolean,
    strength: Float,
) {
    val latest = remember { AtomicReference(FloatArray(PULSE_BANDS)) }
    LaunchedEffect(levels) {
        levels.collect { array ->
            latest.set(array.copyOf(PULSE_BANDS))
        }
    }
    val live by rememberUpdatedState(playing && enabled)
    val depth by rememberUpdatedState(strength.coerceIn(0f, 1f))

    LaunchedEffect(live) {
        if (!live) {
            signal.level.floatValue = 0f
            return@LaunchedEffect
        }
        var lastFrame = 0L
        var envelope = 0f
        var follower = 0f
        var sinceWrite = 1f
        while (true) {
            val frame = withFrameNanos { it }
            val delta = if (lastFrame == 0L) {
                1f / 60f
            } else {
                ((frame - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastFrame = frame

            val bands = latest.get()
            var bass = 0f
            var weight = 0f
            for (band in 0 until PULSE_BANDS) {
                // The lowest band carries the most kick; the upper ones only add body.
                val bandWeight = 1f - band / 10f
                bass += bands[band].coerceIn(0f, 1f) * bandWeight
                weight += bandWeight
            }
            bass = if (weight > 0f) bass / weight else 0f

            follower += (bass - follower) * (1f - exp(-delta / 0.45f))
            val kick = ((bass - follower) / (follower + 0.08f)).coerceIn(0f, 1f)
            val target = maxOf(kick, bass * 0.55f)
            envelope = maxOf(target, envelope - delta * 2.2f)

            val next = (envelope.pow(0.85f) * depth).coerceIn(0f, 1f)
            // 20 Hz is indistinguishable for a shadow halo; writing the state on every
            // frame would redraw every shadow on screen 60×/s.
            sinceWrite += delta
            if (sinceWrite >= 0.05f &&
                abs(next - signal.level.floatValue) > 0.002f
            ) {
                sinceWrite = 0f
                signal.level.floatValue = next
            }
        }
    }
}
