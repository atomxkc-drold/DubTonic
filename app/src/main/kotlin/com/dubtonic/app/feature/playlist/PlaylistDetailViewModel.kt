package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.data.playlist.PlaylistCoverStore
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.PlaylistSpec
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.detail.toMediaItem
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val covers: PlaylistCoverStore,
    private val connection: PlaybackConnection,
    private val paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val playlistId = MutableStateFlow("")

    val playlist: StateFlow<Playlist?> = playlistId
        .flatMapLatest { id ->
            if (id.isBlank()) kotlinx.coroutines.flow.flowOf(null)
            else repository.observePlaylist(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tracks: StateFlow<List<Track>> = playlistId
        .flatMapLatest { id ->
            if (id.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
            else repository.observePlaylistTracks(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val genres: StateFlow<List<String>> = repository.observeTracks()
        .map(::distinctGenres)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val libraryTracks: StateFlow<List<Track>> = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val serverAvailable: Boolean = repository.serverConfigured()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun bindPlaylist(id: String) {
        if (playlistId.value != id) playlistId.value = id
    }

    fun clearMessage() {
        _message.value = null
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun artUri(coverArtId: String?): Uri? =
        coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
            runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
        }

    fun coverUris(): List<Uri> =
        playlist.value?.coverArtIds.orEmpty().mapNotNull(::artUri)

    suspend fun coverColor(): androidx.compose.ui.graphics.Color {
        val uri = playlist.value?.coverImagePath?.takeIf { it.isNotBlank() }?.let {
            Uri.fromFile(File(it))
        } ?: coverUris().firstOrNull()
        return paletteRepository
            .colorsFor(uri, settingsRepository.settings.value.ui.albumColorMode)
            .primary
    }

    fun play(index: Int) {
        val items = tracks.value.map { it.toMediaItem(urls) }
        if (index !in items.indices) return
        connection.play(items, index)
    }

    fun playAll(shuffle: Boolean) {
        val items = tracks.value.map { it.toMediaItem(urls) }
        if (items.isEmpty()) return
        if (shuffle) connection.playShuffled(items) else connection.play(items, 0)
    }

    fun playNext(track: Track) {
        connection.playNext(listOf(track.toMediaItem(urls)))
    }

    fun addToQueue(track: Track) {
        connection.addToQueue(listOf(track.toMediaItem(urls)))
    }

    fun removeTrack(track: Track) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId.value, track.id)
            _message.value = "Removed ${track.title}"
        }
    }

    fun addTracks(trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            val outcome = repository.addTracksToPlaylist(playlistId.value, trackIds)
            _message.value = when {
                outcome.added == 0 && outcome.blockedByLimit > 0 -> "Playlist is full"
                outcome.added == 0 && outcome.duplicates > 0 -> "Already in playlist"
                outcome.blockedByLimit > 0 ->
                    "Added ${outcome.added}; ${outcome.blockedByLimit} didn't fit"
                else -> "Added ${outcome.added} track(s)"
            }
        }
    }

    fun moveTrack(track: Track, offset: Int) {
        val ids = tracks.value.map { it.id }
        val from = ids.indexOf(track.id)
        if (from < 0) return
        val to = (from + offset).coerceIn(0, ids.lastIndex)
        if (to == from) return
        viewModelScope.launch {
            repository.movePlaylistTrack(playlistId.value, from, to)
        }
    }

    fun update(draft: PlaylistDraft) {
        val id = playlistId.value
        if (id.isBlank()) return
        viewModelScope.launch {
            val updated = repository.updatePlaylist(
                id,
                PlaylistSpec(
                    name = draft.name,
                    genre = draft.genre,
                    autofill = draft.autofill,
                    maxSongs = draft.maxSongs,
                )
            )
            if (!updated) {
                _message.value = "This playlist is read-only"
                return@launch
            }
            when {
                draft.clearCover -> repository.setPlaylistCover(id, null)
                draft.coverUri != null -> covers.import(draft.coverUri, id)?.let { path ->
                    repository.setPlaylistCover(id, path)
                }
            }
            var pushNote = ""
            if (draft.pushToServer && repository.serverConfigured()) {
                pushNote = when (val result = repository.pushPlaylist(id)) {
                    is AppResult.Success -> " · pushed to the server"
                    is AppResult.Failure -> " · server push failed: ${result.error.message}"
                }
            }
            _message.value = "Playlist saved$pushNote"
        }
    }

    fun pushToServer() {
        viewModelScope.launch {
            _message.value = when (val result = repository.pushPlaylist(playlistId.value)) {
                is AppResult.Success -> "Pushed to the server"
                is AppResult.Failure -> "Push failed: ${result.error.message}"
            }
        }
    }

    fun delete(deleteRemote: Boolean, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val result = repository.deletePlaylist(playlistId.value, deleteRemote)
            if (result is AppResult.Failure) {
                _message.value = "Deleted locally; server delete failed: ${result.error.message}"
            }
            onDeleted()
        }
    }

    fun copyToLocal(onCreated: (String) -> Unit) {
        val source = playlist.value ?: return
        val ids = tracks.value.map { it.id }
        viewModelScope.launch {
            val id = repository.createPlaylist(
                PlaylistSpec(name = "${source.name} copy")
            )
            repository.addTracksToPlaylist(id, ids)
            onCreated(id)
        }
    }

    suspend fun exportText(): AppResult<String> =
        repository.exportPlaylistM3u8(playlistId.value)
}
