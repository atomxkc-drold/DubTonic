package com.androidharness.musicplayer.feature.home

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.androidharness.musicplayer.core.model.Playlist
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.local.LocalLibraryRepository
import com.androidharness.musicplayer.data.local.LocalLibraryState
import com.androidharness.musicplayer.data.remote.SubsonicCredentialsStore
import com.androidharness.musicplayer.data.remote.SubsonicSession
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.data.settings.HomeShelfMode
import com.androidharness.musicplayer.data.settings.TimeMachineLens
import com.androidharness.musicplayer.data.settings.UiSettings
import com.androidharness.musicplayer.data.settings.UndatedTrackMode
import com.androidharness.musicplayer.domain.repository.MusicRepository
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import com.androidharness.musicplayer.feature.player.PlaybackConnection
import com.androidharness.musicplayer.feature.player.PlaybackUiState
import com.androidharness.musicplayer.ui.image.AlbumColors
import com.androidharness.musicplayer.ui.image.AlbumPaletteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

data class HomeClock(val hour: Int, val minute: Int)

/** How many covers the Home fan deck draws from the library per app launch. */
private const val FAN_SIZE = 24

/** How many rows each Home shelf draws. */
private const val HISTORY_SIZE = 30
private const val TOP_SIZE = 10
private const val DISCOVER_SIZE = 24

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
    credentials: SubsonicCredentialsStore,
    localLibrary: LocalLibraryRepository,
) : ViewModel() {

    /** Signed-in Subsonic user, used by the brand header and the yellow name pill. */
    val session: StateFlow<SubsonicSession?> = credentials.session

    val tracks = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Home shelves: what was played last, what is loved, what wins, what is next. */
    val history: StateFlow<List<Track>> = repository.observeRecentlyPlayed(HISTORY_SIZE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topPlayed: StateFlow<List<Track>> = repository.observeTopPlayed(TOP_SIZE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val neverPlayed: StateFlow<List<Track>> = repository.observeNeverPlayed(DISCOVER_SIZE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Local play counts, the source for the User Plays ring lens. */
    val playCounts: StateFlow<Map<String, Int>> = repository.observePlayCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val playback: StateFlow<PlaybackUiState> = connection.state

    /**
     * Covers for the Home fan deck. The seed is generated once per process, so the deck
     * reshuffles every time the app is launched but stays put while it is open.
     */
    private val sessionSeed = Random.nextLong()

    val fanTracks: StateFlow<List<Track>> = tracks
        .map { all -> selectRandomArtwork(all, FAN_SIZE, sessionSeed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val clock: StateFlow<HomeClock> = clockTicks()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            LocalTime.now().let { HomeClock(it.hour, it.minute) },
        )

    val ui: StateFlow<UiSettings> = settingsRepository.settings
        .map { it.ui }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    /**
     * The aurora borrows the palette of whatever is playing; when nothing plays it falls
     * back to the freshest cover in the library so the wall still has a colour identity.
     */
    val colors: StateFlow<AlbumColors> = ambienceArt()
        .distinctUntilChanged()
        .mapLatest { uri -> paletteRepository.colorsFor(uri) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumColors())

    /** On-device files, so Home can show the local side of the collection. */
    val local: StateFlow<LocalLibraryState> = localLibrary.state

    init {
        connection.connect()
        // The scan result lives in memory: after a cold start the count would read zero
        // until a folder action, so pull it once when grants already exist.
        viewModelScope.launch {
            if (local.value.folders.isNotEmpty() && local.value.tracks.isEmpty()) {
                localLibrary.rescan()
            }
        }
    }

    private fun clockTicks(): Flow<HomeClock> = flow {
        while (true) {
            val now = LocalTime.now()
            emit(HomeClock(now.hour, now.minute))
            delay(30_000)
        }
    }

    private fun ambienceArt(): Flow<Uri?> =
        combine(playback.map { it.artworkUri }.distinctUntilChanged(), tracks) { artwork, library ->
            artwork ?: artworkFor(library.firstOrNull())
        }

    fun artworkFor(track: Track?): Uri? = artUri(track?.coverArtId)

    fun artUri(coverArtId: String?): Uri? = coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
        runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
    }

    fun shuffleAll() {
        play(tracks.value, shuffle = true)
    }

    /** Liked Music tile in the Home launchpad. */
    fun playLiked() {
        play(tracks.value.filter { it.isFavorite }, shuffle = true)
    }

    /** New Release Mix tile: the most recently added songs. */
    fun playRecent() {
        play(tracks.value.sortedByDescending { it.addedAtMs }.take(30), shuffle = false)
    }

    /** Auto-ordered continuous mix that starts from the track already playing. */
    fun playFlow(seedId: String? = null) {
        val library = tracks.value
        if (library.isEmpty()) return
        val seed = seedId?.takeIf { it.isNotBlank() }
            ?: playback.value.trackId.takeIf { it.isNotBlank() }
            ?: settingsRepository.settings.value.ui.lastSonicFlowTrackId
        play(buildSonicFlow(library, seedId = seed, maxTracks = 60), shuffle = false)
        // Remember where the ride started: the card and its pill reopen on that track next
        // launch instead of jumping back to the lowest id in the library.
        seed?.takeIf { it.isNotBlank() }?.let { id ->
            viewModelScope.launch {
                settingsRepository.update {
                    it.copy(ui = it.ui.copy(lastSonicFlowTrackId = id))
                }
            }
        }
    }

    fun playEra(bucket: EraBucket) {
        val ui = settingsRepository.settings.value.ui
        play(
            tracksInEra(
                tracks = tracks.value,
                bucket = bucket,
                lens = ui.timeMachineLens,
                localPlays = playCounts.value,
            ),
            shuffle = true,
        )
    }

    fun playStack(stack: VibeStack) {
        val byId = tracks.value.associateBy { it.id }
        play(stack.trackIds.mapNotNull { byId[it] }, shuffle = false)
    }

    /**
     * Fan tap on a library cover: start the album at its first song and play straight
     * through, rather than dropping into the middle of it.
     */
    fun playAlbumFrom(track: Track) {
        val album = tracks.value
            .filter { candidate ->
                if (track.albumId != null) {
                    candidate.albumId == track.albumId
                } else {
                    candidate.album == track.album
                }
            }
            .sortedWith(
                compareBy({ it.discNumber ?: 1 }, { it.trackNumber ?: 0 })
            )
            .ifEmpty { listOf(track) }
        play(album, shuffle = false)
    }

    /** Fan tap on a local cover: play the on-device queue from that file onwards. */
    fun playLocalFrom(uri: String) {
        val files = local.value.tracks
        if (files.isEmpty()) return
        val start = files.indexOfFirst { it.uri == uri }.takeIf { it >= 0 } ?: 0
        val items = files.drop(start).map { file ->
            MediaItem.Builder()
                .setMediaId(file.uri)
                .setUri(file.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(file.title)
                        .setArtist(file.artist)
                        .setAlbumTitle(file.album)
                        .setArtworkUri(file.artworkUri?.let(Uri::parse))
                        .setDurationMs(file.durationMs)
                        .setIsPlayable(true)
                        .setIsBrowsable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .build()
                )
                .build()
        }
        connection.play(items)
    }

    /** Home shelf rows: play one album on tap, the whole shelf from its header. */
    fun playTrack(track: Track) {
        val library = tracks.value
        if (library.isEmpty()) return
        val start = library.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        play(library.drop(start), shuffle = false)
    }

    fun playTracks(list: List<Track>, shuffle: Boolean = false) {
        play(list, shuffle = shuffle)
    }

    /** Plays a shelf header: the queue the items carry, in the order they are shown. */
    fun playTracksByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        val byId = tracks.value.associateBy { it.id }
        play(ids.mapNotNull { byId[it] }, shuffle = false)
    }

    /** A server playlist: its tracks are read once and queued as they are stored. */
    fun playPlaylist(playlistId: String) {
        viewModelScope.launch {
            play(repository.observePlaylistTracks(playlistId).first(), shuffle = false)
        }
    }

    /** Writes the library filter so the Library opens on that chip. */
    fun setLibraryFilter(filter: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(libraryFilter = filter)) }
        }
    }

    /** Pill order and per-shelf view mode are user preferences, saved as they change. */
    fun setHomeShelfOrder(order: List<String>) {
        viewModelScope.launch { settingsRepository.update { it.copy(ui = it.ui.copy(homeShelfOrder = order)) } }
    }

    fun setHomeShelfMode(shelf: String, mode: HomeShelfMode) {
        viewModelScope.launch {
            settingsRepository.update {
                it.copy(ui = it.ui.copy(homeShelfModes = it.ui.homeShelfModes + (shelf to mode.name)))
            }
        }
    }

    fun setTimeMachineLens(lens: TimeMachineLens) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(timeMachineLens = lens)) }
        }
    }

    fun setUndatedTrackMode(mode: UndatedTrackMode) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(undatedTrackMode = mode)) }
        }
    }

    /** Opt-in only; the lens reads the local cache and never triggers a lookup. */
    fun setGlobalStreamsOptIn(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(globalStreamsOptIn = enabled)) }
        }
    }

    private fun play(list: List<Track>, shuffle: Boolean) {
        if (list.isEmpty()) return
        val items = list.map { it.toMediaItem() }
        if (shuffle) connection.playShuffled(items) else connection.play(items)
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artUri(coverArtId))
                .setDurationMs(durationMs)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()
}
