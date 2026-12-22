package com.dubtonic.app.feature.player

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
    format: String? = null,
    hiRes: Boolean = false,
    serverHealth: ServerHealth = ServerHealth(),
    animate: Boolean = true,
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
            .clickable(onClick = onClick),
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
                                .size(30.dp),
                            fallbackColor = Color.White,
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
