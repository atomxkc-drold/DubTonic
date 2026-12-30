package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPlayingArtwork
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.motion.LocalScrollActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dubtonic.app.ui.theme.SpringSpecs

/** Which artist group the Home rail is showing. */
enum class ArtistFilter(val label: String) {
    MOST_PLAYED("MOST PLAYED"),
    FAVOURITES("FAVOURITES"),
    NOT_LISTENED("NOT LISTENED"),
}

private val FallbackTint = Color(0xFF2F6F63)

private val PillShapeHome = RoundedCornerShape(percent = 50)

/**
 * Artist rail under the mixes: portraits in circles, each name in a pill tinted from that
 * portrait, with three ways to sort the same people.
 */
@Composable
fun HomeArtistRail(
    groups: HomeArtistGroups,
    filter: ArtistFilter,
    onFilter: (ArtistFilter) -> Unit,
    colorFor: suspend (Uri?) -> Color,
    base: Color,
    ink: Color,
    muted: Color,
    accent: Color,
    motion: SpringSpecs,
    onOpenArtist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val artists = when (filter) {
        ArtistFilter.MOST_PLAYED -> groups.mostPlayed
        ArtistFilter.FAVOURITES -> groups.favourites
        ArtistFilter.NOT_LISTENED -> groups.notListened
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(ArtistFilter.entries.toList(), key = { it.name }) { option ->
                FilterChip(
                    label = option.label,
                    selected = option == filter,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    onClick = { onFilter(option) },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        if (artists.isEmpty()) {
            Text(
                text = when (filter) {
                    ArtistFilter.MOST_PLAYED -> "Nothing played yet."
                    ArtistFilter.FAVOURITES -> "No loved artists yet."
                    ArtistFilter.NOT_LISTENED -> "Every artist has had a spin."
                },
                color = muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 2.dp),
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(artists, key = { it.id }) { artist ->
                    HomeArtistCard(
                        artist = artist,
                        colorFor = colorFor,
                        base = base,
                        ink = ink,
                        accent = accent,
                        motion = motion,
                        onClick = if (artist.openable) {
                            { onOpenArtist(artist.id) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    ink: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    val art = LocalPlayingArtwork.current
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(PillShapeHome)
            .then(
                if (art == null) {
                    Modifier.pillBlur()
                        .background(
                            (if (selected) accent else ink.copy(alpha = 0.06f))
                                .pillOpacity(LocalPillTransparency.current),
                        )
                } else {
                    Modifier
                },
            )
            .border(
                1.dp,
                Color.White.copy(alpha = if (selected) 0.44f else 0.18f),
                PillShapeHome,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            PillArtBackdrop(
                uri = art,
                tint = if (selected) accent else ink,
                tintAlpha = if (selected) 0.38f else 0.10f,
                blurDp = 12,
                scrimAlpha = 0.34f,
            )
        }
        Text(
            text = label,
            color = if (art != null) Color.White else if (selected) LocalChrome.current.accentInk else muted,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun HomeArtistCard(
    artist: HomeArtist,
    colorFor: suspend (Uri?) -> Color,
    base: Color,
    ink: Color,
    accent: Color,
    motion: SpringSpecs,
    onClick: (() -> Unit)?,
) {
    var tint by remember(artist.id) { mutableStateOf(FallbackTint) }
    val scrollActivity = LocalScrollActivity.current
    LaunchedEffect(artist.artUri) {
        scrollActivity.awaitIdle()
        tint = runCatching { colorFor(artist.artUri) }.getOrDefault(FallbackTint)
    }

    // The name pill borrows the portrait's colour, then picks ink that stays readable on it.
    val fill by animateColorAsState(
        targetValue = tint.copy(alpha = 0.28f),
        animationSpec = motion.slow(),
        label = "homeArtistPill",
    )
    val pillInk = if (fill.compositeOver(base).luminance() > 0.5f) {
        Color(0xFF0B0F0E)
    } else {
        Color(0xFFF6F7F2)
    }

    Column(
        modifier = Modifier
            .width(128.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.08f))
                ,
            contentAlignment = Alignment.Center,
        ) {
            if (artist.artUri != null) {
                AsyncImage(
                    model = artist.artUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape),
                )
            } else {
                Text(
                    text = artist.name.take(1).uppercase().ifBlank { "?" },
                    color = ink,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(PillShapeHome)
                .then(
                    if (artist.artUri == null) {
                        Modifier.pillBlur()
                            .background(
                                fill.copy(alpha = backgroundAlpha(fill.alpha))
                                    .pillOpacity(LocalPillTransparency.current),
                            )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (artist.artUri != null) {
                // Blur the portrait across the whole capsule; padding the Box left a hard
                // rectangular patch of artwork floating inside the rounded pill.
                PillArtBackdrop(
                    uri = artist.artUri,
                    tint = fill,
                    tintAlpha = 0.24f,
                    blurDp = 12,
                    scrimAlpha = 0.34f,
                )
            }
            Text(
                text = artist.name,
                color = (if (artist.artUri != null) Color.White else pillInk).copy(
                    alpha = 1f - com.dubtonic.app.ui.chrome.LocalTitleTransparency.current
                        .coerceIn(0f, 0.9f),
                ),
                fontSize = 13.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
