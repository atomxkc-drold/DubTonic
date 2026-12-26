package com.dubtonic.app.ui.motion

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.flow.first

/**
 * Directional motion blur for scrolling surfaces.
 *
 * A scroll gesture reports its per-frame delta through nested scroll. Fast movement raises
 * the blur radius; an idle ticker decays it back to zero, so content smears during a fling
 * and snaps back to crisp when scrolling stops.
 *
 * Scroll performance safeguards:
 *  - slow drags never trigger the full-screen RenderEffect (only fast deltas do);
 *  - the decay follows the frame clock and writes only meaningful radius changes;
 *  - if frames stay slow for three consecutive frames, blur suppresses itself for a short
 *    cooldown so a weak GPU degrades to crisp scrolling instead of sustained jitter.
 *
 * Placement matters: this modifier must sit *before* `verticalScroll`/`LazyColumn` in the
 * chain, because nested-scroll dispatch travels outward to ancestors. The radius is read
 * inside `graphicsLayer`, so a moving scroll invalidates the layer only and never
 * recomposes the screen.
 *
 * On API < 31 there is no RenderEffect, so the blur is a no-op rather than a costly
 * software fallback.
 */
@Composable
fun Modifier.motionBlurScroll(
    enabled: Boolean,
    intensityPercent: Int,
): Modifier {
    if (!enabled || intensityPercent <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this
    }

    val density = LocalDensity.current
    val maxRadiusPx = remember(density) { with(density) { MotionBlur.MAX_RADIUS.dp.toPx() } }
    val startThresholdPx = remember(density) { with(density) { MotionBlur.START_DELTA.dp.toPx() } }
    val strength = remember(intensityPercent, maxRadiusPx) {
        // Per-frame scroll delta (px) to blur radius (px).
        (intensityPercent / 100f) * MotionBlur.DELTA_TO_RADIUS * maxRadiusPx / MotionBlur.MAX_RADIUS
    }
    // A plain atomic so the draw lambda can read it without subscribing to snapshot state.
    val suppressUntilNanos = remember { AtomicLong(0L) }

    var radius by remember { mutableFloatStateOf(0f) }

    // Sleep until a scroll raises the blur, then decay it on the frame clock. An idle
    // screen keeps no ticker alive.
    LaunchedEffect(Unit) {
        while (true) {
            snapshotFlow { radius }.first { it > 0f }
            var slowStreak = 0
            var lastFrame = withFrameNanos { it }
            while (radius > 0f) {
                val now = withFrameNanos { it }
                val frameMs = ((now - lastFrame) / 1_000_000f).coerceIn(0.5f, 64f)
                lastFrame = now
                if (System.nanoTime() < suppressUntilNanos.get()) {
                    radius = 0f
                    break
                }
                if (frameMs > MotionBlur.SLOW_FRAME_MS) {
                    slowStreak++
                    if (slowStreak >= MotionBlur.SLOW_FRAME_LIMIT) {
                        suppressUntilNanos.set(System.nanoTime() + MotionBlur.SUPPRESS_NANOS)
                        radius = 0f
                        break
                    }
                } else if (slowStreak > 0) {
                    slowStreak--
                }
                val factor = MotionBlur.DECAY.pow(frameMs / 16f)
                val next = radius * factor
                radius = if (next < MotionBlur.MIN_RADIUS) 0f else next
            }
        }
    }

    val connection = remember(strength, maxRadiusPx, startThresholdPx, suppressUntilNanos) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (System.nanoTime() < suppressUntilNanos.get()) return Offset.Zero
                val delta = abs(available.y)
                if (delta < startThresholdPx) return Offset.Zero
                val target = (delta * strength).coerceIn(0f, maxRadiusPx)
                if (target > radius) radius = target
                return Offset.Zero
            }
        }
    }

    return this
        .nestedScroll(connection)
        .graphicsLayer {
            renderEffect = if (
                radius >= MotionBlur.MIN_RADIUS &&
                System.nanoTime() >= suppressUntilNanos.get()
            ) {
                // Clamp, not Decal: Decal makes everything outside the scroll layer transparent,
                // which cut the first pill or title at the top/left edge while a swipe
                // blurred the surface. Clamp extends the edge pixels instead.
                BlurEffect(radius, radius, TileMode.Clamp)
            } else {
                null
            }
        }
}

object MotionBlur {
    /** Strongest blur while scrolling, in dp. Full-screen RenderEffect is costly. */
    const val MAX_RADIUS = 5f

    /** How far a scroll delta travels, relative to the maximum radius. */
    const val DELTA_TO_RADIUS = 1.4f

    /** Per-frame delta below this (~2 dp) stays crisp; slow drags never pay for blur. */
    const val START_DELTA = 2f

    /** Smallest radius worth a RenderEffect pass, in px. */
    const val MIN_RADIUS = 0.5f

    /** Fraction of the radius kept per 16 ms frame; the rest is the smear fading out. */
    const val DECAY = 0.78f

    /** A frame slower than this counts toward the adaptive downgrade. */
    const val SLOW_FRAME_MS = 20f

    /** Consecutive slow frames before blur disables itself for a cooldown. */
    const val SLOW_FRAME_LIMIT = 3

    /** How long blur stays off after a janky gesture, in nanos. */
    const val SUPPRESS_NANOS = 1_500_000_000L
}
