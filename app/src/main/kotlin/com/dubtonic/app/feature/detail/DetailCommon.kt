package com.dubtonic.app.feature.detail

import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.feature.library.SwipeToQueue
import com.dubtonic.app.playback.toMediaItem
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.SourceIconBadge
import com.dubtonic.app.ui.components.SourcePill
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.feature.player.PlayingBars
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.pillInkOn
import com.dubtonic.app.ui.theme.pillTint

/** Queue item for a detail screen; same metadata shape the library uses. */
fun Track.toMediaItem(urls: SubsonicUrls): MediaItem =
    toMediaItem(artworkUri = artworkUri(urls, coverArtId))

fun artworkUri(urls: SubsonicUrls, coverArtId: String?): Uri? =
    coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
        runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
    }

/** Translucent glass pill fill, clamped so a wild artwork colour cannot break contrast. */
@Composable
fun glassPillFill(alpha: Float = 0.12f): Color {
    val chrome = LocalChrome.current
    return pillTint(chrome.ink, alpha = if (chrome.dark) alpha else alpha * 0.85f)
}

/** Label ink chosen from the rendered pill, not from the theme. */
@Composable
fun glassPillInk(fill: Color): Color {
    val chrome = LocalChrome.current
    return pillInkOn(
        tint = fill,
        base = chrome.base,
        darkInk = chrome.ink,
        lightInk = Color(0xFF0B0F0E),
    )
}

/** Small glass capsule used for metadata and cross-navigation chips. */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val chrome = LocalChrome.current
    val fill = glassPillFill()
    val base = modifier
        .clip(PillShape)
        .pillBlur()
        .background(fill.pillOpacity(LocalPillTransparency.current))
        
    Row(
        modifier = (if (onClick != null) base.clickable(onClick = onClick) else base)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/**
 * Metadata chip drawn as a small card instead of a pill: flat surface, 14dp corners. Used
 * for the technical read-out on album and artist pages.
 */
@Composable
fun MetaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(14.dp)
    val base = modifier
        .clip(shape)
        .background(glassPillFill())
        
    Row(
        modifier = (if (onClick != null) base.clickable(onClick = onClick) else base)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun GlassPillText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = glassPillInk(glassPillFill()),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Accent capsule: the primary action on every detail screen. */
@Composable
fun DetailPlayButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    GlassPill(
        modifier = modifier,
        onClick = onClick,
    ) {
        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = chrome.accent,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = chrome.accent,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun DetailArtwork(
    uri: Uri?,
    fallback: String,
    size: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val frame = modifier.size(size).clip(shape)
    if (uri != null) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = frame,
        )
    } else {
        Box(
            modifier = frame.background(chrome.ink.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallback.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** One song row: play on tap, album, artist and details are one more tap away. */
@Composable
fun DetailTrackRow(
    track: Track,
    artwork: Uri?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onAddToQueue: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    swipeToQueue: Boolean = false,
    swipeRightAction: com.dubtonic.app.domain.settings.SwipeRightAction? = null,
    swipeLeftLabel: String = "Hide",
    onSwipeLeft: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onOpenDetail: (() -> Unit)? = null,
    position: Int? = null,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val fill = glassPillFill()
    val ink = glassPillInk(fill)
    val rightAction = when (swipeRightAction) {
        com.dubtonic.app.domain.settings.SwipeRightAction.QUEUE -> onAddToQueue
        com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT -> onPlayNext
        null -> if (swipeToQueue) onAddToQueue else null
    }
    com.dubtonic.app.feature.library.SwipeActions(
        rightLabel = if (swipeRightAction ==
            com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT
        ) {
            "Play next"
        } else {
            "Add to queue"
        },
        onRight = rightAction,
        leftLabel = swipeLeftLabel,
        onLeft = onSwipeLeft,
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(PillShape)
                .background(fill)
                
                .clickable(onClick = onPlay)
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (position != null) {
                Text(
                    text = position.toString().padStart(2, '0'),
                    color = if (isPlaying) chrome.accent else ink.copy(alpha = 0.55f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(26.dp),
                )
            } else {
                DetailArtwork(
                    uri = artwork,
                    fallback = track.album.ifBlank { track.title },
                    size = 42.dp,
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(10.dp))
            }

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPlaying) {
                        PlayingBars()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = track.title,
                        color = if (isPlaying) chrome.accent else ink,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    SourceIconBadge(track = track, size = 15.dp)
                }
                Text(
                    text = listOfNotNull(
                        track.artist.takeIf { it.isNotBlank() },
                        track.album.takeIf { onOpenAlbum == null && it.isNotBlank() },
                    ).joinToString(" · "),
                    color = ink.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (track.format != null) {
                CodecQualityBadge(track = track)
                Spacer(Modifier.width(6.dp))
            }

            if (onOpenAlbum != null) {
                SmallPillButton(
                    icon = PlayerIcons.Album,
                    description = "Open ${track.album}",
                    onClick = onOpenAlbum,
                )
            }
            if (onOpenArtist != null) {
                SmallPillButton(
                    icon = PlayerIcons.Artist,
                    description = "Open ${track.artist}",
                    onClick = onOpenArtist,
                )
            }
            if (onAddToPlaylist != null) {
                SmallPillButton(
                    icon = PlayerIcons.PlaylistAdd,
                    description = "Add ${track.title} to a playlist",
                    onClick = onAddToPlaylist,
                )
            }
            if (onOpenDetail != null) {
                SmallPillButton(
                    icon = Icons.Filled.Info,
                    description = "Song details for ${track.title}",
                    onClick = onOpenDetail,
                )
            }
        }
    }
}

@Composable
fun SmallPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(PillShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = chrome.ink.copy(alpha = 0.6f),
            modifier = Modifier.size(17.dp),
        )
    }
}

/** Mono section header used by the detail screens. */
@Composable
fun DetailSectionLabel(text: String, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    Text(
        text = text,
        color = chrome.muted,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.4.sp,
        modifier = modifier.padding(top = 4.dp, bottom = 8.dp),
    )
}

/**
 * Round play control filled with the artwork it starts. On the Radio mixes the button is
 * the first album's cover, so the press target already shows what will play.
 */
@Composable
fun CoverPlayButton(
    artwork: Uri?,
    description: String,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.16f))
            
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = artwork,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.26f)),
        )
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(size * 0.48f),
        )
    }
}
