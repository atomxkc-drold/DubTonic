package com.dubtonic.app.feature.youtube

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.feature.player.MiniPlayer
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.feature.player.isHiResPlayback
import com.dubtonic.app.ui.chrome.AppBlack
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.LocalPillBlur
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.components.MatteActionPill
import com.dubtonic.app.ui.components.MatteFrostedCard
import com.dubtonic.app.ui.components.MatteHeaderPill
import com.dubtonic.app.ui.components.MatteIconPill
import com.dubtonic.app.ui.components.mattePress
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.YtMusicMark
import com.dubtonic.app.ui.theme.MatteTokens
import androidx.compose.foundation.interaction.MutableInteractionSource

private val YtRedTop = Color(0xFFD62828)
private val YtRedBottom = Color(0xFFE63939)
private val YtShadow = MatteTokens.sourceShadow(MatteTokens.YtMusicRedTop)
/** Text and tile colours that follow the app theme instead of assuming the dark canvas. */
@Composable
private fun ytInk(): Color = com.dubtonic.app.ui.chrome.LocalChrome.current.ink

@Composable
private fun ytMuted(): Color = com.dubtonic.app.ui.chrome.LocalChrome.current.muted

@Composable
private fun ytTile(): Color =
    if (com.dubtonic.app.ui.chrome.LocalChrome.current.dark) Color(0xFF24252A) else Color(0xFFEDEEF1)

/** Frosted row glass: white on the dark canvas, ink on the light one. */
@Composable
private fun ytGlass(): Color =
    if (com.dubtonic.app.ui.chrome.LocalChrome.current.dark) Color.White else Color.Black

private enum class YoutubeTab { Library, Search }

/**
 * YouTube Music as its own entity in DubTonic.
 *
 * The signed-in Google library, playlists and search are rendered with the app's own matte
 * components instead of a WebView. A tapped song is written into the same Room `tracks`
 * table as everything else and queued through the Media3 session, so the mini player, Now
 * Playing, favourites, play history and the audio pipeline treat it exactly like Subsonic.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun YoutubeMusicScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: YoutubeViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val playlistTrackId by viewModel.playlistTrackId.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val details by playerViewModel.details.collectAsStateWithLifecycle()
    val localTrack by playerViewModel.localTrack.collectAsStateWithLifecycle()
    val serverHealth by playerViewModel.serverHealth.collectAsStateWithLifecycle()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    val context = LocalContext.current

    var tab by rememberSaveable { mutableStateOf(YoutubeTab.Library) }
    var menuOpen by remember { mutableStateOf(false) }

    BackHandler(enabled = state.openPlaylist != null) { viewModel.closePlaylist() }

    LaunchedEffect(state.connected) {
        if (state.connected) viewModel.refreshLibrary()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                if (chrome.dark) AppBlack else com.dubtonic.app.ui.chrome.lightCanvas(),
            ),
    ) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            blurRadiusDp = ui.blurRadiusDp,
        )

        androidx.compose.material3.Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            bottomBar = {
                sharedTransitionScope.MiniPlayer(
                    state = playback,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onClick = onOpenPlayer,
                    onPlayPause = playerViewModel::playPause,
                    onPrevious = playerViewModel::previous,
                    onNext = playerViewModel::next,
                    onOpenQueue = {},
                    format = details?.format ?: localTrack?.codec,
                    hiRes = isHiResPlayback(details, localTrack),
                    serverHealth = serverHealth,
                    animate = !ui.reducedMotion,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                Header(
                    title = state.openPlaylist?.title ?: stringResource(R.string.youtube_title),
                    kicker = stringResource(R.string.youtube_kicker),
                    subtitle = state.accountName?.takeIf { it.isNotBlank() },
                    connected = state.connected,
                    menuOpen = menuOpen,
                    onMenuOpen = { menuOpen = true },
                    onMenuDismiss = { menuOpen = false },
                    onBack = {
                        if (state.openPlaylist != null) viewModel.closePlaylist() else onBack()
                    },
                    onRefresh = {
                        menuOpen = false
                        viewModel.refreshLibrary()
                    },
                    onSettings = {
                        menuOpen = false
                        onOpenSettings()
                    },
                    onOpenWeb = {
                        menuOpen = false
                        openYoutubeMusic(context)
                    },
                )

                if (state.openPlaylist == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteActionPill(
                            title = "LIBRARY",
                            icon = com.dubtonic.app.ui.icons.PlayerIcons.Queue,
                            onClick = { tab = YoutubeTab.Library },
                            gradientColors = if (tab == YoutubeTab.Library) {
                                listOf(YtRedTop, YtRedBottom)
                            } else {
                                null
                            },
                            shadowColor = if (tab == YoutubeTab.Library) YtShadow else Color.Transparent,
                            contentColor = when {
                                tab == YoutubeTab.Library -> Color.White
                                else -> ytInk()
                            },
                            dark = true,
                        )
                        MatteActionPill(
                            title = "SEARCH",
                            icon = Icons.Filled.Search,
                            onClick = { tab = YoutubeTab.Search },
                            gradientColors = if (tab == YoutubeTab.Search) {
                                listOf(YtRedTop, YtRedBottom)
                            } else {
                                null
                            },
                            shadowColor = if (tab == YoutubeTab.Search) YtShadow else Color.Transparent,
                            contentColor = if (tab == YoutubeTab.Search) Color.White else ytInk(),
                            dark = true,
                        )
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(24.dp)
                                .background(MatteTokens.hairline(true)),
                        )
                        MatteIconPill(
                            icon = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.youtube_reload),
                            onClick = viewModel::refreshLibrary,
                            size = 38.dp,
                            contentColor = ytInk(),
                            dark = true,
                        )
                    }
                }

                Box(Modifier.weight(1f)) {
                    if (state.openPlaylist != null) {
                        PlaylistBody(
                            playlist = state.openPlaylist!!,
                            tracks = state.playlistTracks,
                            loading = state.playlistLoading,
                            error = state.playlistError,
                            onPlayAll = viewModel::playAllPlaylist,
                            onPlay = viewModel::playPlaylistTrack,
                            favoriteIds = favoriteIds,
                            onFavorite = viewModel::toggleFavorite,
                            onPlayNext = viewModel::playNext,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = viewModel::requestAddToPlaylist,
                        )
                    } else {
                        when (tab) {
                            YoutubeTab.Library -> LibraryBody(
                                state = state,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onConnect = onOpenSettings,
                                onRetry = viewModel::refreshLibrary,
                            )
                            YoutubeTab.Search -> SearchBody(
                                state = state,
                                onQueryChange = viewModel::onQueryChange,
                                onSubmit = viewModel::submitSearch,
                                onClear = viewModel::clearSearch,
                                onPlay = viewModel::playSearchResult,
                                onPlayAll = viewModel::playAllSearchResults,
                                favoriteIds = favoriteIds,
                                onFavorite = viewModel::toggleFavorite,
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddToPlaylist = viewModel::requestAddToPlaylist,
                            )
                        }
                    }
                }
                playlistTrackId?.let { mediaId ->
                    AddToPlaylistSheet(
                        trackIds = listOf(mediaId),
                        onDismiss = viewModel::clearPlaylistRequest,
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(
    title: String,
    kicker: String,
    subtitle: String?,
    connected: Boolean,
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    onOpenWeb: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MatteIconPill(
            icon = Icons.Filled.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            onClick = onBack,
            size = 44.dp,
            contentColor = ytInk(),
            dark = true,
        )
        Spacer(Modifier.width(10.dp))
        YtMusicMark(size = 30.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MatteHeaderPill(text = kicker, dark = true)
                MatteHeaderPill(
                    text = if (connected) "CONNECTED" else "SIGNED OUT",
                    dark = true,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = ytMuted(),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                color = ytInk(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            MatteIconPill(
                icon = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.youtube_more),
                onClick = onMenuOpen,
                size = 44.dp,
                contentColor = ytInk(),
                dark = true,
            )
            androidx.compose.material3.DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = onMenuDismiss,
                containerColor = ytTile(),
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.youtube_reload)) },
                    onClick = onRefresh,
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings_youtube)) },
                    onClick = onSettings,
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.youtube_open_browser)) },
                    onClick = onOpenWeb,
                )
            }
        }
    }
}

@Composable
private fun LibraryBody(
    state: YoutubeUiState,
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
) {
    when {
        !state.connected -> ConnectCard(onConnect = onConnect)
        state.libraryLoading && state.library.isEmpty() -> LoadingPanel()
        state.libraryError != null && state.library.isEmpty() -> ErrorCard(
            message = state.libraryError,
            onRetry = onRetry,
        )
        state.library.isEmpty() -> EmptyCard(
            title = stringResource(R.string.youtube_library_empty_title),
            body = stringResource(R.string.youtube_library_empty_body),
        )
        else -> LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item("library-header") {
                SectionHeading(
                    title = stringResource(R.string.youtube_library_section),
                    count = state.library.size,
                )
            }
            items(items = state.library, key = { it.browseId }) { playlist ->
                PlaylistRow(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
            }
        }
    }
}

@Composable
private fun PlaylistRow(playlist: YoutubePlaylist, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val transparency = LocalPillTransparency.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mattePress(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(
                ytGlass().copy(alpha = 0.05f)
                    .copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.05f))
                    .pillOpacity(transparency),
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(ytTile()),
            contentAlignment = Alignment.Center,
        ) {
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                YtMusicMark(size = 24.dp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                color = ytInk(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = playlist.subtitle,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (playlist.itemCount != null) {
            MatteHeaderPill(text = "${playlist.itemCount} SONGS", dark = true)
        }
    }
}

@Composable
private fun PlaylistBody(
    playlist: YoutubePlaylist,
    tracks: List<YoutubeTrack>,
    loading: Boolean,
    error: String?,
    onPlayAll: () -> Unit,
    onPlay: (YoutubeTrack) -> Unit,
    favoriteIds: Set<String>,
    onFavorite: (YoutubeTrack) -> Unit,
    onPlayNext: (YoutubeTrack) -> Unit,
    onAddToQueue: (YoutubeTrack) -> Unit,
    onAddToPlaylist: (YoutubeTrack) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    color = ytInk(),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = playlist.subtitle,
                        color = ytMuted(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            MatteActionPill(
                title = "PLAY ALL",
                icon = Icons.Filled.PlayArrow,
                onClick = onPlayAll,
                enabled = tracks.isNotEmpty() && !loading,
                gradientColors = listOf(YtRedTop, YtRedBottom),
                shadowColor = YtShadow,
                contentColor = Color.White,
                dark = true,
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            loading -> LoadingPanel()
            error != null && tracks.isEmpty() -> ErrorCard(message = error, onRetry = onPlayAll)
            tracks.isEmpty() -> EmptyCard(
                title = stringResource(R.string.youtube_playlist_empty_title),
                body = stringResource(R.string.youtube_playlist_empty_body),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items = tracks, key = { it.videoId }) { track ->
                    TrackRow(
                        index = tracks.indexOf(track) + 1,
                        track = track,
                        favorite = track.mediaId in favoriteIds,
                        onFavorite = { onFavorite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onClick = { onPlay(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchBody(
    state: YoutubeUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onPlay: (YoutubeTrack) -> Unit,
    onPlayAll: () -> Unit,
    favoriteIds: Set<String>,
    onFavorite: (YoutubeTrack) -> Unit,
    onPlayNext: (YoutubeTrack) -> Unit,
    onAddToQueue: (YoutubeTrack) -> Unit,
    onAddToPlaylist: (YoutubeTrack) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        SearchField(
            value = state.query,
            onValueChange = onQueryChange,
            onSubmit = onSubmit,
            onClear = onClear,
        )
        Spacer(Modifier.height(8.dp))
        if (state.searching) {
            LoadingPanel()
        } else if (state.searchResults.isEmpty()) {
            EmptyCard(
                title = stringResource(R.string.youtube_search_empty_title),
                body = stringResource(R.string.youtube_search_empty_body),
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionHeading(
                    title = stringResource(R.string.youtube_search_section),
                    count = state.searchResults.size,
                    modifier = Modifier.weight(1f),
                )
                MatteActionPill(
                    title = "PLAY ALL",
                    icon = Icons.Filled.PlayArrow,
                    onClick = onPlayAll,
                    gradientColors = listOf(YtRedTop, YtRedBottom),
                    shadowColor = YtShadow,
                    contentColor = Color.White,
                    dark = true,
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items = state.searchResults, key = { it.videoId }) { track ->
                    TrackRow(
                        index = null,
                        track = track,
                        favorite = track.mediaId in favoriteIds,
                        onFavorite = { onFavorite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onClick = { onPlay(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    index: Int?,
    track: YoutubeTrack,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val transparency = LocalPillTransparency.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mattePress(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(
                ytGlass().copy(alpha = 0.05f)
                    .copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.05f))
                    .pillOpacity(transparency),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                text = index.toString().padStart(2, '0'),
                color = ytMuted(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.width(26.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(ytTile()),
        ) {
            if (!track.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = ytInk(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                track.artist.takeIf { it.isNotBlank() },
                track.album.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (track.durationMs > 0L) {
            Text(
                text = formatDuration(track.durationMs),
                color = ytMuted(),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Song options",
                    tint = ytMuted(),
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = ytGlass(),
            ) {
                DropdownMenuItem(
                    text = { Text(if (favorite) "Remove favourite" else "Add to favourites") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = null,
                            tint = if (favorite) Color(0xFFFFC107) else ytInk(),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onFavorite()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Play next") },
                    leadingIcon = { Icon(PlayerIcons.SkipNext, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to queue") },
                    leadingIcon = { Icon(PlayerIcons.Queue, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onAddToQueue()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to playlist") },
                    leadingIcon = { Icon(PlayerIcons.PlaylistAdd, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onAddToPlaylist()
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .pillBlur()
            .background(
                ytGlass().copy(alpha = 0.07f)
                    .copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.07f))
                    .pillOpacity(LocalPillTransparency.current),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { focusRequester.requestFocus() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = ytMuted(),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = stringResource(R.string.youtube_search_placeholder),
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = ytInk()),
                cursorBrush = SolidColor(YtRedBottom),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.search_clear),
                tint = ytMuted(),
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear),
            )
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            color = ytInk(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        MatteHeaderPill(text = count.toString(), dark = true)
    }
}

@Composable
private fun ConnectCard(onConnect: () -> Unit) {
    Box(Modifier.padding(14.dp)) {
        MatteFrostedCard(modifier = Modifier.fillMaxWidth(), dark = true) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YtMusicMark(size = 26.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.youtube_connect_title),
                        color = ytInk(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.youtube_connect_body),
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(14.dp))
                MatteActionPill(
                    title = stringResource(R.string.youtube_connect_action),
                    icon = Icons.Filled.PlayArrow,
                    onClick = onConnect,
                    gradientColors = listOf(YtRedTop, YtRedBottom),
                    shadowColor = YtShadow,
                    contentColor = Color.White,
                    dark = true,
                )
            }
        }
    }
}

@Composable
private fun LoadingPanel() {
    Box(Modifier.fillMaxWidth().padding(vertical = 30.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            color = YtRedBottom,
            strokeWidth = 2.dp,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        MatteFrostedCard(modifier = Modifier.fillMaxWidth(), dark = true) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.youtube_error_title),
                    color = ytInk(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                MatteActionPill(
                    title = stringResource(R.string.youtube_retry),
                    onClick = onRetry,
                    contentColor = ytInk(),
                    dark = true,
                )
            }
        }
    }
}

@Composable
private fun EmptyCard(title: String, body: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        MatteFrostedCard(modifier = Modifier.fillMaxWidth(), dark = true) {
            Column(Modifier.padding(18.dp)) {
                Text(
                    text = title,
                    color = ytInk(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun formatDuration(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val minutes = total / 60
    val seconds = total % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun openYoutubeMusic(context: android.content.Context) {
    val intent = android.content.Intent(
        android.content.Intent.ACTION_VIEW,
        android.net.Uri.parse("https://music.youtube.com/"),
    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
