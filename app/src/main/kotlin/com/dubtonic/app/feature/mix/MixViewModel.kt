package com.dubtonic.app.feature.mix

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.PlaylistExportTrack
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.result.AppError
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.core.util.M3u8Writer
import com.dubtonic.app.domain.repository.PlaylistSpec
import com.dubtonic.app.domain.settings.TranscodeProfile
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.feature.detail.artworkUri
import com.dubtonic.app.feature.detail.toMediaItem
import com.dubtonic.app.feature.home.VibeStack
import com.dubtonic.app.feature.home.buildVibeStacks
import com.dubtonic.app.feature.home.radioMixModeFromId
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.player.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

/** A generated mix and the library tracks behind it, in the order the mix plays them. */
data class MixUiState(
    val stack: VibeStack? = null,
    val tracks: List<Track> = emptyList(),
)

/**
 * A "Radio from your shelf" mix opened from Home. The mix is derived, not stored: it is
 * rebuilt from the library with the same seed Home used, then matched by its stable id
 * (decade + genre), so the page lists exactly the songs the card was dealt from.
 */
@HiltViewModel
class MixViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
) : ViewModel() {

    private val mixId = MutableStateFlow("")
    private val seed = MutableStateFlow(0L)

    val state: StateFlow<MixUiState> = combine(
        repository.observeTracks(),
        repository.observePlayCounts(),
        mixId,
        seed,
    ) { library, plays, id, dealSeed ->
        val mode = radioMixModeFromId(id)
        val stack = if (id.isBlank()) {
            null
        } else {
            buildVibeStacks(
                tracks = library,
                mode = mode,
                limit = Int.MAX_VALUE,
                seed = dealSeed,
                localPlays = plays,
            ).firstOrNull { it.id == id }
        }
        val byId = library.associateBy { it.id }
        MixUiState(
            stack = stack,
            tracks = stack?.trackIds.orEmpty().mapNotNull { byId[it] },
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MixUiState(),
    )

    val playback: StateFlow<PlaybackUiState> = connection.state

    fun bind(id: String, dealSeed: Long) {
        if (mixId.value != id) mixId.value = id
        if (seed.value != dealSeed) seed.value = dealSeed
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    /** Starts the mix at [index]; the play buttons always begin with the first song. */
    fun play(index: Int = 0) {
        val items = state.value.tracks.map { it.toMediaItem(urls) }
        if (index !in items.indices) return
        connection.play(items, index)
    }

    fun playNext(track: Track) {
        connection.playNext(listOf(track.toMediaItem(urls)))
    }

    fun addToQueue(track: Track) {
        connection.addToQueue(listOf(track.toMediaItem(urls)))
    }

    /** Re-deals the same mix with a fresh seed, so the ride starts somewhere else. */
    fun remix() {
        seed.value = Random.nextLong()
    }

    /** Copies the current order into a real playlist and returns its id. */
    suspend fun saveAsPlaylist(): String? {
        val tracks = state.value.tracks
        if (tracks.isEmpty()) return null
        val name = state.value.stack?.title?.takeIf { it.isNotBlank() } ?: "Mix"
        return runCatching {
            val id = repository.createPlaylist(PlaylistSpec(name = name))
            repository.addTracksToPlaylist(id, tracks.map { it.id })
            id
        }.getOrNull()
    }

    /** UTF-8 .m3u8 text for the current mix, with local paths or stream links. */
    suspend fun exportText(): AppResult<String> {
        val tracks = state.value.tracks
        if (tracks.isEmpty()) {
            return AppResult.Failure(AppError.NotConfigured("This mix has no tracks to save"))
        }
        val rows = mutableListOf<PlaylistExportTrack>()
        for (track in tracks) {
            val location = track.localUri?.takeIf { it.isNotBlank() }
                ?: runCatching { urls.streamUrl(track.id, TranscodeProfile()) }.getOrNull()
            if (location.isNullOrBlank()) {
                return AppResult.Failure(
                    AppError.NotConfigured(
                        "Connect to your server to save stream links for this mix",
                    ),
                )
            }
            rows += PlaylistExportTrack(
                title = track.title,
                artist = track.artist,
                durationMs = track.durationMs,
                location = location,
            )
        }
        val name = state.value.stack?.title?.takeIf { it.isNotBlank() } ?: "Mix"
        return AppResult.Success(M3u8Writer.write(name, rows))
    }
}
