package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
class NewPlaylistViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val covers: PlaylistCoverStore,
) : ViewModel() {

    val genres: StateFlow<List<String>> = repository.observeTracks()
        .map(::distinctGenres)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val serverAvailable: Boolean = repository.serverConfigured()

    private val _saving = MutableStateFlow(false)
    val saving: StateFlow<Boolean> = _saving.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun artUri(coverArtId: String?): Uri? =
        coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
            runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
        }

    fun create(draft: PlaylistDraft, onCreated: (String) -> Unit) {
        if (_saving.value) return
        _saving.value = true
        viewModelScope.launch {
            val id = repository.createPlaylist(
                PlaylistSpec(
                    name = draft.name,
                    genre = draft.genre,
                    autofill = draft.autofill,
                    maxSongs = draft.maxSongs,
                )
            )
            draft.coverUri?.let { uri ->
                covers.import(uri, id)?.let { path ->
                    repository.setPlaylistCover(id, path)
                }
            }
            if (draft.pushToServer) {
                when (val result = repository.pushPlaylist(id)) {
                    is AppResult.Success -> Unit
                    is AppResult.Failure -> {
                        _message.value = "Saved locally; server push failed: ${result.error}"
                    }
                }
            }
            _saving.value = false
            onCreated(id)
        }
    }
}
