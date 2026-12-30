package com.dubtonic.app.feature.youtube

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowRight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import com.dubtonic.app.feature.search.SearchHistoryStrip
import com.dubtonic.app.feature.search.SearchHistoryViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.data.remote.youtube.YoutubeMood
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
import com.dubtonic.app.data.remote.youtube.YoutubeShelf
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.feature.hints.hintAnchor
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

private enum class YoutubeTab { Home, Library, Search, Explore }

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

    var tab by rememberSaveable { mutableStateOf(YoutubeTab.Home) }
    var menuOpen by remember { mutableStateOf(false) }
    var showYoutubeCookies by remember { mutableStateOf(false) }
    var showYoutubeSignIn by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var watchedVideo by remember { mutableStateOf<YoutubeTrack?>(null) }

    val refreshAll = {
        viewModel.refreshLibrary(force = true)
        viewModel.refreshHome(force = true)
        viewModel.refreshExplore(force = true)
    }
    val togglePinned: (YoutubePlaylist) -> Unit = { playlist ->
        if (!viewModel.togglePinnedPlaylist(playlist.browseId)) {
            android.widget.Toast.makeText(
                context,
                context.getString(R.string.youtube_pin_limit),
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    BackHandler(enabled = state.openMood != null && state.openPlaylist == null) {
        viewModel.closeMood()
    }
    BackHandler(enabled = state.openPlaylist != null) { viewModel.closePlaylist() }
    BackHandler(enabled = state.openPlaylist == null && state.openMood == null) { onBack() }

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
                    onOpenEqualizer = { showEqualizer = true },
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
                    title = state.openPlaylist?.title
                        ?: state.openMood?.title
                        ?: stringResource(R.string.youtube_title),
                    kicker = stringResource(R.string.youtube_kicker),
                    subtitle = state.accountName?.takeIf { it.isNotBlank() },
                    connected = state.connected,
                    menuOpen = menuOpen,
                    onMenuOpen = { menuOpen = true },
                    onMenuDismiss = { menuOpen = false },
                    onBack = {
                        when {
                            state.openPlaylist != null -> viewModel.closePlaylist()
                            state.openMood != null -> viewModel.closeMood()
                            else -> onBack()
                        }
                    },
                    onRefresh = {
                        menuOpen = false
                        refreshAll()
                    },
                    onSettings = {
                        menuOpen = false
                        onOpenSettings()
                    },
                    onOpenWeb = {
                        menuOpen = false
                        openYoutubeMusic(context)
                    },
                    onSignIn = if (state.connected) null else {
                        {
                            menuOpen = false
                            showYoutubeSignIn = true
                        }
                    },
                )

                if (state.openPlaylist == null && state.openMood == null) {
                    YoutubeTabBar(
                        selected = tab,
                        accountName = state.accountName,
                        accountAvatar = state.accountAvatar,
                        connected = state.connected,
                        onSelect = { tab = it },
                        onProfileClick = {
                            if (state.connected) menuOpen = true else showYoutubeSignIn = true
                        },
                    )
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
                            onWatch = { watchedVideo = it },
                            playingTrackId = playback.trackId,
                        )
                    } else if (state.openMood != null) {
                        MoodBody(
                            mood = state.openMood!!,
                            playlists = state.moodPlaylists,
                            loading = state.moodLoading,
                            error = state.moodError,
                            pinnedIds = state.pinnedIds,
                            onOpenPlaylist = viewModel::openPlaylist,
                            onTogglePin = togglePinned,
                            onRetry = { viewModel.openMood(state.openMood!!, force = true) },
                        )
                    } else {
                        when (tab) {
                            YoutubeTab.Home -> HomeBody(
                                state = state,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onOpenSearch = { tab = YoutubeTab.Search },
                                onOpenLibrary = { tab = YoutubeTab.Library },
                                onConnect = { showYoutubeSignIn = true },
                                onRetry = refreshAll,
                                onRefresh = refreshAll,
                                onPlayRecent = viewModel::playRecentTrack,
                                onPlayRecentAll = viewModel::playRecentAll,
                                onPlayFavorite = viewModel::playFavoriteTrack,
                                onPlayFavoritesAll = viewModel::playFavoritesAll,
                                onPlayHomeTrack = viewModel::playHomeTrack,
                            )
                            YoutubeTab.Library -> LibraryBody(
                                state = state,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onTogglePin = togglePinned,
                                onConnect = { showYoutubeSignIn = true },
                                onRetry = viewModel::refreshLibrary,
                                onOpenSearch = { tab = YoutubeTab.Search },
                                onRefresh = { viewModel.refreshLibrary(force = true) },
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
                                onWatch = { watchedVideo = it },
                            )
                            YoutubeTab.Explore -> ExploreBody(
                                state = state,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onOpenMood = viewModel::openMood,
                                onPlayTrack = viewModel::playExploreTrack,
                                onPlayShelf = viewModel::playExploreShelf,
                                onRefresh = { viewModel.refreshExplore(force = true) },
                                onConnect = { showYoutubeSignIn = true },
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

                if (showYoutubeCookies) {
                    YoutubeCookiesDialog(
                        onDismiss = {
                            showYoutubeCookies = false
                            viewModel.dismissNotice()
                        },
                        onSave = { raw ->
                            showYoutubeCookies = false
                            viewModel.importYoutubeCookies(raw)
                        },
                    )
                }
            }
        }

        if (showYoutubeSignIn) {
            YoutubeSignInScreen(
                onDismiss = { showYoutubeSignIn = false },
                onSignedIn = { raw ->
                    showYoutubeSignIn = false
                    viewModel.importYoutubeCookies(raw)
                },
                onPasteInstead = {
                    showYoutubeSignIn = false
                    showYoutubeCookies = true
                },
            )
        }

        if (showEqualizer) {
            com.dubtonic.app.feature.player.EqualizerHost(
                viewModel = playerViewModel,
                onDismiss = { showEqualizer = false },
            )
        }
        watchedVideo?.let { video ->
            YoutubeVideoPlayerSheet(
                videoId = video.videoId,
                title = video.title,
                onDismiss = { watchedVideo = null },
            )
        }
    }
}

@Composable
private fun YoutubeTabBar(
    selected: YoutubeTab,
    accountName: String?,
    accountAvatar: String?,
    connected: Boolean,
    onSelect: (YoutubeTab) -> Unit,
    onProfileClick: () -> Unit,
) {
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val railShape = RoundedCornerShape(50)
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(railShape)
                .background(
                    ytGlass().copy(alpha = 0.06f)
                        .pillOpacity(LocalPillTransparency.current),
                )
                .border(1.dp, MatteTokens.hairline(chrome.dark), railShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                Triple(YoutubeTab.Home, "HOME", Icons.Filled.Home),
                Triple(YoutubeTab.Library, "LIBRARY", com.dubtonic.app.ui.icons.PlayerIcons.Queue),
                Triple(YoutubeTab.Search, "SEARCH", Icons.Filled.Search),
                Triple(YoutubeTab.Explore, "NEW", com.dubtonic.app.ui.icons.PlayerIcons.Sparkle),
            ).forEach { (target, label, icon) ->
                val active = selected == target
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(CircleShape)
                        .then(
                            if (active) {
                                Modifier.background(
                                    Brush.verticalGradient(listOf(YtRedTop, YtRedBottom)),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(target) }
                        .semantics {
                            contentDescription = when (target) {
                                YoutubeTab.Home -> "YouTube Music home tab"
                                YoutubeTab.Library -> "YouTube Music library tab"
                                YoutubeTab.Search -> "YouTube Music search tab"
                                YoutubeTab.Explore -> "YouTube Music new music tab"
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) Color.White else ytMuted(),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = label,
                        color = if (active) Color.White else ytInk(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
        ProfileAvatar(
            name = accountName,
            avatarUrl = accountAvatar,
            connected = connected,
            onClick = onProfileClick,
        )
    }
}

@Composable
private fun ProfileAvatar(
    name: String?,
    avatarUrl: String?,
    connected: Boolean,
    onClick: () -> Unit,
) {
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    val shape = CircleShape
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(shape)
            .background(ytTile())
            .border(
                width = 1.5.dp,
                color = if (connected) YtRedBottom else MatteTokens.hairline(chrome.dark),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = when {
                    !connected -> "Sign in to YouTube Music"
                    !name.isNullOrBlank() -> "YouTube Music profile: $name"
                    else -> "YouTube Music profile"
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            connected && !avatarUrl.isNullOrBlank() -> AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            connected && !name.isNullOrBlank() -> Text(
                text = name.trim().take(1).uppercase(),
                color = ytInk(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            else -> YtMusicMark(size = 26.dp)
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
    onSignIn: (() -> Unit)? = null,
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
                modifier = Modifier.hintAnchor("youtube.menu"),
                size = 44.dp,
                contentColor = ytInk(),
                dark = true,
            )
            androidx.compose.material3.DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = onMenuDismiss,
                containerColor = ytTile(),
            ) {
                val itemColors = androidx.compose.material3.MenuDefaults.itemColors(
                    textColor = ytInk(),
                    leadingIconColor = ytInk(),
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.youtube_reload), color = ytInk()) },
                    colors = itemColors,
                    onClick = onRefresh,
                )
                if (onSignIn != null) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Sign in to YouTube Music", color = ytInk()) },
                        colors = itemColors,
                        onClick = onSignIn,
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.settings_youtube), color = ytInk())
                    },
                    colors = itemColors,
                    onClick = onSettings,
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.youtube_open_browser), color = ytInk())
                    },
                    colors = itemColors,
                    onClick = onOpenWeb,
                )
            }
        }
    }
}

@Composable
private fun HomeBody(
    state: YoutubeUiState,
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onPlayRecent: (YoutubeTrack) -> Unit,
    onPlayRecentAll: () -> Unit,
    onPlayFavorite: (YoutubeTrack) -> Unit,
    onPlayFavoritesAll: () -> Unit,
    onPlayHomeTrack: (YoutubeTrack) -> Unit,
) {
    val orderedLibrary = remember(state.library, state.pinnedIds) {
        if (state.pinnedIds.isEmpty()) {
            state.library
        } else {
            val byId = state.library.associateBy { it.browseId }
            val pinned = state.pinnedIds.mapNotNull(byId::get)
            val pinnedIds = pinned.map { it.browseId }.toSet()
            pinned + state.library.filterNot { it.browseId in pinnedIds }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item("home-hero") {
            HomeHero(
                accountName = state.accountName,
                connected = state.connected,
                playlistCount = orderedLibrary.size,
                recentCount = state.recentTracks.size,
                onOpenSearch = onOpenSearch,
                onOpenLibrary = onOpenLibrary,
                onRefresh = onRefresh,
                onResume = if (state.recentTracks.isNotEmpty()) onPlayRecentAll else null,
            )
        }
        if (!state.connected) {
            item("home-connect") {
                ConnectCard(onConnect = onConnect)
            }
        }
        if (state.recentTracks.isNotEmpty()) {
            item("home-recent") {
                HomeTrackShelf(
                    title = "JUMP BACK IN",
                    subtitle = "Recently played on YouTube Music",
                    tracks = state.recentTracks,
                    onPlay = onPlayRecent,
                    onPlayAll = onPlayRecentAll,
                )
            }
        }
        when {
            state.connected && state.libraryLoading && orderedLibrary.isEmpty() -> {
                item("home-library-loading") { LoadingPanel() }
            }
            state.connected && state.libraryError != null && orderedLibrary.isEmpty() -> {
                item("home-library-error") {
                    ErrorCard(message = state.libraryError, onRetry = onRetry)
                }
            }
            state.connected && orderedLibrary.isEmpty() -> {
                item("home-empty") {
                    EmptyCard(
                        title = "Your YouTube Music library is empty",
                        body = "Playlists you save or create in YouTube Music show up here. Search or explore to start listening now.",
                    )
                }
            }
            orderedLibrary.isNotEmpty() -> {
                item("home-library") {
                    HomePlaylistShelf(
                        title = "YOUR PLAYLISTS",
                        subtitle = "Picked from your YouTube Music library",
                        playlists = orderedLibrary,
                        pinnedIds = state.pinnedIds.toSet(),
                        onOpenPlaylist = onOpenPlaylist,
                        onSeeAll = onOpenLibrary,
                    )
                }
            }
        }
        if (state.homeShelves.isNotEmpty()) {
            items(
                items = state.homeShelves,
                key = { "home-shelf-${it.title}" },
            ) { shelf ->
                when {
                    shelf.playlists.isNotEmpty() -> HomePlaylistShelf(
                        title = shelf.title.uppercase(),
                        subtitle = "From YouTube Music",
                        playlists = shelf.playlists,
                        onOpenPlaylist = onOpenPlaylist,
                    )
                    shelf.tracks.isNotEmpty() -> HomeTrackShelf(
                        title = shelf.title.uppercase(),
                        subtitle = "From YouTube Music",
                        tracks = shelf.tracks,
                        onPlay = onPlayHomeTrack,
                        onPlayAll = { onPlayHomeTrack(shelf.tracks.first()) },
                    )
                }
            }
        } else if (state.homeLoading) {
            item("home-loading") { LoadingPanel() }
        } else if (state.homeError != null) {
            item("home-home-error") {
                ErrorCard(message = state.homeError, onRetry = onRetry)
            }
        }
        if (state.favoriteTracks.isNotEmpty()) {
            item("home-favorites") {
                HomeTrackShelf(
                    title = "LIKED SONGS",
                    subtitle = "Songs you hearted from YouTube Music",
                    tracks = state.favoriteTracks,
                    onPlay = onPlayFavorite,
                    onPlayAll = onPlayFavoritesAll,
                )
            }
        }
        item("home-footer") {
            Text(
                text = if (state.connected) {
                    "Signed in as ${state.accountName ?: "YouTube Music"} · ad-free InnerTube audio"
                } else {
                    "Sign in to personalise your home and library, or explore public new music any time."
                },
                color = ytMuted(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun HomeHero(
    accountName: String?,
    connected: Boolean,
    playlistCount: Int,
    recentCount: Int,
    onOpenSearch: () -> Unit,
    onOpenLibrary: () -> Unit,
    onRefresh: () -> Unit,
    onResume: (() -> Unit)?,
) {
    val shape = RoundedCornerShape(28.dp)
    val greeting = remember {
        val hour = java.time.LocalTime.now().hour
        when {
            hour < 12 -> "Good morning"
            hour < 18 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFE12D2D), Color(0xFF8E1414)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                YtMusicMark(size = 28.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = greeting,
                    color = Color.White.copy(alpha = 0.74f),
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = if (connected) {
                        accountName?.takeIf { it.isNotBlank() } ?: "YouTube Music"
                    } else {
                        "YouTube Music"
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MatteIconPill(
                icon = Icons.Filled.Refresh,
                contentDescription = "Refresh YouTube Music",
                onClick = onRefresh,
                size = 42.dp,
                contentColor = Color.White,
                dark = true,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
                .clickable(onClick = onOpenSearch)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Search songs, albums, artists",
                color = Color.White.copy(alpha = 0.88f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (connected) "LIBRARY" else "PUBLIC",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onOpenLibrary)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = PlayerIcons.Queue,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "LIBRARY · $playlistCount",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            if (onResume != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onResume)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFFB91C1C),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "RESUME",
                        color = Color(0xFFB91C1C),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            text = "Your library, playlists and ad-free audio in one place" +
                if (recentCount > 0) " · $recentCount recent" else "",
            color = Color.White.copy(alpha = 0.68f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun HomeTrackShelf(
    title: String,
    subtitle: String,
    tracks: List<YoutubeTrack>,
    onPlay: (YoutubeTrack) -> Unit,
    onPlayAll: () -> Unit,
) {
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = ytInk(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = subtitle,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MatteHeaderPill(text = "${tracks.size} SONGS", dark = true)
            Spacer(Modifier.width(6.dp))
            MatteIconPill(
                icon = Icons.Filled.PlayArrow,
                contentDescription = "Play $title",
                onClick = onPlayAll,
                size = 36.dp,
                iconSize = 18.dp,
                contentColor = chrome.ink,
                dark = true,
            )
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = tracks, key = { it.videoId }) { track ->
                HomeTrackCard(track = track, onClick = { onPlay(track) })
            }
        }
    }
}

@Composable
private fun HomeTrackCard(
    track: YoutubeTrack,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(128.dp)
            .mattePress(interaction, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(ytTile()),
        ) {
            if (!track.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    YtMusicMark(size = 34.dp)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(YtRedBottom.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = track.title,
            color = ytInk(),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            color = ytMuted(),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HomePlaylistShelf(
    title: String,
    subtitle: String,
    playlists: List<YoutubePlaylist>,
    pinnedIds: Set<String> = emptySet(),
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onSeeAll: (() -> Unit)? = null,
) {
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = ytInk(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = subtitle,
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onSeeAll != null) {
                MatteIconPill(
                    icon = Icons.Filled.KeyboardArrowRight,
                    contentDescription = "Open YouTube Music library",
                    onClick = onSeeAll,
                    size = 36.dp,
                    iconSize = 20.dp,
                    contentColor = chrome.ink,
                    dark = true,
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items = playlists, key = { it.browseId }) { playlist ->
                HomePlaylistCard(
                    playlist = playlist,
                    pinned = playlist.browseId in pinnedIds,
                    onClick = { onOpenPlaylist(playlist) },
                )
            }
        }
    }
}

@Composable
private fun ExploreBody(
    state: YoutubeUiState,
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onOpenMood: (YoutubeMood) -> Unit,
    onPlayTrack: (YoutubeTrack) -> Unit,
    onPlayShelf: (YoutubeShelf) -> Unit,
    onRefresh: () -> Unit,
    onConnect: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item("explore-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFE12D2D), Color(0xFF8E1414)),
                        ),
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "FIND NEW MUSIC",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    Text(
                        text = "New releases, trending songs, charts and moods picked by YouTube Music.",
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.width(8.dp))
                MatteIconPill(
                    icon = Icons.Filled.Refresh,
                    contentDescription = "Refresh new music",
                    onClick = onRefresh,
                    size = 42.dp,
                    contentColor = Color.White,
                    dark = true,
                )
            }
        }
        if (state.exploreMoods.isNotEmpty()) {
            item("explore-moods") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MOODS & GENRES",
                        color = ytInk(),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = state.exploreMoods,
                            key = { "${it.title}-${it.params}" },
                        ) { mood ->
                            MoodChip(mood = mood, onClick = { onOpenMood(mood) })
                        }
                    }
                }
            }
        }
        when {
            state.exploreLoading && state.exploreShelves.isEmpty() -> {
                item("explore-loading") { LoadingPanel() }
            }
            state.exploreError != null && state.exploreShelves.isEmpty() -> {
                item("explore-error") {
                    ErrorCard(message = state.exploreError, onRetry = onRefresh)
                }
            }
            state.exploreShelves.isEmpty() -> {
                item("explore-empty") {
                    EmptyCard(
                        title = "Nothing to explore yet",
                        body = "Pull the refresh button to load new releases and trending music from YouTube Music.",
                    )
                }
            }
            else -> {
                items(
                    items = state.exploreShelves,
                    key = { "explore-${it.title}" },
                ) { shelf ->
                    when {
                        shelf.playlists.isNotEmpty() -> HomePlaylistShelf(
                            title = shelf.title.uppercase(),
                            subtitle = "New on YouTube Music",
                            playlists = shelf.playlists,
                            onOpenPlaylist = onOpenPlaylist,
                        )
                        shelf.tracks.isNotEmpty() -> HomeTrackShelf(
                            title = shelf.title.uppercase(),
                            subtitle = "Trending on YouTube Music",
                            tracks = shelf.tracks,
                            onPlay = onPlayTrack,
                            onPlayAll = { onPlayShelf(shelf) },
                        )
                    }
                }
            }
        }
        if (!state.connected) {
            item("explore-connect") {
                ConnectCard(onConnect = onConnect)
            }
        }
    }
}

@Composable
private fun MoodChip(
    mood: YoutubeMood,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                ytGlass().copy(alpha = 0.07f)
                    .pillOpacity(LocalPillTransparency.current),
            )
            .border(1.dp, MatteTokens.hairline(com.dubtonic.app.ui.chrome.LocalChrome.current.dark), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(YtRedBottom),
        )
        Text(
            text = mood.title,
            color = ytInk(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun MoodBody(
    mood: YoutubeMood,
    playlists: List<YoutubePlaylist>,
    loading: Boolean,
    error: String?,
    pinnedIds: List<String>,
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onTogglePin: (YoutubePlaylist) -> Unit,
    onRetry: () -> Unit,
) {
    when {
        loading && playlists.isEmpty() -> LoadingPanel()
        error != null && playlists.isEmpty() -> ErrorCard(message = error, onRetry = onRetry)
        playlists.isEmpty() -> EmptyCard(
            title = "No playlists in ${mood.title}",
            body = "Try another mood or refresh this category.",
        )
        else -> LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("mood-header") {
                Text(
                    text = "${playlists.size} playlists in ${mood.title}",
                    color = ytMuted(),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            items(items = playlists, key = { it.browseId }) { playlist ->
                PlaylistRow(
                    playlist = playlist,
                    pinned = playlist.browseId in pinnedIds,
                    onClick = { onOpenPlaylist(playlist) },
                    onTogglePin = { onTogglePin(playlist) },
                )
            }
        }
    }
}

@Composable
private fun HomePlaylistCard(
    playlist: YoutubePlaylist,
    pinned: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(140.dp)
            .mattePress(interaction, pressedScale = 0.96f)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(ytTile()),
        ) {
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    YtMusicMark(size = 34.dp)
                }
            }
            if (pinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(YtRedBottom)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "PINNED",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = playlist.title,
            color = ytInk(),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = buildString {
                if (playlist.itemCount != null) append("${playlist.itemCount} songs")
                if (playlist.subtitle.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(playlist.subtitle)
                }
            },
            color = ytMuted(),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LibraryBody(
    state: YoutubeUiState,
    onOpenPlaylist: (YoutubePlaylist) -> Unit,
    onTogglePin: (YoutubePlaylist) -> Unit,
    onConnect: () -> Unit,
    onRetry: () -> Unit,
    onOpenSearch: () -> Unit = {},
    onRefresh: () -> Unit = {},
) {
    val ordered = remember(state.library, state.pinnedIds) {
        if (state.pinnedIds.isEmpty()) {
            state.library
        } else {
            val byId = state.library.associateBy { it.browseId }
            val pinned = state.pinnedIds.mapNotNull(byId::get)
            val pinnedIds = pinned.map { it.browseId }.toSet()
            pinned + state.library.filterNot { it.browseId in pinnedIds }
        }
    }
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item("library-hero") {
                YoutubeLibraryHero(
                    accountName = state.accountName,
                    playlistCount = ordered.size,
                    pinnedCount = state.pinnedIds.count { id -> ordered.any { it.browseId == id } },
                    onOpenSearch = onOpenSearch,
                    onRefresh = onRefresh,
                )
            }
            item("library-header") {
                SectionHeading(
                    title = stringResource(R.string.youtube_library_section),
                    count = ordered.size,
                )
            }
            items(items = ordered, key = { it.browseId }) { playlist ->
                PlaylistRow(
                    playlist = playlist,
                    pinned = playlist.browseId in state.pinnedIds,
                    onClick = { onOpenPlaylist(playlist) },
                    onTogglePin = { onTogglePin(playlist) },
                )
            }
        }
    }
}

@Composable
private fun YoutubeLibraryHero(
    accountName: String?,
    playlistCount: Int,
    pinnedCount: Int,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFFE12D2D).copy(alpha = 0.20f),
                        Color(0xFFD62828).copy(alpha = 0.06f),
                    ),
                ),
            )
            .border(1.dp, MatteTokens.hairline(chrome.dark), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                YtMusicMark(size = 34.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "YouTube Music",
                    color = ytInk(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = accountName?.takeIf { it.isNotBlank() } ?: "Signed in library",
                    color = ytMuted(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MatteHeaderPill(text = "$playlistCount LISTS", dark = true)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MatteActionPill(
                title = "SEARCH YOUTUBE",
                icon = Icons.Filled.Search,
                onClick = onOpenSearch,
                modifier = Modifier.weight(1f),
                gradientColors = listOf(YtRedTop, YtRedBottom),
                shadowColor = YtShadow,
                contentColor = Color.White,
                dark = true,
            )
            MatteIconPill(
                icon = Icons.Filled.Refresh,
                contentDescription = "Refresh YouTube library",
                onClick = onRefresh,
                size = 44.dp,
                contentColor = ytInk(),
                dark = true,
            )
        }
        if (pinnedCount > 0) {
            Text(
                text = "$pinnedCount pinned to the top",
                color = ytMuted(),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: YoutubePlaylist,
    pinned: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    val transparency = LocalPillTransparency.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mattePress(interaction, pressedScale = 0.98f)
            .clip(shape)
            .background(
                ytGlass().copy(alpha = if (pinned) 0.10f else 0.06f)
                    .copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(if (pinned) 0.10f else 0.06f))
                    .pillOpacity(transparency),
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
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
                YtMusicMark(size = 26.dp)
            }
            if (pinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(YtRedBottom),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = PlayerIcons.Pin,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                color = ytInk(),
                style = MaterialTheme.typography.titleSmall,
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
            Spacer(Modifier.width(6.dp))
        }
        MatteIconPill(
            icon = PlayerIcons.Pin,
            contentDescription = stringResource(
                if (pinned) R.string.youtube_unpin_playlist else R.string.youtube_pin_playlist,
            ),
            onClick = onTogglePin,
            size = 38.dp,
            iconSize = 18.dp,
            contentColor = if (pinned) YtRedBottom else ytMuted(),
            dark = true,
        )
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
    onWatch: (YoutubeTrack) -> Unit = {},
    playingTrackId: String = "",
) {
    val chrome = com.dubtonic.app.ui.chrome.LocalChrome.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val playingIndex = tracks.indexOfFirst { track ->
        track.videoId == playingTrackId || track.mediaId == playingTrackId
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 6.dp)) {
        val headerShape = RoundedCornerShape(24.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(headerShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFE12D2D).copy(alpha = 0.20f),
                            Color(0xFFD62828).copy(alpha = 0.05f),
                        ),
                    ),
                )
                .border(1.dp, MatteTokens.hairline(chrome.dark), headerShape)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp))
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
                    YtMusicMark(size = 30.dp)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = playlist.title,
                    color = ytInk(),
                    style = MaterialTheme.typography.titleLarge,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (playlist.itemCount != null) {
                        MatteHeaderPill(text = "${playlist.itemCount} SONGS", dark = true)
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
                    com.dubtonic.app.feature.library.ScrollToPlayingButton(
                        enabled = playingIndex >= 0,
                        onClick = {
                            if (playingIndex >= 0) {
                                scope.launch {
                                    listState.animateScrollToItem(playingIndex.coerceAtLeast(0))
                                }
                            }
                        },
                    )
                }
            }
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
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(tracks, key = { _, track -> track.videoId }) { index, track ->
                    TrackRow(
                        index = index + 1,
                        track = track,
                        favorite = track.mediaId in favoriteIds,
                        onFavorite = { onFavorite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onWatch = { onWatch(track) },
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
    onWatch: (YoutubeTrack) -> Unit = {},
) {
    val historyVm: SearchHistoryViewModel = hiltViewModel()
    val searchHistory by historyVm.history.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        SearchField(
            value = state.query,
            onValueChange = onQueryChange,
            onSubmit = {
                onSubmit()
                historyVm.remember(state.query)
            },
            onClear = onClear,
        )
        if (state.query.isBlank()) {
            SearchHistoryStrip(
                history = searchHistory,
                onPick = { term ->
                    onQueryChange(term)
                    onSubmit()
                    historyVm.remember(term)
                },
                onClear = historyVm::clear,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        LaunchedEffect(state.query) {
            val q = state.query.trim()
            if (q.length >= 2) {
                delay(1400)
                historyVm.remember(q)
            }
        }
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
                        onWatch = { onWatch(track) },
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
    onWatch: () -> Unit = {},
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
                ytGlass().copy(alpha = 0.06f)
                    .copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.06f))
                    .pillOpacity(transparency),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                .size(52.dp)
                .clip(RoundedCornerShape(15.dp))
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
        IconButton(
            onClick = onFavorite,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (favorite) "Remove favourite" else "Add to favourites",
                tint = if (favorite) Color(0xFFFF6B6B) else ytMuted().copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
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
                containerColor = ytTile(),
            ) {
                val itemColors = androidx.compose.material3.MenuDefaults.itemColors(
                    textColor = ytInk(),
                    leadingIconColor = ytInk(),
                )
                DropdownMenuItem(
                    text = { Text(if (favorite) "Remove favourite" else "Add to favourites") },
                    colors = itemColors,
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
                    text = { Text("Watch in YouTube player") },
                    colors = itemColors,
                    leadingIcon = { Icon(Icons.Filled.PlayArrow, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onWatch()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Play next") },
                    colors = itemColors,
                    leadingIcon = { Icon(PlayerIcons.SkipNext, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to queue") },
                    colors = itemColors,
                    leadingIcon = { Icon(PlayerIcons.Queue, null, tint = ytInk()) },
                    onClick = {
                        menuOpen = false
                        onAddToQueue()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to playlist") },
                    colors = itemColors,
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
