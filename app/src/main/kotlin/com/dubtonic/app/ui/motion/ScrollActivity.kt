package com.dubtonic.app.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.delay

/**
 * Lightweight, allocation-free scroll state shared across the app.
 *
 * Scrollable containers report movement through [Modifier.trackScrollActivity]; decorative
 * animations read [isScrolling] inside their animation loops and pause their writes while
 * the finger or fling is moving. Reading a @Volatile flag never triggers composition, so
 * starting or stopping a scroll never recomposes the screen.
 */
class ScrollActivity {
    @Volatile
    private var lastScrollNanos: Long = 0L

    fun onScroll() {
        lastScrollNanos = System.nanoTime()
    }

    /** True while a scroll or fling is actively moving the screen. */
    val isScrolling: Boolean
        get() = System.nanoTime() - lastScrollNanos < IDLE_WINDOW_NANOS

    /** Suspends while the screen is scrolling; useful for deferring optional artwork work. */
    suspend fun awaitIdle() {
        while (isScrolling) delay(64)
    }

    private companion object {
        /** Keeps the flag true through a short pause between fling frames. */
        const val IDLE_WINDOW_NANOS = 120_000_000L
    }
}

val LocalScrollActivity = staticCompositionLocalOf { ScrollActivity() }

/**
 * Reports nested scroll movement to [ScrollActivity]. Place before the scrollable
 * (`verticalScroll`/`LazyColumn`) in the modifier chain so nested-scroll dispatch reaches it.
 */
@Composable
fun Modifier.trackScrollActivity(): Modifier {
    val activity = LocalScrollActivity.current
    val connection = remember(activity) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.x != 0f || available.y != 0f) activity.onScroll()
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.x != 0f || consumed.y != 0f ||
                    available.x != 0f || available.y != 0f
                ) {
                    activity.onScroll()
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                activity.onScroll()
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                activity.onScroll()
                return Velocity.Zero
            }
        }
    }
    return this.nestedScroll(connection)
}

/**
 * A looping 0..1 progress value that pauses while the screen is being scrolled.
 *
 * The value is written once per frame only while the finger is still, and callers read it
 * inside `graphicsLayer`/`Canvas` draw blocks, so pausing costs one skipped write and no
 * recomposition. Use it instead of `rememberInfiniteTransition` for decorative motion on
 * long scrolling screens (cover orbit, flow conveyor, dial spin).
 */
@Composable
fun rememberPausableTurn(
    periodMillis: Long,
    enabled: Boolean = true,
    initial: Float = 0f,
): State<Float> {
    val activity = LocalScrollActivity.current
    val progress = remember { mutableFloatStateOf(initial) }
    LaunchedEffect(periodMillis, enabled) {
        if (!enabled) {
            progress.floatValue = initial
            return@LaunchedEffect
        }
        val period = periodMillis.coerceAtLeast(1L)
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            if (!activity.isScrolling) {
                val deltaMillis = (now - last) / 1_000_000f
                val next = progress.floatValue + deltaMillis / period
                progress.floatValue = next - kotlin.math.floor(next)
            }
            last = now
        }
    }
    return progress
}
