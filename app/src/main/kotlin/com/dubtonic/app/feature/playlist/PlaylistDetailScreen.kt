package com.dubtonic.app.feature.playlist

import androidx.activity.compose.BackHandler

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.core.util.M3u8Writer
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.feature.library.CompactListRow
import com.dubtonic.app.feature.library.DetailedListRow
import com.dubtonic.app.feature.library.ListCard
import com.dubtonic.app.feature.library.ListDetailedCard
import com.dubtonic.app.feature.library.ListGridTile
import com.dubtonic.app.feature.library.ListPlayBadge
import com.dubtonic.app.feature.library.ScrollToPlayingButton
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.library.listRowIndexFor
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.detail.DetailPlayButton
import com.dubtonic.app.feature.detail.DetailSectionLabel
import com.dubtonic.app.feature.detail.GlassPill
import com.dubtonic.app.feature.detail.GlassPillText
import com.dubtonic.app.feature.detail.MetaCard
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.components.SourceIconBadge
import com.dubtonic.app.feature.player.PlayingBars
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.icons.PlayerIcons
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    viewModel: PlaylistDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val playlist by viewModel.playlist.collectAsStateWithLifecycle()
    val currentPlaylist = playlist
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val libraryTracks by viewModel.libraryTracks.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val chrome = LocalChrome.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }

    var menuOpen by remember { mutableStateOf(false) }
    var editOpen by remember { mutableStateOf(false) }
    var addSongsOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    var deleteRemote by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    var exportWarningOpen by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val text = pendingExport
        pendingExport = null
        if (uri != null && text != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(text.toByteArray(Charsets.UTF_8))
                } ?: error("No output stream")
            }.isSuccess
            viewModel.showMessage(
                if (ok) "Playlist file saved" else "Couldn't save the playlist"
            )
        }
    }

    LaunchedEffect(playlistId) { viewModel.bindPlaylist(playlistId) }

    val editable = playlist?.isUserCreated == true
    val coverUris = playlist?.coverArtIds.orEmpty().mapNotNull(viewModel::artUri)
    val totalDurationMs = tracks.sumOf { it.durationMs }
    val remainingSlots = playlist?.let { current ->
        if (current.maxSongs > 0) {
            (current.maxSongs - tracks.size).coerceAtLeast(0)
        } else {
            -1
        }
    } ?: -1

    val startExport = {
        scope.launch {
            when (val result = viewModel.exportText()) {
                is AppResult.Success -> {
                    pendingExport = result.value
                    exportLauncher.launch(M3u8Writer.fileName(playlist?.name ?: "playlist"))
                }
                is AppResult.Failure -> viewModel.showMessage(result.error.message)
            }
        }
    }

            val topBar: @Composable (Modifier) -> Unit = { modifier ->
                ChromeTopBar(
                    title = playlist?.name ?: "Playlist",
                    kicker = "Playlists",
                    onBack = onBack,
                    modifier = modifier,
                    action = {
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Playlist options",
                                    tint = chrome.ink.copy(alpha = 0.8f),
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            PlaylistMenu(
                                expanded = menuOpen,
                                playlist = playlist,
                                serverAvailable = viewModel.serverAvailable,
                                onDismiss = { menuOpen = false },
                                onEdit = {
                                    menuOpen = false
                                    editOpen = true
                                },
                                onExport = {
                                    menuOpen = false
                                    exportWarningOpen = true
                                },
                                onPush = {
                                    menuOpen = false
                                    viewModel.pushToServer()
                                },
                                onDelete = {
                                    menuOpen = false
                                    deleteRemote = false
                                    deleteOpen = true
                                },
                                onCopy = {
                                    menuOpen = false
                                    viewModel.copyToLocal(onOpenPlaylist)
                                },
                            )
                        }
                    },
                )
            }


    Box(Modifier.fillMaxSize().background(chrome.base)) {
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
            val heroArt = playlist?.coverImagePath
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { Uri.fromFile(File(it)) }.getOrNull() }
                ?: coverUris.firstOrNull()
                ?: playback.artworkUri
            ChromeBackdrop(
                artwork = heroArt,
                blurRadiusDp = 34,
                reducedMotion = ui.reducedMotion,
            )

            val body: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, listPadding ->
                val songsLayout = listLayoutFor(AppListCategory.SONGS)
                val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
                val listState = rememberLazyListState()
                val playingIndex = tracks.indexOfFirst { track -> track.isPlayedAs(playback.trackId) }
                LazyColumn(
                    state = listState,
                    modifier = listModifier,
                    contentPadding = listPadding,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PlaylistArt(
                                        coverUris = coverUris,
                                        customCoverPath = playlist?.coverImagePath,
                                        modifier = Modifier.size(120.dp),
                                        shape = RoundedCornerShape(22.dp),
                                    )
                                    Column(
                                        Modifier
                                            .weight(1f)
                                            .padding(start = 14.dp, end = 46.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = playlist?.name ?: "Playlist",
                                            color = chrome.ink,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                ScrollToPlayingButton(
                                    enabled = playingIndex >= 0,
                                    onClick = {
                                        if (playingIndex >= 0) {
                                            scope.launch {
                                                listState.animateScrollToItem(
                                                    2 + listRowIndexFor(
                                                        playingIndex,
                                                        songsLayout,
                                                        songsGridColumns,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                playlist?.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                                    MetaCard { GlassPillText(genre.uppercase()) }
                                }
                                MetaCard { GlassPillText("${tracks.size} TRACKS") }
                                if (totalDurationMs > 0) {
                                    MetaCard { GlassPillText(listenTime(totalDurationMs)) }
                                }
                                playlist?.let { current ->
                                    if (current.maxSongs > 0) {
                                        MetaCard {
                                            GlassPillText("${tracks.size}/${current.maxSongs}")
                                        }
                                    }
                                    if (current.autofill) {
                                        MetaCard { GlassPillText("AUTOFILL") }
                                    }
                                    if (!current.remoteId.isNullOrBlank()) {
                                        MetaCard { GlassPillText("SERVER") }
                                    }
                                    if (current.isUserCreated && current.needsServerPush) {
                                        MetaCard { GlassPillText("SERVER OUTDATED") }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                DetailPlayButton(
                                    label = stringResource(R.string.playlist_play),
                                    onClick = { viewModel.playAll(shuffle = false) },
                                )
                                GlassPill(onClick = { viewModel.playAll(shuffle = true) }) {
                                    GlassPillText(stringResource(R.string.playlist_shuffle).uppercase())
                                }
                                if (editable) {
                                    GlassPill(onClick = { addSongsOpen = true }) {
                                        Icon(
                                            imageVector = PlayerIcons.PlaylistAdd,
                                            contentDescription = null,
                                            tint = chrome.ink.copy(alpha = 0.8f),
                                            modifier = Modifier.size(15.dp),
                                        )
                                        GlassPillText(
                                            stringResource(R.string.playlist_add_songs).uppercase()
                                        )
                                    }
                                }
                            }

                            if (playlist != null && !editable) {
                                Text(
                                    text = stringResource(R.string.playlist_server_readonly),
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }

                            message?.let { text ->
                                Text(
                                    text = text,
                                    color = chrome.accent,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    item { DetailSectionLabel("TRACKS") }

                    listLayoutItems(
                        items = tracks,
                        layout = songsLayout,
                        gridColumns = songsGridColumns,
                        itemKey = { track -> track.id },
                    ) { track, rowLayout ->
                        val index = tracks.indexOf(track)
                        PlaylistTrackRow(
                            index = index,
                            lastIndex = tracks.lastIndex,
                            track = track,
                            artwork = viewModel.artUri(track.coverArtId),
                            isPlaying = track.isPlayedAs(playback.trackId) && playback.isPlaying,
                            editable = editable,
                            onPlay = { viewModel.play(index) },
                            onPlayNext = { viewModel.playNext(track) },
                            onQueue = { viewModel.addToQueue(track) },
                            onMoveUp = { viewModel.moveTrack(track, -1) },
                            onMoveDown = { viewModel.moveTrack(track, 1) },
                            onRemove = { viewModel.removeTrack(track) },
                            onDetails = { onOpenSong(track.id) },
                            layout = rowLayout,
                            gridColumns = songsGridColumns,
                        )
                    }

                    if (tracks.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.playlist_empty),
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = stringResource(R.string.playlist_empty_hint),
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    item { Spacer(Modifier.height(24.dp)) }
                }
            }

            if (stickyBar) {
                body(
                    Modifier.fillMaxSize().navigationBarsPadding(),
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = barHeight + 12.dp,
                        bottom = 12.dp,
                    ),
                )
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    topBar(Modifier.padding(horizontal = 16.dp))
                    body(
                        Modifier.fillMaxSize(),
                        PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }

        if (stickyBar) {
            StickyTopBar(
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onGloballyPositioned { coordinates ->
                        val measured = with(density) { coordinates.size.height.toDp() }
                        if (measured != barHeight) barHeight = measured
                    },
            ) {
                topBar(Modifier.padding(horizontal = 16.dp))
            }
        }
    }

    if (editOpen && currentPlaylist != null) {
        CreatePlaylistSheet(
            genres = genres,
            serverAvailable = viewModel.serverAvailable,
            initial = PlaylistDraft(
                name = currentPlaylist.name,
                genre = currentPlaylist.genre,
                autofill = currentPlaylist.autofill,
                maxSongs = currentPlaylist.maxSongs,
            ),
            initialCoverPath = currentPlaylist.coverImagePath,
            collageUris = coverUris,
            onDismiss = { editOpen = false },
            onConfirm = { draft ->
                editOpen = false
                viewModel.update(draft)
            },
        )
    }

    if (addSongsOpen && currentPlaylist != null) {
        AddSongsSheet(
            tracks = libraryTracks,
            existingIds = tracks.mapTo(HashSet()) { it.id },
            remainingSlots = remainingSlots,
            artUri = viewModel::artUri,
            onDismiss = { addSongsOpen = false },
            onAdd = viewModel::addTracks,
        )
    }

    if (exportWarningOpen) {
        AlertDialog(
            onDismissRequest = { exportWarningOpen = false },
            containerColor = chrome.base,
            title = { Text(stringResource(R.string.playlist_export), color = chrome.ink) },
            text = {
                Text(
                    text = stringResource(R.string.playlist_save_warning),
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    exportWarningOpen = false
                    startExport()
                }) {
                    Text(stringResource(R.string.playlist_save), color = chrome.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { exportWarningOpen = false }) {
                    Text(stringResource(R.string.playlist_cancel), color = chrome.muted)
                }
            },
        )
    }

    if (deleteOpen && currentPlaylist != null) {
        AlertDialog(
            onDismissRequest = { deleteOpen = false },
            containerColor = chrome.base,
            title = { Text(stringResource(R.string.playlist_delete_confirm), color = chrome.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = currentPlaylist.name,
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!currentPlaylist.remoteId.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { deleteRemote = !deleteRemote },
                        ) {
                            Checkbox(
                                checked = deleteRemote,
                                onCheckedChange = { deleteRemote = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = chrome.accent,
                                    checkmarkColor = chrome.accentInk,
                                    uncheckedColor = chrome.muted,
                                ),
                            )
                            Text(
                                text = stringResource(R.string.playlist_delete_remote),
                                color = chrome.ink,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteOpen = false
                    viewModel.delete(deleteRemote, onBack)
                }) {
                    Text(stringResource(R.string.playlist_delete), color = chrome.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteOpen = false }) {
                    Text(stringResource(R.string.playlist_cancel), color = chrome.muted)
                }
            },
        )
    }
}

@Composable
private fun PlaylistMenu(
    expanded: Boolean,
    playlist: Playlist?,
    serverAvailable: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onPush: () -> Unit,
    onDelete: () -> Unit,
    onCopy: () -> Unit,
) {
    val chrome = LocalChrome.current
    val editable = playlist?.isUserCreated == true
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = chrome.base,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 12.dp,
    ) {
        if (editable) {
            MenuItem(stringResource(R.string.playlist_edit), Icons.Filled.Edit, onEdit)
        } else if (playlist != null) {
            MenuItem(stringResource(R.string.playlist_copy_local), Icons.Filled.Add, onCopy)
        }
        MenuItem(stringResource(R.string.playlist_export), Icons.Filled.Share, onExport)
        if (editable && serverAvailable) {
            MenuItem(stringResource(R.string.playlist_push), PlayerIcons.PlaylistAdd, onPush)
        }
        if (editable) {
            MenuItem(stringResource(R.string.playlist_delete), Icons.Filled.Delete, onDelete)
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    DropdownMenuItem(
        text = { Text(label, color = chrome.ink) },
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = chrome.muted, modifier = Modifier.size(18.dp))
        },
        onClick = onClick,
    )
}

@Composable
private fun PlaylistTrackRow(
    index: Int,
    lastIndex: Int,
    track: Track,
    artwork: Uri?,
    isPlaying: Boolean,
    editable: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onDetails: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    if (layout != AppListLayout.PILLS) {
        PlaylistTrackAlt(
            index = index,
            lastIndex = lastIndex,
            track = track,
            artwork = artwork,
            isPlaying = isPlaying,
            editable = editable,
            layout = layout,
            gridColumns = gridColumns,
            onPlay = onPlay,
            onPlayNext = onPlayNext,
            onQueue = onQueue,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onRemove = onRemove,
            onDetails = onDetails,
        )
        return
    }
    val chrome = LocalChrome.current
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(chrome.ink.copy(alpha = if (isPlaying) 0.09f else 0.05f))
            
            .clickable(onClick = onPlay)
            .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = (index + 1).toString().padStart(2, '0'),
            color = if (isPlaying) chrome.accent else chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(28.dp),
        )
        DetailArtwork(
            uri = artwork,
            fallback = track.album.ifBlank { track.title },
            size = 44.dp,
            shape = RoundedCornerShape(12.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isPlaying) {
                    PlayingBars()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = track.title,
                    color = if (isPlaying) chrome.accent else chrome.ink,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${track.artist} · ${track.album}",
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SourceIconBadge(track = track, size = 20.dp)
        Spacer(Modifier.width(4.dp))
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Options for ${track.title}",
                    tint = chrome.muted,
                    modifier = Modifier.size(19.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = chrome.base,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 12.dp,
            ) {
                RowItem(stringResource(R.string.playlist_play_next), Icons.Filled.PlayArrow) {
                    menuOpen = false
                    onPlayNext()
                }
                RowItem(stringResource(R.string.playlist_queue), PlayerIcons.Queue) {
                    menuOpen = false
                    onQueue()
                }
                if (editable && index > 0) {
                    RowItem(stringResource(R.string.playlist_move_up), Icons.Filled.KeyboardArrowUp) {
                        menuOpen = false
                        onMoveUp()
                    }
                }
                if (editable && index < lastIndex) {
                    RowItem(
                        stringResource(R.string.playlist_move_down),
                        Icons.Filled.KeyboardArrowDown,
                    ) {
                        menuOpen = false
                        onMoveDown()
                    }
                }
                if (editable) {
                    RowItem(stringResource(R.string.playlist_remove), Icons.Filled.Delete) {
                        menuOpen = false
                        onRemove()
                    }
                }
                RowItem(stringResource(R.string.playlist_song_details), Icons.Filled.Info) {
                    menuOpen = false
                    onDetails()
                }
            }
        }
    }
}

@Composable
private fun PlaylistCover(
    uri: Uri?,
    fallback: String,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
) {
    val chrome = LocalChrome.current
    if (uri != null) {
        coil3.compose.AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(chrome.ink.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = fallback.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun PlaylistTrackAlt(
    index: Int,
    lastIndex: Int,
    track: Track,
    artwork: Uri?,
    isPlaying: Boolean,
    editable: Boolean,
    layout: AppListLayout,
    gridColumns: Int,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onDetails: () -> Unit,
) {
    val chrome = LocalChrome.current
    var menuOpen by remember { mutableStateOf(false) }
    val menu: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Options for ${track.title}",
                    tint = chrome.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = chrome.base,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 12.dp,
            ) {
                RowItem(stringResource(R.string.playlist_play_next), Icons.Filled.PlayArrow) {
                    menuOpen = false
                    onPlayNext()
                }
                RowItem(stringResource(R.string.playlist_queue), PlayerIcons.Queue) {
                    menuOpen = false
                    onQueue()
                }
                if (editable && index > 0) {
                    RowItem(stringResource(R.string.playlist_move_up), Icons.Filled.KeyboardArrowUp) {
                        menuOpen = false
                        onMoveUp()
                    }
                }
                if (editable && index < lastIndex) {
                    RowItem(
                        stringResource(R.string.playlist_move_down),
                        Icons.Filled.KeyboardArrowDown,
                    ) {
                        menuOpen = false
                        onMoveDown()
                    }
                }
                if (editable) {
                    RowItem(stringResource(R.string.playlist_remove), Icons.Filled.Delete) {
                        menuOpen = false
                        onRemove()
                    }
                }
                RowItem(stringResource(R.string.playlist_song_details), Icons.Filled.Info) {
                    menuOpen = false
                    onDetails()
                }
            }
        }
    }
    val subtitle = "${track.artist} · ${track.album}"
    val detail = listOfNotNull(
        (index + 1).toString().padStart(2, '0'),
        track.format?.uppercase()?.takeIf { it.isNotBlank() },
        track.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" },
    ).joinToString(" · ")
    val artShape = RoundedCornerShape(16.dp)
    val art: @Composable (Modifier) -> Unit = { modifier ->
        PlaylistCover(
            uri = artwork,
            fallback = track.album.ifBlank { track.title },
            modifier = modifier,
            shape = artShape,
        )
    }
    when (layout) {
        AppListLayout.PILLS -> Unit
        AppListLayout.COMPACT_LIST -> CompactListRow(
            title = track.title,
            subtitle = subtitle,
            onClick = onPlay,
            playing = isPlaying,
            leading = {
                PlaylistCover(
                    uri = artwork,
                    fallback = track.album.ifBlank { track.title },
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(9.dp),
                )
            },
            trailing = { menu() },
        )
        AppListLayout.DETAILED_LIST -> DetailedListRow(
            title = track.title,
            subtitle = subtitle,
            detail = detail,
            onClick = onPlay,
            playing = isPlaying,
            leading = {
                PlaylistCover(
                    uri = artwork,
                    fallback = track.album.ifBlank { track.title },
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ListPlayBadge(onPlay = onPlay, size = 30.dp)
                    menu()
                }
            },
        )
        AppListLayout.CARDS -> ListCard(
            title = track.title,
            subtitle = track.artist.ifBlank { null },
            onClick = onPlay,
            playing = isPlaying,
            onPlay = onPlay,
            art = { modifier -> PlaylistCover(artwork, track.album.ifBlank { track.title }, modifier, RoundedCornerShape(16.dp)) },
        )
        AppListLayout.DETAILED_CARDS -> ListDetailedCard(
            title = track.title,
            subtitle = subtitle,
            detail = detail,
            onClick = onPlay,
            playing = isPlaying,
            leading = {
                PlaylistCover(
                    uri = artwork,
                    fallback = track.album.ifBlank { track.title },
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(18.dp),
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ListPlayBadge(onPlay = onPlay, size = 34.dp)
                    menu()
                }
            },
        )
        AppListLayout.GRID -> ListGridTile(
            title = track.title,
            subtitle = track.artist.ifBlank { null },
            onClick = onPlay,
            playing = isPlaying,
            onPlay = onPlay,
            showSubtitle = gridColumns <= 3,
            art = art,
        )
    }
}

@Composable
private fun RowItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    DropdownMenuItem(
        text = { Text(label, color = chrome.ink) },
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = chrome.muted, modifier = Modifier.size(18.dp))
        },
        onClick = onClick,
    )
}

private fun listenTime(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes < 1L) return "<1 MIN"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}H ${minutes}M" else "$minutes MIN"
}
