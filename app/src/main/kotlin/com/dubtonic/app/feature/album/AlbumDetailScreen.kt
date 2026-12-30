package com.dubtonic.app.feature.album

import androidx.activity.compose.BackHandler

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.toTrack
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.feature.library.ScrollToPlayingButton
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.library.listRowIndexFor
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.detail.DetailPlayButton
import com.dubtonic.app.feature.detail.DetailSectionLabel
import com.dubtonic.app.feature.detail.DetailTrackRow
import com.dubtonic.app.feature.detail.GlassPill
import com.dubtonic.app.feature.detail.GlassPillText
import com.dubtonic.app.feature.detail.MetaCard
import com.dubtonic.app.feature.detail.artworkUri
import com.dubtonic.app.feature.detail.toMediaItem
import com.dubtonic.app.feature.library.albumOrder
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Album detail. Reads straight from Room, so a downloaded album opens with no network at
 * all, and the artist is always one tap away.
 */
@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val localLibrary: LocalLibraryRepository,
) : ViewModel() {

    private val albumId = MutableStateFlow("")

    val album: StateFlow<Album?> = combine(
        albumId,
        repository.observeAlbums(),
    ) { id, albums ->
        if (id.isBlank()) null else albums.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Server tracks plus any on-device files tagged with this album, so a phone copy of the
     * record sits in the same running order instead of hiding in the Local tab.
     */
    val tracks: StateFlow<List<Track>> = combine(
        albumId,
        repository.observeTracks(),
        localLibrary.state,
    ) { id, tracks, local ->
        if (id.isBlank()) {
            emptyList()
        } else {
            val server = tracks.filter { it.albumId == id }
            val album = album.value
            val name = album?.name?.trim()?.lowercase()
            val artist = album?.artist?.trim()?.lowercase()
            val localMatches = local.tracks.map { it.toTrack() }.filter { file ->
                name != null && file.album.trim().lowercase() == name &&
                    (artist.isNullOrBlank() || file.artist.trim().lowercase() == artist)
            }
            // A phone copy of a server song must occupy one row, not two: the canonical id
            // is shared once the scan has indexed the file, while unlinked files fall back
            // to their own local id.
            albumOrder((server + localMatches).distinctBy { it.canonicalId ?: it.id })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun bindAlbum(id: String) {
        if (albumId.value != id) albumId.value = id
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    fun playAll(shuffle: Boolean) {
        val items = (if (shuffle) tracks.value.shuffled() else tracks.value)
            .map { it.toMediaItem(urls) }
        if (items.isEmpty()) return
        if (shuffle) connection.playShuffled(items) else connection.play(items, 0)
    }

    fun playTrack(index: Int) {
        val items = tracks.value.map { it.toMediaItem(urls) }
        if (index !in items.indices) return
        connection.play(items, index)
    }

    /** Append one album track to Up Next without leaving this screen. */
    fun addToQueue(track: Track) {
        connection.addToQueue(listOf(track.toMediaItem(urls)))
    }

    /** Slot one album track right after the current song. */
    fun playNext(track: Track) {
        connection.playNext(listOf(track.toMediaItem(urls)))
    }
}

@Composable
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val album by viewModel.album.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }
    var addToPlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(albumId) { viewModel.bindAlbum(albumId) }

    val chrome = LocalChrome.current
    val totalDurationMs = tracks.sumOf { it.durationMs }

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            blurRadiusDp = 34,
            reducedMotion = ui.reducedMotion,
        )

        val body: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, listPadding ->
            val songsLayout = listLayoutFor(AppListCategory.SONGS)
            val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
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
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DetailArtwork(
                                uri = viewModel.artUri(album?.coverArtId),
                                fallback = album?.name.orEmpty(),
                                size = 150.dp,
                                shape = RoundedCornerShape(24.dp),
                            )
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = album?.name ?: "Unknown album",
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                album?.artist?.takeIf { it.isNotBlank() }?.let { artist ->
                                    GlassPill(onClick = { onOpenArtist(album?.artistId.orEmpty()) }) {
                                        GlassPillText(artist.uppercase())
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    album?.year?.let { year -> MetaCard { GlassPillText("$year") } }
                                    MetaCard { GlassPillText("${tracks.size} TRACKS") }
                                    if (totalDurationMs > 0) {
                                        MetaCard { GlassPillText(listenTime(totalDurationMs)) }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DetailPlayButton(
                                label = "Play album",
                                onClick = { viewModel.playAll(shuffle = false) },
                            )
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
                            )
                            GlassPill(onClick = { viewModel.playAll(shuffle = true) }) {
                                GlassPillText("SHUFFLE")
                            }
                            GlassPill(
                                onClick = {
                                    addToPlaylistIds = tracks.map { it.id }
                                },
                            ) {
                                Icon(
                                    imageVector = PlayerIcons.PlaylistAdd,
                                    contentDescription = null,
                                    tint = chrome.ink.copy(alpha = 0.8f),
                                    modifier = Modifier.size(15.dp),
                                )
                                GlassPillText("PLAYLIST")
                            }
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
                    DetailTrackRow(
                        track = track,
                        artwork = viewModel.artUri(track.coverArtId),
                        isPlaying = track.isPlayedAs(playback.trackId) && playback.isPlaying,
                        onPlay = { viewModel.playTrack(index) },
                        onAddToQueue = { viewModel.addToQueue(track) },
                        onPlayNext = { viewModel.playNext(track) },
                        swipeToQueue = ui.swipeToQueue,
                        swipeRightAction = ui.swipeRightAction,
                        onOpenArtist = album?.artistId
                            ?.takeIf { it.isNotBlank() }
                            ?.let { id -> { onOpenArtist(id) } },
                        onAddToPlaylist = { addToPlaylistIds = listOf(track.id) },
                        onOpenDetail = { onOpenSong(track.id) },
                        position = index + 1,
                        layout = rowLayout,
                        gridColumns = songsGridColumns,
                    )
                }

                if (tracks.isEmpty()) {
                    item {
                        Text(
                            text = "No tracks stored for this album yet. Sync to pull them in.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 20.dp),
                        )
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
                ChromeTopBar(
                    title = album?.name ?: "Album",
                    kicker = album?.artist ?: "Album",
                    onBack = onBack,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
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
                ChromeTopBar(
                    title = album?.name ?: "Album",
                    kicker = album?.artist ?: "Album",
                    onBack = onBack,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }

    if (addToPlaylistIds.isNotEmpty()) {
        AddToPlaylistSheet(
            trackIds = addToPlaylistIds,
            onDismiss = { addToPlaylistIds = emptyList() },
        )
    }
}

private fun listenTime(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes < 1L) return "<1 MIN"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}H ${minutes}M" else "$minutes MIN"
}
