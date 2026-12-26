package com.dubtonic.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.R
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandGold
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.YtMusicMark
import com.dubtonic.app.ui.theme.PillShape

/**
 * The one source badge used by Now Playing, the library and song details.
 *
 * Four solid matte states, no gradients:
 *  - SERVER stream: yellow capsule, black text
 *  - local device file: white capsule, black text
 *  - downloaded server song: blue capsule, yellow text
 *  - YouTube Music: the service's white wordmark capsule
 *
 * A download is not "local" for this badge: it keeps the server blue so the listener can
 * still tell where the bytes came from.
 */
@Composable
fun SourcePill(
    track: Track,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val source = when {
        track.isYoutubeMusic -> PlaybackSource.YT_MUSIC
        track.isDownloaded -> PlaybackSource.SUBSONIC
        track.isLocal -> PlaybackSource.LOCAL
        else -> PlaybackSource.SUBSONIC
    }
    SourcePill(
        source = source,
        downloaded = track.isDownloaded,
        modifier = modifier,
        compact = compact,
    )
}

@Composable
fun SourcePill(
    source: PlaybackSource?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    downloaded: Boolean = false,
) {
    val resolved = source ?: PlaybackSource.SUBSONIC
    val isDownloaded = downloaded && resolved == PlaybackSource.SUBSONIC
    if (compact) {
        // In rows and cards the badge is just the source icon; the full wordmark is
        // reserved for Now Playing where there is room for it.
        SourceIconBadge(
            source = resolved,
            downloaded = isDownloaded,
            size = 20.dp,
            modifier = modifier,
        )
        return
    }
    val label = when {
        isDownloaded -> "LOCAL"
        resolved == PlaybackSource.LOCAL -> "LOCAL"
        resolved == PlaybackSource.SUBSONIC -> "SERVER"
        else -> "YouTube Music"
    }
    val dark = LocalChrome.current.dark
    val background = when {
        isDownloaded -> BrandBlue
        resolved == PlaybackSource.LOCAL -> BrandBlue
        resolved == PlaybackSource.SUBSONIC -> BrandGold
        // The wordmark capsule is white in light mode; in dark mode it becomes a dark
        // charcoal pill so it sits with the rest of the dark chrome.
        dark -> Color(0xFF23262E)
        else -> Color.White
    }
    val ink = when {
        resolved == PlaybackSource.YT_MUSIC -> if (dark) Color.White else Color.Black
        resolved == PlaybackSource.SUBSONIC && !isDownloaded -> Color.Black
        else -> Color.White
    }
    val vertical = if (compact) 3.dp else 4.dp
    val horizontal = if (compact) 7.dp else 8.dp
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(background)
            .padding(horizontal = horizontal, vertical = vertical),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (resolved == PlaybackSource.YT_MUSIC) {
            YtMusicMark(size = if (compact) 11.dp else 13.dp)
        } else {
            Icon(
                imageVector = when {
                    isDownloaded -> PlayerIcons.Check
                    resolved == PlaybackSource.LOCAL -> PlayerIcons.Smartphone
                    else -> PlayerIcons.Server
                },
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(if (compact) 11.dp else 12.dp),
            )
        }
        Text(
            text = label,
            color = ink,
            fontSize = if (compact) 9.sp else 10.sp,
            lineHeight = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (resolved == PlaybackSource.YT_MUSIC) (-0.2).sp else 1.sp,
        )
    }
}


/**
 * Icon-only source badge for lists, cards and queue rows.
 *
 * YouTube Music is its red mark, a server song the yellow capsule with the neutral server
 * glyph, a device file a blue phone on white, and a downloaded server song the same phone
 * on blue. No text, no glass.
 */
@Composable
fun SourceIconBadge(
    track: Track,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val source = when {
        track.isYoutubeMusic -> PlaybackSource.YT_MUSIC
        track.isDownloaded -> PlaybackSource.SUBSONIC
        track.isLocal -> PlaybackSource.LOCAL
        else -> PlaybackSource.SUBSONIC
    }
    SourceIconBadge(
        source = source,
        downloaded = track.isDownloaded,
        modifier = modifier,
        size = size,
    )
}

@Composable
fun SourceIconBadge(
    source: PlaybackSource?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    downloaded: Boolean = false,
) {
    val resolved = source ?: PlaybackSource.SUBSONIC
    val isDownloaded = downloaded && resolved == PlaybackSource.SUBSONIC
    when {
        resolved == PlaybackSource.YT_MUSIC -> Image(
            painter = painterResource(R.drawable.logo_youtube_music),
            contentDescription = "YouTube Music",
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size),
        )
        resolved == PlaybackSource.SUBSONIC && !isDownloaded -> Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(BrandGold),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayerIcons.Server,
                contentDescription = "From the server",
                tint = Color.Black,
                modifier = Modifier.size(size * 0.6f),
            )
        }
        else -> Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(BrandBlue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayerIcons.Smartphone,
                contentDescription = if (isDownloaded) "Downloaded" else "On this device",
                tint = Color.White,
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}
