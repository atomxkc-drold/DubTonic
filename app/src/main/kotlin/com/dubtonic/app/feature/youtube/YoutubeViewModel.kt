package com.dubtonic.app.feature.youtube

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.data.connectivity.ConnectivityMonitor
import com.dubtonic.app.data.remote.youtube.YoutubeMood
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
import com.dubtonic.app.data.remote.youtube.YoutubeShelf
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.data.repository.YoutubeMusicRepository
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.playback.toMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class YoutubeUiState(
    val query: String = "",
    val searching: Boolean = false,
    val searchResults: List<YoutubeTrack> = emptyList(),
    val library: List<YoutubePlaylist> = emptyList(),
    /** Playlist browseIds pinned above the rest of the YT Music library, in pin order. */
    val pinnedIds: List<String> = emptyList(),
    val libraryLoading: Boolean = false,
    val libraryError: String? = null,
    val openPlaylist: YoutubePlaylist? = null,
    val playlistTracks: List<YoutubeTrack> = emptyList(),
    val playlistLoading: Boolean = false,
    val playlistError: String? = null,
    val connected: Boolean = false,
    val accountName: String? = null,
    val accountAvatar: String? = null,
    val notice: String? = null,
    /** Local history shelves for the YouTube Music home. */
    val recentTracks: List<YoutubeTrack> = emptyList(),
    val favoriteTracks: List<YoutubeTrack> = emptyList(),
    /** Real YouTube Music home shelves (Today's hits, holiday, personalised mixes…). */
    val homeShelves: List<YoutubeShelf> = emptyList(),
    val homeLoading: Boolean = false,
    val homeError: String? = null,
    /** Explore tab: new releases, trending songs, charts and mood/genre categories. */
    val exploreShelves: List<YoutubeShelf> = emptyList(),
    val exploreMoods: List<YoutubeMood> = emptyList(),
    val exploreLoading: Boolean = false,
    val exploreError: String? = null,
    val openMood: YoutubeMood? = null,
    val moodPlaylists: List<YoutubePlaylist> = emptyList(),
    val moodLoading: Boolean = false,
    val moodError: String? = null,
)

/**
 * One native YouTube Music surface: the signed-in library, a song search, and playlists.
 * Every tap becomes a normal media-session queue, so the rest of the app never needs to
 * know that the track came from Google instead of Subsonic.
 */
@HiltViewModel
class YoutubeViewModel @Inject constructor(
    private val repository: YoutubeMusicRepository,
    private val connection: PlaybackConnection,
    private val connectivity: ConnectivityMonitor,
) : ViewModel() {

    private val _state = MutableStateFlow(YoutubeUiState(connected = repository.connected.value))
    val state: StateFlow<YoutubeUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    /** Filled hearts for the YT lists; the rows live in the shared tracks table. */
    val favoriteIds: StateFlow<Set<String>> = repository.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _playlistTrackId = MutableStateFlow<String?>(null)
    /** Set while the Add-to-playlist sheet is open for a YouTube song. */
    val playlistTrackId: StateFlow<String?> = _playlistTrackId.asStateFlow()

    init {
        viewModelScope.launch {
            repository.connected.collect { connected ->
                _state.update { current ->
                    if (connected) {
                        current.copy(connected = true)
                    } else {
                        // Drop the previous account's playlists as soon as the session ends.
                        current.copy(
                            connected = false,
                            library = emptyList(),
                            libraryLoading = false,
                            libraryError = null,
                            openPlaylist = null,
                            playlistTracks = emptyList(),
                            playlistLoading = false,
                            playlistError = null,
                        )
                    }
                }
                if (connected) {
                    refreshLibrary()
                    repository.refreshAccountName()
                    refreshHome()
                    refreshExplore()
                }
            }
        }
        refreshHome()
        refreshExplore()
        viewModelScope.launch {
            repository.accountName.collect { name ->
                _state.update { it.copy(accountName = name) }
            }
        }
        viewModelScope.launch {
            repository.accountAvatar.collect { avatar ->
                _state.update { it.copy(accountAvatar = avatar) }
            }
        }
        viewModelScope.launch {
            repository.pinnedPlaylists.collect { pins ->
                _state.update { it.copy(pinnedIds = pins) }
            }
        }
        viewModelScope.launch {
            repository.observeRecentlyPlayedTracks().collect { tracks ->
                _state.update { it.copy(recentTracks = tracks) }
            }
        }
        viewModelScope.launch {
            repository.observeFavoriteTracks().collect { tracks ->
                _state.update { it.copy(favoriteTracks = tracks) }
            }
        }
    }

    /** Returns false when 5 playlists are already pinned and this one is not. */
    fun togglePinnedPlaylist(browseId: String): Boolean =
        repository.togglePinnedPlaylist(browseId)

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        scheduleSearch(value)
    }

    fun submitSearch() {
        scheduleSearch(_state.value.query, immediate = true)
    }

    fun clearSearch() {
        searchJob?.cancel()
        _state.update {
            it.copy(query = "", searchResults = emptyList(), searching = false)
        }
    }

    fun refreshLibrary(force: Boolean = false) {
        if (!repository.connected.value) {
            _state.update { it.copy(library = emptyList(), libraryLoading = false) }
            return
        }
        if (_state.value.libraryLoading) return
        viewModelScope.launch {
            _state.update { it.copy(libraryLoading = true, libraryError = null) }
            val result = runCatching { repository.library(force) }
            _state.update {
                it.copy(
                    library = result.getOrDefault(it.library),
                    libraryLoading = false,
                    libraryError = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    fun refreshHome(force: Boolean = false) {
        if (_state.value.homeLoading) return
        viewModelScope.launch {
            _state.update { it.copy(homeLoading = true, homeError = null) }
            val result = runCatching { repository.home(force) }
            _state.update {
                it.copy(
                    homeShelves = result.getOrDefault(it.homeShelves),
                    homeLoading = false,
                    homeError = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    fun refreshExplore(force: Boolean = false) {
        if (_state.value.exploreLoading) return
        viewModelScope.launch {
            _state.update { it.copy(exploreLoading = true, exploreError = null) }
            val result = runCatching { repository.explore(force) }
            _state.update { current ->
                val value = result.getOrNull()
                current.copy(
                    exploreShelves = value?.shelves?.takeIf { it.isNotEmpty() } ?: current.exploreShelves,
                    exploreMoods = value?.moods?.takeIf { it.isNotEmpty() } ?: current.exploreMoods,
                    exploreLoading = false,
                    exploreError = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    fun openMood(mood: YoutubeMood, force: Boolean = false) {
        _state.update {
            it.copy(
                openMood = mood,
                moodPlaylists = emptyList(),
                moodLoading = true,
                moodError = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching { repository.moodPlaylists(mood, force) }
            _state.update { current ->
                if (current.openMood != mood) {
                    current
                } else {
                    current.copy(
                        moodPlaylists = result.getOrDefault(emptyList()),
                        moodLoading = false,
                        moodError = result.exceptionOrNull()?.let(::friendlyError),
                    )
                }
            }
        }
    }

    fun closeMood() {
        _state.update {
            it.copy(
                openMood = null,
                moodPlaylists = emptyList(),
                moodLoading = false,
                moodError = null,
            )
        }
    }

    fun playExploreTrack(track: YoutubeTrack) {
        val shelf = _state.value.exploreShelves.firstOrNull { candidate ->
            candidate.tracks.any { it.videoId == track.videoId }
        }
        queueFrom(shelf?.tracks ?: listOf(track), track)
    }

    fun playExploreShelf(shelf: YoutubeShelf) {
        if (shelf.tracks.isEmpty()) return
        queueFrom(shelf.tracks, shelf.tracks.first())
    }

    fun playHomeTrack(track: YoutubeTrack) {
        val shelf = _state.value.homeShelves.firstOrNull { candidate ->
            candidate.tracks.any { it.videoId == track.videoId }
        }
        queueFrom(shelf?.tracks ?: listOf(track), track)
    }

    fun openPlaylist(playlist: YoutubePlaylist, force: Boolean = false) {
        _state.update {
            it.copy(
                openPlaylist = playlist,
                playlistTracks = emptyList(),
                playlistLoading = true,
                playlistError = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching { repository.playlist(playlist.browseId, force) }
            _state.update {
                it.copy(
                    playlistTracks = result.getOrDefault(emptyList()),
                    playlistLoading = false,
                    playlistError = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    fun closePlaylist() {
        _state.update {
            it.copy(openPlaylist = null, playlistTracks = emptyList(), playlistError = null)
        }
    }

    fun playSearchResult(track: YoutubeTrack) {
        val queue = _state.value.searchResults
        queueFrom(queue, track)
    }

    fun playAllSearchResults() {
        val queue = _state.value.searchResults
        if (queue.isEmpty()) return
        queueFrom(queue, queue.first())
    }

    fun playPlaylistTrack(track: YoutubeTrack) {
        val queue = _state.value.playlistTracks
        queueFrom(queue, track)
    }

    fun playAllPlaylist() {
        val queue = _state.value.playlistTracks
        if (queue.isEmpty()) return
        queueFrom(queue, queue.first())
    }

    fun playRecentTrack(track: YoutubeTrack) {
        queueFrom(_state.value.recentTracks, track)
    }

    fun playFavoriteTrack(track: YoutubeTrack) {
        queueFrom(_state.value.favoriteTracks, track)
    }

    fun playRecentAll() {
        val queue = _state.value.recentTracks
        if (queue.isEmpty()) return
        queueFrom(queue, queue.first())
    }

    fun playFavoritesAll() {
        val queue = _state.value.favoriteTracks
        if (queue.isEmpty()) return
        queueFrom(queue, queue.first())
    }

    fun toggleFavorite(track: YoutubeTrack) = viewModelScope.launch {
        val remembered = repository.remember(track)
        repository.setFavorite(remembered.id, !remembered.isFavorite)
    }

    fun playNext(track: YoutubeTrack) = viewModelScope.launch {
        val remembered = repository.remember(track)
        connection.playNext(listOf(remembered.toMediaItem(remembered.coverArtUri())))
    }

    fun addToQueue(track: YoutubeTrack) = viewModelScope.launch {
        val remembered = repository.remember(track)
        connection.addToQueue(listOf(remembered.toMediaItem(remembered.coverArtUri())))
    }

    /** Remembers the row first, so the playlist add can resolve its media id. */
    fun requestAddToPlaylist(track: YoutubeTrack) = viewModelScope.launch {
        repository.remember(track)
        _playlistTrackId.value = track.mediaId
    }

    fun clearPlaylistRequest() {
        _playlistTrackId.value = null
    }

    private fun com.dubtonic.app.core.model.Track.coverArtUri() =
        coverArtId?.takeIf { it.isNotBlank() }?.toUri()

    /** Called after the settings dialog saves cookies, so the screen fills without a restart. */
    fun onCookiesImported() {
        viewModelScope.launch {
            repository.refreshAccountName()
            refreshLibrary()
        }
    }

    /** Paste and validate a music.youtube.com cookie export from this screen. */
    fun importYoutubeCookies(raw: String) {
        viewModelScope.launch {
            val imported = runCatching { repository.importCookies(raw) }.getOrDefault(false)
            _state.update {
                it.copy(
                    notice = if (imported) null else "Those cookies did not sign in. Copy a fresh music.youtube.com cookie export.",
                )
            }
            if (imported) {
                repository.refreshAccountName()
                refreshLibrary()
                refreshHome()
                refreshExplore()
            }
        }
    }

    /** Clear the stored YouTube Music session. */
    fun clearYoutubeAccount() {
        repository.clearCookies()
        _state.update {
            it.copy(
                notice = "Signed out of YouTube Music.",
                connected = false,
                accountName = null,
                library = emptyList(),
                libraryLoading = false,
                libraryError = null,
                openPlaylist = null,
                playlistTracks = emptyList(),
                playlistError = null,
            )
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun queueFrom(source: List<YoutubeTrack>, start: YoutubeTrack) {
        if (source.isEmpty()) return
        val index = source.indexOfFirst { it.videoId == start.videoId }.coerceAtLeast(0)
        viewModelScope.launch {
            val tracks = repository.rememberAll(source)
            if (tracks.isEmpty()) return@launch
            connection.play(
                tracks.map { track ->
                    track.toMediaItem(
                        artworkUri = track.coverArtId?.takeIf { it.isNotBlank() }?.toUri(),
                        resolvedSource = AudioSourceType.YT_MUSIC,
                    )
                },
                startIndex = index.coerceIn(0, tracks.lastIndex),
            )
        }
    }

    private fun scheduleSearch(raw: String, immediate: Boolean = false) {
        searchJob?.cancel()
        val query = raw.trim()
        if (query.length < 2) {
            _state.update { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            if (!immediate) delay(DEBOUNCE_MS)
            if (!connectivity.isOnline()) {
                _state.update {
                    it.copy(
                        searching = false,
                        searchResults = emptyList(),
                        notice = "You're offline — connect to search YouTube Music",
                    )
                }
                return@launch
            }
            _state.update { it.copy(searching = true) }
            val result = runCatching { repository.search(query) }
            _state.update {
                it.copy(
                    searchResults = result.getOrDefault(emptyList()),
                    searching = false,
                    notice = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    private fun friendlyError(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: "YouTube Music is unavailable"

    private companion object {
        const val DEBOUNCE_MS = 350L
    }
}
