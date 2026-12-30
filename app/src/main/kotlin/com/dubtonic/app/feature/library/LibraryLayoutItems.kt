package com.dubtonic.app.feature.library

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.SwipeRightAction
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.feature.player.audioQuality
import com.dubtonic.app.feature.player.AudioQuality
import com.dubtonic.app.feature.playlist.PlaylistArt
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.SourcePill
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.SpringSpecs

@Composable
internal fun AlbumCover(
    artworkUri: Uri?,
    albumColor: Color,
    title: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    initialStyle: androidx.compose.ui.text.TextStyle? = null,
) {
    val chrome = LocalChrome.current
    if (artworkUri != null) {
        AsyncImage(
            model = artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(albumColor.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink,
                style = initialStyle ?: MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
internal fun ArtistCover(
    artworkUri: Uri?,
    artistColor: Color,
    name: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
) {
    val chrome = LocalChrome.current
    if (artworkUri != null) {
        AsyncImage(
            model = artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(artistColor.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink.copy(alpha = 0.85f),
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun LocalCover(
    track: LocalTrack,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    val chrome = LocalChrome.current
    val model = track.artworkUri
    if (!model.isNullOrBlank()) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(DefaultArtColor.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = track.title.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** Shared overflow options for layouts that draw a song without TrackPill. */
@Composable
private fun AltTrackMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    track: Track,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onFavorite: () -> Unit,
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onDownload: () -> Unit,
    onOpenSong: () -> Unit,
    onHide: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = MenuSurface,
        shape = MenuShape,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        TrackMenuItem(label = "Play next", icon = Icons.Filled.PlayArrow) {
            onDismiss()
            onPlayNext()
        }
        TrackMenuItem(label = "Add to queue", icon = Icons.Filled.Add) {
            onDismiss()
            onAddToQueue()
        }
        TrackMenuItem(label = "Add to playlist", icon = PlayerIcons.PlaylistAdd) {
            onDismiss()
            onAddToPlaylist()
        }
        TrackMenuItem(
            label = if (track.isFavorite) "Unfavorite" else "Favorite",
            icon = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        ) {
            onDismiss()
            onFavorite()
        }
        TrackMenuItem(label = "Go to ${track.artist}", icon = PlayerIcons.Artist) {
            onDismiss()
            onGoToArtist()
        }
        TrackMenuItem(label = "Go to ${track.album}", icon = PlayerIcons.Album) {
            onDismiss()
            onGoToAlbum()
        }
        TrackMenuItem(
            label = if (track.isDownloaded) "Remove download" else "Download",
            icon = if (track.isDownloaded) PlayerIcons.Check else PlayerIcons.Download,
        ) {
            onDismiss()
            onDownload()
        }
        TrackMenuItem(label = "Song details", icon = Icons.Filled.Info) {
            onDismiss()
            onOpenSong()
        }
        TrackMenuItem(label = "Hide song", icon = PlayerIcons.Hide) {
            onDismiss()
            onHide()
        }
    }
}

@Composable
private fun TrackMenuButton(
    track: Track,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onFavorite: () -> Unit,
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onDownload: () -> Unit,
    onOpenSong: () -> Unit,
    onHide: () -> Unit,
) {
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "More options for ${track.title}",
                tint = InkText.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
        AltTrackMenu(
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            track = track,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
            onFavorite = onFavorite,
            onGoToArtist = onGoToArtist,
            onGoToAlbum = onGoToAlbum,
            onDownload = onDownload,
            onOpenSong = onOpenSong,
            onHide = onHide,
        )
    }
}

/**
 * Draws one library song in the layout picked under Settings → Lists. Pills is the original
 * TrackPill; every other layout keeps the same tap/long-press and menu actions.
 */
@Composable
internal fun TrackLayoutItem(
    item: TrackUi,
    layout: AppListLayout,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    swipeToQueue: Boolean,
    swipeRightAction: SwipeRightAction,
    playing: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onFavorite: () -> Unit,
    onDownload: () -> Unit,
    onGoToArtist: () -> Unit,
    onGoToAlbum: () -> Unit,
    onOpenSong: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onHide: () -> Unit,
    gridColumns: Int = 2,
) {
    if (layout == AppListLayout.PILLS) {
        TrackPill(
            item = item,
            motion = motion,
            colorFor = colorFor,
            swipeToQueue = swipeToQueue,
            swipeRightAction = swipeRightAction,
            playing = playing,
            onPlay = onPlay,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onFavorite = onFavorite,
            onDownload = onDownload,
            onGoToArtist = onGoToArtist,
            onGoToAlbum = onGoToAlbum,
            onOpenSong = onOpenSong,
            onAddToPlaylist = onAddToPlaylist,
            onHide = onHide,
        )
        return
    }

    val track = item.track
    val subtitle = listOfNotNull(
        track.artist.takeIf { it.isNotBlank() },
        track.album.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "Unknown artist" }
    val meta = listOfNotNull(
        clockTime(track.durationMs),
        track.format?.uppercase()?.takeIf { it.isNotBlank() },
        track.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" },
    ).joinToString(" · ")
    val playNext = swipeRightAction == SwipeRightAction.PLAY_NEXT
    val swipeLabel = if (playNext) "Play next" else "Add to queue"
    val swipeIcon = if (playNext) PlayerIcons.SkipNext else PlayerIcons.Queue
    val swipeAction = if (playNext) onPlayNext else onAddToQueue

    when (layout) {
        AppListLayout.PILLS -> Unit
        AppListLayout.COMPACT_LIST -> {
            SwipeToQueue(
                enabled = swipeToQueue,
                onQueue = swipeAction,
                label = swipeLabel,
                icon = swipeIcon,
            ) {
                CompactListRow(
                    title = track.title,
                    subtitle = subtitle,
                    playing = playing,
                    onClick = onPlay,
                    onLongClick = onHide,
                    leading = {
                        AlbumCover(
                            artworkUri = item.artworkUri,
                            albumColor = DefaultArtColor,
                            title = track.title,
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(9.dp),
                        )
                    },
                    badge = {
                        SourcePill(track = track, compact = true)
                    },
                    trailing = {
                        clockTime(track.durationMs)?.let { time ->
                            Text(
                                text = time,
                                color = InkText.copy(alpha = 0.5f),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    },
                )
            }
        }
        AppListLayout.DETAILED_LIST -> {
            SwipeToQueue(
                enabled = swipeToQueue,
                onQueue = swipeAction,
                label = swipeLabel,
                icon = swipeIcon,
            ) {
                DetailedListRow(
                    title = track.title,
                    subtitle = subtitle,
                    detail = meta,
                    playing = playing,
                    onClick = onPlay,
                    onLongClick = onHide,
                    leading = {
                        AlbumCover(
                            artworkUri = item.artworkUri,
                            albumColor = DefaultArtColor,
                            title = track.title,
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(14.dp),
                        )
                    },
                    badge = { SourcePill(track = track, compact = true) },
                    trailing = {
                        TrackMenuButton(
                            track = track,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onFavorite = onFavorite,
                            onGoToArtist = onGoToArtist,
                            onGoToAlbum = onGoToAlbum,
                            onDownload = onDownload,
                            onOpenSong = onOpenSong,
                            onHide = onHide,
                        )
                    },
                )
            }
        }
        AppListLayout.CARDS -> {
            ListCard(
                title = track.title,
                subtitle = track.artist.ifBlank { null },
                onClick = onPlay,
                playing = playing,
                onPlay = onPlay,
                art = { modifier ->
                    AlbumCover(
                        artworkUri = item.artworkUri,
                        albumColor = DefaultArtColor,
                        title = track.title,
                        modifier = modifier,
                        shape = RoundedCornerShape(16.dp),
                    )
                },
            )
        }
        AppListLayout.DETAILED_CARDS -> {
            ListDetailedCard(
                title = track.title,
                subtitle = subtitle,
                detail = meta,
                playing = playing,
                onClick = onPlay,
                onLongClick = onHide,
                leading = {
                    AlbumCover(
                        artworkUri = item.artworkUri,
                        albumColor = DefaultArtColor,
                        title = track.title,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(18.dp),
                    )
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onPlay, size = 34.dp)
                        TrackMenuButton(
                            track = track,
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onAddToPlaylist = onAddToPlaylist,
                            onFavorite = onFavorite,
                            onGoToArtist = onGoToArtist,
                            onGoToAlbum = onGoToAlbum,
                            onDownload = onDownload,
                            onOpenSong = onOpenSong,
                            onHide = onHide,
                        )
                    }
                },
            )
        }
        AppListLayout.GRID -> {
            ListGridTile(
                title = track.title,
                subtitle = track.artist.ifBlank { null },
                onClick = onPlay,
                playing = playing,
                onPlay = onPlay,
                showSubtitle = gridColumns <= 3,
                art = { modifier ->
                    AlbumCover(
                        artworkUri = item.artworkUri,
                        albumColor = DefaultArtColor,
                        title = track.title,
                        modifier = modifier,
                        shape = RoundedCornerShape(14.dp),
                    )
                },
            )
        }
    }
}

@Composable
internal fun AlbumLayoutItem(
    item: AlbumUi,
    layout: AppListLayout,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    playing: Boolean = false,
    gridColumns: Int = 2,
) {
    if (layout == AppListLayout.PILLS) {
        AlbumPill(
            item = item,
            motion = motion,
            colorFor = colorFor,
            onPlay = onPlay,
            onClick = onClick,
            playing = playing,
        )
        return
    }
    val album = item.album
    val subtitle = listOfNotNull(
        album.artist.takeIf { it.isNotBlank() },
        album.year?.toString(),
    ).joinToString(" · ")
    val duration = clockTime(album.durationMs)
    val detail = listOfNotNull(
        "${album.songCount} songs",
        duration,
        if (album.isFavorite) "Favourite" else null,
    ).joinToString(" · ")
    val artShape = RoundedCornerShape(16.dp)
    when (layout) {
        AppListLayout.PILLS -> Unit
        AppListLayout.COMPACT_LIST -> CompactListRow(
            title = album.name,
            subtitle = subtitle.ifBlank { detail },
            playing = playing,
            onClick = onClick,
            leading = {
                AlbumCover(
                    artworkUri = item.artworkUri,
                    albumColor = DefaultArtColor,
                    title = album.name,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(9.dp),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 28.dp)
            },
        )
        AppListLayout.DETAILED_LIST -> DetailedListRow(
            title = album.name,
            subtitle = subtitle,
            detail = detail,
            playing = playing,
            onClick = onClick,
            leading = {
                AlbumCover(
                    artworkUri = item.artworkUri,
                    albumColor = DefaultArtColor,
                    title = album.name,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                )
            },
            trailing = {
                PlayAffordance(onPlay = onPlay)
            },
        )
        AppListLayout.CARDS -> ListCard(
            title = album.name,
            subtitle = subtitle,
            onClick = onClick,
            playing = playing,
            onPlay = onPlay,
            art = { modifier ->
                AlbumCover(
                    artworkUri = item.artworkUri,
                    albumColor = DefaultArtColor,
                    title = album.name,
                    modifier = modifier,
                    shape = artShape,
                )
            },
        )
        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
            title = album.name,
            subtitle = subtitle,
            detail = detail,
            playing = playing,
            onClick = onClick,
            leading = {
                AlbumCover(
                    artworkUri = item.artworkUri,
                    albumColor = DefaultArtColor,
                    title = album.name,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(18.dp),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 36.dp)
            },
        )
        AppListLayout.GRID -> ListGridTile(
            title = album.name,
            subtitle = album.artist.ifBlank { null },
            onClick = onClick,
            playing = playing,
            onPlay = onPlay,
            showSubtitle = gridColumns <= 3,
            art = { modifier ->
                AlbumCover(
                    artworkUri = item.artworkUri,
                    albumColor = DefaultArtColor,
                    title = album.name,
                    modifier = modifier,
                    shape = RoundedCornerShape(14.dp),
                )
            },
        )
    }
}

@Composable
internal fun ArtistLayoutItem(
    item: ArtistUi,
    layout: AppListLayout,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    isSyncing: Boolean = false,
    playing: Boolean = false,
    gridColumns: Int = 2,
) {
    if (layout == AppListLayout.PILLS) {
        ArtistPill(
            item = item,
            motion = motion,
            colorFor = colorFor,
            onPlay = onPlay,
            onClick = onClick,
            isSyncing = isSyncing,
            playing = playing,
        )
        return
    }
    val artist = item.artist
    val subtitle = when {
        artist.albumCount > 0 -> "${artist.albumCount} albums"
        isSyncing -> "Pending"
        else -> null
    }
    when (layout) {
        AppListLayout.PILLS -> Unit
        AppListLayout.COMPACT_LIST -> CompactListRow(
            title = artist.name,
            subtitle = subtitle,
            playing = playing,
            onClick = onClick,
            leading = {
                ArtistCover(
                    artworkUri = item.artworkUri,
                    artistColor = DefaultArtColor,
                    name = artist.name,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 28.dp)
            },
        )
        AppListLayout.DETAILED_LIST -> DetailedListRow(
            title = artist.name,
            subtitle = subtitle,
            detail = listOfNotNull(
                "${artist.albumCount} albums",
                if (isSyncing) "Syncing" else null,
            ).joinToString(" · "),
            playing = playing,
            onClick = onClick,
            leading = {
                ArtistCover(
                    artworkUri = item.artworkUri,
                    artistColor = DefaultArtColor,
                    name = artist.name,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            trailing = {
                PlayAffordance(onPlay = onPlay)
            },
        )
        AppListLayout.CARDS -> ListCard(
            title = artist.name,
            subtitle = subtitle,
            onClick = onClick,
            playing = playing,
            onPlay = onPlay,
            artShape = RoundedCornerShape(50),
            art = { modifier ->
                ArtistCover(
                    artworkUri = item.artworkUri,
                    artistColor = DefaultArtColor,
                    name = artist.name,
                    modifier = modifier,
                )
            },
        )
        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
            title = artist.name,
            subtitle = subtitle,
            detail = listOfNotNull(
                "${artist.albumCount} albums",
                if (isSyncing) "Syncing" else null,
            ).joinToString(" · "),
            playing = playing,
            onClick = onClick,
            leading = {
                ArtistCover(
                    artworkUri = item.artworkUri,
                    artistColor = DefaultArtColor,
                    name = artist.name,
                    modifier = Modifier.fillMaxSize(),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 36.dp)
            },
        )
        AppListLayout.GRID -> ListGridTile(
            title = artist.name,
            subtitle = subtitle,
            onClick = onClick,
            playing = playing,
            onPlay = onPlay,
            showSubtitle = gridColumns <= 3,
            artShape = RoundedCornerShape(50),
            art = { modifier ->
                ArtistCover(
                    artworkUri = item.artworkUri,
                    artistColor = DefaultArtColor,
                    name = artist.name,
                    modifier = modifier,
                )
            },
        )
    }
}

@Composable
internal fun PlaylistLayoutItem(
    item: PlaylistUi,
    layout: AppListLayout,
    motion: SpringSpecs,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    gridColumns: Int = 2,
) {
    if (layout == AppListLayout.PILLS) {
        PlaylistPill(
            item = item,
            motion = motion,
            onOpen = onOpen,
            onPlay = onPlay,
        )
        return
    }
    val playlist = item.playlist
    val subtitle = listOfNotNull(
        playlist.owner?.takeIf { it.isNotBlank() },
        "${playlist.songCount} songs",
    ).joinToString(" · ")
    val duration = clockTime(playlist.durationMs)
    val detail = listOfNotNull(
        "${playlist.songCount} songs",
        duration,
        if (playlist.isPublic) "Public" else null,
    ).joinToString(" · ")
    val artShape = RoundedCornerShape(16.dp)
    val art: @Composable (Modifier) -> Unit = { modifier ->
        PlaylistArt(
            coverUris = item.coverUris,
            customCoverPath = playlist.coverImagePath,
            modifier = modifier,
            shape = artShape,
            fallbackColor = DefaultArtColor.copy(alpha = 0.45f),
            iconTint = InkText.copy(alpha = 0.8f),
        )
    }
    when (layout) {
        AppListLayout.PILLS -> Unit
        AppListLayout.COMPACT_LIST -> CompactListRow(
            title = playlist.name,
            subtitle = subtitle,
            onClick = onOpen,
            leading = {
                PlaylistArt(
                    coverUris = item.coverUris,
                    customCoverPath = playlist.coverImagePath,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(9.dp),
                    fallbackColor = DefaultArtColor.copy(alpha = 0.45f),
                    iconTint = InkText.copy(alpha = 0.8f),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 28.dp)
            },
        )
        AppListLayout.DETAILED_LIST -> DetailedListRow(
            title = playlist.name,
            subtitle = subtitle,
            detail = detail,
            onClick = onOpen,
            leading = {
                PlaylistArt(
                    coverUris = item.coverUris,
                    customCoverPath = playlist.coverImagePath,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                    fallbackColor = DefaultArtColor.copy(alpha = 0.45f),
                    iconTint = InkText.copy(alpha = 0.8f),
                )
            },
            trailing = {
                PlayAffordance(onPlay = onPlay)
            },
        )
        AppListLayout.CARDS -> ListCard(
            title = playlist.name,
            subtitle = subtitle,
            onClick = onOpen,
            onPlay = onPlay,
            art = art,
        )
        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
            title = playlist.name,
            subtitle = subtitle,
            detail = detail,
            onClick = onOpen,
            leading = {
                PlaylistArt(
                    coverUris = item.coverUris,
                    customCoverPath = playlist.coverImagePath,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(18.dp),
                    fallbackColor = DefaultArtColor.copy(alpha = 0.45f),
                    iconTint = InkText.copy(alpha = 0.8f),
                )
            },
            trailing = {
                ListPlayBadge(onPlay = onPlay, size = 36.dp)
            },
        )
        AppListLayout.GRID -> ListGridTile(
            title = playlist.name,
            subtitle = "${playlist.songCount} songs",
            onClick = onOpen,
            onPlay = onPlay,
            showSubtitle = gridColumns <= 3,
            art = art,
        )
    }
}

/** Local files and server downloads use the LOCAL category layout. */
@Composable
internal fun LocalTrackLayoutItem(
    track: LocalTrack,
    layout: AppListLayout,
    playing: Boolean,
    gridColumns: Int,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onFavorite: () -> Unit,
    isFavorite: Boolean,
    onAddToPlaylist: () -> Unit,
    onHide: () -> Unit,
    onEditMetadata: () -> Unit,
) {
    val subtitle = listOfNotNull(
        track.artist.takeIf { it.isNotBlank() },
        track.album.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "On this device" }
    val detail = localQualityLine(track)
    var localMenuOpen by remember(track.uri) { mutableStateOf(false) }
    val localMenuButton: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { localMenuOpen = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Song options",
                    tint = InkText.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = localMenuOpen,
                onDismissRequest = { localMenuOpen = false },
                containerColor = MenuSurface,
                shape = MenuShape,
            ) {
                TrackMenuItem(
                    label = "Play next",
                    icon = PlayerIcons.SkipNext,
                ) {
                    localMenuOpen = false
                    onPlayNext()
                }
                TrackMenuItem(
                    label = "Add to queue",
                    icon = PlayerIcons.Queue,
                ) {
                    localMenuOpen = false
                    onQueue()
                }
                TrackMenuItem(
                    label = "Add to playlist",
                    icon = PlayerIcons.PlaylistAdd,
                ) {
                    localMenuOpen = false
                    onAddToPlaylist()
                }
                TrackMenuItem(
                    label = "Edit metadata",
                    icon = Icons.Filled.Edit,
                ) {
                    localMenuOpen = false
                    onEditMetadata()
                }
                TrackMenuItem(
                    label = "Hide song",
                    icon = PlayerIcons.Hide,
                ) {
                    localMenuOpen = false
                    onHide()
                }
            }
        }
    }
    when (layout) {
        AppListLayout.PILLS, AppListLayout.COMPACT_LIST -> CompactListRow(
            title = track.title,
            subtitle = subtitle,
            playing = playing,
            onClick = onPlay,
            onLongClick = onHide,
            leading = {
                LocalCover(track, Modifier.fillMaxSize(), RoundedCornerShape(9.dp))
            },
            badge = {
                SourcePill(source = PlaybackSource.LOCAL, compact = true)
            },
            trailing = {
                clockTime(track.durationMs)?.let { time ->
                    Text(
                        text = time,
                        color = InkText.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            },
        )
        AppListLayout.DETAILED_LIST -> DetailedListRow(
            title = track.title,
            subtitle = subtitle,
            detail = detail,
            playing = playing,
            onClick = onPlay,
            onLongClick = onHide,
            leading = {
                LocalCover(track, Modifier.fillMaxSize(), RoundedCornerShape(14.dp))
            },
            badge = { SourcePill(source = PlaybackSource.LOCAL, compact = true) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onFavorite, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove from favourites" else "Add to favourites",
                            tint = if (isFavorite) com.dubtonic.app.ui.theme.FavoriteGold else InkText.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play",
                            tint = InkText.copy(alpha = 0.8f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    localMenuButton()
                }
            },
        )
        AppListLayout.CARDS -> ListCard(
            title = track.title,
            subtitle = track.artist.ifBlank { "On this device" },
            onClick = onPlay,
            playing = playing,
            onPlay = onPlay,
            art = { modifier -> LocalCover(track, modifier, RoundedCornerShape(16.dp)) },
        )
        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
            title = track.title,
            subtitle = subtitle,
            detail = detail,
            playing = playing,
            onClick = onPlay,
            onLongClick = onHide,
            leading = { LocalCover(track, Modifier.fillMaxSize(), RoundedCornerShape(18.dp)) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onFavorite, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove from favourites" else "Add to favourites",
                            tint = if (isFavorite) com.dubtonic.app.ui.theme.FavoriteGold else InkText.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    ListPlayBadge(onPlay = onPlay, size = 36.dp)
                    localMenuButton()
                }
            },
        )
        AppListLayout.GRID -> ListGridTile(
            title = track.title,
            subtitle = track.artist.ifBlank { "On this device" },
            onClick = onPlay,
            playing = playing,
            onPlay = onPlay,
            showSubtitle = gridColumns <= 3,
            art = { modifier -> LocalCover(track, modifier, RoundedCornerShape(14.dp)) },
        )
    }
}
