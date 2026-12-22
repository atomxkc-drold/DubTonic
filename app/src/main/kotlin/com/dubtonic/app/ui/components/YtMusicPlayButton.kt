package com.dubtonic.app.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.PlayerIcons
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * YouTube Music's transport button: a neutral round plate with a coloured disc inside it and
 * a play/pause glyph. The disc is matte rather than glossy to match DubTonic, and the whole
 * control springs on press while the glyph cross-scales when playback flips.
 *
 * With [parallax] the disc drifts a few percent with the phone's tilt (rotation vector), like
 * a wallpaper, so the plate reads as a window onto the coloured disc.
 */
@Composable
fun YtMusicPlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    enabled: Boolean = true,
    source: PlaybackSource = PlaybackSource.YT_MUSIC,
    parallax: Boolean = false,
) {
    val chrome = LocalChrome.current
    val dark = chrome.dark
    val plate = if (dark) Color(0xFF1E1E1E) else Color(0xFFF1F5F7)
    val plateEdge = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.85f)
    // Only the disc changes with the source: server is yellow, local is blue, YouTube stays red.
    val (discTop, discBottom) = when (source) {
        PlaybackSource.SUBSONIC -> Color(0xFFFFD24A) to Color(0xFFF0AE00)
        PlaybackSource.LOCAL -> Color(0xFF3440E6) to Color(0xFF1A22CC)
        PlaybackSource.YT_MUSIC -> Color(0xFFDD3B31) to Color(0xFFD0322A)
    }
    val glyphTint = if (dark) chrome.base else Color.White

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "ytPlatePress",
    )
    val discScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "ytDiscPress",
    )

    val tilt = rememberTilt(enabled = parallax)
    val density = LocalDensity.current
    val travelPx = with(density) { (size * 0.055f).toPx() }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = if (enabled) 1f else 0.42f
            }
            .clip(CircleShape)
            .background(plate)
            .border(1.dp, plateEdge, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Soft light that follows the disc, so the plate gets a little depth.
        if (parallax) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val drift = tilt.value
                        translationX = drift.x * travelPx * 0.6f
                        translationY = drift.y * travelPx * 0.6f
                    }
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                            center = Offset(0.35f * 200f, 0.30f * 200f),
                            radius = 120f,
                        ),
                    ),
            )
        }

        Box(
            modifier = Modifier
                .size(size * 0.56f)
                .graphicsLayer {
                    scaleX = discScale
                    scaleY = discScale
                    if (parallax) {
                        val drift = tilt.value
                        translationX = drift.x * travelPx
                        translationY = drift.y * travelPx
                    }
                }
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(discTop, discBottom))),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = {
                    (fadeIn(tween(140)) + scaleIn(initialScale = 0.62f, animationSpec = tween(160))) togetherWith
                        (fadeOut(tween(110)) + scaleOut(targetScale = 0.62f, animationSpec = tween(120)))
                },
                label = "ytGlyph",
            ) { isPlaying ->
                Icon(
                    imageVector = if (isPlaying) PlayerIcons.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = glyphTint,
                    modifier = Modifier.size(size * 0.27f),
                )
            }
        }
    }
}

/**
 * Device tilt as a normalised vector, read in a graphics layer so sensor events never
 * recompose the button. Rotation vector roll/pitch map to horizontal/vertical drift.
 */
@Composable
private fun rememberTilt(enabled: Boolean): androidx.compose.runtime.State<Offset> {
    val context = LocalContext.current
    val tilt = remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    DisposableEffect(context, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        if (manager == null || sensor == null) return@DisposableEffect onDispose {}

        val matrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                SensorManager.getOrientation(matrix, orientation)
                val roll = orientation[2]
                val pitch = orientation[1]
                val targetX = (-sin(roll) / 0.55f).coerceIn(-1f, 1f)
                val targetY = (atan2(sin(pitch), cos(pitch)) / 0.55f).coerceIn(-1f, 1f)
                // Low-pass so small hand movements do not jitter the disc.
                val current = tilt.value
                tilt.value = Offset(
                    current.x + (targetX - current.x) * 0.12f,
                    current.y + (targetY - current.y) * 0.12f,
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return tilt
}
