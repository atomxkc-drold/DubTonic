package com.androidharness.musicplayer.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.local.LocalLibraryRepository
import com.androidharness.musicplayer.data.local.LocalTrack
import com.androidharness.musicplayer.data.remote.SubsonicCredentialsStore
import com.androidharness.musicplayer.data.remote.SubsonicSession
import com.androidharness.musicplayer.data.settings.AppSettings
import com.androidharness.musicplayer.data.settings.AudioCodec
import com.androidharness.musicplayer.data.settings.UiSettings
import com.androidharness.musicplayer.domain.repository.MusicRepository
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import com.androidharness.musicplayer.playback.audio.AudioLevelTap
import com.androidharness.musicplayer.ui.image.AlbumColors
import com.androidharness.musicplayer.ui.image.AlbumPaletteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val connection: PlaybackConnection,
    private val repository: MusicRepository,
    paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
    private val audioLevelTap: AudioLevelTap,
    credentials: SubsonicCredentialsStore,
    localLibrary: LocalLibraryRepository,
) : ViewModel() {

    val session: StateFlow<SubsonicSession?> = credentials.session

    val playback: StateFlow<PlaybackUiState> = connection.state

    /** Live per-band energy from the audio pipeline, for the beat visualiser. */
    val levels: StateFlow<FloatArray> = audioLevelTap.levels

    val colors: StateFlow<AlbumColors> = connection.state
        .map { it.artworkUri }
        .distinctUntilChanged()
        .mapLatest { uri -> paletteRepository.colorsFor(uri) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumColors())

    val appSettings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val uiSettings: StateFlow<UiSettings> = settingsRepository.settings
        .map { it.ui }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    /** Present when the current item is an on-device file. */
    val localTrack: StateFlow<LocalTrack?> = connection.state
        .map { it.trackId }
        .distinctUntilChanged()
        .map { id -> localLibrary.trackByUri(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val details: StateFlow<Track?> = connection.state
        .map { it.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id.isBlank()) flowOf(null) else repository.observeTrack(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        connection.connect()
    }

    fun playPause() = connection.togglePlayPause()

    fun next() = connection.next()

    fun previous() = connection.previous()

    fun seekToFraction(fraction: Float) {
        val duration = playback.value.durationMs
        if (duration > 0) connection.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong())
    }

    fun toggleShuffle() = connection.setShuffle(!playback.value.shuffleEnabled)

    fun cycleRepeat() = connection.cycleRepeatMode()

    fun toggleFavorite() {
        val track = details.value ?: return
        viewModelScope.launch { repository.toggleFavorite(track.id, !track.isFavorite) }
    }

    fun setRating(rating: Int) {
        val track = details.value ?: return
        viewModelScope.launch { repository.setRating(track.id, rating) }
    }

    fun setAudioCompatibility(enabled: Boolean) = update { settings ->
        settings.copy(playback = settings.playback.copy(audioCompatibilityMode = enabled))
    }

    fun setCellularCodec(codec: AudioCodec) = update { settings ->
        val network = settings.network
        settings.copy(
            network = network.copy(
                cellularTranscode = network.cellularTranscode.copy(
                    enabled = codec != AudioCodec.ORIGINAL,
                    codec = codec,
                    maxBitrateKbps = if (codec == AudioCodec.ORIGINAL) {
                        0
                    } else {
                        network.cellularTranscode.maxBitrateKbps.coerceAtLeast(96)
                    },
                )
            )
        )
    }

    /** 0 small, 1 medium, 2 large. */
    fun setArtworkSize(size: Int) = update { settings ->
        settings.copy(ui = settings.ui.copy(nowPlayingArtSize = size.coerceIn(0, 2)))
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }
}
