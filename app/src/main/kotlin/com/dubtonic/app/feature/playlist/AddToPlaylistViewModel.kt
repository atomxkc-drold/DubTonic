package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.data.playlist.PlaylistCoverStore
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.PlaylistSpec
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AddToPlaylistViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val covers: PlaylistCoverStore,
) : ViewModel() {

    val playlists: StateFlow<List<Playlist>> = repository.observeUserPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val genres: StateFlow<List<String>> = repository.observeTracks()
        .map(::distinctGenres)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val serverAvailable: Boolean = repository.serverConfigured()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun artUri(coverArtId: String?): Uri? =
        coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
            runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
        }

    fun clearMessage() {
        _message.value = null
    }

    fun add(trackIds: List<String>, playlist: Playlist) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            val outcome = repository.addTracksToPlaylist(playlist.id, trackIds)
            _message.value = when {
                outcome.missingPlaylist -> "Playlist not found"
                outcome.added == 0 && outcome.blockedByLimit > 0 ->
                    "${playlist.name} is full"
                outcome.added == 0 && outcome.duplicates > 0 ->
                    "Already in ${playlist.name}"
                outcome.added == 0 -> "Nothing added"
                outcome.blockedByLimit > 0 ->
                    "Added ${outcome.added} to ${playlist.name}; ${outcome.blockedByLimit} didn't fit"
                else -> "Added ${outcome.added} to ${playlist.name}"
            }
        }
    }

    fun createAndAdd(
        draft: PlaylistDraft,
        trackIds: List<String>,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _message.value = "Creating ${draft.name}…"
            val spec = PlaylistSpec(
                name = draft.name,
                genre = draft.genre,
                autofill = draft.autofill,
                maxSongs = draft.maxSongs,
            )
            // Add the picked tracks before autofill runs, otherwise the fill can consume
            // every slot and the tracks this sheet was opened for get rejected.
            val id = repository.createPlaylist(spec.copy(autofill = false))
            draft.coverUri?.let { uri ->
                covers.import(uri, id)?.let { path ->
                    repository.setPlaylistCover(id, path)
                }
            }
            val outcome = repository.addTracksToPlaylist(id, trackIds)
            if (draft.autofill) {
                repository.updatePlaylist(id, spec)
            }
            var pushNote = ""
            if (draft.pushToServer) {
                pushNote = when (val result = repository.pushPlaylist(id)) {
                    is AppResult.Success -> " and pushed to the server"
                    is AppResult.Failure -> " (server push failed)"
                }
            }
            _message.value = if (outcome.added > 0) {
                "Created ${draft.name} with ${outcome.added} track(s)$pushNote"
            } else {
                "Created ${draft.name}$pushNote"
            }
            onCreated(id)
        }
    }
}
