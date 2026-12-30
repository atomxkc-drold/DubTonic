package com.dubtonic.app.feature.library

import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.lifecycle.viewModelScope
import androidx.core.os.bundleOf
import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.ArtistProfile
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.withoutExactDuplicates
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.playback.toMediaItem
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import com.dubtonic.app.ui.image.AppImageLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrackUi(
    val track: Track,
    val artworkUri: Uri?,
)

data class LibraryUiState(
    val tracks: List<TrackUi> = emptyList(),
    /** Server tracks cached on this device, shown under Local → Server downloads. */
    val downloaded: List<TrackUi> = emptyList(),
    val albums: List<AlbumUi> = emptyList(),
    val artists: List<ArtistUi> = emptyList(),
    val playlists: List<PlaylistUi> = emptyList(),
    val query: String = "",
    val isSyncing: Boolean = false,
    val message: String? = null,
    val filter: LibraryFilter = LibraryFilter.ALL,
    val section: LibrarySection = LibrarySection.TRACKS,
    val trackSort: TrackSort = TrackSort.TITLE,
    val artistCount: Int = 0,
    /** Media id of the sounding track, so lists can mark the row that is playing. */
    val currentTrackId: String = "",
    /** Raw MediaSession media id, before canonical/server resolution, for Local matching. */
    val currentMediaId: String = "",
    val currentAlbumId: String? = null,
    val currentArtistId: String? = null,
    val currentIsPlaying: Boolean = false,
    /** Ids (raw, local URI and canonical) of favourited rows, for the Local section lookup. */
    val favoriteKeys: Set<String> = emptySet(),
)

enum class LibraryFilter {
    ALL,
    FAVORITES,
    DOWNLOADED,
}

sealed interface LibraryIntent {
    data class QueryChanged(val value: String) : LibraryIntent
    data class Play(val index: Int) : LibraryIntent
    data class PlayTrack(val trackId: String) : LibraryIntent
    data class PlayOffline(val trackId: String) : LibraryIntent
    data class PlayNext(val trackId: String) : LibraryIntent
    data class AddToQueue(val trackId: String) : LibraryIntent
    data object Sync : LibraryIntent
    data class ToggleFavorite(val trackId: String, val favorite: Boolean) : LibraryIntent
    data class Download(val trackId: String) : LibraryIntent
    data class RemoveDownload(val trackId: String) : LibraryIntent
    data class FilterChanged(val filter: LibraryFilter) : LibraryIntent
    data class PlayLocal(val index: Int) : LibraryIntent
    data class PlayNextLocal(val uri: String) : LibraryIntent
    data class AddToQueueLocal(val uri: String) : LibraryIntent
    data object RescanLocal : LibraryIntent
    data class SectionChanged(val section: LibrarySection) : LibraryIntent
    data class TrackSortChanged(val sort: TrackSort) : LibraryIntent
    data class PlayAlbum(val albumId: String) : LibraryIntent
    data class PlayArtist(val artistId: String) : LibraryIntent
    data class PlayPlaylist(val playlistId: String) : LibraryIntent
    data object ShuffleAll : LibraryIntent
    data object ShuffleAlbums : LibraryIntent
    data object ShuffleArtists : LibraryIntent
    data class HideTrack(val key: String, val title: String) : LibraryIntent
    data object DismissMessage : LibraryIntent
}

private data class LibraryData(
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val playlists: List<Playlist>,
    val profiles: Map<String, ArtistProfile> = emptyMap(),
)

private data class LibraryControls(
    val query: String,
    val syncing: Boolean,
    val message: String?,
    val filter: LibraryFilter,
    val section: LibrarySection,
    val sort: TrackSort,
)

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val imageLoader: AppImageLoader,
    private val paletteRepository: AlbumPaletteRepository,
    private val localLibrary: LocalLibraryRepository,
    private val artistProfiles: ArtistProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val syncCoordinator: com.dubtonic.app.data.sync.SyncCoordinator,
    private val cacheEvictor: com.dubtonic.app.data.cache.AudioCacheEvictor,
) : ViewModel() {

    private val hiddenTrackKeys = settingsRepository.settings
        .map { it.library.hiddenTrackKeys }
        .distinctUntilChanged()

    /** Files found in the folders the user granted through the system picker. */
    val local: StateFlow<LocalLibraryState> = combine(
        localLibrary.state,
        hiddenTrackKeys,
    ) { state, hidden ->
        if (hidden.isEmpty()) {
            state
        } else {
            state.copy(tracks = state.tracks.filterNot { localTrackHidden(it, hidden) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalLibraryState())

    private fun localTrackHidden(
        track: LocalTrack,
        hidden: Set<String>,
    ): Boolean = track.uri in hidden ||
        track.canonicalId in hidden ||
        com.dubtonic.app.core.model.exactDuplicateKeyOf(
            track.title,
            track.artist,
            track.album,
            track.durationMs,
        ) in hidden

    private var lastHiddenKeys: Set<String> = emptySet()
    private var lastHiddenMessage: String? = null

    private val query = MutableStateFlow("")
    private val syncing = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val filter = MutableStateFlow(LibraryFilter.ALL)
    private val section = MutableStateFlow(LibrarySection.TRACKS)
    private val trackSort = MutableStateFlow(TrackSort.TITLE)

    private val allTracks = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Live byte count of the running download, drawn by the library sync pill. */
    val downloads: StateFlow<DownloadProgress?> = repository.downloadProgress

    private val albums = repository.observeAlbums()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val artists = repository.observeArtists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val playlists = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val results = query
        .debounce(120)
        .distinctUntilChanged()
        .flatMapLatest { value ->
            // A blank query reuses the already-collected track flow instead of opening a
            // second identical Room query.
            if (value.isBlank()) allTracks else repository.search(value)
        }

    private val data = combine(
        results,
        albums,
        artists,
        playlists,
        artistProfiles.observeProfiles(),
    ) { tracks: List<Track>, albumsList: List<Album>, artistsList: List<Artist>,
        playlistsList: List<Playlist>, profiles: Map<String, ArtistProfile> ->
        LibraryData(
            tracks = tracks,
            albums = albumsList,
            artists = artistsList,
            playlists = playlistsList,
            profiles = profiles,
        )
    }

    private val controlsBase = combine(
        query,
        syncing,
        message,
        filter,
        section,
    ) { currentQuery: String, isSyncing: Boolean, currentMessage: String?,
        currentFilter: LibraryFilter, currentSection: LibrarySection ->
        ControlsBase(currentQuery, isSyncing, currentMessage, currentFilter, currentSection)
    }

    private val controls = combine(controlsBase, trackSort) { base: ControlsBase, sort: TrackSort ->
        LibraryControls(
            query = base.query,
            syncing = base.syncing,
            message = base.message,
            filter = base.filter,
            section = base.section,
            sort = sort,
        )
    }

    val state: StateFlow<LibraryUiState> = combine(
        data,
        controls,
        connection.state
            .map { current -> current.trackId to current.isPlaying }
            .distinctUntilChanged(),
    ) { library: LibraryData, control: LibraryControls, nowPlaying: Pair<String, Boolean> ->
        buildState(
            library = library,
            control = control,
            currentTrackId = nowPlaying.first,
            currentIsPlaying = nowPlaying.second,
        )
    }
        // Grouping and sorting a few thousand tracks is real work; keep it off the frame
        // thread and let Room changes and playback state arrive without a dropped frame.
        .flowOn(Dispatchers.Default)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState(),
    )

    fun onIntent(intent: LibraryIntent) {
        when (intent) {
            is LibraryIntent.QueryChanged -> query.value = intent.value
            is LibraryIntent.Play -> play(intent.index)
            is LibraryIntent.PlayTrack -> {
                val index = state.value.tracks.indexOfFirst { it.track.id == intent.trackId }
                if (index >= 0) play(index)
            }
            is LibraryIntent.PlayOffline -> {
                val queue = state.value.downloaded
                val index = queue.indexOfFirst { it.track.id == intent.trackId }
                if (index >= 0) {
                    connection.play(
                        queue.map { it.track.toMediaItem(artworkFor(it.track.coverArtId)) },
                        index,
                    )
                }
            }
            is LibraryIntent.PlayNext -> queueTrack(intent.trackId, playNext = true)
            is LibraryIntent.AddToQueue -> queueTrack(intent.trackId, playNext = false)
            LibraryIntent.Sync -> sync()
            is LibraryIntent.ToggleFavorite ->
                viewModelScope.launch {
                    repository.toggleFavorite(intent.trackId, intent.favorite)
                }
            is LibraryIntent.Download -> download(intent.trackId)
            is LibraryIntent.RemoveDownload -> removeDownload(intent.trackId)
            is LibraryIntent.FilterChanged -> {
                filter.value = intent.filter
                viewModelScope.launch {
                    settingsRepository.update {
                        it.copy(ui = it.ui.copy(libraryFilter = intent.filter.name))
                    }
                }
            }
            is LibraryIntent.PlayLocal -> playLocal(intent.index)
            is LibraryIntent.PlayNextLocal -> queueLocal(intent.uri, playNext = true)
            is LibraryIntent.AddToQueueLocal -> queueLocal(intent.uri, playNext = false)
            LibraryIntent.RescanLocal -> rescanLocal()
            is LibraryIntent.SectionChanged -> section.value = intent.section
            is LibraryIntent.TrackSortChanged -> trackSort.value = intent.sort
            is LibraryIntent.PlayAlbum -> playAlbum(intent.albumId)
            is LibraryIntent.PlayArtist -> playArtist(intent.artistId)
            is LibraryIntent.PlayPlaylist -> playPlaylist(intent.playlistId)
            LibraryIntent.ShuffleAll -> shuffleAll()
            LibraryIntent.ShuffleAlbums -> shuffleAlbums()
            LibraryIntent.ShuffleArtists -> shuffleArtists()
            is LibraryIntent.HideTrack -> hideTrack(intent.key, intent.title)
            LibraryIntent.DismissMessage -> dismissMessageOrUndoHide()
        }
    }

    /**
     * Local-only rescan from the Local page: walks the granted device folders for music
     * files and reconciles downloaded server files, without starting a full server sync.
     */
    private fun rescanLocal() {
        if (localLibrary.state.value.scanning) return
        viewModelScope.launch {
            message.value = "Scanning device files and downloads…"
            localLibrary.rescan()
            cacheEvictor.reconcile()
            val onDevice = localLibrary.state.value.tracks.size
            message.value = "Local files rescanned · $onDevice on device"
        }
    }

    private fun hideTrack(key: String, title: String) {
        if (key.isBlank()) return
        val keys = setOf(key)
        viewModelScope.launch {
            settingsRepository.update { current ->
                current.copy(
                    library = current.library.copy(
                        hiddenTrackKeys = current.library.hiddenTrackKeys + keys,
                    ),
                )
            }
        }
        val text = "Hidden \"$title\" · tap to undo"
        lastHiddenKeys = keys
        lastHiddenMessage = text
        message.value = text
    }

    private fun dismissMessageOrUndoHide() {
        val keys = lastHiddenKeys
        if (keys.isNotEmpty() && message.value == lastHiddenMessage) {
            viewModelScope.launch {
                settingsRepository.update { current ->
                    current.copy(
                        library = current.library.copy(
                            hiddenTrackKeys = current.library.hiddenTrackKeys - keys,
                        ),
                    )
                }
            }
            message.value = "Song restored"
            lastHiddenKeys = emptySet()
            lastHiddenMessage = null
        } else {
            message.value = null
        }
    }

    suspend fun colorFor(artwork: Uri?): Color = paletteRepository
        .colorsFor(artwork, settingsRepository.settings.value.ui.albumColorMode)
        .primary

    private fun buildState(
        library: LibraryData,
        control: LibraryControls,
        currentTrackId: String,
        currentIsPlaying: Boolean,
    ): LibraryUiState {
        val q = control.query.trim()
        val section = control.section
        val playingTrack = allTracks.value.firstOrNull { it.isPlayedAs(currentTrackId) }

        // Build only the section that is on screen. Sorting and wrapping every track, album
        // and artist on every playback event tripled the work on a large library and kept
        // three full lists alive in the state.
        val tracksUi = if (section == LibrarySection.TRACKS) {
            val filtered = library.tracks.filter { track ->
                when (control.filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.FAVORITES -> track.isFavorite
                    LibraryFilter.DOWNLOADED -> track.isDownloaded
                }
            }
            sortTracks(filtered.withoutExactDuplicates(), control.sort).map { track ->
                TrackUi(track = track, artworkUri = artworkFor(track.coverArtId))
            }
        } else {
            emptyList()
        }

        val downloadedUi = if (section == LibrarySection.LOCAL) {
            sortTracks(
                library.tracks.filter { track ->
                    track.isDownloaded && (
                        q.isBlank() ||
                            track.title.contains(q, true) ||
                            track.artist.contains(q, true) ||
                            track.album.contains(q, true)
                        )
                }.withoutExactDuplicates(),
                control.sort,
            ).map { track -> TrackUi(track = track, artworkUri = artworkFor(track.coverArtId)) }
        } else {
            emptyList()
        }

        val albumsUi = if (section == LibrarySection.ALBUMS) {
            library.albums
                .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { album: Album -> album.name })
                .map { album -> AlbumUi(album = album, artworkUri = artworkFor(album.coverArtId)) }
        } else {
            emptyList()
        }

        val artistsUi = if (section == LibrarySection.ARTISTS) {
            val albumsByArtistId = library.albums.filterNot { it.artistId.isNullOrBlank() }
                .groupBy { it.artistId!! }
            val albumsByArtistName = library.albums.groupBy { it.artist.trim().lowercase() }
            library.artists
                .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { artist: Artist -> artist.name })
                .map { artist ->
                    val key = artist.name.trim().lowercase()
                    val albums = albumsByArtistId[artist.id] ?: albumsByArtistName[key].orEmpty()
                    val syncedCount = albumsByArtistId[artist.id]?.size
                        ?: albumsByArtistName[key]?.size
                    val resolved = artist.copy(albumCount = syncedCount ?: artist.albumCount)
                    // Portrait first (TheAudioDB), then the server's own artist image, then
                    // the cover of their first album so the row never falls back to a letter.
                    val portrait = library.profiles[artist.id]?.thumbUrl
                    val serverArt = artist.coverArtId?.takeIf { it.isNotBlank() }
                    val albumArt = albums
                        .firstOrNull { !it.coverArtId.isNullOrBlank() }
                        ?.coverArtId
                    ArtistUi(
                        artist = resolved,
                        artworkUri = portrait?.toUri() ?: artworkFor(serverArt ?: albumArt),
                    )
                }
        } else {
            emptyList()
        }

        val playlistsUi = if (section == LibrarySection.PLAYLISTS) {
            library.playlists
                .filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { playlist: Playlist -> playlist.name })
                .map { playlist ->
                    PlaylistUi(
                        playlist = playlist,
                        coverUris = playlist.coverArtIds.mapNotNull(::artworkFor),
                    )
                }
        } else {
            emptyList()
        }

        val favoriteKeys = library.tracks.asSequence()
            .filter { it.isFavorite }
            .flatMap { track ->
                sequenceOf(track.id, track.localUri.orEmpty(), track.canonicalId.orEmpty())
            }
            .filter { it.isNotBlank() }
            .toSet()

        return LibraryUiState(
            tracks = tracksUi,
            downloaded = downloadedUi,
            favoriteKeys = favoriteKeys,
            albums = albumsUi,
            artists = artistsUi,
            playlists = playlistsUi,
            query = control.query,
            isSyncing = control.syncing,
            message = control.message,
            filter = control.filter,
            section = control.section,
            trackSort = control.sort,
            artistCount = library.artists.size,
            currentTrackId = playingTrack?.id ?: currentTrackId,
            currentMediaId = currentTrackId,
            currentAlbumId = playingTrack?.albumId,
            currentArtistId = playingTrack?.artistId,
            currentIsPlaying = currentIsPlaying,
        )
    }

    init {
        viewModelScope.launch {
            syncCoordinator.state.collect { status ->
                syncing.value = status.running
                if (status.message != null) message.value = status.message
            }
        }
        viewModelScope.launch {
            val saved = settingsRepository.settings.first().ui.libraryFilter
            // LOCAL used to be a track filter; it is a section of its own now. Migrate once.
            if (saved == "LOCAL") {
                section.value = LibrarySection.LOCAL
                filter.value = LibraryFilter.ALL
                settingsRepository.update {
                    it.copy(ui = it.ui.copy(libraryFilter = LibraryFilter.ALL.name))
                }
            } else {
                // The Offline pill moved under Local → Server downloads.
                val restored = runCatching { LibraryFilter.valueOf(saved) }
                    .getOrDefault(LibraryFilter.ALL)
                filter.value = if (restored == LibraryFilter.DOWNLOADED) {
                    LibraryFilter.ALL
                } else {
                    restored
                }
            }
            if (local.value.tracks.isEmpty() && local.value.folders.isNotEmpty()) {
                localLibrary.rescan()
            }
        }
    }

    /** Plays the on-device list from [index] onwards, straight from the granted folders. */
    private fun playLocal(index: Int) {
        val items = local.value.tracks.map { it.toMediaItem() }
        if (items.isEmpty()) return
        connection.play(items, index.coerceIn(0, items.lastIndex))
    }

    /** Queue one on-device file without leaving the Library. */
    private fun queueLocal(uri: String, playNext: Boolean) {
        val track = local.value.tracks.firstOrNull { it.uri == uri } ?: return
        val item = track.toMediaItem()
        if (playNext) {
            connection.playNext(listOf(item))
            message.value = "Playing next: ${track.title}"
        } else {
            connection.addToQueue(listOf(item))
            message.value = "Added to queue: ${track.title}"
        }
    }

    private fun play(index: Int) {
        val tracks = state.value.tracks
        if (tracks.isEmpty()) return
        connection.play(tracks.map { it.track.toMediaItem(artworkFor(it.track.coverArtId)) }, index)
        tracks.getOrNull(index + 1)?.artworkUri?.let(imageLoader::preload)
    }

    /** Queue one library song without disturbing what is already playing. */
    private fun queueTrack(trackId: String, playNext: Boolean) {
        val track = allTracks.value.firstOrNull { it.id == trackId } ?: return
        val item = track.toMediaItem(artworkFor(track.coverArtId))
        if (playNext) {
            connection.playNext(listOf(item))
            message.value = "Playing next: ${track.title}"
        } else {
            connection.addToQueue(listOf(item))
            message.value = "Added to queue: ${track.title}"
        }
    }

    private fun playAlbum(albumId: String) {
        val tracks = albumOrder(allTracks.value.filter { it.albumId == albumId })
        if (tracks.isEmpty()) return
        connection.play(tracks.map { it.toMediaItem(artworkFor(it.coverArtId)) }, 0)
        tracks.getOrNull(1)?.coverArtId?.let { imageLoader.preload(artworkFor(it)) }
    }

    private fun playArtist(artistId: String) {
        val tracks = sortTracks(
            allTracks.value.filter { it.artistId == artistId },
            TrackSort.ARTIST,
        )
        if (tracks.isEmpty()) return
        connection.play(tracks.map { it.toMediaItem(artworkFor(it.coverArtId)) }, 0)
        tracks.getOrNull(1)?.coverArtId?.let { imageLoader.preload(artworkFor(it)) }
    }

    private fun playPlaylist(playlistId: String) {
        viewModelScope.launch {
            val tracks = repository.observePlaylistTracks(playlistId).first()
            if (tracks.isEmpty()) return@launch
            connection.play(tracks.map { it.toMediaItem(artworkFor(it.coverArtId)) }, 0)
            tracks.getOrNull(1)?.coverArtId?.let { imageLoader.preload(artworkFor(it)) }
        }
    }

    private fun shuffleAll() {
        val tracks = state.value.tracks
        if (tracks.isEmpty()) return
        connection.playShuffled(tracks.map { it.track.toMediaItem(artworkFor(it.track.coverArtId)) })
    }

    private fun shuffleAlbums() {
        val albumIds = state.value.albums.map { it.album.id }.toSet()
        val tracks = allTracks.value.filter { it.albumId in albumIds }
        if (tracks.isEmpty()) return
        connection.playShuffled(tracks.map { it.toMediaItem(artworkFor(it.coverArtId)) })
    }

    private fun shuffleArtists() {
        val artistIds = state.value.artists.map { it.artist.id }.toSet()
        val tracks = allTracks.value.filter { it.artistId in artistIds }
        if (tracks.isEmpty()) return
        connection.playShuffled(tracks.map { it.toMediaItem(artworkFor(it.coverArtId)) })
    }

    /**
     * Secret behind a five-second hold on the settings gear: a shuffled "Lucky dip" of
     * liked songs, falling back to the visible library when nothing is liked yet.
     */
    fun playLuckyDip(): String {
        val tracks = state.value.tracks
        if (tracks.isEmpty()) return "Nothing in the library yet"
        val liked = tracks.filter { it.track.isFavorite }
        val pick = if (liked.isNotEmpty()) liked else tracks
        connection.playShuffled(pick.map { it.track.toMediaItem(artworkFor(it.track.coverArtId)) })
        return if (liked.isNotEmpty()) "Lucky dip · ${liked.size} liked songs"
        else "Lucky dip · shuffling ${tracks.size} songs"
    }

    private fun sync() {
        // The coordinator owns the job, so leaving the page no longer cancels the sync.
        syncCoordinator.start()
    }

    private fun download(trackId: String) {
        viewModelScope.launch {
            message.value = when (val result = repository.downloadTrack(trackId)) {
                is AppResult.Success -> "Downloaded for offline playback"
                is AppResult.Failure -> result.error.message
            }
        }
    }

    private fun removeDownload(trackId: String) {
        viewModelScope.launch {
            repository.removeDownload(trackId)
            message.value = "Removed download"
        }
    }

    private fun artworkFor(coverArtId: String?): Uri? = coverArtId?.let { id ->
        runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
    }
}

private data class ControlsBase(
    val query: String,
    val syncing: Boolean,
    val message: String?,
    val filter: LibraryFilter,
    val section: LibrarySection,
)
