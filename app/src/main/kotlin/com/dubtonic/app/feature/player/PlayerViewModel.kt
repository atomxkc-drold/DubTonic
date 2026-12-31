package com.dubtonic.app.feature.player

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.ArtistProfile
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.data.remote.ServerHealthMonitor
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.SubsonicSession
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.repository.LyricsRepository
import com.dubtonic.app.data.repository.TrackLyrics
import com.dubtonic.app.data.repository.YoutubeMusicRepository
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.NowPlayingLayout
import com.dubtonic.app.domain.settings.UiSettings
import com.dubtonic.app.data.audio.FfmpegEngine
import com.dubtonic.app.data.audio.FfmpegUpdate
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.PlaylistSpec
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.feature.home.buildSonicFlow
import com.dubtonic.app.playback.AudioOutputDevice
import com.dubtonic.app.playback.OutputDeviceProfile
import com.dubtonic.app.playback.AudioOutputMonitor
import com.dubtonic.app.playback.AudioLinkFormat
import com.dubtonic.app.playback.BatteryStyle
import com.dubtonic.app.playback.toMediaItem
import com.dubtonic.app.playback.audio.AudioLevelTap
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import com.dubtonic.app.ui.image.AppImageLoader
import com.dubtonic.app.ui.image.BackdropGallery
import com.dubtonic.app.ui.image.backdropFileName
import com.dubtonic.app.ui.image.renderBackdrop
import com.dubtonic.app.ui.image.renderWallpaperBackdrop
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Outcome of "Save backdrop to gallery", surfaced to Now Playing as a transient pill. */
sealed interface BackdropSaveState {
    data object Idle : BackdropSaveState

    data object Saving : BackdropSaveState

    data class Saved(val folder: String) : BackdropSaveState

    data object Failed : BackdropSaveState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val connection: PlaybackConnection,
    private val repository: MusicRepository,
    private val artistProfiles: ArtistProfileRepository,
    paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
    private val audioLevelTap: AudioLevelTap,
    credentials: SubsonicCredentialsStore,
    localLibrary: LocalLibraryRepository,
    @ApplicationContext private val context: Context,
    private val imageLoader: AppImageLoader,
    healthMonitor: ServerHealthMonitor,
    private val serverLibrary: com.dubtonic.app.data.remote.ServerLibraryRepository,
    private val audioOutput: AudioOutputMonitor,
    private val urls: SubsonicUrls,
    private val scrobbler: com.dubtonic.app.data.scrobble.ListenBrainzScrobbler,
    private val youtubeMusic: YoutubeMusicRepository,
    private val lyricsRepository: LyricsRepository,
    private val ffmpeg: FfmpegEngine,
    private val youtubeStreamResolver: com.dubtonic.app.data.remote.youtube.YoutubeStreamResolver,
) : ViewModel() {

    val session: StateFlow<SubsonicSession?> = credentials.session

    val playback: StateFlow<PlaybackUiState> = connection.state

    /** 500 ms position tick, kept apart from [playback] so only the scrubber subscribes. */
    val positionMs: StateFlow<Long> = connection.positionMs

    /** Live server round-trip, shared with Settings through the singleton monitor. */
    val serverHealth = healthMonitor.health

    /** Live per-band energy from the audio pipeline, for the beat visualiser. */
    val levels: StateFlow<FloatArray> = audioLevelTap.levels

    val colors: StateFlow<AlbumColors> = combine(
        connection.state.map { it.artworkUri }.distinctUntilChanged(),
        settingsRepository.settings.map { it.ui.albumColorMode to it.ui.tintIntensity }
            .distinctUntilChanged(),
        settingsRepository.settings.map { it.ui.forcedPalette }.distinctUntilChanged(),
    ) { uri, mode, forced -> Triple(uri, mode, forced) }
        .mapLatest { (uri, mode, _) -> paletteRepository.colorsFor(uri, mode.first) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumColors())

    data class LyricsUi(
        val loading: Boolean = false,
        val lyrics: TrackLyrics? = null,
        val loaded: Boolean = false,
    )

    private val _lyrics = MutableStateFlow(LyricsUi())
    val lyrics: StateFlow<LyricsUi> = _lyrics.asStateFlow()
    private var lyricsJob: Job? = null

    /** Resets for a new track and starts the availability lookup the Lyrics button tints from. */
    fun prepareLyrics() {
        lyricsJob?.cancel()
        _lyrics.value = LyricsUi()
        loadLyrics()
    }

    fun loadLyrics() {
        val track = details.value ?: return
        // A finished lookup sticks to this track: opening the sheet shows the result at once
        // instead of flashing "Looking up lyrics…" for something the cache already holds.
        if (_lyrics.value.loaded || _lyrics.value.loading) return
        _lyrics.value = LyricsUi(loading = true)
        lyricsJob = viewModelScope.launch {
            val result = runCatching { lyricsRepository.forTrack(track) }.getOrNull()
            // A slow lookup must not paint the previous track's lyrics onto the new one.
            if (details.value?.id == track.id) {
                _lyrics.value = LyricsUi(lyrics = result, loaded = true)
            }
        }
    }

    val appSettings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val uiSettings: StateFlow<UiSettings> = settingsRepository.settings
        .map { it.ui }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    val details: StateFlow<Track?> = connection.state
        .map { it.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id.isBlank()) flowOf(null) else repository.observeTrack(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Present when the current item resolves to an on-device file. */
    val localTrack: StateFlow<LocalTrack?> = details
        .map { track -> track?.localUri?.let(localLibrary::trackByUri) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Cached portrait of the current track's artist, for the "go to artist" sheet. */
    val artistProfile: StateFlow<ArtistProfile?> = details
        .map { it?.artistId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(null) else artistProfiles.observe(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Live download of the track on screen, so the download button can show progress. */
    val downloadProgress = repository.downloadProgress

    /** The output Android is playing through: Bluetooth brand, USB, wired or the phone. */
    val outputDevice: StateFlow<AudioOutputDevice> = audioOutput.device

    private val _audioLink = MutableStateFlow<AudioLinkFormat?>(null)

    /** Codec/sample/bits of the active link, refreshed when the output sheet opens. */
    val audioLink: StateFlow<AudioLinkFormat?> = _audioLink.asStateFlow()

    fun refreshAudioLink() {
        viewModelScope.launch {
            audioOutput.refreshBattery()
            // Local playback has no server details row, so the file's own tags fill in the
            // source format for the DAC pill.
            val stream = details.value?.let { track ->
                AudioLinkFormat(
                    codec = track.format?.uppercase()?.takeIf { it.isNotBlank() },
                    sampleRateHz = track.sampleRateHz,
                    bitsPerSample = track.bitsPerSample,
                    fromBluetooth = false,
                )
            } ?: localTrack.value?.let { local ->
                AudioLinkFormat(
                    codec = local.codec.uppercase().takeIf { it.isNotBlank() },
                    sampleRateHz = local.sampleRateHz,
                    bitsPerSample = local.bitsPerSample,
                    fromBluetooth = false,
                )
            }
            val bluetooth = if (outputDevice.value.isBluetooth) {
                runCatching { audioOutput.readBluetoothLink() }.getOrNull()
            } else {
                null
            }
            // A USB DAC has no association to unlock: the descriptors are always readable.
            // Carry the source format along, since that is the honest half of the pairing:
            // Android resamples it to a rate it never reports.
            val usb = if (outputDevice.value.isUsb) {
                runCatching { audioOutput.readUsbLink() }.getOrNull()?.copy(
                    sourceCodec = stream?.codec,
                    sourceSampleRateHz = stream?.sampleRateHz,
                    sourceBitsPerSample = stream?.bitsPerSample,
                )
            } else {
                null
            }
            _audioLink.value = bluetooth ?: usb ?: stream
        }
    }

    /** Saved output-device profiles, favourites first. */
    val deviceProfiles: StateFlow<List<OutputDeviceProfile>> = audioOutput.profiles

    fun renameOutputDevice(key: String, name: String) = audioOutput.renameDevice(key, name)

    fun setOutputDeviceImage(key: String, uri: Uri?) = audioOutput.setDeviceImage(key, uri)

    fun setOutputBatteryStyle(key: String, style: BatteryStyle) =
        audioOutput.setDeviceBatteryStyle(key, style)

    fun setOutputBattery(key: String, percent: Int?) =
        audioOutput.setDeviceBattery(key, percent)

    fun setOutputFavorite(key: String, favorite: Boolean) =
        audioOutput.setDeviceFavorite(key, favorite)

    fun deleteOutputDevice(key: String) = audioOutput.deleteDevice(key)

    fun refreshOutputDevice() = audioOutput.refresh()

    /**
     * Whole playable library, used to grow a related mix around the current song.
     * Eagerly collected: reading `.value` from "Start a mix" used to see the initial
     * empty list because nothing in the player subscribed to the flow, so the button
     * always answered "Nothing similar in the library yet".
     */
    private val library: StateFlow<List<Track>> = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _relatedMix = MutableStateFlow<List<Track>>(emptyList())

    /** The ten related songs last built for the sparkle button / its long-press page. */
    val relatedMix: StateFlow<List<Track>> = _relatedMix.asStateFlow()

    private val _relatedNotice = MutableStateFlow<String?>(null)

    /** Transient confirmation under the transport ("10 songs queued next"). */
    val relatedNotice: StateFlow<String?> = _relatedNotice.asStateFlow()

    private var noticeJob: Job? = null

    /** Colour sampled from the custom library picture, for the library title pill. */
    private val libraryImageTint: StateFlow<Color?> = settingsRepository.settings
        .map { settings ->
            settings.ui.libraryImagePath
                ?.let { path -> java.io.File(path) }
                ?.takeIf { file -> file.isFile }
                ?.let { file -> Triple(file, file.lastModified(), file.length()) }
        }
        .distinctUntilChanged()
        .mapLatest { fileInfo ->
            fileInfo?.let { (file, _, _) -> paletteRepository.accentColorFor(file) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Header title and image for the library: custom values first, then the server's own. */
    val libraryIdentity: StateFlow<com.dubtonic.app.ui.chrome.LibraryIdentity> = combine(
        uiSettings,
        session,
        serverLibrary.name,
        libraryImageTint,
    ) { ui, current, serverName, tint ->
        com.dubtonic.app.ui.chrome.LibraryIdentity(
            title = ui.libraryTitle.trim().ifBlank { serverName ?: current?.username.orEmpty() },
            imageModel = ui.libraryImagePath?.let { java.io.File(it) }
                ?: current?.let { "${it.baseUrl.trimEnd('/')}/favicon.ico" },
            tint = tint,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        com.dubtonic.app.ui.chrome.LibraryIdentity(title = "", imageModel = null),
    )

    private val codecReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            // A codec switch in Developer options arrives as a broadcast; re-read at once
            // instead of waiting for the next poll tick.
            refreshAudioLink()
        }
    }

    init {
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                codecReceiver,
                android.content.IntentFilter(
                    "android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED",
                ).apply {
                    addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
                },
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        viewModelScope.launch {
            session.collect { if (it != null) serverLibrary.refresh() }
        }
        connection.connect()
        // A YouTube row starts with a video thumbnail. Resolve the real release cover in
        // the background once the track actually plays.
        viewModelScope.launch {
            connection.state.map { it.trackId }.distinctUntilChanged().collect { id ->
                if (AudioSourceType.isYoutubeId(id)) youtubeMusic.enrichCoverFor(id)
            }
        }
        // The release-cover lookup writes the new artwork to Room; push that row's cover
        // into the live player state so Now Playing swaps away from the thumbnail at once.
        viewModelScope.launch {
            details.collect { track ->
                if (track == null) return@collect
                val currentId = connection.state.value.trackId
                if (!track.isPlayedAs(currentId)) return@collect
                artworkUri(track)?.let { connection.updateArtwork(currentId, it) }
            }
        }
        // Warm the next queued YouTube Music URL while the current song is playing, so a
        // skip or auto-advance opens the stream from memory instead of waiting on a new
        // InnerTube player round-trip.
        viewModelScope.launch {
            var prefetchedKey: String? = null
            connection.state.collect { state ->
                if (!AudioSourceType.isYoutubeId(state.trackId)) return@collect
                val next = state.queue.getOrNull(state.currentIndex + 1) ?: return@collect
                val videoId = AudioSourceType.youtubeVideoId(next.mediaId) ?: return@collect
                val key = next.mediaId + "@" + state.currentIndex
                if (key == prefetchedKey) return@collect
                prefetchedKey = key
                launch(Dispatchers.IO) {
                    runCatching { youtubeStreamResolver.prefetch(videoId) }
                }
            }
        }
        // Scrobble each genuinely new track once, at the moment it starts.
        viewModelScope.launch {
            var lastTrackId: String? = null
            connection.state.collect { state ->
                if (!state.isPlaying || state.title.isBlank() || state.artist.isBlank()) {
                    return@collect
                }
                if (state.trackId == lastTrackId) return@collect
                lastTrackId = state.trackId
                if (!settingsRepository.settings.value.ui.scrobbleListenBrainz) return@collect
                scrobbler.playingNow(state.title, state.artist, state.album)
                scrobbler.submit(
                    title = state.title,
                    artist = state.artist,
                    album = state.album,
                    listenedAt = System.currentTimeMillis() / 1_000L,
                )
            }
        }
    }

    fun playPause() = connection.togglePlayPause()

    fun dismissMiniPlayer() = connection.dismiss()

    fun next() = connection.next()

    fun previous() = connection.previous()

    fun playQueueItem(index: Int) = connection.playQueueItem(index)

    fun removeQueueItem(index: Int) = connection.removeQueueItem(index)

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

    /** Downloads the current track for offline play, or removes that copy when it exists. */
    fun toggleDownload() {
        val track = details.value ?: return
        viewModelScope.launch {
            if (track.isDownloaded) {
                repository.removeDownload(track.id)
            } else {
                repository.downloadTrack(track.id)
            }
        }
    }

    fun setRating(rating: Float) {
        val track = details.value ?: return
        viewModelScope.launch { repository.setRating(track.id, rating) }
    }

    /**
     * Tap on the sparkle: grows ten songs around what is playing and queues them **behind
     * the current item**, so the song on screen finishes first and the ride continues.
     */
    fun queueRelatedMix() {
        val mix = relatedRecommendations()
        if (mix.isEmpty()) {
            flashNotice("Nothing similar in the library yet")
            return
        }
        _relatedMix.value = mix
        connection.playNext(mix.map { it.toMediaItem(artworkUri(it)) })
        flashNotice("${mix.size} related songs queued next")
    }

    /** Long-press: build/refresh the list without touching the queue, ready for the sheet. */
    fun refreshRelatedMix() {
        _relatedMix.value = relatedRecommendations()
    }

    /** Plays the related sheet from a row, keeping the list as the new queue. */
    fun playRelatedFrom(index: Int) {
        val mix = _relatedMix.value.ifEmpty {
            relatedRecommendations().also { _relatedMix.value = it }
        }
        if (index !in mix.indices) return
        connection.play(mix.map { it.toMediaItem(artworkUri(it)) }, index)
    }

    /** `+` on a related row: insert it directly after the current song. */
    fun queueRelatedNext(track: Track) {
        connection.playNext(listOf(track.toMediaItem(artworkUri(track))))
        flashNotice("Playing next: ${track.title}")
    }

    /** Footer action: append the whole related list behind what is already queued. */
    fun addRelatedToQueue() {
        val mix = _relatedMix.value.ifEmpty {
            relatedRecommendations().also { _relatedMix.value = it }
        }
        if (mix.isEmpty()) return
        connection.addToQueue(mix.map { it.toMediaItem(artworkUri(it)) })
        flashNotice("${mix.size} songs added to the queue")
    }

    /**
     * Turns the transient mix into a real playlist, which then lives on the normal playlist
     * page with rename, cover, push-to-server and delete actions.
     */
    fun saveRelatedAsPlaylist() {
        val mix = _relatedMix.value.ifEmpty {
            relatedRecommendations().also { _relatedMix.value = it }
        }
        if (mix.isEmpty()) return
        viewModelScope.launch {
            val name = "Mix · ${details.value?.title ?: "Related"}".take(80)
            val id = repository.createPlaylist(PlaylistSpec(name = name))
            val outcome = repository.addTracksToPlaylist(id, mix.map { it.id })
            flashNotice(
                if (outcome.added > 0) {
                    "Saved ${outcome.added} songs as “$name”"
                } else {
                    "Created “$name”, but no server songs were added"
                }
            )
        }
    }

    private fun relatedRecommendations(): List<Track> {
        val seedTrack = details.value
        val seedId = playback.value.trackId.ifBlank { seedTrack?.playbackId.orEmpty() }
        val all = library.value
        if (all.isEmpty()) return emptyList()
        // buildSonicFlow starts from the seed and then walks to the nearest neighbours.
        // One extra slot so the seed itself can be dropped from the queue.
        if (seedId.isNotBlank()) {
            val flow = buildSonicFlow(
                tracks = all,
                seedId = seedId,
                maxTracks = RELATED_MIX_SIZE + 1,
                seed = System.currentTimeMillis(),
            )
            if (flow.firstOrNull()?.isPlayedAs(seedId) == true) {
                return flow.drop(1).take(RELATED_MIX_SIZE)
            }
        }
        // A YouTube or just-added local row may not be merged into the index yet. Rank the
        // library by the same artist and album instead of leaving Related dead.
        val artist = seedTrack?.artist?.trim()?.lowercase().orEmpty()
        val album = seedTrack?.album?.trim()?.lowercase().orEmpty()
        val ranked = all.asSequence()
            .distinctBy { it.canonicalId ?: it.id }
            .filterNot { it.isPlayedAs(seedId) }
            .sortedWith(
                compareByDescending<Track> {
                    artist.isNotEmpty() && it.artist.trim().lowercase() == artist
                }
                    .thenByDescending<Track> {
                        album.isNotEmpty() && it.album.trim().lowercase() == album
                    }
                    .thenBy { it.id },
            )
            .take(RELATED_MIX_SIZE)
            .toList()
        return ranked.ifEmpty { all.shuffled().take(RELATED_MIX_SIZE) }
    }

    private fun artworkUri(track: Track): Uri? =
        track.coverArtId?.takeIf { it.isNotBlank() }?.let { id ->
            runCatching { urls.coverArtUrl(id, size = 512).toUri() }.getOrNull()
        }

    private fun flashNotice(text: String) {
        _relatedNotice.value = text
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            delay(2_800)
            if (_relatedNotice.value == text) _relatedNotice.value = null
        }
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

    fun setTransportStyle(style: String) = update { settings ->
        val normalized = style.takeIf { it in NowPlayingLayout.TransportStyles } ?: "ARC"
        settings.copy(
            nowPlayingLayout = settings.nowPlayingLayout.copy(transportStyle = normalized),
        )
    }

    fun setVisualizerEnabled(enabled: Boolean) = update { settings ->
        settings.copy(ui = settings.ui.copy(visualizerEnabled = enabled))
    }

    fun setEqualizerEnabled(enabled: Boolean) = update { settings ->
        settings.copy(
            playback = settings.playback.copy(
                equalizer = settings.playback.equalizer.copy(enabled = enabled),
            ),
        )
    }

    fun setEqualizerPreamp(value: Float) = update { settings ->
        settings.copy(
            playback = settings.playback.copy(
                equalizer = settings.playback.equalizer.copy(preampDb = value),
            ),
        )
    }

    fun setEqualizerBands(
        bands: List<com.dubtonic.app.domain.settings.EqualizerBand>,
    ) = update { settings ->
        settings.copy(
            playback = settings.playback.copy(
                equalizer = settings.playback.equalizer.copy(bands = bands.take(16)),
            ),
        )
    }

    fun resetEqualizerBands() = update { settings ->
        settings.copy(
            playback = settings.playback.copy(
                equalizer = settings.playback.equalizer.copy(
                    bands = com.dubtonic.app.domain.settings.DefaultEqualizerBands,
                ),
            ),
        )
    }

    /** True when this build carries an arm64 FFmpeg payload. */
    val ffmpegAvailable: Boolean = ffmpeg.available

    private val _ffmpegVersion = MutableStateFlow<String?>(null)
    val ffmpegVersion: StateFlow<String?> = _ffmpegVersion.asStateFlow()

    private val _ffmpegUpdate = MutableStateFlow<FfmpegUpdate>(FfmpegUpdate.Idle)
    val ffmpegUpdate: StateFlow<FfmpegUpdate> = _ffmpegUpdate.asStateFlow()

    /** Reads the bundled binary's version once, when the FFmpeg sheet first opens. */
    fun loadFfmpegVersion() {
        if (_ffmpegVersion.value != null) return
        viewModelScope.launch { _ffmpegVersion.value = ffmpeg.version() }
    }

    fun checkFfmpegUpdate() {
        if (_ffmpegUpdate.value == FfmpegUpdate.Checking) return
        if (settingsRepository.settings.value.ui.privacyKillSwitch) {
            _ffmpegUpdate.value = FfmpegUpdate.Failed("Privacy mode is on")
            return
        }
        _ffmpegUpdate.value = FfmpegUpdate.Checking
        viewModelScope.launch { _ffmpegUpdate.value = ffmpeg.checkForUpdate() }
    }

    fun setDownloadConversion(enabled: Boolean) = update { settings ->
        settings.copy(downloads = settings.downloads.withConvert(enabled))
    }

    fun setDownloadCodec(codec: AudioCodec) = update { settings ->
        settings.copy(downloads = settings.downloads.withCodec(codec))
    }

    fun setDownloadBitrate(value: Float) = update { settings ->
        settings.copy(downloads = settings.downloads.withBitrate(value.roundToInt()))
    }

    fun setDownloadSampleRate(hz: Int) = update { settings ->
        settings.copy(downloads = settings.downloads.withSampleRate(hz))
    }

    fun setDownloadChannels(channels: Int) = update { settings ->
        settings.copy(downloads = settings.downloads.withChannels(channels))
    }

    fun setDownloadBitDepth(depth: Int) = update { settings ->
        settings.copy(downloads = settings.downloads.withBitDepth(depth))
    }

    /** Apps offered by the save/cache popup, for both server and YouTube Music songs. */
    fun setDownloadApps(packages: List<String>) = update { settings ->
        settings.copy(
            youtube = settings.youtube.copy(
                downloadApps = packages.filter { it.isNotBlank() }.distinct().take(12),
            ),
        )
    }

    fun setNowPlayingLayout(layout: NowPlayingLayout) = update { settings ->
        settings.copy(nowPlayingLayout = layout.normalized())
    }

    fun resetNowPlayingLayout() = update { settings ->
        settings.copy(nowPlayingLayout = NowPlayingLayout())
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    private val _backdropSave = MutableStateFlow<BackdropSaveState>(BackdropSaveState.Idle)

    /** Save progress for the "Save backdrop to gallery" menu row. */
    val backdropSave: StateFlow<BackdropSaveState> = _backdropSave.asStateFlow()

    /**
     * Renders the Now Playing backdrop at the screen's resolution, using the current
     * Appearance settings, and writes it to Pictures/DubTonic. The device wallpaper is
     * never touched.
     */
    fun saveBackdropImage() {
        if (_backdropSave.value == BackdropSaveState.Saving) return
        val artworkUri = playback.value.artworkUri ?: run {
            _backdropSave.value = BackdropSaveState.Failed
            return
        }

        _backdropSave.value = BackdropSaveState.Saving
        viewModelScope.launch {
            val result = runCatching {
                val artwork = withContext(Dispatchers.IO) {
                    imageLoader.bitmapFor(artworkUri, 2048)
                } ?: return@runCatching null
                if (artwork.config == Bitmap.Config.HARDWARE) {
                    throw IllegalStateException("Hardware bitmap reached the software renderer")
                }

                val metrics = context.resources.displayMetrics
                val width = metrics.widthPixels.coerceAtLeast(720)
                val height = metrics.heightPixels.coerceAtLeast(width)
                val ui = settingsRepository.settings.value.ui
                val blurRadiusPx = ui.backdropBlurRadiusDp * metrics.density

                withContext(Dispatchers.IO) {
                    val rendered = if (ui.nowPlayingArtSize == 2) {
                        renderWallpaperBackdrop(artwork, width, height, blurRadiusPx)
                    } else {
                        renderBackdrop(artwork, width, height, blurRadiusPx)
                    }
                    try {
                        val name = backdropFileName(
                            title = details.value?.title ?: playback.value.title,
                            artist = details.value?.artist ?: playback.value.artist,
                            timestampMillis = System.currentTimeMillis(),
                        )
                        BackdropGallery.save(context, rendered, name)
                    } finally {
                        rendered.recycle()
                    }
                }
            }
            result.exceptionOrNull()?.let {
                Log.e("DubTonic", "Backdrop save failed", it)
            }

            val folder = result.getOrNull()
            _backdropSave.value = if (folder != null) {
                BackdropSaveState.Saved(folder)
            } else {
                BackdropSaveState.Failed
            }
        }
    }

    /** Clears the transient pill once the UI has shown it. */
    fun dismissBackdropSave() {
        if (_backdropSave.value != BackdropSaveState.Saving) {
            _backdropSave.value = BackdropSaveState.Idle
        }
    }

    /** The legacy storage permission was declined, or saving is impossible right now. */
    fun reportBackdropSaveDenied() {
        _backdropSave.value = BackdropSaveState.Failed
    }

    private companion object {
        /** Ten songs after the reference, as the mix spec asks. */
        const val RELATED_MIX_SIZE = 10
    }
}
