package com.dubtonic.app.feature.library

import androidx.activity.compose.BackHandler

import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.input.ImeAction
import com.dubtonic.app.feature.search.SearchHistoryStrip
import com.dubtonic.app.feature.search.SearchHistoryViewModel
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.ui.motion.motionBlurScroll
import com.dubtonic.app.ui.motion.trackScrollActivity
import coil3.compose.AsyncImage
import com.dubtonic.app.feature.player.AudioQuality
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.feature.player.MiniPlayer
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.feature.player.QueueSheet
import com.dubtonic.app.feature.player.ArtworkBackdrop
import com.dubtonic.app.feature.metadata.MetadataEditorSheet
import com.dubtonic.app.feature.player.isHiResPlayback
import com.dubtonic.app.feature.player.audioQuality
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.chromeFieldColors
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.SpringSpecs
import com.dubtonic.app.ui.theme.pillInkOn
import com.dubtonic.app.ui.theme.pillTint

internal val Ink: Color
    @Composable get() = LocalChrome.current.base

/**
 * Shared pill fill. Contrast comes from the rendered colour, not a fixed white wash: the
 * tint is clamped and composited over the page before any label colour is chosen, which is
 * what stops light mode from washing out.
 */
internal val PillBase: Color
    @Composable get() = pillTint(
        tint = LocalChrome.current.ink,
        alpha = if (LocalChrome.current.dark) 0.12f else 0.10f,
    )

/** Label colour that always sits on the rendered pill, whatever the theme. */
internal val PillInk: Color
    @Composable get() = pillInkOn(
        tint = PillBase,
        base = LocalChrome.current.base,
        darkInk = LocalChrome.current.ink,
        lightInk = Color(0xFF0B0F0E),
    )

/** Opaque popup surface: the base pushed slightly toward the ink so text stays readable. */
internal val MenuSurface: Color
    @Composable get() = LocalChrome.current.ink
        .copy(alpha = if (LocalChrome.current.dark) 0.16f else 0.10f)
        .compositeOver(LocalChrome.current.base)


internal val MenuShape = RoundedCornerShape(20.dp)

internal val AccentTeal: Color
    @Composable get() = LocalChrome.current.accent
internal val InkText: Color
    @Composable get() = LocalChrome.current.ink
internal val DefaultArtColor = Color(0xFF4A5A70)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onOpenSong: (String) -> Unit = {},
    onOpenPlaylist: (String) -> Unit = {},
    onCreatePlaylist: () -> Unit = {},
    initialSection: LibrarySection = LibrarySection.TRACKS,
    viewModel: LibraryViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val historyVm: SearchHistoryViewModel = hiltViewModel()
    val searchHistory by historyVm.history.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val local by viewModel.local.collectAsStateWithLifecycle()
    val identity = com.dubtonic.app.ui.chrome.LocalLibraryIdentity.current
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val serverHealth by playerViewModel.serverHealth.collectAsStateWithLifecycle()
    val details by playerViewModel.details.collectAsStateWithLifecycle()
    val localTrack by playerViewModel.localTrack.collectAsStateWithLifecycle()
    val colors by playerViewModel.colors.collectAsStateWithLifecycle()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val session by playerViewModel.session.collectAsStateWithLifecycle()
    val motion = remember(ui) { SpringSpecs(ui) }
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var queueFromMiniPlayer by remember { mutableStateOf(false) }
    var addToPlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var editMetadataTrack by remember { mutableStateOf<LocalTrack?>(null) }

    // Home's Playlists pill lands here: open that section instead of the default Songs tab.
    // Only once per back-stack entry: coming back from an artist or album must keep whatever
    // list the user was browsing instead of snapping to Songs.
    var appliedInitialSection by rememberSaveable { mutableStateOf(false) }
    // Local has two shelves: server tracks cached on this device, and files from folders.
    var localPage by rememberSaveable { mutableStateOf(1) }
    LaunchedEffect(initialSection) {
        if (!appliedInitialSection) {
            appliedInitialSection = true
            viewModel.onIntent(LibraryIntent.SectionChanged(initialSection))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
    ) {
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            primary = colors.primary.takeIf { playback.hasQueue },
            secondary = colors.secondary.takeIf { playback.hasQueue },
            blurRadiusDp = ui.blurRadiusDp,
            reducedMotion = ui.reducedMotion,
        )

        Scaffold(
            containerColor = Color.Transparent,
            // The column below applies statusBarsPadding itself; Scaffold's own top inset
            // would add a second status-bar-sized gap under the notification shade.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                sharedTransitionScope.MiniPlayer(
                    state = playback,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onClick = onOpenPlayer,
                    onPlayPause = playerViewModel::playPause,
                    onPrevious = playerViewModel::previous,
                    onNext = playerViewModel::next,
                    onOpenQueue = {
                        queueFromMiniPlayer = true
                        showQueue = true
                    },
                    onOpenEqualizer = { showEqualizer = true },
                    onDismiss = playerViewModel::dismissMiniPlayer,
                    format = details?.format ?: localTrack?.codec,
                    hiRes = isHiResPlayback(details, localTrack),
                    serverHealth = serverHealth,
                    animate = !ui.reducedMotion,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .imePadding()
                    .pointerInput(state.section) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val edge = 28.dp.toPx()
                            if (down.position.x > edge && down.position.x < size.width - edge) {
                                return@awaitEachGesture
                            }
                            var dx = 0f
                            var event: androidx.compose.ui.input.pointer.PointerEvent
                            do {
                                event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                dx += (change.position - change.previousPosition).x
                                if (kotlin.math.abs(dx) > 10f) change.consume()
                            } while (event.changes.any { it.pressed })
                            val sections = listOf(
                                LibrarySection.TRACKS,
                                LibrarySection.ALBUMS,
                                LibrarySection.ARTISTS,
                                LibrarySection.LOCAL,
                            )
                            val index = sections.indexOf(state.section).coerceAtLeast(0)
                            when {
                                dx < -80f && index < sections.lastIndex ->
                                    viewModel.onIntent(LibraryIntent.SectionChanged(sections[index + 1]))
                                dx > 80f && index > 0 ->
                                    viewModel.onIntent(LibraryIntent.SectionChanged(sections[index - 1]))
                            }
                        }
                    }
                    .then(if (stickyBar) Modifier else Modifier.statusBarsPadding())
                    .motionBlurScroll(
                        enabled = ui.scrollBlurMode == ScrollBlurMode.MOTION && !ui.reducedMotion,
                        intensityPercent = ui.motionBlurIntensity,
                    )
                    .trackScrollActivity()
                    .padding(horizontal = 16.dp),
            ) {
                if (stickyBar) {
                    Spacer(Modifier.height(barHeight))
                } else {
                    Header(
                        subtitle = state.subtitle(),
                        username = identity.title.ifBlank { session?.username },
                        isSyncing = state.isSyncing,
                        onSync = { viewModel.onIntent(LibraryIntent.Sync) },
                        onBack = onBack,
                        onOpenSettings = onOpenSettings,
                        onSecret = viewModel::playLuckyDip,
                        onOpenQueue = {
                            queueFromMiniPlayer = false
                            showQueue = true
                        },
                    )
                }

                if (state.isSyncing || downloads != null) {
                    Spacer(Modifier.height(10.dp))
                    SyncProgressPill(
                        isSyncing = state.isSyncing,
                        download = downloads,
                    )
                }

                Spacer(Modifier.height(10.dp))

                var searchText by remember(state.section) { mutableStateOf(state.query) }
                LaunchedEffect(state.query) {
                    if (state.query != searchText) searchText = state.query
                }
                OutlinedTextField(
                    value = searchText,
                    onValueChange = {
                        searchText = it
                        viewModel.onIntent(LibraryIntent.QueryChanged(it))
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = InkText),
                    placeholder = { Text("Search library") },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = InkText.copy(alpha = 0.55f),
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = chromeFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (searchText.trim().isNotEmpty()) historyVm.remember(searchText)
                    }),
                    modifier = Modifier.fillMaxWidth().hintAnchor("library.search"),
                )
                LaunchedEffect(searchText) {
                    val q = searchText.trim()
                    if (q.length >= 2) {
                        delay(1400)
                        historyVm.remember(q)
                    }
                }
                if (searchText.isBlank()) {
                    SearchHistoryStrip(
                        history = searchHistory,
                        onPick = { term ->
                            searchText = term
                            viewModel.onIntent(LibraryIntent.QueryChanged(term))
                            historyVm.remember(term)
                        },
                        onClear = historyVm::clear,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))

                SectionSelector(
                    selected = state.section,
                    onSelect = { viewModel.onIntent(LibraryIntent.SectionChanged(it)) },
                    modifier = Modifier.hintAnchor("library.sections"),
                )

                if (state.section == LibrarySection.LOCAL) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChipPill(
                            label = "Server downloads",
                            selected = localPage == 0,
                            onClick = { localPage = 0 },
                        )
                        FilterChipPill(
                            label = "Device files",
                            selected = localPage == 1,
                            onClick = { localPage = 1 },
                        )
                        FilterChipPill(
                            label = if (local.scanning) "Scanning…" else "Rescan",
                            selected = false,
                            onClick = {
                                if (!local.scanning) viewModel.onIntent(LibraryIntent.RescanLocal)
                            },
                        )
                    }
                }

                if (state.section == LibrarySection.TRACKS) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChipPill(
                            label = "All",
                            selected = state.filter == LibraryFilter.ALL,
                            onClick = {
                                viewModel.onIntent(LibraryIntent.FilterChanged(LibraryFilter.ALL))
                            },
                        )
                        FilterChipPill(
                            label = "Favorites",
                            selected = state.filter == LibraryFilter.FAVORITES,
                            onClick = {
                                viewModel.onIntent(
                                    LibraryIntent.FilterChanged(LibraryFilter.FAVORITES)
                                )
                            },
                        )
                    }
                }

                state.message?.let { message ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkText.copy(alpha = 0.75f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(PillBase)
                            .clickable { viewModel.onIntent(LibraryIntent.DismissMessage) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                Spacer(Modifier.height(12.dp))

                when (state.section) {
                    LibrarySection.TRACKS -> TracksContent(
                        state = state,
                        motion = motion,
                        colorFor = viewModel::colorFor,
                        swipeToQueue = ui.swipeToQueue,
                        swipeRightAction = ui.swipeRightAction,
                        onIntent = viewModel::onIntent,
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onOpenSong = onOpenSong,
                        onAddToPlaylist = { ids -> addToPlaylistIds = ids },
                    )
                    LibrarySection.LOCAL -> if (localPage == 0) {
                        val downloads = state.downloaded
                        TracksContent(
                            state = state.copy(
                                tracks = downloads,
                                section = LibrarySection.TRACKS,
                                filter = LibraryFilter.DOWNLOADED,
                            ),
                            motion = motion,
                            colorFor = viewModel::colorFor,
                            swipeToQueue = ui.swipeToQueue,
                            swipeRightAction = ui.swipeRightAction,
                            onIntent = { intent ->
                                if (intent is LibraryIntent.Play) {
                                    downloads.getOrNull(intent.index)?.let { item ->
                                        viewModel.onIntent(LibraryIntent.PlayOffline(item.track.id))
                                    }
                                } else {
                                    viewModel.onIntent(intent)
                                }
                            },
                            onOpenArtist = onOpenArtist,
                            onOpenAlbum = onOpenAlbum,
                            onOpenSong = onOpenSong,
                            onAddToPlaylist = { ids -> addToPlaylistIds = ids },
                            category = AppListCategory.LOCAL,
                        )
                    } else LocalTracksContent(
                        tracks = local.tracks,
                        scanning = local.scanning,
                        swipeToQueue = ui.swipeToQueue,
                        swipeRightAction = ui.swipeRightAction,
                        currentTrackId = state.currentMediaId,
                        currentIsPlaying = state.currentIsPlaying,
                        onPlay = { index -> viewModel.onIntent(LibraryIntent.PlayLocal(index)) },
                        onQueue = { track ->
                            viewModel.onIntent(LibraryIntent.AddToQueueLocal(track.uri))
                        },
                        onPlayNext = { track ->
                            viewModel.onIntent(LibraryIntent.PlayNextLocal(track.uri))
                        },
                        isFavorite = { track ->
                            val canonical = track.canonicalId
                            track.uri in state.favoriteKeys ||
                                (canonical != null && canonical in state.favoriteKeys)
                        },
                        onFavorite = { track ->
                            val canonical = track.canonicalId
                            val current = track.uri in state.favoriteKeys ||
                                (canonical != null && canonical in state.favoriteKeys)
                            viewModel.onIntent(
                                LibraryIntent.ToggleFavorite(canonical ?: track.uri, !current)
                            )
                        },
                        onAddToPlaylist = { track ->
                            addToPlaylistIds = listOf(track.canonicalId ?: track.uri)
                        },
                        onHide = { track ->
                            viewModel.onIntent(
                                LibraryIntent.HideTrack(
                                    com.dubtonic.app.core.model.exactDuplicateKeyOf(
                                        track.title,
                                        track.artist,
                                        track.album,
                                        track.durationMs,
                                    ),
                                    track.title,
                                ),
                            )
                        },
                        onEditMetadata = { track -> editMetadataTrack = track },
                    )
                    LibrarySection.ALBUMS -> AlbumsContent(
                        state = state,
                        motion = motion,
                        colorFor = viewModel::colorFor,
                        onIntent = viewModel::onIntent,
                        onOpenAlbum = onOpenAlbum,
                    )
                    LibrarySection.ARTISTS -> ArtistsContent(
                        state = state,
                        motion = motion,
                        colorFor = viewModel::colorFor,
                        onIntent = viewModel::onIntent,
                        onOpenArtist = onOpenArtist,
                    )
                    LibrarySection.PLAYLISTS -> PlaylistsContent(
                        state = state,
                        motion = motion,
                        onIntent = viewModel::onIntent,
                        onOpenPlaylist = onOpenPlaylist,
                        onCreatePlaylist = onCreatePlaylist,
                    )
                }
            }
        }
        }

        // Keep this bar outside the capture Box above. A bar nested inside its own
        // backdrop records itself, and hwui follows that self-reference until RenderThread
        // overflows its stack (SIGSEGV / APP CRASH(NATIVE)).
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
                Header(
                    subtitle = state.subtitle(),
                    username = identity.title.ifBlank { session?.username },
                    isSyncing = state.isSyncing,
                    onSync = { viewModel.onIntent(LibraryIntent.Sync) },
                    onBack = onBack,
                    onOpenSettings = onOpenSettings,
                    onSecret = viewModel::playLuckyDip,
                    onOpenQueue = {
                        queueFromMiniPlayer = false
                        showQueue = true
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        if (showQueue) {
            QueueSheet(
                state = playback,
                onDismiss = { showQueue = false },
                onPlayIndex = playerViewModel::playQueueItem,
                onRemove = playerViewModel::removeQueueItem,
                backdrop = {
                    if (queueFromMiniPlayer) {
                        ArtworkBackdrop(playback.artworkUri, 30)
                    } else {
                        ChromeBackdrop(
                            artwork = playback.artworkUri,
                            primary = colors.primary.takeIf { playback.hasQueue },
                            secondary = colors.secondary.takeIf { playback.hasQueue },
                            blurRadiusDp = ui.blurRadiusDp,
                            reducedMotion = ui.reducedMotion,
                        )
                    }
                },
            )
        }

        if (addToPlaylistIds.isNotEmpty()) {
            AddToPlaylistSheet(
                trackIds = addToPlaylistIds,
                onDismiss = { addToPlaylistIds = emptyList() },
            )
        }

        editMetadataTrack?.let { track ->
            MetadataEditorSheet(
                uri = track.uri,
                codec = track.codec,
                artworkUri = track.artworkUri,
                onDismiss = { editMetadataTrack = null },
            )
        }

        if (showEqualizer) {
            com.dubtonic.app.feature.player.EqualizerHost(
                viewModel = playerViewModel,
                onDismiss = { showEqualizer = false },
            )
        }
    }
}
