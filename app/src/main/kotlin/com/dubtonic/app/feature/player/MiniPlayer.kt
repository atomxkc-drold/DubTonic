package com.dubtonic.app.feature.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.R
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.ServerHealth
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.ui.chrome.ConnectionDot
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.ui.components.SourceWaveRing
import com.dubtonic.app.ui.components.YtMusicPlayButton
import com.dubtonic.app.ui.glass.GlassSurface
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.YtMusicMark

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.MiniPlayer(
    state: PlaybackUiState,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    format: String? = null,
    hiRes: Boolean = false,
    serverHealth: ServerHealth = ServerHealth(),
    animate: Boolean = true,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (!state.hasQueue) return

    val nowPlayingLabel = stringResource(R.string.cd_now_playing)
    val playerShape = RoundedCornerShape(24.dp)
    val playerHeight = 68.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .matteShadow(playerShape, 16.dp)
            .clip(playerShape)
            .background(Color.Black)
            .semantics { contentDescription = nowPlayingLabel }
            // One gesture handler for the whole bar: a short double-tap window keeps a
            // single tap opening Now Playing near-instantly, while a second tap inside it
            // toggles playback and a horizontal/vertical drag changes track or dismisses.
            .pointerInput(onClick, onPlayPause, onPrevious, onNext, onDismiss) {
                var lastTapUp = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = true)
                    var dx = 0f
                    var dy = 0f
                    var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                    var canceled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            canceled = true
                            break
                        }
                        val delta = change.position - change.previousPosition
                        dx += delta.x
                        dy += delta.y
                        if (kotlin.math.hypot(dx.toDouble(), dy.toDouble()) >
                            viewConfiguration.touchSlop
                        ) {
                            change.consume()
                        }
                        if (!change.pressed) {
                            up = change
                            break
                        }
                        if (event.changes.none { it.pressed }) {
                            canceled = true
                            break
                        }
                    }
                    val lifted = up
                    if (canceled || lifted == null) return@awaitEachGesture
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) >
                        viewConfiguration.touchSlop
                    ) {
                        if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                            if (dx > 90f) onNext() else if (dx < -90f) onPrevious()
                        } else if (dy > 70f) {
                            onDismiss()
                        }
                        lastTapUp = 0L
                        return@awaitEachGesture
                    }
                    val upTime = lifted.uptimeMillis
                    if (upTime - lastTapUp in 0..DOUBLE_TAP_WINDOW_MS) {
                        lastTapUp = 0L
                        onPlayPause()
                        return@awaitEachGesture
                    }
                    lastTapUp = upTime
                    // Wait briefly for a second tap before treating this as a single tap.
                    val second = withTimeoutOrNull(DOUBLE_TAP_WINDOW_MS) {
                        awaitFirstDown(requireUnconsumed = true)
                    }
                    if (second == null && lastTapUp == upTime) {
                        lastTapUp = 0L
                        onClick()
                    } else if (second != null) {
                        lastTapUp = 0L
                        onPlayPause()
                        // Drain the second tap so its release is not read as a new gesture.
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == second.id }
                            if (change == null || !change.pressed) break
                        }
                    }
                }
            },
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(playerHeight)) {
            ArtworkBackdrop(state.artworkUri, blurRadiusDp = 30)
        }
        // The bar is always dark, so keep the blurred art behind a scrim: the title and
        // controls stay white (and readable) even when the system theme is light.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(playerHeight)
                .background(Color.Black.copy(alpha = 0.22f)),
        )
        GlassSurface(
            modifier = Modifier.fillMaxWidth().height(playerHeight),
            shape = playerShape,
            alpha = 0.16f,
            borderAlpha = 0.28f,
            content = {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(52.dp)) {
                        AsyncImage(
                            model = state.artworkUri,
                            contentDescription = stringResource(R.string.cd_album_art),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .sharedElement(
                                    sharedContentState = rememberSharedContentState(key = SHARED_ART_KEY),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                ),
                        )
                        if (state.effectiveSource == PlaybackSource.YT_MUSIC) {
                            // A YouTube Music mark riding on the cover, like the service's
                            // own wordmark. Other sources keep their ring only.
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                YtMusicMark(size = 15.dp)
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = state.title.ifBlank { stringResource(R.string.not_playing) },
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            ConnectionDot(health = serverHealth, size = 6.dp)
                            Text(
                                text = state.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        // The codec mark sits under both lines so the title and artist keep
                        // their full width instead of being squeezed by a side badge.
                        val codec = format?.uppercase()
                        val aac = codec == "AAC" || codec == "M4A" ||
                            codec == "M4B" || codec == "M4P"
                        if (hiRes || codec == "FLAC" || aac) {
                            Spacer(modifier = Modifier.height(2.dp))
                            if (hiRes) {
                                HiResBadge(height = 12.dp)
                            } else if (aac) {
                                AacBadge(height = 12.dp, dark = true)
                            } else {
                                FlacBadge(height = 12.dp)
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Source-coded playing glyph moved off the cover: blue local,
                        // yellow Subsonic, red YT, sitting where the queue icon used to be.
                        SourceWaveRing(
                            playing = state.isPlaying,
                            source = state.effectiveSource,
                            animate = animate,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(30.dp)
                                .hintAnchor("mini.ring"),
                            fallbackColor = Color.White,
                            onClick = onOpenEqualizer,
                        )
                        IconButton(onClick = onPrevious, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = PlayerIcons.SkipPrevious,
                                contentDescription = stringResource(R.string.cd_skip_previous),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        YtMusicPlayButton(
                            playing = state.isPlaying,
                            onClick = onPlayPause,
                            size = 44.dp,
                            source = state.effectiveSource
                                ?: com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                        IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                            Icon(
                                imageVector = PlayerIcons.SkipNext,
                                contentDescription = stringResource(R.string.cd_skip_next),
                                tint = Color.White.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            },
        )
    }
}

const val SHARED_ART_KEY = "now-playing-album-art"

/** Short window that separates a single tap from a double tap on the mini player. */
private const val DOUBLE_TAP_WINDOW_MS = 150L

/**
 * The mini player only knows the display format, so resolve the hi-res tier from the
 * full track (Subsonic) or the local scanner's stream facts before picking a badge.
 */
internal fun isHiResPlayback(track: Track?, local: LocalTrack?): Boolean =
    track?.audioQuality() == AudioQuality.HI_RES ||
        bitdepthIsHighRes(
            bitDepth = local?.bitsPerSample ?: 0,
            bitrateKbps = local?.bitrateKbps ?: 0,
        )
