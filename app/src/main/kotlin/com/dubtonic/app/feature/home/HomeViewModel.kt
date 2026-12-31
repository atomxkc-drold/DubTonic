package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.os.bundleOf
import androidx.compose.ui.graphics.Color
import androidx.media3.datasource.cache.SimpleCache
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.withoutExactDuplicates
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.data.local.toTrack
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.SubsonicSession
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.settings.HomeShelfMode
import com.dubtonic.app.domain.settings.RadioMixMode
import com.dubtonic.app.domain.settings.StorageGraphStyle
import com.dubtonic.app.domain.settings.TimeMachineLens
import com.dubtonic.app.domain.settings.UiSettings
import com.dubtonic.app.domain.settings.UndatedTrackMode
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.player.PlaybackUiState
import com.dubtonic.app.playback.toMediaItem
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import com.dubtonic.app.ui.image.ArtworkStorage
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.random.Random

data class HomeClock(val hour: Int, val minute: Int)

/** One artist on the Home rail, with the numbers that qualify it for a group. */
data class HomeArtist(
    val id: String,
    val name: String,
    val artUri: Uri?,
    val plays: Int,
    val favourites: Int,
    /** False for an artist that only exists as a file on this phone. */
    val openable: Boolean = true,
)

private class ArtistAccumulator(
    var name: String,
    var serverId: String? = null,
    var localId: String? = null,
) {
    var plays: Int = 0
    var favourites: Int = 0
    var portraitUrl: String? = null
    var coverArtId: String? = null
}

private const val LOCAL_ARTIST_PREFIX = "local-artist:"

private val whitespaceRun = Regex("\\s+")

/** Case/space-insensitive key so "This Curse", "THIS CURSE" and "This  Curse" merge. */
internal fun artistKey(name: String): String =
    whitespaceRun.replace(name.trim().lowercase(), " ")

data class HomeArtistGroups(
    val mostPlayed: List<HomeArtist> = emptyList(),
    val favourites: List<HomeArtist> = emptyList(),
    val notListened: List<HomeArtist> = emptyList(),
)

/** How many covers the Home fan deck draws from the library per app launch. */
private const val FAN_SIZE = 24

/** How many rows each Home shelf draws. */
private const val HISTORY_SIZE = 30
private const val TOP_SIZE = 10
private const val DISCOVER_SIZE = 24
private const val TOP_RATED_SIZE = 10

/** Artists shown per Home rail group. */
private const val ARTIST_RAIL = 12

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
    private val artistProfiles: ArtistProfileRepository,
    credentials: SubsonicCredentialsStore,
    localLibrary: LocalLibraryRepository,
    smartMixes: com.dubtonic.app.data.smart.SmartMixRepository,
    private val playbackCache: SimpleCache,
    artworkStorage: ArtworkStorage,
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

    /**
     * The Top 10, re-ranked from real listening instead of a fixed star order. Local plays
     * and the server's play count both feed it, with the rating as a tie-breaker, so the
     * list moves on its own as songs are played instead of sitting on the same ten forever.
     */
    val topTen: StateFlow<List<Track>> = combine(tracks, repository.observePlayCounts()) { all, plays ->
        all.map { track ->
            val played = maxOf(plays[track.id] ?: 0, track.serverPlayCount)
            val score = played * 1.5f + track.rating * 4f + (if (track.isFavorite) 2f else 0f)
            track to (played to score)
        }
            .sortedWith(
                compareByDescending<Pair<Track, Pair<Int, Float>>> { it.second.second }
                    .thenByDescending { it.second.first }
                    .thenByDescending { it.first.rating }
                    .thenBy { it.first.title.lowercase() },
            )
            .take(TOP_RATED_SIZE)
            .map { it.first }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saved Playlist Maker mixes, counted for the collection stats panel. */
    val mixCount: StateFlow<Int> = smartMixes.observeSaved()
        .map { mixes -> mixes.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Downloaded server songs: counted in LOCAL, not in the stream cache. */
    val downloadCount: StateFlow<Int> = repository.observeDownloadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Bytes held by completed downloads. */
    val downloadBytes: StateFlow<Long> = repository.observeDownloadBytes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /**
     * Read-through stream cache: bytes of songs that were not downloaded but were saved
     * while streaming, so they can be replayed without hitting the server again.
     */
    val streamCacheBytes: StateFlow<Long> = flow {
        while (true) {
            emit(runCatching { playbackCache.cacheSpace }.getOrDefault(0L))
            delay(10_000L)
        }
    }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** Drops every cached stream so the CACHE slice can be reclaimed. */
    fun clearStreamCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val keys = playbackCache.keys.toList()
                keys.forEach { key -> runCatching { playbackCache.removeResource(key) } }
            }
        }
    }

    /**
     * Album art, artist portraits, local covers, playlist covers and saved backdrops.
     * Scanned less often than the audio cache: the directory tree is deeper and the card
     * does not need this number to change every few seconds.
     */
    val imageBytes: StateFlow<Long> = flow {
        while (true) {
            emit(runCatching { artworkStorage.bytes() }.getOrDefault(0L))
            delay(30_000L)
        }
    }
        .flowOn(Dispatchers.IO)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)

    /** Local play counts, the source for the User Plays ring lens. */
    val playCounts: StateFlow<Map<String, Int>> = repository.observePlayCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Re-dealt every time the app comes to the foreground, so Home's fan deck, Sonic Flow
     * arc, Discover shelf, vibe stacks and artist picks are never the same twice.
     */
    private val _mixSeed = MutableStateFlow(Random.nextLong())
    val mixSeed: StateFlow<Long> = _mixSeed.asStateFlow()

    fun regenerateMix() {
        _mixSeed.value = Random.nextLong()
    }

    private val hiddenTrackKeys: Flow<Set<String>> =
        settingsRepository.settings
            .map { it.library.hiddenTrackKeys }
            .distinctUntilChanged()

    /** Server library plus the files on this phone, one row per logical song. */
    private val libraryWithLocal: Flow<List<Track>> = combine(
        tracks,
        localLibrary.state,
        hiddenTrackKeys,
    ) { server, local, hidden ->
        val visibleLocal = local.tracks
            .filterNot { localTrackHidden(it, hidden) }
            .map { it.toTrack() }
        (server + visibleLocal)
            .distinctBy { it.canonicalId ?: it.id }
            .withoutExactDuplicates()
    }
        .flowOn(Dispatchers.Default)

    /**
     * Artist rail: most played, loved, and never started, each with its portrait.
     *
     * The rail is built from the tracks themselves, not just the server's artist table, so
     * local files join in and a sync shows up immediately. Artists whose names differ only by
     * case or spacing are one rail entry: the old table lookup counted "This Curse" and
     * "THIS CURSE" separately and gave both the same plays through the name fallback.
     */
    val homeArtists: StateFlow<HomeArtistGroups> = combine(
        libraryWithLocal,
        playCounts,
        repository.observeArtists(),
        artistProfiles.observeProfiles(),
        mixSeed,
    ) { library, plays, artists, profiles, seed ->
        val artistById = artists.associateBy { it.id }
        val groups = LinkedHashMap<String, ArtistAccumulator>()
        library.forEach { track ->
            val serverArtist = track.artistId
                ?.takeIf { it.isNotBlank() }
                ?.let(artistById::get)
            val displayName = serverArtist?.name?.trim()?.takeIf { it.isNotBlank() }
                ?: track.artist.trim()
            if (displayName.isBlank()) return@forEach
            val key = artistKey(displayName)
            val acc = groups.getOrPut(key) {
                ArtistAccumulator(
                    name = displayName,
                    serverId = serverArtist?.id,
                    localId = track.artistId?.takeIf { it.startsWith(LOCAL_ARTIST_PREFIX) },
                )
            }
            if (serverArtist != null && acc.serverId == null) {
                acc.serverId = serverArtist.id
                acc.name = serverArtist.name.trim().ifBlank { acc.name }
            }
            if (acc.portraitUrl == null) {
                acc.portraitUrl = serverArtist?.id?.let { profiles[it]?.thumbUrl }
            }
            if (acc.portraitUrl == null) {
                acc.portraitUrl = track.artistId?.let { profiles[it]?.thumbUrl }
            }
            if (acc.coverArtId.isNullOrBlank()) acc.coverArtId = track.coverArtId
            acc.plays += plays[track.id] ?: 0
            if (track.isFavorite) acc.favourites++
        }
        val rows = groups.values.map { acc ->
            HomeArtist(
                // Server artists keep their real id. Local-only and YouTube artists use a
                // name key, which the artist screen resolves against the library.
                id = acc.serverId ?: "artist:${artistKey(acc.name)}",
                name = acc.name,
                artUri = acc.portraitUrl?.toUri() ?: artUri(acc.coverArtId),
                plays = acc.plays,
                favourites = acc.favourites,
                openable = true,
            )
        }
        HomeArtistGroups(
            mostPlayed = rows.filter { it.plays > 0 }
                .sortedWith(
                    compareByDescending<HomeArtist> { it.plays }
                        .thenByDescending { it.favourites },
                )
                .take(ARTIST_RAIL),
            favourites = rows.filter { it.favourites > 0 }
                .sortedWith(
                    compareByDescending<HomeArtist> { it.favourites }
                        .thenByDescending { it.plays },
                )
                .take(ARTIST_RAIL),
            notListened = rows.filter { it.plays == 0 }
                .shuffled(Random(seed))
                .take(ARTIST_RAIL),
        )
    }
        // Grouping the whole library and ranking every artist is not frame work.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeArtistGroups())

    val playback: StateFlow<PlaybackUiState> = connection.state

    /** Live position for the continue-strip progress line, separate from [playback]. */
    val positionMs: StateFlow<Long> = connection.positionMs

    val fanTracks: StateFlow<List<Track>> = combine(tracks, mixSeed) { all, seed ->
        selectRandomArtwork(all, FAN_SIZE, seed)
    }
        .flowOn(Dispatchers.Default)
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
    val colors: StateFlow<AlbumColors> = combine(
        ambienceArt().distinctUntilChanged(),
        settingsRepository.settings.map { it.ui.albumColorMode to it.ui.tintIntensity }
            .distinctUntilChanged(),
        settingsRepository.settings.map { it.ui.forcedPalette }.distinctUntilChanged(),
    ) { art, mode, forced -> Triple(art, mode, forced) }
        .mapLatest { (art, mode, _) -> paletteRepository.colorsFor(art, mode.first) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumColors())

    /** On-device files, so Home can show the local side of the collection. */
    val local: StateFlow<LocalLibraryState> = combine(
        localLibrary.state,
        hiddenTrackKeys,
    ) { state, hidden ->
        if (hidden.isEmpty()) {
            state
        } else {
            state.copy(tracks = state.tracks.filterNot { localTrackHidden(it, hidden) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocalLibraryState())

    private fun localTrackHidden(
        track: com.dubtonic.app.data.local.LocalTrack,
        hidden: Set<String>,
    ): Boolean = track.uri in hidden ||
        track.canonicalId in hidden ||
        com.dubtonic.app.core.model.exactDuplicateKeyOf(
            track.title,
            track.artist,
            track.album,
            track.durationMs,
        ) in hidden

    init {
        connection.connect()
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

    /** Dominant colour of an artwork, used to tint the artist name pills. */
    suspend fun colorFor(uri: Uri?): Color = paletteRepository
        .colorsFor(uri, settingsRepository.settings.value.ui.albumColorMode)
        .primary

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

    /**
     * Secret behind a five-second hold on the settings gear: a shuffled "Lucky dip" of
     * liked songs, falling back to the whole library when nothing is liked yet.
     */
    fun playLuckyDip(): String {
        val library = tracks.value
        if (library.isEmpty()) return "Nothing in the library yet"
        val liked = library.filter { it.isFavorite }
        val pick = if (liked.isNotEmpty()) liked else library
        play(pick, shuffle = true)
        return if (liked.isNotEmpty()) "Lucky dip · ${liked.size} liked songs"
        else "Lucky dip · shuffling ${library.size} songs"
    }

    /** New Release Mix tile: the most recently added songs. */
    fun playRecent() {
        play(tracks.value.sortedByDescending { it.addedAtMs }.take(30), shuffle = false)
    }

    /** Auto-ordered continuous mix that starts from the track already playing. */
    fun playFlow(seedId: String? = null) {
        val library = tracks.value
        if (library.isEmpty()) return
        // Playing track first for continuity; otherwise the session seed picks a fresh start.
        val seed = seedId?.takeIf { it.isNotBlank() }
            ?: playback.value.trackId.takeIf { it.isNotBlank() }
        play(
            buildSonicFlow(library, seedId = seed, maxTracks = 60, seed = mixSeed.value),
            shuffle = false,
        )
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
        val items = files.drop(start).map { file -> file.toMediaItem() }
        connection.play(items)
    }

    /** Home shelf rows: play one album on tap, the whole shelf from its header. */
    fun playTrack(track: Track) {
        val library = tracks.value
        if (library.isEmpty()) return
        val start = library.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        play(library.drop(start), shuffle = false)
    }

    /** Plays the top-rated list from the tapped row down, so the rest of the list follows. */
    fun playTopRatedFrom(index: Int) {
        play(topTen.value.drop(index), shuffle = false)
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

    /** Rounded capsules or a segmented block meter for the storage graph. */
    fun setStorageGraphStyle(style: StorageGraphStyle) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(storageGraphStyle = style)) }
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

    /** The ALBUMS pill above the dial: toggles the cover ring around the ring. */
    fun setDialAlbumsVisible(visible: Boolean) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(dialAlbumsVisible = visible)) }
        }
    }

    /** Radio from your shelf mix grouping; stays selected until the user changes it again. */
    fun setRadioMixMode(mode: RadioMixMode) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(ui = it.ui.copy(radioMixMode = mode)) }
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
        val items = list.map { track -> track.toMediaItem(artUri(track.coverArtId)) }
        if (shuffle) connection.playShuffled(items) else connection.play(items)
    }
}
