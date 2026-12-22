package com.dubtonic.app.ui.components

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.PlayerIcons

/**
 * YouTube Music's transport button: a neutral round plate with a red disc inside it and a
 * white play/pause glyph. The disc is matte rather than glossy to match DubTonic, and the
 * whole control springs on press while the glyph cross-scales when playback flips.
 */
@Composable
fun YtMusicPlayButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    enabled: Boolean = true,
    source: PlaybackSource = PlaybackSource.YT_MUSIC,
) {
    val dark = LocalChrome.current.dark
    val plate = if (dark) Color(0xFF1E1E1E) else Color(0xFFF1F5F7)
    val plateEdge = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.85f)
    // Only the disc changes with the source: server is yellow, local is blue, YouTube stays red.
    val (redTop, redBottom) = when (source) {
        PlaybackSource.SUBSONIC -> Color(0xFFFFD24A) to Color(0xFFF0AE00)
        PlaybackSource.LOCAL -> Color(0xFF3440E6) to Color(0xFF1A22CC)
        PlaybackSource.YT_MUSIC -> Color(0xFFDD3B31) to Color(0xFFD0322A)
    }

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

    androidx.compose.foundation.layout.Box(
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
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .size(size * 0.56f)
                .graphicsLayer {
                    scaleX = discScale
                    scaleY = discScale
                }
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(redTop, redBottom))),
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
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.27f),
                )
            }
        }
    }
}
