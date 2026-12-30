package com.dubtonic.app.feature.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPulseSignal
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * The studio monitor pair beside YOUR MUSIC.
 *
 * Paused, they breathe: a slow bob, a gentle lean and a sway that never quite repeats.
 * Playing, the whole cabinet rocks and lifts on ~104 BPM, the woofer throws two rings per
 * kick, sparkles pop on the strongest beat, and a live pulse from the audio chain adds an
 * extra kick when Pulse/visualiser is on. The pair tilts in 3D so it reads as a cabinet
 * being driven, not a sticker sliding around.
 */
@Composable
internal fun SpeakerJamMascot(
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val accent = chrome.accent
    val ember = Color(0xFFFF9A3C)
    val livePulse = LocalPulseSignal.current

    val power = animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "speakerPower",
    )

    // Idle time runs forever so the pair is never a dead sticker; the beat clock only runs while playing.
    val idle = remember { mutableFloatStateOf(0f) }
    val clock = remember { mutableFloatStateOf(0f) }
    val pulse = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (last != 0L) {
                idle.floatValue += ((frame - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            last = frame
        }
    }

    LaunchedEffect(playing) {
        if (!playing) {
            clock.floatValue = 0f
            pulse.floatValue = 0f
            return@LaunchedEffect
        }
        var last = 0L
        while (true) {
            val frame = withFrameNanos { it }
            if (last != 0L) {
                val dt = ((frame - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                clock.floatValue += dt
                val bars = clock.floatValue * BEAT_HZ
                val within = bars - floor(bars)
                val step = floor(bars).toInt() % 4
                val groove = exp(-within * 6.5f) * if (step == 0 || step == 2) 1f else 0.58f
                val live = (livePulse?.value ?: 0f) * 1.15f
                pulse.floatValue = maxOf(groove, live).coerceIn(0f, 1f)
            }
            last = frame
        }
    }

    // One transform for the cabinet and the rings, so the pulse stays welded to the driver.
    val speakerLayer: GraphicsLayerScope.() -> Unit = {
        val p = power.value
        val kick = pulse.floatValue
        val t = clock.floatValue
        val i = idle.floatValue
        val breathe = sin(i * TAU * 0.29f)
        val bob = sin(i * TAU * 0.19f)
        val lean = sin(i * TAU * 0.135f)

        // Idle alone moves at 35% of the amplitude, so a paused pair still breathes.
        val life = 0.35f + 0.65f * p
        rotationZ = sin(t * TAU * BEAT_HZ * 0.5f) * 6.5f * p + lean * 2.2f * life
        rotationY = sin(i * TAU * 0.17f) * 7f * life + kick * 3.5f * p
        cameraDistance = 14f * density

        val bounce = kick * 0.075f * p
        scaleX = 1f + bounce * 0.55f + breathe * 0.012f * (1f - p * 0.5f)
        scaleY = 1f + bounce + bob * 0.012f * (1f - p * 0.5f)
        translationY = -kick * 5.dp.toPx() * p + bob * 1.2.dp.toPx() * (1f - p * 0.4f)
        translationX = sin(t * TAU * BEAT_HZ * 0.5f) * 2.dp.toPx() * p
    }

    Box(
        modifier = modifier.semantics {
            contentDescription = if (playing) "Speaker pair jamming" else "Speaker pair"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = power.value
            val kick = pulse.floatValue
            val imgH = SpeakerImageHeight.toPx()
            val imgW = imgH * SPEAKER_ASPECT
            val cx = size.width / 2f
            val cy = size.height / 2f

            // A soft halo keeps a black cabinet readable on a dark theme.
            val glowAlpha = 0.10f + 0.16f * kick * p
            val glowRadius = imgW * (0.44f + 0.05f * kick)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = glowAlpha),
                        accent.copy(alpha = glowAlpha * 0.35f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy + imgH * 0.10f),
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = Offset(cx, cy + imgH * 0.10f),
            )

        }

        // A short, slack cable links the two cabinets. It shares the cabinet transform and
        // tucks its ends behind the image, so it reads as plugged into both without shouting.
        Canvas(Modifier.fillMaxSize().graphicsLayer(speakerLayer)) {
            val imgH = SpeakerImageHeight.toPx()
            val imgW = imgH * SPEAKER_ASPECT
            val cx = size.width / 2f
            val cy = size.height / 2f
            val left = Offset(cx - imgW * 0.075f, cy + imgH * 0.325f)
            val right = Offset(cx + imgW * 0.068f, cy + imgH * 0.329f)
            val sag = imgH * 0.11f
            val cord = Path().apply {
                moveTo(left.x, left.y)
                cubicTo(
                    left.x + imgW * 0.02f, left.y + sag,
                    right.x - imgW * 0.02f, right.y + sag,
                    right.x, right.y,
                )
            }
            drawPath(
                path = cord,
                color = chrome.muted.copy(alpha = 0.62f),
                style = Stroke(width = 1.15.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        Image(
            painter = painterResource(R.drawable.home_speaker_pair),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(SpeakerImageHeight)
                .width(SpeakerImageHeight * SPEAKER_ASPECT)
                .graphicsLayer(speakerLayer),
        )

        // Rings sit above the cabinets, so a driver pulse sweeps across the black front
        // instead of hiding behind it.
        Canvas(Modifier.fillMaxSize().graphicsLayer(speakerLayer)) {
            val p = power.value
            if (p <= 0.01f) return@Canvas
            val t = clock.floatValue
            val kick = pulse.floatValue
            val imgH = SpeakerImageHeight.toPx()
            val imgW = imgH * SPEAKER_ASPECT
            val cx = size.width / 2f
            val cy = size.height / 2f

            val woofers = listOf(
                Offset(cx - imgW * 0.196f, cy + imgH * 0.212f),   // left cabinet woofer
                Offset(cx + imgW * 0.187f, cy + imgH * 0.223f),   // right cabinet woofer
            )
            // Every kick flashes the woofer, so the driver itself reads as pumping.
            val flash = kick * 0.34f * p
            if (flash > 0.02f) {
                woofers.forEach { centre ->
                    val r = imgW * 0.15f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = flash),
                                ember.copy(alpha = flash * 0.55f),
                                Color.Transparent,
                            ),
                            center = centre,
                            radius = r,
                        ),
                        radius = r,
                        center = centre,
                    )
                }
            }

            woofers.forEachIndexed { speaker, centre ->
                for (i in 0..1) {
                    val phase = ((t * 0.9f + i * 0.5f + speaker * 0.25f) % 1f)
                    val radius = imgW * (0.05f + phase * 0.24f)
                    val alpha = (1f - phase) * 0.55f * p * (0.45f + 0.55f * kick)
                    if (alpha > 0.01f) {
                        drawCircle(
                            color = if (i == 0) ember.copy(alpha = alpha) else accent.copy(alpha = alpha * 0.85f),
                            radius = radius,
                            center = centre,
                            style = Stroke(
                                width = (1.5f * (1f - phase * 0.5f)).dp.toPx(),
                                cap = StrokeCap.Round,
                            ),
                        )
                    }
                }
            }

            val spark = ((kick - 0.22f) / 0.78f).coerceIn(0f, 1f)
            if (spark > 0.02f) {
                drawSparkle(
                    centre = Offset(cx - imgW * 0.46f, cy - imgH * 0.42f - (1f - spark) * 4.dp.toPx()),
                    radius = 5.dp.toPx() * spark * p,
                    color = accent,
                )
                drawSparkle(
                    centre = Offset(cx + imgW * 0.45f, cy - imgH * 0.05f - (1f - spark) * 5.dp.toPx()),
                    radius = 4.dp.toPx() * spark * p,
                    color = ember,
                )
                drawSparkle(
                    centre = Offset(cx - imgW * 0.36f, cy + imgH * 0.36f),
                    radius = 3.dp.toPx() * spark * p,
                    color = Color.White,
                )
            }
        }
    }
}


private const val BEAT_HZ = 104f / 60f
private const val TAU = PI.toFloat() * 2f

/** 549 × 420 cut from the cabinet render, white paper removed. */
private const val SPEAKER_ASPECT = 549f / 420f
private val SpeakerImageHeight = 62.dp

private fun DrawScope.drawSparkle(centre: Offset, radius: Float, color: Color) {
    if (radius <= 0.3f) return
    val inner = radius * 0.30f
    val path = Path().apply {
        moveTo(centre.x, centre.y - radius)
        lineTo(centre.x + inner, centre.y - inner)
        lineTo(centre.x + radius, centre.y)
        lineTo(centre.x + inner, centre.y + inner)
        lineTo(centre.x, centre.y + radius)
        lineTo(centre.x - inner, centre.y + inner)
        lineTo(centre.x - radius, centre.y)
        lineTo(centre.x - inner, centre.y - inner)
        close()
    }
    drawPath(path, color)
}
