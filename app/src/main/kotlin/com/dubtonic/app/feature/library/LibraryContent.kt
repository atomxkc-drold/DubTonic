package com.dubtonic.app.feature.library
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.components.SourcePill
import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.ui.motion.LocalScrollActivity
import com.dubtonic.app.ui.motion.motionBlurScroll
import coil3.compose.AsyncImage
import com.dubtonic.app.feature.player.AudioQuality
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.feature.player.MiniPlayer
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.feature.player.PlayingBars
import com.dubtonic.app.feature.player.audioQuality
import com.dubtonic.app.feature.playlist.PlaylistArt
import com.dubtonic.app.feature.playlist.SpringPill
import com.dubtonic.app.core.model.DownloadPhase
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.chromeFieldColors
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.FavoriteGold
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.SpringSpecs
import com.dubtonic.app.ui.theme.pillInkOn
import com.dubtonic.app.ui.theme.pillTint


internal fun LibraryUiState.subtitle(): String = when (section) {
    LibrarySection.TRACKS -> "${tracks.size} songs · $artistCount artists"
    LibrarySection.ALBUMS -> "${albums.size} albums"
    LibrarySection.ARTISTS -> "${artists.size} artists"
    LibrarySection.LOCAL -> "On this device"
    LibrarySection.PLAYLISTS -> "${playlists.size} playlists"
}


/**
 * On-device files from the folders granted in Settings. Same row rhythm as the Subsonic
 * list, with the embedded cover and the file's own stream facts.
 */
@Composable
internal fun ColumnScope.LocalTracksContent(
    tracks: List<LocalTrack>,
    scanning: Boolean,
    swipeToQueue: Boolean,
    swipeRightAction: com.dubtonic.app.domain.settings.SwipeRightAction,
    currentTrackId: String,
    currentIsPlaying: Boolean,
    onPlay: (Int) -> Unit,
    onQueue: (LocalTrack) -> Unit,
    onPlayNext: (LocalTrack) -> Unit = onQueue,
    isFavorite: (LocalTrack) -> Boolean = { false },
    onFavorite: (LocalTrack) -> Unit = {},
    onAddToPlaylist: (LocalTrack) -> Unit = {},
    onHide: (LocalTrack) -> Unit = {},
    onEditMetadata: (LocalTrack) -> Unit = {},
) {
    val playNext = swipeRightAction ==
        com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT
    if (scanning && tracks.isEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = AccentTeal,
                strokeWidth = 2.dp,
            )
            Text(
                text = "Reading on-device files…",
                color = InkText.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }

    if (tracks.isEmpty()) {
        Text(
            text = "No local files yet. Add a folder in Settings → Local files.",
            color = InkText.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = 24.dp),
        )
        return
    }

    val layout = listLayoutFor(AppListCategory.LOCAL)
    val gridColumns = listGridColumnsFor(AppListCategory.LOCAL)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playingIndex = tracks.indexOfFirst { track ->
        currentTrackId == (track.canonicalId ?: track.uri)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScrollToPlayingButton(
            enabled = playingIndex >= 0,
            onClick = {
                if (playingIndex >= 0) {
                    scope.launch {
                        listState.animateScrollToItem(
                            listRowIndexFor(playingIndex, layout, gridColumns),
                        )
                    }
                }
            },
        )
    }
    if (layout != AppListLayout.PILLS) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (layout == AppListLayout.COMPACT_LIST) 4.dp else 10.dp,
            ),
        ) {
            listLayoutItems(
                items = tracks,
                layout = layout,
                gridColumns = gridColumns,
                itemKey = { track -> track.uri },
            ) { track, itemLayout ->
                LocalTrackLayoutItem(
                    track = track,
                    layout = itemLayout,
                    playing = currentIsPlaying && currentTrackId ==
                        (track.canonicalId ?: track.uri),
                    gridColumns = gridColumns,
                    onPlay = { onPlay(tracks.indexOf(track)) },
                    onQueue = { onQueue(track) },
                    onPlayNext = { onPlayNext(track) },
                    onFavorite = { onFavorite(track) },
                    isFavorite = isFavorite(track),
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onHide = { onHide(track) },
                    onEditMetadata = { onEditMetadata(track) },
                )
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items = tracks, key = { _, track -> track.uri }) { index, track ->
            val shape = PillShape
            val playing = currentIsPlaying && currentTrackId == (track.canonicalId ?: track.uri)
            var menuOpen by remember(track.uri) { mutableStateOf(false) }
            SwipeToQueue(
                enabled = swipeToQueue,
                onQueue = { if (playNext) onPlayNext(track) else onQueue(track) },
                label = if (playNext) "Play next" else "Add to queue",
                icon = if (playNext) PlayerIcons.SkipNext else PlayerIcons.Queue,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(PillBase.pillOpacity(LocalPillTransparency.current))
                        .combinedClickable(
                            onClick = { onPlay(index) },
                            onLongClick = {
                                menuOpen = false
                                onHide(track)
                            },
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = track.artworkUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                    )
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (playing) {
                                PlayingBars()
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = track.title,
                                color = if (playing) AccentTeal else InkText,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                track.artist.takeIf { it.isNotBlank() },
                                track.album.takeIf { it.isNotBlank() },
                            ).joinToString(" · ").ifBlank { "On this device" },
                            color = InkText.copy(alpha = 0.62f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = localQualityLine(track),
                            color = InkText.copy(alpha = 0.55f),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { onFavorite(track) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (isFavorite(track)) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Filled.FavoriteBorder
                            },
                            contentDescription = if (isFavorite(track)) {
                                "Remove from favourites"
                            } else {
                                "Add to favourites"
                            },
                            tint = if (isFavorite(track)) {
                                FavoriteGold
                            } else {
                                InkText.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Song options",
                                tint = InkText.copy(alpha = 0.5f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = MenuSurface,
                            shape = MenuShape,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Play next", color = InkText) },
                                leadingIcon = {
                                    Icon(PlayerIcons.SkipNext, null, tint = InkText)
                                },
                                onClick = {
                                    menuOpen = false
                                    onPlayNext(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Add to queue", color = InkText) },
                                leadingIcon = { Icon(PlayerIcons.Queue, null, tint = InkText) },
                                onClick = {
                                    menuOpen = false
                                    onQueue(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Add to playlist", color = InkText) },
                                leadingIcon = {
                                    Icon(PlayerIcons.PlaylistAdd, null, tint = InkText)
                                },
                                onClick = {
                                    menuOpen = false
                                    onAddToPlaylist(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit metadata", color = InkText) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Edit, null, tint = InkText)
                                },
                                onClick = {
                                    menuOpen = false
                                    onEditMetadata(track)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Hide song", color = InkText) },
                                leadingIcon = { Icon(PlayerIcons.Hide, null, tint = InkText) },
                                onClick = {
                                    menuOpen = false
                                    onHide(track)
                                },
                            )
                        }
                    }
                    SourcePill(
                        source = com.dubtonic.app.core.model.PlaybackSource.LOCAL,
                        compact = true,
                    )
                }
            }
        }
    }
}

/** `FLAC · 48 kHz · 16 bit · 900 kbps`, skipping whatever the file does not report. */
internal fun localQualityLine(track: LocalTrack): String = buildList {
    add(track.codec)
    track.sampleRateHz?.let { rate ->
        add(if (rate % 1000 == 0) "${rate / 1000} kHz" else "${(rate / 100.0).toInt() / 10.0} kHz")
    }
    track.bitsPerSample?.let { add("$it bit") }
    track.bitrateKbps?.let { add("$it kbps") }
}.joinToString(" · ")

@Composable
internal fun ColumnScope.TracksContent(
    state: LibraryUiState,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    swipeToQueue: Boolean,
    swipeRightAction: com.dubtonic.app.domain.settings.SwipeRightAction,
    onIntent: (LibraryIntent) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    onAddToPlaylist: (List<String>) -> Unit,
    category: AppListCategory = AppListCategory.SONGS,
) {
    val layout = listLayoutFor(category)
    val gridColumns = listGridColumnsFor(category)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playingIndex = state.tracks.indexOfFirst { item ->
        item.track.id == state.currentTrackId ||
            (state.currentTrackId.isNotBlank() &&
                item.track.canonicalId == state.currentTrackId)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        TracksToolbar(
            sort = state.trackSort,
            onSortChanged = { onIntent(LibraryIntent.TrackSortChanged(it)) },
            onShuffle = { onIntent(LibraryIntent.ShuffleAll) },
            targetEnabled = playingIndex >= 0,
            onScrollToPlaying = {
                if (playingIndex >= 0) {
                    scope.launch {
                        listState.animateScrollToItem(
                            listRowIndexFor(playingIndex, layout, gridColumns),
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(10.dp))
    }

    if (state.tracks.isEmpty()) {
        EmptyState(
            query = state.query,
            filter = state.filter,
            section = state.section,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    } else {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (layout == AppListLayout.COMPACT_LIST) 4.dp else 10.dp,
            ),
        ) {
            listLayoutItems(
                items = state.tracks,
                layout = layout,
                gridColumns = gridColumns,
                itemKey = { item -> item.track.id },
            ) { item, itemLayout ->
                val index = state.tracks.indexOf(item)
                TrackLayoutItem(
                    item = item,
                    layout = itemLayout,
                    motion = motion,
                    colorFor = colorFor,
                    swipeToQueue = swipeToQueue,
                    swipeRightAction = swipeRightAction,
                    playing = state.currentIsPlaying && state.currentTrackId == item.track.id,
                    onPlay = { onIntent(LibraryIntent.Play(index)) },
                    onPlayNext = { onIntent(LibraryIntent.PlayNext(item.track.id)) },
                    onAddToQueue = { onIntent(LibraryIntent.AddToQueue(item.track.id)) },
                    onFavorite = {
                        onIntent(
                            LibraryIntent.ToggleFavorite(
                                trackId = item.track.id,
                                favorite = !item.track.isFavorite,
                            )
                        )
                    },
                    onDownload = {
                        onIntent(
                            if (item.track.isDownloaded) {
                                LibraryIntent.RemoveDownload(item.track.id)
                            } else {
                                LibraryIntent.Download(item.track.id)
                            }
                        )
                    },
                    onGoToArtist = {
                        item.track.artistId
                            ?.takeIf { it.isNotBlank() }
                            ?.let(onOpenArtist)
                    },
                    onGoToAlbum = {
                        item.track.albumId
                            ?.takeIf { it.isNotBlank() }
                            ?.let(onOpenAlbum)
                    },
                    onOpenSong = { onOpenSong(item.track.id) },
                    onAddToPlaylist = { onAddToPlaylist(listOf(item.track.id)) },
                    onHide = {
                        onIntent(
                            LibraryIntent.HideTrack(
                                item.track.exactDuplicateKey,
                                item.track.title,
                            ),
                        )
                    },
                    gridColumns = gridColumns,
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.AlbumsContent(
    state: LibraryUiState,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onIntent: (LibraryIntent) -> Unit,
    onOpenAlbum: (String) -> Unit,
) {
    val layout = listLayoutFor(AppListCategory.ALBUMS)
    val gridColumns = listGridColumnsFor(AppListCategory.ALBUMS)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playingIndex = state.albums.indexOfFirst { item ->
        item.album.id == state.currentAlbumId
    }
    if (state.albums.isEmpty()) {
        EmptyState(
            query = state.query,
            filter = state.filter,
            section = state.section,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            ScrollToPlayingButton(
                enabled = playingIndex >= 0,
                onClick = {
                    if (playingIndex >= 0) {
                        scope.launch {
                            listState.animateScrollToItem(
                                listRowIndexFor(playingIndex, layout, gridColumns),
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { onIntent(LibraryIntent.ShuffleAlbums) },
                modifier = Modifier.size(40.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = PillBase,
                    contentColor = InkText,
                ),
            ) {
                Icon(
                    imageVector = PlayerIcons.Shuffle,
                    contentDescription = "Shuffle albums",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (layout == AppListLayout.COMPACT_LIST) 4.dp else 10.dp,
            ),
        ) {
            listLayoutItems(
                items = state.albums,
                layout = layout,
                gridColumns = gridColumns,
                itemKey = { item -> item.album.id },
            ) { item, itemLayout ->
                AlbumLayoutItem(
                    item = item,
                    layout = itemLayout,
                    motion = motion,
                    colorFor = colorFor,
                    onPlay = { onIntent(LibraryIntent.PlayAlbum(item.album.id)) },
                    onClick = { onOpenAlbum(item.album.id) },
                    playing = state.currentIsPlaying && state.currentAlbumId == item.album.id,
                    gridColumns = gridColumns,
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.ArtistsContent(
    state: LibraryUiState,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onIntent: (LibraryIntent) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    val layout = listLayoutFor(AppListCategory.ARTISTS)
    val gridColumns = listGridColumnsFor(AppListCategory.ARTISTS)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playingIndex = state.artists.indexOfFirst { item ->
        item.artist.id == state.currentArtistId
    }
    if (state.artists.isEmpty()) {
        EmptyState(
            query = state.query,
            filter = state.filter,
            section = state.section,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            ScrollToPlayingButton(
                enabled = playingIndex >= 0,
                onClick = {
                    if (playingIndex >= 0) {
                        scope.launch {
                            listState.animateScrollToItem(
                                listRowIndexFor(playingIndex, layout, gridColumns),
                            )
                        }
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = { onIntent(LibraryIntent.ShuffleArtists) },
                modifier = Modifier.size(40.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = PillBase,
                    contentColor = InkText,
                ),
            ) {
                Icon(
                    imageVector = PlayerIcons.Shuffle,
                    contentDescription = "Shuffle artists",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (layout == AppListLayout.COMPACT_LIST) 4.dp else 10.dp,
            ),
        ) {
            listLayoutItems(
                items = state.artists,
                layout = layout,
                gridColumns = gridColumns,
                itemKey = { item -> item.artist.id },
            ) { item, itemLayout ->
                ArtistLayoutItem(
                    item = item,
                    layout = itemLayout,
                    motion = motion,
                    colorFor = colorFor,
                    onPlay = { onIntent(LibraryIntent.PlayArtist(item.artist.id)) },
                    onClick = { onOpenArtist(item.artist.id) },
                    isSyncing = state.isSyncing,
                    playing = state.currentIsPlaying && state.currentArtistId == item.artist.id,
                    gridColumns = gridColumns,
                )
            }
        }
    }
}

@Composable
internal fun ColumnScope.PlaylistsContent(
    state: LibraryUiState,
    motion: SpringSpecs,
    onIntent: (LibraryIntent) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
) {
    val layout = listLayoutFor(AppListCategory.PLAYLISTS)
    val gridColumns = listGridColumnsFor(AppListCategory.PLAYLISTS)
    if (state.playlists.isEmpty()) {
        EmptyState(
            query = state.query,
            filter = state.filter,
            section = state.section,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
    } else {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (layout == AppListLayout.COMPACT_LIST) 4.dp else 10.dp,
            ),
        ) {
            listLayoutItems(
                items = state.playlists,
                layout = layout,
                gridColumns = gridColumns,
                itemKey = { item -> item.playlist.id },
            ) { item, itemLayout ->
                PlaylistLayoutItem(
                    item = item,
                    layout = itemLayout,
                    motion = motion,
                    onOpen = { onOpenPlaylist(item.playlist.id) },
                    onPlay = { onIntent(LibraryIntent.PlayPlaylist(item.playlist.id)) },
                    gridColumns = gridColumns,
                )
            }
        }
    }
    SpringPill(
        label = "New playlist",
        enabled = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        onClick = onCreatePlaylist,
    )
}

@Composable
internal fun TracksToolbar(
    sort: TrackSort,
    onSortChanged: (TrackSort) -> Unit,
    onShuffle: () -> Unit,
    targetEnabled: Boolean = false,
    onScrollToPlaying: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Row(
                modifier = Modifier
                    .matteShadow(PillShape, 6.dp)
                    .clip(PillShape)
                    .background(PillBase.pillOpacity(LocalPillTransparency.current))
                    
                    .clickable { menuOpen = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = sort.label(),
                    color = PillInk,
                    style = MaterialTheme.typography.labelLarge,
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = "Sort",
                    tint = PillInk.copy(alpha = 0.7f),
                )
            }
            // Opaque popup surface, not a white wash: light mode keeps its dark ink and dark
            // mode keeps its light ink, on every server and every album tint.
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = MenuSurface,
                shape = MenuShape,
                tonalElevation = 0.dp,
                shadowElevation = 12.dp,
                modifier = Modifier,
            ) {
                TrackSort.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option.label(),
                                color = if (option == sort) AccentTeal else InkText,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onSortChanged(option)
                        },
                    )
                }
            }
        }

        Spacer(Modifier.weight(1f))

        if (onScrollToPlaying != null) {
            ScrollToPlayingButton(
                enabled = targetEnabled,
                onClick = onScrollToPlaying,
            )
            Spacer(Modifier.width(8.dp))
        }
        FilledIconButton(
            onClick = onShuffle,
            modifier = Modifier.size(40.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = PillBase,
                contentColor = InkText,
            ),
        ) {
            Icon(
                imageVector = PlayerIcons.Shuffle,
                contentDescription = "Shuffle all",
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun SectionSelector(
    selected: LibrarySection,
    onSelect: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Playlists is not a switcher entry: it is a destination reached from Home. It still
        // shows up when it is the active section, so the user is never without a marker.
        LibrarySection.entries
            .filter { it != LibrarySection.PLAYLISTS || it == selected }
            .forEach { section ->
                FilterChipPill(
                    label = section.label(),
                    selected = section == selected,
                    onClick = { onSelect(section) },
                )
            }
    }
}

internal fun LibrarySection.label(): String = when (this) {
    LibrarySection.TRACKS -> "Songs"
    LibrarySection.ALBUMS -> "Albums"
    LibrarySection.ARTISTS -> "Artists"
    LibrarySection.LOCAL -> "Local"
    LibrarySection.PLAYLISTS -> "Playlists"
}

internal fun TrackSort.label(): String = when (this) {
    TrackSort.TITLE -> "Title"
    TrackSort.ARTIST -> "Artist"
    TrackSort.ALBUM -> "Album"
    TrackSort.RECENT -> "Recently added"
    TrackSort.DURATION -> "Duration"
}

@Composable
internal fun Header(
    subtitle: String,
    username: String?,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    onSecret: (() -> String?)? = null,
) {
    ChromeTopBar(
        title = "Library",
        kicker = subtitle,
        onBack = onBack,
        onSettings = onOpenSettings,
        onSecret = onSecret,
        username = username,
        modifier = modifier,
        action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.size(44.dp).hintAnchor("library.queue"),
                ) {
                    Icon(
                        imageVector = PlayerIcons.Queue,
                        contentDescription = "Up next",
                        tint = LocalChrome.current.ink.copy(alpha = 0.75f),
                    )
                }
                FilledIconButton(
                    onClick = onSync,
                    enabled = !isSyncing,
                    modifier = Modifier.size(44.dp).hintAnchor("library.sync"),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = AccentTeal,
                        contentColor = LocalChrome.current.accentInk,
                        disabledContainerColor = AccentTeal.copy(alpha = 0.6f),
                        disabledContentColor = LocalChrome.current.accentInk,
                    ),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = LocalChrome.current.accentInk,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = "Sync library")
                    }
                }
            }
        },
    )
}

@Composable
internal fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isLocal = label == "Local"
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                label,
                color = if (isLocal) {
                    Color.White.copy(alpha = if (selected) 1f else 0.82f)
                } else {
                    PillInk.copy(alpha = if (selected) 1f else 0.72f)
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            )
        },
        shape = PillShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = if (isLocal) BrandBlue.copy(alpha = 0.45f).pillOpacity(LocalPillTransparency.current) else PillBase.pillOpacity(LocalPillTransparency.current),
            selectedContainerColor = if (isLocal) BrandBlue.pillOpacity(LocalPillTransparency.current) else AccentTeal.copy(alpha = 0.22f).pillOpacity(LocalPillTransparency.current),
            disabledContainerColor = if (isLocal) BrandBlue.pillOpacity(LocalPillTransparency.current) else PillBase.pillOpacity(LocalPillTransparency.current),
            labelColor = if (isLocal) Color.White else PillInk,
            selectedLabelColor = if (isLocal) Color.White else PillInk,
            disabledLabelColor = PillInk.copy(alpha = 0.4f),
        ),
        border = null,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TrackPill(
    item: TrackUi,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    swipeToQueue: Boolean,
    swipeRightAction: com.dubtonic.app.domain.settings.SwipeRightAction,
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
) {
    var albumColor by remember(item.track.id) { mutableStateOf(DefaultArtColor) }
    var menuOpen by remember { mutableStateOf(false) }
    val scrollActivity = LocalScrollActivity.current

    LaunchedEffect(item.artworkUri) {
        // Palette extraction decodes art on a worker pool; starting it for every row that
        // enters during a fling stole CPU from scroll frames. Wait until the list is still.
        scrollActivity.awaitIdle()
        albumColor = runCatching { colorFor(item.artworkUri) }
            .getOrDefault(DefaultArtColor)
    }

    // List rows apply the tint directly: animating two colours per row forces text
    // re-layout while the user scrolls. Detail screens keep the animated version.
    val pillColor = albumColor.copy(alpha = 0.22f).compositeOver(PillBase)

    val shape = PillShape
    val track = item.track
    // Bitrate only rides along when the row is wide enough for it; codec + duration
    // come first so a narrow phone still shows what matters.
    val wideRow = LocalConfiguration.current.screenWidthDp >= 400
    val meta = listOfNotNull(
        clockTime(track.durationMs),
        track.format?.uppercase()?.takeIf { it.isNotBlank() },
        track.bitrateKbps?.takeIf { it > 0 && wideRow }?.let { "$it kbps" },
    ).joinToString(" · ")
    val quality = track.audioQuality()
    // The artwork tint can be pale or deep, so the label ink is chosen from the rendered
    // pill rather than assumed from the theme.
    val rowInk = pillInkOn(
        tint = pillColor,
        base = LocalChrome.current.base,
        darkInk = InkText,
        lightInk = Color(0xFF0B0F0E),
    )
    // Favouriting turns the note gold; unfavouriting fades it back to the row's own ink.
    val noteTint = if (track.isFavorite) FavoriteGold else InkText.copy(alpha = 0.7f)

    SwipeToQueue(
        enabled = swipeToQueue,
        onQueue = if (
            swipeRightAction == com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT
        ) {
            onPlayNext
        } else {
            onAddToQueue
        },
        label = if (
            swipeRightAction == com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT
        ) {
            "Play next"
        } else {
            "Add to queue"
        },
        icon = if (
            swipeRightAction == com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT
        ) {
            PlayerIcons.SkipNext
        } else {
            PlayerIcons.Queue
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pillColor.pillOpacity(LocalPillTransparency.current))
                .combinedClickable(
                    onClick = onPlay,
                    onLongClick = {
                        menuOpen = false
                        onHide()
                    },
                )
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumThumb(
                artworkUri = item.artworkUri,
                albumColor = albumColor,
                title = track.title,
                size = 46.dp,
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (playing) {
                        PlayingBars()
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = track.title,
                        color = if (playing) LocalChrome.current.accent else rowInk,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                Text(
                    text = "${track.artist} · ${track.album}",
                    color = rowInk.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(5.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    SourcePill(track = track, compact = true)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = meta,
                        color = InkText.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        letterSpacing = 0.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (quality != AudioQuality.UNKNOWN) {
                        Spacer(Modifier.width(4.dp))
                        // Codec-specific badge: MP3, AAC, OPUS, FLAC, HI-RES.
                        CodecQualityBadge(track = track)
                    }
                }
            }

            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More options for ${track.title}",
                        tint = InkText.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp),
                    )
                }
                // Consistent opaque surface for action menu to prevent bleed-through
                // from underlying song rows and artwork.
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = MenuSurface,
                    shape = MenuShape,
                    tonalElevation = 0.dp,
                    shadowElevation = 12.dp,
                    modifier = Modifier,
                ) {
                    TrackMenuItem(
                        label = "Play next",
                        icon = Icons.Filled.PlayArrow,
                    ) {
                        menuOpen = false
                        onPlayNext()
                    }
                    TrackMenuItem(
                        label = "Add to queue",
                        icon = Icons.Filled.Add,
                    ) {
                        menuOpen = false
                        onAddToQueue()
                    }
                    TrackMenuItem(
                        label = "Add to playlist",
                        icon = PlayerIcons.PlaylistAdd,
                    ) {
                        menuOpen = false
                        onAddToPlaylist()
                    }
                    TrackMenuItem(
                        label = if (track.isFavorite) "Unfavorite" else "Favorite",
                        icon = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    ) {
                        menuOpen = false
                        onFavorite()
                    }
                    TrackMenuItem(
                        label = "Go to ${track.artist}",
                        icon = PlayerIcons.Artist,
                    ) {
                        menuOpen = false
                        onGoToArtist()
                    }
                    TrackMenuItem(
                        label = "Go to ${track.album}",
                        icon = PlayerIcons.Album,
                    ) {
                        menuOpen = false
                        onGoToAlbum()
                    }
                    TrackMenuItem(
                        label = if (track.isDownloaded) "Remove download" else "Download",
                        icon = if (track.isDownloaded) PlayerIcons.Check else PlayerIcons.Download,
                    ) {
                        menuOpen = false
                        onDownload()
                    }
                    TrackMenuItem(
                        label = "Song details",
                        icon = Icons.Filled.Info,
                    ) {
                        menuOpen = false
                        onOpenSong()
                    }
                    TrackMenuItem(
                        label = "Hide song",
                        icon = PlayerIcons.Hide,
                    ) {
                        menuOpen = false
                        onHide()
                    }
                }
            }
        }
    }
}

/**
 * Swipe a song row right to append it to Up Next. The row springs back afterwards, so the
 * list never loses its item; the action is only a shortcut.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToQueue(
    enabled: Boolean,
    onQueue: () -> Unit,
    label: String = "Add to queue",
    icon: androidx.compose.ui.graphics.vector.ImageVector = PlayerIcons.Queue,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.StartToEnd) onQueue()
            false
        },
    )
    val dismissDirection = state.dismissDirection
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = false,
        modifier = modifier,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (dismissDirection == SwipeToDismissBoxValue.Settled) 0f else 1f
                    }
                    .clip(PillShape)
                    .background(AccentTeal.copy(alpha = 0.22f)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier.padding(start = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = PillInk,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = label,
                        color = PillInk,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
    ) {
        content()
    }
}

/**
 * Two-way swipe wrapper for song rows. Right runs the user's chosen queue action, left runs
 * the chosen remove/hide action; both spring back so the list owns the data change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeActions(
    rightLabel: String?,
    onRight: (() -> Unit)?,
    leftLabel: String?,
    onLeft: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (onRight == null && onLeft == null) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> onRight?.invoke()
                SwipeToDismissBoxValue.EndToStart -> onLeft?.invoke()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = onRight != null,
        enableDismissFromEndToStart = onLeft != null,
        modifier = modifier,
        backgroundContent = {
            val direction = state.dismissDirection
            val right = direction == SwipeToDismissBoxValue.StartToEnd
            val label = if (right) rightLabel else leftLabel
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (direction == SwipeToDismissBoxValue.Settled) 0f else 1f
                    }
                    .clip(PillShape)
                    .background(
                        if (right) AccentTeal.copy(alpha = 0.26f)
                        else Color(0xFFB3261E).copy(alpha = 0.30f),
                    ),
                contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!right) {
                        Text(
                            text = label.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Icon(
                        imageVector = if (right) PlayerIcons.Queue else Icons.Filled.Close,
                        contentDescription = null,
                        tint = if (right) PillInk else Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    if (right) {
                        Text(
                            text = label.orEmpty(),
                            color = PillInk,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        },
    ) {
        content()
    }
}

@Composable
internal fun TrackMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text = label, color = InkText) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = InkText.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp),
            )
        },
        onClick = onClick,
    )
}

internal fun clockTime(durationMs: Long): String? {
    if (durationMs <= 0L) return null
    val totalSeconds = durationMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

@Composable
internal fun AlbumPill(
    item: AlbumUi,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    playing: Boolean = false,
) {
    var albumColor by remember(item.album.id) { mutableStateOf(DefaultArtColor) }
    val scrollActivity = LocalScrollActivity.current

    LaunchedEffect(item.artworkUri) {
        scrollActivity.awaitIdle()
        albumColor = runCatching { colorFor(item.artworkUri) }
            .getOrDefault(DefaultArtColor)
    }

    val pillColor = albumColor.copy(alpha = 0.22f).compositeOver(PillBase)

    val shape = PillShape
    val meta = listOfNotNull(
        item.album.artist.takeIf { it.isNotBlank() },
        item.album.year?.toString(),
        "${item.album.songCount} songs",
    ).joinToString(" · ")
    val rowInk = pillInkOn(
        tint = pillColor,
        base = LocalChrome.current.base,
        darkInk = InkText,
        lightInk = Color(0xFF0B0F0E),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pillColor.pillOpacity(LocalPillTransparency.current))
            
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumThumb(
            artworkUri = item.artworkUri,
            albumColor = albumColor,
            title = item.album.name,
            size = 56.dp,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    PlayingBars()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = item.album.name,
                    color = if (playing) LocalChrome.current.accent else rowInk,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                text = meta,
                color = rowInk.copy(alpha = 0.62f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        PlayAffordance(onPlay = onPlay)
    }
}

@Composable
internal fun ArtistPill(
    item: ArtistUi,
    motion: SpringSpecs,
    colorFor: suspend (Uri?) -> Color,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    isSyncing: Boolean = false,
    playing: Boolean = false,
) {
    var artistColor by remember(item.artist.id) { mutableStateOf(DefaultArtColor) }
    val scrollActivity = LocalScrollActivity.current

    LaunchedEffect(item.artworkUri) {
        scrollActivity.awaitIdle()
        artistColor = runCatching { colorFor(item.artworkUri) }
            .getOrDefault(DefaultArtColor)
    }

    val pillColor = artistColor.copy(alpha = 0.22f).compositeOver(PillBase)

    val shape = PillShape
    val rowInk = pillInkOn(
        tint = pillColor,
        base = LocalChrome.current.base,
        darkInk = InkText,
        lightInk = Color(0xFF0B0F0E),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pillColor.pillOpacity(LocalPillTransparency.current))
            
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtistAvatar(
            artworkUri = item.artworkUri,
            artistColor = artistColor,
            name = item.artist.name,
            size = 56.dp,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    PlayingBars()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = item.artist.name,
                    color = if (playing) LocalChrome.current.accent else rowInk,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (item.artist.albumCount > 0) {
                Text(
                    text = "${item.artist.albumCount} albums",
                    color = rowInk.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else if (isSyncing) {
                Text(
                    text = "Pending",
                    color = rowInk.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        PlayAffordance(onPlay = onPlay)
    }
}

@Composable
internal fun PlaylistPill(
    item: PlaylistUi,
    motion: SpringSpecs,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    var playlistColor by remember(item.playlist.id) { mutableStateOf(DefaultArtColor) }

    val pillColor by animateColorAsState(
        targetValue = playlistColor.copy(alpha = 0.22f).compositeOver(PillBase),
        animationSpec = motion.slow(),
        label = "playlistPill",
    )

    val shape = PillShape
    val meta = listOfNotNull(
        item.playlist.owner?.takeIf { it.isNotBlank() },
        "${item.playlist.songCount} songs",
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pillColor.pillOpacity(LocalPillTransparency.current))
            
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistArt(
            coverUris = item.coverUris,
            customCoverPath = item.playlist.coverImagePath,
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(16.dp),
            fallbackColor = playlistColor.copy(alpha = 0.45f),
            iconTint = InkText.copy(alpha = 0.8f),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                text = item.playlist.name,
                color = InkText,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = meta,
                color = InkText.copy(alpha = 0.55f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        PlayAffordance(onPlay = onPlay)
    }
}

@Composable
internal fun PlayAffordance(onPlay: () -> Unit) {
    FilledIconButton(
        onClick = onPlay,
        modifier = Modifier.size(36.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = InkText.copy(alpha = 0.14f),
            contentColor = InkText,
        ),
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Play",
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun AlbumThumb(
    artworkUri: Uri?,
    albumColor: Color,
    title: String,
    size: Dp = 48.dp,
) {
    val shape = RoundedCornerShape(if (size >= 56.dp) 16.dp else 14.dp)
    if (artworkUri != null) {
        AsyncImage(
            model = artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(albumColor.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title.take(1).uppercase(),
                color = InkText,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
internal fun ArtistAvatar(
    artworkUri: Uri?,
    artistColor: Color,
    name: String,
    size: Dp,
) {
    val shape = RoundedCornerShape(50)
    if (artworkUri != null) {
        AsyncImage(
            model = artworkUri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(artistColor.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
internal fun EmptyState(
    query: String,
    filter: LibraryFilter,
    section: LibrarySection,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = when {
                query.isNotBlank() -> "No matches for \"$query\"."
                section == LibrarySection.TRACKS && filter == LibraryFilter.FAVORITES ->
                    "No favorites yet. Tap the heart on a song to keep it here."
                section == LibrarySection.TRACKS && filter == LibraryFilter.DOWNLOADED ->
                    "No offline tracks yet. Download a song to listen without a connection."
                section == LibrarySection.ALBUMS -> "No albums yet. Connect a music server, then sync."
                section == LibrarySection.ARTISTS -> "No artists yet. Connect a music server, then sync."
                section == LibrarySection.PLAYLISTS -> "No playlists yet."
                else -> "No library yet. Connect a music server, then sync."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = InkText.copy(alpha = 0.55f),
        )
    }
}

/**
 * Sync and download progress in one pill, directly under the header's sync button.
 *
 * A download wins over a library sync: it is the transfer the user started and can watch.
 * When the server sends no Content-Length the bar stays indeterminate instead of inventing a
 * percentage.
 */
@Composable
internal fun SyncProgressPill(
    isSyncing: Boolean,
    download: DownloadProgress?,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            // Live status text: keep this pill opaque so the sync progress reads over any
            // backdrop, regardless of the Pill transparency setting.
            .background(PillBase.compositeOver(chrome.base))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = when {
                    download == null -> "Syncing library"
                    download.phase == DownloadPhase.CONVERTING ->
                        "Converting ${download.title}"
                    else -> "Downloading ${download.title}"
                },
                color = PillInk,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = download?.label ?: "…",
                color = AccentTeal,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (download != null && download.isDeterminate) {
            LinearProgressIndicator(
                progress = { download.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(PillShape),
                color = AccentTeal,
                trackColor = chrome.ink.copy(alpha = 0.16f),
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(PillShape),
                color = AccentTeal,
                trackColor = chrome.ink.copy(alpha = 0.16f),
            )
        }
    }
}
