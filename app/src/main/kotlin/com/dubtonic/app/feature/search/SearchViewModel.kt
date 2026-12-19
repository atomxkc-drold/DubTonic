package com.dubtonic.app.feature.search

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.data.repository.YoutubeMusicRepository
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.playback.toMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One search box, two catalogues: the synced library and YouTube Music. */
data class SearchUiState(
    val query: String = "",
    val history: List<String> = emptyList(),
    val server: List<Track> = emptyList(),
    val youtube: List<YoutubeTrack> = emptyList(),
    val serverLoading: Boolean = false,
    val youtubeLoading: Boolean = false,
    val youtubeError: String? = null,
    val hasYoutubeSession: Boolean = false,
    val searched: Boolean = false,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val youtube: YoutubeMusicRepository,
    private val settings: SettingsRepository,
    private val connection: PlaybackConnection,
    private val urls: SubsonicUrls,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            settings.settings.collect { saved ->
                _state.update { it.copy(history = saved.ui.searchHistory) }
            }
        }
        viewModelScope.launch {
            youtube.connected.collect { connected ->
                _state.update { it.copy(hasYoutubeSession = connected) }
            }
        }
    }

    fun onQueryChange(value: String) {
        _state.update { it.copy(query = value) }
        schedule(value)
    }

    /** Keyboard action: search now and remember the term. */
    fun submit() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        remember(query)
        schedule(query, immediate = true)
    }

    fun useHistory(term: String) {
        _state.update { it.copy(query = term) }
        remember(term)
        schedule(term, immediate = true)
    }

    fun clearQuery() {
        searchJob?.cancel()
        _state.update {
            it.copy(
                query = "",
                server = emptyList(),
                youtube = emptyList(),
                serverLoading = false,
                youtubeLoading = false,
                youtubeError = null,
                searched = false,
            )
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            settings.update { it.copy(ui = it.ui.copy(searchHistory = emptyList())) }
        }
    }

    fun playServer(track: Track) {
        val queue = _state.value.server
        if (queue.isEmpty()) return
        val start = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        connection.play(queue.map { it.toMediaItem(artUri(it.coverArtId)) }, start)
    }

    /** Queues the whole server half of the results from the top. */
    fun playAllServer() {
        val queue = _state.value.server
        if (queue.isEmpty()) return
        connection.play(queue.map { it.toMediaItem(artUri(it.coverArtId)) })
    }

    /**
     * YouTube results join the same queue as everything else. The rows are written to the
     * tracks table first, so the Now Playing screen can load favourite/rating/history
     * state through the normal repository.
     */
    fun playYoutube(result: YoutubeTrack) {
        val queue = _state.value.youtube
        if (queue.isEmpty()) return
        val start = queue.indexOfFirst { it.videoId == result.videoId }.coerceAtLeast(0)
        remember(_state.value.query.trim())
        viewModelScope.launch {
            val tracks = youtube.rememberAll(queue)
            if (tracks.isEmpty()) return@launch
            connection.play(
                tracks.map { it.toMediaItem(it.coverArtId?.let(::artUri)) },
                startIndex = start.coerceIn(0, tracks.lastIndex),
            )
        }
    }

    fun playAllYoutube() {
        val queue = _state.value.youtube
        if (queue.isEmpty()) return
        remember(_state.value.query.trim())
        viewModelScope.launch {
            val tracks = youtube.rememberAll(queue)
            if (tracks.isEmpty()) return@launch
            connection.play(tracks.map { it.toMediaItem(it.coverArtId?.let(::artUri)) })
        }
    }

    fun artUri(coverArtId: String?): Uri? = coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
        runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
    }

    private fun schedule(raw: String, immediate: Boolean = false) {
        searchJob?.cancel()
        val query = raw.trim()
        if (query.length < 2) {
            _state.update {
                it.copy(
                    server = emptyList(),
                    youtube = emptyList(),
                    serverLoading = false,
                    youtubeLoading = false,
                    youtubeError = null,
                    searched = false,
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            if (!immediate) delay(DEBOUNCE_MS)
            _state.update {
                it.copy(
                    serverLoading = true,
                    youtubeLoading = true,
                    youtubeError = null,
                    searched = true,
                )
            }
            launch { runServer(query) }
            runYoutube(query)
        }
    }

    private suspend fun runServer(query: String) {
        try {
            val tracks = repository.search(query).first()
            _state.update { it.copy(server = tracks.take(40), serverLoading = false) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            _state.update { it.copy(server = emptyList(), serverLoading = false) }
        }
    }

    private suspend fun runYoutube(query: String) {
        try {
            val results = youtube.search(query)
            _state.update { it.copy(youtube = results, youtubeLoading = false, youtubeError = null) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            _state.update {
                it.copy(
                    youtube = emptyList(),
                    youtubeLoading = false,
                    youtubeError = failure.message ?: "YouTube Music is unavailable",
                )
            }
        }
    }

    private fun remember(term: String) {
        val query = term.trim()
        if (query.isEmpty()) return
        viewModelScope.launch {
            settings.update { saved ->
                val history = (listOf(query) + saved.ui.searchHistory)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(MAX_HISTORY)
                saved.copy(ui = saved.ui.copy(searchHistory = history))
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 350L
        const val MAX_HISTORY = 12
    }
}
