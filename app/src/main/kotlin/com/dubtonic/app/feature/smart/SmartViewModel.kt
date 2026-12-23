package com.dubtonic.app.feature.smart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import androidx.core.net.toUri
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.playback.toMediaItem
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SmartResult(val track: Track, val score: Float)

enum class SmartMode { SEARCH, MOOD, SIMILAR }

data class SmartUiState(
    val query: String = "",
    val mode: SmartMode = SmartMode.SEARCH,
    val heading: String = "",
    val results: List<SmartResult> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
)

/**
 * Drives the Smart Library screen: model download/indexing status, semantic queries, mood
 * filters and "more like this". All ranking happens in [SmartIndex]; this only maps hits
 * back to the track rows the list renders.
 */
@HiltViewModel
class SmartViewModel @Inject constructor(
    private val index: SmartIndex,
    private val connection: PlaybackConnection,
    private val urls: SubsonicUrls,
    private val repository: com.dubtonic.app.domain.repository.MusicRepository,
) : ViewModel() {

    val status: StateFlow<SmartStatus> = index.status
    val moods: List<SmartMood> = index.moods

    private val _state = MutableStateFlow(SmartUiState())
    val state: StateFlow<SmartUiState> = _state.asStateFlow()

    private var tracksById: Map<String, Track> = emptyMap()
    private var searchJob: Job? = null

    init {
        if (index.status.value.ready) loadTracks()
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value, mode = SmartMode.SEARCH, error = null) }
        searchJob?.cancel()
        val query = value.trim()
        if (query.length < 2) {
            _state.update { it.copy(results = emptyList(), loading = false) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(280)
            runSearch(query)
        }
    }

    fun submit() {
        val query = _state.value.query.trim()
        if (query.length >= 2) {
            searchJob?.cancel()
            viewModelScope.launch { runSearch(query) }
        }
    }

    fun mood(mood: SmartMood) {
        viewModelScope.launch {
            _state.update {
                it.copy(mode = SmartMode.MOOD, heading = mood.label, loading = true, error = null)
            }
            ensureTracks()
            val hits = runCatching { index.mood(mood.label) }.getOrDefault(emptyList())
            _state.update { it.copy(results = map(hits), loading = false) }
        }
    }

    fun moreLike(track: Track) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    mode = SmartMode.SIMILAR,
                    heading = "More like ${track.title}",
                    loading = true,
                    error = null,
                )
            }
            ensureTracks()
            val hits = runCatching { index.moreLike(track.id) }.getOrDefault(emptyList())
            _state.update { it.copy(results = map(hits), loading = false) }
        }
    }

    fun clearResults() {
        searchJob?.cancel()
        _state.update {
            it.copy(
                query = "",
                mode = SmartMode.SEARCH,
                heading = "",
                results = emptyList(),
                loading = false,
            )
        }
    }

    fun enable() {
        viewModelScope.launch {
            _state.update { it.copy(error = null) }
            val problem = index.enable()
            if (problem != null) {
                _state.update { it.copy(error = problem) }
            } else {
                loadTracks()
            }
        }
    }

    fun rebuild() {
        viewModelScope.launch {
            val problem = index.rebuild()
            if (problem != null) _state.update { it.copy(error = problem) }
        }
    }

    fun removeModel() {
        viewModelScope.launch {
            index.remove()
            tracksById = emptyMap()
            _state.value = SmartUiState()
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun artUri(coverArtId: String?): Uri? = coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
        runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
    }

    /** Plays the current result list from [track], keeping semantic order as the queue. */
    fun play(track: Track) {
        val queue = _state.value.results.map { it.track }
        if (queue.isEmpty()) return
        val start = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        connection.play(queue.map { it.toMediaItem(artUri(it.coverArtId)) }, start)
    }

    /** Ensures the id→track map exists before hits are mapped, so the first mood works. */
    private suspend fun ensureTracks() {
        if (tracksById.isEmpty()) {
            tracksById = index.tracks().associateBy { it.id }
        }
    }

    /** Creates a playlist from the current smart results. */
    fun saveResultsAsPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val tracks = _state.value.results.map { it.track }
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val playlistId = runCatching {
                repository.createPlaylist(
                    com.dubtonic.app.domain.repository.PlaylistSpec(name = trimmed),
                )
            }.getOrNull()
            if (playlistId == null) {
                _state.update { it.copy(notice = "Could not create the playlist") }
                return@launch
            }
            runCatching {
                repository.addTracksToPlaylist(playlistId, tracks.map { it.id })
            }
            _state.update { it.copy(notice = "Saved ${tracks.size} tracks to $trimmed") }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun loadTracks() {
        viewModelScope.launch {
            tracksById = index.tracks().associateBy { it.id }
            // Re-run whatever the user was looking at with the freshly loaded rows.
            val current = _state.value
            if (current.results.isNotEmpty()) {
                _state.update {
                    it.copy(results = it.results.mapNotNull { result ->
                        tracksById[result.track.id]?.let { track -> SmartResult(track, result.score) }
                    })
                }
            }
        }
    }

    private suspend fun runSearch(query: String) {
        _state.update {
            it.copy(mode = SmartMode.SEARCH, heading = "", loading = true, error = null)
        }
        ensureTracks()
        val hits = runCatching { index.search(query) }
            .onFailure { error ->
                _state.update { it.copy(error = error.message ?: "Search failed") }
            }
            .getOrDefault(emptyList())
        _state.update {
            it.copy(
                results = map(hits),
                loading = false,
                error = if (!index.status.value.ready) {
                    "Enable Smart Library to search inside your songs"
                } else {
                    it.error
                },
            )
        }
    }

    private fun map(hits: List<SmartHit>): List<SmartResult> = hits.mapNotNull { hit ->
        tracksById[hit.trackId]?.let { SmartResult(it, hit.score) }
    }
}
