package com.dubtonic.app.feature.artist

import androidx.activity.compose.BackHandler

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.annotation.DrawableRes
import com.dubtonic.app.domain.stream.CustomStreamKind
import com.dubtonic.app.domain.stream.CustomStreamLink
import com.dubtonic.app.domain.stream.customStreamUrl
import com.dubtonic.app.domain.stream.streamUrl
import com.dubtonic.app.domain.stream.StreamPlatform
import com.dubtonic.app.domain.stream.StreamDestination
import com.dubtonic.app.ui.components.StreamLinkIcon
import android.widget.Toast
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Album
import com.dubtonic.app.data.remote.SubsonicApi
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.toTrack
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.ArtistProfile
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.R
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.remote.validated
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.domain.settings.UiSettings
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
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.detail.DetailPlayButton
import com.dubtonic.app.feature.detail.DetailSectionLabel
import com.dubtonic.app.feature.detail.DetailTrackRow
import com.dubtonic.app.feature.detail.GlassPill
import com.dubtonic.app.feature.detail.GlassPillText
import com.dubtonic.app.feature.detail.MetaCard
import com.dubtonic.app.feature.detail.artworkUri
import com.dubtonic.app.feature.detail.toMediaItem
import com.dubtonic.app.feature.home.artistKey
import com.dubtonic.app.feature.library.albumOrder
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.SpringSpecs
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Artist detail, driven entirely by the local library so it opens offline.
 *
 * The id arrives from the navigation route; [bindArtist] is the single place that decides
 * which artist the screen shows, which keeps the screen free of navigation plumbing.
 */
@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val localLibrary: LocalLibraryRepository,
    private val api: SubsonicApi,
    private val profiles: ArtistProfileRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val artistId = MutableStateFlow("")

    val streamLinks: StateFlow<com.dubtonic.app.domain.settings.StreamLinkSettings> = settingsRepository.settings
        .map { it.streamLinks }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.dubtonic.app.domain.settings.StreamLinkSettings())

    /**
     * Non-null for a local-only or YouTube artist: the route carries `artist:<name key>`
     * instead of a server id, and tracks are matched by the artist name on the row.
     */
    private val nameKey = MutableStateFlow<String?>(null)
    private val allTracks: StateFlow<List<Track>> = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val localTracks: StateFlow<List<Track>> = localLibrary.state
        .map { state -> state.tracks.map { it.toTrack() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val artist: StateFlow<Artist?> = combine(
        artistId,
        nameKey,
        repository.observeArtists(),
        allTracks,
        localTracks,
    ) { id, key, artists, library, local ->
        if (key != null) {
            val mine = (library + local).filter { artistKey(it.artist) == key }
            val name = mine.firstOrNull()?.artist?.trim().orEmpty()
            if (name.isBlank()) {
                null
            } else {
                Artist(
                    id = "artist:$key",
                    name = name,
                    albumCount = mine.mapNotNull { it.albumId }.distinct().size,
                    coverArtId = mine.firstOrNull()?.coverArtId,
                )
            }
        } else if (id.isBlank()) {
            null
        } else {
            // Server-backed artists live in the artists table. YouTube Music rows carry the
            // channel browse id instead, and local-only rows may never be synced into that
            // table, so fall back to the name on their tracks rather than showing "Unknown".
            artists.firstOrNull { it.id == id } ?: run {
                val mine = (library + local).filter { it.artistId == id }
                mine.firstOrNull { it.artist.isNotBlank() }?.let { track ->
                    Artist(
                        id = id,
                        name = track.artist.trim(),
                        albumCount = mine.mapNotNull { it.albumId?.takeIf(String::isNotBlank) }
                            .distinct()
                            .size,
                        coverArtId = mine.firstNotNullOfOrNull {
                            it.coverArtId?.takeIf(String::isNotBlank)
                        },
                    )
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val tracks: StateFlow<List<Track>> = combine(
        artistId,
        nameKey,
        allTracks,
        localTracks,
        artist,
    ) { id, key, library, local, current ->
        if (key != null) {
            (library + local)
                .filter { artistKey(it.artist) == key }
                .distinctBy { it.canonicalId ?: it.id }
                .sortedWith(
                    compareBy<Track> { it.album }
                        .thenBy { it.discNumber ?: 1 }
                        .thenBy { it.trackNumber ?: 0 },
                )
        } else {
            val server = library.filter { track -> track.artistId == id }
            val name = current?.name?.trim()?.lowercase()
            val fromPhone = local.filter { file ->
                name != null && file.artist.trim().lowercase() == name && file.artistId != id
            }
            (server + fromPhone).distinctBy { it.canonicalId ?: it.id }
                .sortedWith(
                    compareBy<Track> { it.album }
                        .thenBy { it.discNumber ?: 1 }
                        .thenBy { it.trackNumber ?: 0 },
                )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** Albums by id, plus albums that only carry the artist's name (older servers). */
    val albums: StateFlow<List<Album>> = combine(
        artistId,
        nameKey,
        repository.observeAlbums(),
        artist,
    ) { id, key, library, current ->
        val name = current?.name?.trim()?.lowercase()
        val localMine = localTracks.value
            .filter { key != null && artistKey(it.artist) == key }
        val localAlbums = localMine.map { file ->
            Album(
                id = file.albumId.orEmpty(),
                name = file.album.ifBlank { file.title },
                artist = file.artist,
                artistId = file.artistId,
                coverArtId = null,
                songCount = 1,
                durationMs = file.durationMs,
                year = file.year,
            )
        }
        val server = library.filter { album ->
            if (key != null) {
                artistKey(album.artist) == key
            } else {
                album.artistId == id ||
                    (album.artistId.isNullOrBlank() && name != null &&
                        album.artist.trim().lowercase() == name)
            }
        }
        (server + localAlbums).distinctBy { it.id }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { album: Album -> album.name })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ui: StateFlow<UiSettings> = settingsRepository.settings
        .map { it.ui }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    /**
     * Portrait from `getArtistInfo2`, the OpenSubsonic call most servers back with Last.fm
     * artwork. Fetched once per artist and kept in memory; TheAudioDB and finally the album
     * cover stand in when the server has no picture.
     */
    private val remoteImage = MutableStateFlow<String?>(null)
    private val imageCache = mutableMapOf<String, String?>()

    /** External artwork and biography, straight from Room so it survives reopening offline. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val artistProfile: StateFlow<ArtistProfile?> = artistId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(null) else profiles.observe(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Circular hero: TheAudioDB cutout or portrait first, then the server's own picture. */
    val heroUrl: StateFlow<String?> = combine(remoteImage, artistProfile) { server, profile ->
        profile?.heroUrl ?: server
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Wide page backdrop from TheAudioDB, null when the artist has no fanart. */
    val backdropUrl: StateFlow<String?> = artistProfile
        .map { it?.backdropUrl }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun bindArtist(id: String) {
        val key = id.takeIf { it.startsWith("artist:") }
            ?.removePrefix("artist:")
            ?.takeIf { it.isNotBlank() }
        nameKey.value = key
        val targetId = if (key != null) "artist:$key" else id
        if (artistId.value != targetId) artistId.value = targetId
        if (key != null) {
            // Local and YouTube artists have no server row and no getArtistInfo2 entry.
            remoteImage.value = null
            viewModelScope.launch { loadProfile(targetId) }
            return
        }
        if (!imageCache.containsKey(id)) {
            viewModelScope.launch {
                val url = runCatching {
                    val info = api.getArtistInfo(urls.rest("getArtistInfo2"), id).validated().artistInfo2
                    listOf(info?.largeImageUrl, info?.mediumImageUrl, info?.smallImageUrl)
                        .firstOrNull { !it.isNullOrBlank() }
                }.getOrNull()
                imageCache[id] = url
                if (artistId.value == id) remoteImage.value = url
            }
        } else {
            remoteImage.value = imageCache[id]
        }
        viewModelScope.launch { loadProfile(id) }
    }

    /**
     * The library row arrives asynchronously, so wait briefly for the name (and MusicBrainz
     * id) before asking for a profile. Artists that are not in the library still resolve by
     * the name on their tracks, which is what a local-only artist has.
     */
    private suspend fun loadProfile(id: String) {
        val current = withTimeoutOrNull(1_500) {
            artist.filterNotNull().first { it.id == id }
        }
        val name = current?.name
            ?: allTracks.value.firstOrNull { it.artistId == id }?.artist
            ?: return
        profiles.resolve(id, name, current?.musicBrainzId)
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    fun playAll(shuffle: Boolean) {
        val items = (if (shuffle) tracks.value.shuffled() else tracks.value)
            .map { it.toMediaItem(urls) }
        if (items.isEmpty()) return
        if (shuffle) connection.playShuffled(items) else connection.play(items, 0)
    }

    fun playAlbum(albumId: String) {
        val items = albumOrder(allTracks.value.filter { it.albumId == albumId })
            .map { it.toMediaItem(urls) }
        if (items.isNotEmpty()) connection.play(items, 0)
    }

    /** Plays the artist queue starting at the tapped song. */
    fun playTrack(trackId: String) {
        val queue = tracks.value
        val index = queue.indexOfFirst { it.isPlayedAs(trackId) }
        if (index < 0) return
        connection.play(queue.map { it.toMediaItem(urls) }, index)
    }

    /** Append one artist track to Up Next without leaving this screen. */
    fun addToQueue(track: Track) {
        connection.addToQueue(listOf(track.toMediaItem(urls)))
    }

    /** Slot one artist track right after the current song. */
    fun playNext(track: Track) {
        connection.playNext(listOf(track.toMediaItem(urls)))
    }
}

@Composable
fun ArtistDetailScreen(
    artistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val artist by viewModel.artist.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val heroUrl by viewModel.heroUrl.collectAsStateWithLifecycle()
    val backdropUrl by viewModel.backdropUrl.collectAsStateWithLifecycle()
    val profile by viewModel.artistProfile.collectAsStateWithLifecycle()
    // TheAudioDB portrait first, then the server's getArtistInfo2 picture, then nothing.
    val heroUri = remember(heroUrl, artist) {
        heroUrl?.toUri() ?: viewModel.artUri(artist?.coverArtId)
    }
    val backdropUri = remember(backdropUrl) { backdropUrl?.toUri() }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val motion = remember(ui) { SpringSpecs(ui) }
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }
    var addToPlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(artistId) { viewModel.bindArtist(artistId) }

    val chrome = LocalChrome.current

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
        ChromeBackdrop(
            artwork = backdropUri ?: playback.artworkUri,
            blurRadiusDp = ui.blurRadiusDp,
            reducedMotion = ui.reducedMotion,
        )

        val body: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, listPadding ->
            val songsLayout = listLayoutFor(AppListCategory.SONGS)
            val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
            val albumsLayout = listLayoutFor(AppListCategory.ALBUMS)
            val albumsGridColumns = listGridColumnsFor(AppListCategory.ALBUMS)
            val listState = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val playingSongIndex = tracks.indexOfFirst { track -> track.isPlayedAs(playback.trackId) }
            LazyColumn(
                state = listState,
                modifier = listModifier,
                contentPadding = listPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val streamLinks by viewModel.streamLinks.collectAsStateWithLifecycle()
                    ArtistHero(
                        artist = artist,
                        streamPlatforms = if (streamLinks.enabled) {
                            StreamPlatform.entries.filter { it in streamLinks.platforms }
                        } else {
                            emptyList()
                        },
                        customLinks = if (streamLinks.enabled) {
                            streamLinks.customLinks
                        } else {
                            emptyList()
                        },
                        artworkUri = heroUri,
                        albumCount = albums.size,
                        trackCount = tracks.size,
                        onPlayAll = { viewModel.playAll(shuffle = false) },
                        onShuffle = { viewModel.playAll(shuffle = true) },
                        canScrollToPlaying = playingSongIndex >= 0,
                        onScrollToPlaying = {
                            if (playingSongIndex >= 0) {
                                var lazyIndex = 1
                                if (profile?.hasAnything == true) lazyIndex += 1
                                if (albums.isNotEmpty()) {
                                    lazyIndex += 1 + listRowIndexFor(
                                        albums.lastIndex,
                                        albumsLayout,
                                        albumsGridColumns,
                                    ) + 1
                                }
                                if (tracks.isNotEmpty()) {
                                    lazyIndex += 1
                                    lazyIndex += listRowIndexFor(
                                        playingSongIndex,
                                        songsLayout,
                                        songsGridColumns,
                                    )
                                }
                                scope.launch {
                                    listState.animateScrollToItem(lazyIndex.coerceAtLeast(0))
                                }
                            }
                        },
                    )
                }

                if (profile?.hasAnything == true) {
                    item {
                        ArtistAbout(
                            profile = profile,
                            motion = motion,
                        )
                    }
                }

                if (albums.isNotEmpty()) {
                    item { DetailSectionLabel("ALBUMS · ${albums.size}") }
                    listLayoutItems(
                        items = albums,
                        layout = albumsLayout,
                        gridColumns = albumsGridColumns,
                        itemKey = { album -> album.id },
                    ) { album, rowLayout ->
                        ArtistAlbumRow(
                            album = album,
                            artwork = viewModel.artUri(album.coverArtId),
                            motion = motion,
                            onOpen = { onOpenAlbum(album.id) },
                            onPlay = { viewModel.playAlbum(album.id) },
                            layout = rowLayout,
                            gridColumns = albumsGridColumns,
                        )
                    }
                }

                if (tracks.isNotEmpty()) {
                    item { DetailSectionLabel("SONGS · ${tracks.size}") }
                    listLayoutItems(
                        items = tracks,
                        layout = songsLayout,
                        gridColumns = songsGridColumns,
                        itemKey = { track -> track.id },
                    ) { track, rowLayout ->
                        DetailTrackRow(
                            track = track,
                            artwork = viewModel.artUri(track.coverArtId),
                            isPlaying = track.isPlayedAs(playback.trackId) && playback.isPlaying,
                            onPlay = { viewModel.playTrack(track.id) },
                            onAddToQueue = { viewModel.addToQueue(track) },
                            onPlayNext = { viewModel.playNext(track) },
                            swipeToQueue = ui.swipeToQueue,
                            swipeRightAction = ui.swipeRightAction,
                            onOpenAlbum = track.albumId
                                ?.takeIf { it.isNotBlank() }
                                ?.let { id -> { onOpenAlbum(id) } },
                            onAddToPlaylist = { addToPlaylistIds = listOf(track.id) },
                            onOpenDetail = { onOpenSong(track.id) },
                            layout = rowLayout,
                            gridColumns = songsGridColumns,
                        )
                    }
                }

                if (artist == null) {
                    item {
                        Text(
                            text = "This artist is not in the local library yet. Sync to fill it in.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 24.dp),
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
                    title = artist?.name ?: "Artist",
                    kicker = "Artist",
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
                    title = artist?.name ?: "Artist",
                    kicker = "Artist",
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

/**
 * Biography and quick facts from TheAudioDB, under the hero.
 *
 * Collapsed to a few lines by default so the page still opens on the records; the expand
 * uses the app's spring so it settles like everything else. The credit line is the source
 * link the API's terms ask for, and it is always visible, not only when expanded.
 */
@Composable
private fun ArtistAbout(
    profile: ArtistProfile?,
    motion: SpringSpecs,
) {
    if (profile == null) return
    val chrome = LocalChrome.current
    val uriHandler = LocalUriHandler.current

    var expanded by remember(profile.artistId) { mutableStateOf(false) }

    val facts = listOfNotNull(
        profile.country
            ?.substringAfterLast(", ")
            ?.takeIf { it.isNotBlank() }
            ?.uppercase(Locale.ROOT),
        profile.members?.takeIf { it > 0 }?.let { "$it MEMBERS" },
        profile.genre?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT),
    )
    val bio = profile.bio?.takeIf { it.isNotBlank() }
    val canExpand = bio != null && (bio.length > 320 || bio.contains('\n'))

    Column(Modifier.fillMaxWidth()) {
        DetailSectionLabel(stringResource(R.string.artist_about).uppercase(Locale.ROOT))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(chrome.ink.copy(alpha = if (chrome.dark) 0.10f else 0.06f))
                
                .animateContentSize(animationSpec = motion.gentle<IntSize>())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (facts.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    facts.forEach { fact ->
                        MetaCard { GlassPillText(fact) }
                    }
                }
            }

            if (bio != null) {
                Text(
                    text = bio,
                    color = chrome.ink.copy(alpha = 0.86f),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp,
                    maxLines = if (expanded) Int.MAX_VALUE else 7,
                    overflow = TextOverflow.Ellipsis,
                )
                if (canExpand) {
                    GlassPill(onClick = { expanded = !expanded }) {
                        GlassPillText(
                            stringResource(
                                if (expanded) R.string.artist_about_less else R.string.artist_about_more
                            ).uppercase(Locale.ROOT),
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.artist_about_credit),
                color = chrome.muted.copy(alpha = 0.9f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(
                    onClickLabel = stringResource(R.string.artist_about_open_source),
                ) {
                    val id = profile.sourceId
                    val url = if (id.isNullOrBlank()) {
                        "https://www.theaudiodb.com"
                    } else {
                        "https://www.theaudiodb.com/artist/$id"
                    }
                    runCatching { uriHandler.openUri(url) }
                },
            )
        }
    }
}

@Composable
private fun ArtistHero(
    artist: Artist?,
    streamPlatforms: List<StreamPlatform>,
    customLinks: List<CustomStreamLink>,
    artworkUri: Uri?,
    albumCount: Int,
    trackCount: Int,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    canScrollToPlaying: Boolean = false,
    onScrollToPlaying: () -> Unit = {},
) {
    val chrome = LocalChrome.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DetailArtwork(
            uri = artworkUri,
            fallback = artist?.name.orEmpty(),
            size = 164.dp,
            shape = CircleShape,
        )
        Text(
            text = artist?.name ?: "Unknown artist",
            color = chrome.ink,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetaCard { GlassPillText("$albumCount ALBUMS") }
            MetaCard { GlassPillText("$trackCount SONGS") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            DetailPlayButton(label = "Play all", onClick = onPlayAll)
            ScrollToPlayingButton(
                enabled = canScrollToPlaying,
                onClick = onScrollToPlaying,
            )
            GlassPill(onClick = onShuffle) {
                GlassPillText("SHUFFLE")
            }
        }
        if (streamPlatforms.isNotEmpty() || customLinks.isNotEmpty()) {
            StreamLinkRow(
                artistName = artist?.name.orEmpty(),
                platforms = streamPlatforms,
                customLinks = customLinks,
            )
        }
    }
}

@DrawableRes
private fun StreamPlatform.logoRes(): Int = when (this) {
    StreamPlatform.SPOTIFY -> R.drawable.logo_spotify
    StreamPlatform.APPLE_MUSIC -> R.drawable.logo_apple_music
    StreamPlatform.DEEZER -> R.drawable.logo_deezer
    StreamPlatform.YOUTUBE_MUSIC -> R.drawable.logo_youtube_music
    StreamPlatform.AMAZON_MUSIC -> R.drawable.logo_amazon_music
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StreamLinkRow(
    artistName: String,
    platforms: List<StreamPlatform>,
    customLinks: List<CustomStreamLink>,
) {
    val chrome = LocalChrome.current
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    var chosen by remember { mutableStateOf<StreamPlatform?>(null) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        platforms.forEach { platform ->
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(chrome.ink.copy(alpha = 0.08f))
                    .clickable { chosen = platform }
                    .semantics { contentDescription = "${platform.label} links" },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(platform.logoRes()),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                )
            }
        }
        customLinks.forEach { link ->
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                        when (link.kind) {
                            CustomStreamKind.APP -> {
                                val launch = context.packageManager
                                    .getLaunchIntentForPackage(link.target)
                                    ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                if (launch != null) {
                                    runCatching { context.startActivity(launch) }
                                        .onFailure {
                                            Toast.makeText(
                                                context,
                                                "${link.label} could not be opened",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                } else {
                                    Toast.makeText(
                                        context,
                                        "${link.label} is not installed",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                            CustomStreamKind.WEB -> {
                                val url = customStreamUrl(link.target, artistName)
                                runCatching { uriHandler.openUri(url) }
                                    .onFailure {
                                        Toast.makeText(
                                            context,
                                            "Could not open ${link.label}",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                            }
                        }
                    }
                    .semantics { contentDescription = "${link.label} link" },
                contentAlignment = Alignment.Center,
            ) {
                StreamLinkIcon(
                    link = link,
                    size = 44.dp,
                    fallbackInk = chrome.ink,
                    fallbackBackground = chrome.ink.copy(alpha = 0.08f),
                )
            }
        }
    }
    chosen?.let { platform ->
        ModalBottomSheet(onDismissRequest = { chosen = null }) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = platform.label,
                    color = chrome.ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                StreamDestination.entries.forEach { destination ->
                    GlassPill(
                        onClick = {
                            uriHandler.openUri(streamUrl(platform, destination, artistName))
                            chosen = null
                        },
                    ) {
                        GlassPillText(destination.label.uppercase())
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAlbumCover(
    artwork: Uri?,
    name: String,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
) {
    val chrome = LocalChrome.current
    if (artwork != null) {
        coil3.compose.AsyncImage(
            model = artwork,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .clip(shape)
                .background(chrome.ink.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifBlank { "?" },
                color = chrome.ink,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun ArtistAlbumRow(
    album: Album,
    artwork: Uri?,
    motion: SpringSpecs,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    val chrome = LocalChrome.current
    if (layout != AppListLayout.PILLS) {
        val subtitle = listOfNotNull(
            album.artist.takeIf { it.isNotBlank() },
            album.year?.toString(),
        ).joinToString(" · ")
        val detail = listOfNotNull(
            "${album.songCount} songs",
            album.year?.toString()?.let { "$it release" },
        ).joinToString(" · ")
        when (layout) {
            AppListLayout.PILLS -> Unit
            AppListLayout.COMPACT_LIST -> CompactListRow(
                title = album.name,
                subtitle = subtitle,
                onClick = onOpen,
                leading = {
                    ArtistAlbumCover(
                        artwork = artwork,
                        name = album.name,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(9.dp),
                    )
                },
                trailing = { ListPlayBadge(onPlay = onPlay, size = 28.dp) },
            )
            AppListLayout.DETAILED_LIST -> DetailedListRow(
                title = album.name,
                subtitle = subtitle,
                detail = detail,
                onClick = onOpen,
                leading = {
                    ArtistAlbumCover(
                        artwork = artwork,
                        name = album.name,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(14.dp),
                    )
                },
                trailing = { ListPlayBadge(onPlay = onPlay, size = 32.dp) },
            )
            AppListLayout.CARDS -> ListCard(
                title = album.name,
                subtitle = subtitle,
                onClick = onOpen,
                onPlay = onPlay,
                art = { modifier ->
                    ArtistAlbumCover(
                        artwork = artwork,
                        name = album.name,
                        modifier = modifier,
                        shape = RoundedCornerShape(16.dp),
                    )
                },
            )
            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                title = album.name,
                subtitle = subtitle,
                detail = detail,
                onClick = onOpen,
                leading = {
                    ArtistAlbumCover(
                        artwork = artwork,
                        name = album.name,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(18.dp),
                    )
                },
                trailing = { ListPlayBadge(onPlay = onPlay, size = 36.dp) },
            )
            AppListLayout.GRID -> ListGridTile(
                title = album.name,
                subtitle = subtitle,
                onClick = onOpen,
                onPlay = onPlay,
                showSubtitle = gridColumns <= 3,
                art = { modifier ->
                    ArtistAlbumCover(
                        artwork = artwork,
                        name = album.name,
                        modifier = modifier,
                        shape = RoundedCornerShape(14.dp),
                    )
                },
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(
                chrome.ink.copy(alpha = if (chrome.dark) 0.12f else 0.08f)
                    .pillOpacity(LocalPillTransparency.current),
            )
            
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DetailArtwork(
            uri = artwork,
            fallback = album.name,
            size = 54.dp,
            shape = RoundedCornerShape(16.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = album.name,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    album.year?.toString(),
                    "${album.songCount} songs",
                ).joinToString(" · "),
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GlassPill(onClick = onPlay) {
            Text(
                text = "PLAY",
                color = chrome.accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
