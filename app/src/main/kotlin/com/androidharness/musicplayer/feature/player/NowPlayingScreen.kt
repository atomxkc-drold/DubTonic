package com.androidharness.musicplayer.feature.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.settings.CodecDisplayMode
import com.androidharness.musicplayer.playback.audio.AudioLevelTap
import com.androidharness.musicplayer.ui.icons.PlayerIcons
import com.androidharness.musicplayer.ui.theme.PillShape
import kotlin.math.abs
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/**
 * Full-bleed artwork player.
 *
 * The cover fills the top half and is mirrored, blurred and dimmed underneath so the lower
 * half reads as a reflection of the same image rather than a flat gradient. The controls
 * sit low, directly above a bar visualiser driven by the audio pipeline.
 *
 * Gestures: double-tap the cover to favourite, swipe left/right to skip, pull down to close.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NowPlayingScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val colors by viewModel.colors.collectAsStateWithLifecycle()
    val levels by viewModel.levels.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val track = details?.takeIf { it.id == playback.trackId }
    val accent = colors.primary

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { viewModel.toggleFavorite() })
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            when {
                                abs(dragX) > abs(dragY) && abs(dragX) > 90f ->
                                    if (dragX > 0) viewModel.previous() else viewModel.next()
                                dragY > 140f -> onBack()
                            }
                            dragX = 0f
                            dragY = 0f
                        },
                        onDrag = { _, drag ->
                            dragX += drag.x
                            dragY += drag.y
                        },
                    )
                },
        ) {
            ArtworkBackdrop(playback.artworkUri, uiSettings.backdropBlurRadiusDp)
        }

        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.Start,
        ) {
            // Nearly edge to edge: a thin margin, rounded corners, tucked under the status
            // bar and ending just above the title.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .statusBarsPadding()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp),
            ) {
                AlbumArtCard(
                    artworkUri = playback.artworkUri,
                    fadeFraction = artBottomFade(uiSettings.backdropBlurRadiusDp),
                    favorite = track?.isFavorite == true,
                    onClick = viewModel::playPause,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {

            TextPill(
                text = playback.title.ifBlank { "Nothing playing" },
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
            )

            Spacer(Modifier.height(8.dp))

            TextPill(
                text = subtitle(playback.artist, playback.album),
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
            )

            Spacer(Modifier.height(14.dp))

            QualityLine(track, accent, uiSettings.codecDisplayMode)

            Spacer(Modifier.height(10.dp))

            WaveformScrubber(
                trackId = playback.trackId,
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
                isPlaying = playback.isPlaying,
                accent = accent,
                onSeek = viewModel::seekToFraction,
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = clock(playback.positionMs),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = clock(playback.durationMs),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(Modifier.height(30.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                QuickAction(
                    icon = PlayerIcons.Sparkle,
                    description = "Shuffle",
                    highlighted = playback.shuffleEnabled,
                    accent = accent,
                    enabled = playback.isConnected,
                    onClick = viewModel::toggleShuffle,
                )
                QuickAction(
                    icon = PlayerIcons.Download,
                    description = "Downloads and cache",
                    onClick = onOpenSettings,
                )
                QuickAction(
                    icon = PlayerIcons.Equalizer,
                    description = "Equalizer",
                    onClick = onOpenSettings,
                )
                QuickAction(
                    icon = PlayerIcons.Spectrum,
                    description = "Audio spectrum",
                    onClick = onOpenSettings,
                )
                QuickAction(
                    icon = Icons.Filled.Info,
                    description = "Track details",
                    onClick = onOpenSettings,
                )
                QuickAction(
                    icon = Icons.Filled.MoreVert,
                    description = "More options",
                    onClick = onOpenSettings,
                )
            }

            // Comfortable separation between the action row and the transport row: both are
            // full touch targets, so they must not read as one dense cluster.
            Spacer(Modifier.height(34.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = playback.isConnected,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        PlayerIcons.Queue, "Open library",
                        tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = viewModel::previous,
                    enabled = playback.isConnected,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        PlayerIcons.SkipPrevious, "Previous",
                        tint = Color.White, modifier = Modifier.size(34.dp),
                    )
                }
                Box(
                    Modifier.size(72.dp).clip(CircleShape)
                        .background(
                            if (playback.isConnected) {
                                Color.White.copy(alpha = if (playback.isPlaying) 0.18f else 0.10f)
                            } else {
                                Color.White.copy(alpha = 0.05f)
                            }
                        )
                        .border(
                            1.dp,
                            if (playback.isConnected) {
                                Color.White.copy(alpha = if (playback.isPlaying) 0.34f else 0.22f)
                            } else {
                                Color.White.copy(alpha = 0.10f)
                            },
                            CircleShape,
                        )
                        .clickable(enabled = playback.isConnected, onClick = viewModel::playPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playback.isPlaying) PlayerIcons.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playback.isPlaying) "Pause" else "Play",
                        tint = if (playback.isConnected) Color.White else Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(
                    onClick = viewModel::next,
                    enabled = playback.isConnected,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        PlayerIcons.SkipNext, "Next",
                        tint = Color.White, modifier = Modifier.size(34.dp),
                    )
                }
                IconButton(
                    onClick = viewModel::toggleFavorite,
                    enabled = track != null,
                    modifier = Modifier.size(48.dp),
                ) {
                    val favorite = track?.isFavorite == true
                    Icon(
                        imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                        tint = when {
                            track == null -> Color.White.copy(alpha = 0.30f)
                            favorite -> accent
                            else -> Color.White.copy(alpha = 0.85f)
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            BeatVisualizer(
                levels = levels,
                accent = accent,
                active = playback.isPlaying,
            )
                Spacer(Modifier.height(8.dp))
            }
        }

        // The cover owns the top edge, so the back arrow floats over the artwork.
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White.copy(alpha = 0.85f),
                )
            }
        }
    }
}

/**
 * Album art card: a square cover with rounded corners. It stays fully opaque so the corners
 * keep their curve, while a blurred, darkened band hides the bottom of the artwork.
 * A favourited track draws a gold ring that starts at the top centre and runs both ways
 * around the cover to meet at the bottom centre. Only the ring animates.
 */
@Composable
private fun AlbumArtCard(
    artworkUri: Uri?,
    fadeFraction: Float,
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    val dissolveStart = (1f - fadeFraction).coerceIn(0.1f, 0.9f)
    val ring = remember { Animatable(0f) }

    LaunchedEffect(favorite) {
        if (favorite) {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(durationMillis = 900, easing = LinearEasing))
        } else {
            ring.snapTo(0f)
        }
    }

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Square artwork: a hair taller than wide, never letterboxed.
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        Box(modifier = Modifier.size(side)) {
            if (favorite) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GoldGlow, shape)
                        .blur(18.dp)
                        .graphicsLayer { alpha = 0.55f },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .clickable(onClick = onClick),
            ) {
                if (artworkUri != null) {
                    AsyncImage(
                        model = artworkUri,
                        contentDescription = "Album art. Tap to play or pause.",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Bottom band: the same cover, blurred, then darkened into the backdrop.
                    AsyncImage(
                        model = artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(22.dp)
                            .graphicsLayer()
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        dissolveStart to Color.Transparent,
                                        1f to Color.Black,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "\u266a", color = Color.White.copy(alpha = 0.4f), fontSize = 44.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                dissolveStart to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.85f),
                            )
                        ),
                )
            }

            if (favorite) {
                FavouriteRing(
                    progress = ring.value,
                    cornerRadius = 28.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Two strokes that leave the top centre together, travel opposite ways around the rounded
 * cover and close the loop at the bottom centre. Nothing else on screen moves.
 */
@Composable
private fun FavouriteRing(
    progress: Float,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
) {
    if (progress <= 0f) return
    Canvas(modifier) {
        val radius = cornerRadius.toPx()
        val width = size.width
        val height = size.height
        val centreX = width / 2f

        val left = Path().apply {
            moveTo(centreX, 0f)
            lineTo(radius, 0f)
            arcTo(Rect(0f, 0f, radius * 2f, radius * 2f), 270f, -90f, false)
            lineTo(0f, height - radius)
            arcTo(Rect(0f, height - radius * 2f, radius * 2f, height), 180f, -90f, false)
            lineTo(centreX, height)
        }
        val right = Path().apply {
            moveTo(centreX, 0f)
            lineTo(width - radius, 0f)
            arcTo(Rect(width - radius * 2f, 0f, width, radius * 2f), 270f, 90f, false)
            lineTo(width, height - radius)
            arcTo(Rect(width - radius * 2f, height - radius * 2f, width, height), 0f, 90f, false)
            lineTo(centreX, height)
        }

        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        listOf(left, right).forEach { path ->
            val measure = PathMeasure()
            measure.setPath(path, false)
            val drawn = Path()
            measure.getSegment(0f, measure.length * progress, drawn, true)
            drawPath(drawn, color = GoldFrame, style = stroke)
        }
    }
}

private val GoldGlow = Color(0xFFFFD75E)
private val GoldFrame = Color(0xFFF2C14E)

/** Rounded pill behind a line of text, so the title stays readable over any artwork. */
@Composable
private fun TextPill(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    maxLines: Int = 1,
) {
    val shape = PillShape
    Box(
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = (fontSize.value * 1.22f).sp,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Share of the artwork's bottom edge swallowed by the fade. Raising the backdrop blur also
 * raises this, which is what hides the seam where the art meets the blurred background.
 */
private fun artBottomFade(blurRadiusDp: Int): Float =
    (0.30f + (blurRadiusDp.coerceIn(0, 60) / 60f) * 0.25f).coerceIn(0.30f, 0.55f)

/**
 * Mirrored, blurred cover behind the controls. There is no sharp full-width cover any more:
 * the artwork lives in its own card, so the backdrop only needs a soft top scrim to keep the
 * back arrow readable.
 */
@Composable
private fun BoxScope.ArtworkBackdrop(uri: Uri?, blurRadiusDp: Int = 38) {
    if (uri == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    AsyncImage(
        model = uri,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleY = -1f
                scaleX = 1.08f
                alpha = 0.90f
            }
            .blur(blurRadiusDp.dp),
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.10f),
                0.30f to Color.Black.copy(alpha = 0.28f),
                0.52f to Color.Black.copy(alpha = 0.62f),
                0.78f to Color.Black.copy(alpha = 0.86f),
                1f to Color.Black.copy(alpha = 0.96f),
            )
        )
    )

    Box(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.22f)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                )
            ),
    )
}

@Composable
private fun QualityLine(track: Track?, accent: Color, mode: CodecDisplayMode) {
    if (track == null) return
    FullQualityLine(track = track, mode = mode)
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    description: String,
    highlighted: Boolean = false,
    accent: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.32f
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.White.copy(alpha = 0.04f)
                    highlighted -> accent.copy(alpha = 0.24f)
                    else -> Color.White.copy(alpha = 0.07f)
                }
            )
            .border(
                1.dp,
                when {
                    !enabled -> Color.White.copy(alpha = 0.08f)
                    highlighted -> accent.copy(alpha = 0.65f)
                    else -> Color.White.copy(alpha = 0.16f)
                },
                CircleShape,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.32f)
                highlighted -> accent
                else -> Color.White.copy(alpha = 0.82f)
            }.copy(alpha = alpha),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Bar visualiser fed by [com.androidharness.musicplayer.playback.audio.VisualizerProcessor].
 *
 * Bars rise fast and fall slowly so kicks punch through and tails settle, and everything
 * decays to silence when playback stops.
 */
@Composable
private fun BeatVisualizer(
    levels: FloatArray,
    accent: Color,
    active: Boolean,
) {
    val smoothed = remember { FloatArray(AudioLevelTap.BAR_COUNT) }
    val current by rememberUpdatedState(levels)
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(active) {
        while (true) {
            withFrameNanos { }
            val target = if (active) current else SILENCE
            for (index in smoothed.indices) {
                val goal = target.getOrElse(index) { 0f }
                val rate = if (goal > smoothed[index]) 0.5f else 0.14f
                smoothed[index] += (goal - smoothed[index]) * rate
            }
            tick++
        }
    }

    Canvas(Modifier.fillMaxWidth().height(52.dp)) {
        // Reading the frame counter inside the draw scope invalidates only the draw pass.
        @Suppress("UNUSED_VARIABLE")
        val frame = tick

        val count = smoothed.size
        val gap = size.width / (count * 3.2f)
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)

        for (index in 0 until count) {
            val value = smoothed[index].coerceIn(0f, 1f)
            val barHeight = (size.height * (0.05f + 0.95f * value)).coerceAtLeast(2f)
            val x = index * (barWidth + gap)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accent, accent.copy(alpha = 0.35f)),
                    startY = size.height - barHeight,
                    endY = size.height,
                ),
                topLeft = Offset(x, size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

private val SILENCE = FloatArray(AudioLevelTap.BAR_COUNT)

private fun subtitle(artist: String, album: String): String = when {
    artist.isBlank() && album.isBlank() -> " "
    album.isBlank() -> artist
    artist.isBlank() -> album
    else -> "$artist · $album"
}

private fun sampleRateLabel(hz: Int): String = when {
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> "${(hz / 100.0).toInt() / 10.0} kHz"
}

private fun clock(ms: Long): String {
    val totalSeconds = (ms / 1000L).toInt().coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = (totalSeconds % 60).toString().padStart(2, '0')
    return "$minutes:$seconds"
}
