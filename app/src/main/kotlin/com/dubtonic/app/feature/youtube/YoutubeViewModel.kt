package com.dubtonic.app.feature.youtube

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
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
    val libraryLoading: Boolean = false,
    val libraryError: String? = null,
    val openPlaylist: YoutubePlaylist? = null,
    val playlistTracks: List<YoutubeTrack> = emptyList(),
    val playlistLoading: Boolean = false,
    val playlistError: String? = null,
    val connected: Boolean = false,
    val accountName: String? = null,
    val notice: String? = null,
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
                _state.update { it.copy(connected = connected) }
                if (connected) {
                    refreshLibrary()
                    repository.refreshAccountName()
                }
            }
        }
        viewModelScope.launch {
            repository.accountName.collect { name ->
                _state.update { it.copy(accountName = name) }
            }
        }
    }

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

    fun refreshLibrary() {
        if (!repository.connected.value) {
            _state.update { it.copy(library = emptyList(), libraryLoading = false) }
            return
        }
        if (_state.value.libraryLoading) return
        viewModelScope.launch {
            _state.update { it.copy(libraryLoading = true, libraryError = null) }
            val result = runCatching { repository.library() }
            _state.update {
                it.copy(
                    library = result.getOrDefault(emptyList()),
                    libraryLoading = false,
                    libraryError = result.exceptionOrNull()?.let(::friendlyError),
                )
            }
        }
    }

    fun openPlaylist(playlist: YoutubePlaylist) {
        _state.update {
            it.copy(
                openPlaylist = playlist,
                playlistTracks = emptyList(),
                playlistLoading = true,
                playlistError = null,
            )
        }
        viewModelScope.launch {
            val result = runCatching { repository.playlist(playlist.browseId) }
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
