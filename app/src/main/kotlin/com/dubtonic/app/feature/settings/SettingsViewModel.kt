package com.dubtonic.app.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.data.audio.FfmpegEngine
import com.dubtonic.app.data.cache.AudioCacheEvictor
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.ServerHealthMonitor
import com.dubtonic.app.data.remote.SubsonicApi
import com.dubtonic.app.data.remote.SubsonicAuth
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.SubsonicException
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.remote.validated
import com.dubtonic.app.data.repository.YoutubeMusicRepository
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.SavedBackdrop
import com.dubtonic.app.domain.settings.AlbumColorMode
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.BuiltInTheme
import com.dubtonic.app.domain.settings.HomeShelfMode
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.domain.settings.TimeMachineLens
import com.dubtonic.app.domain.settings.ThemePreset
import com.dubtonic.app.domain.settings.TimeMachineMotion
import com.dubtonic.app.domain.settings.TranscodeProfile
import com.dubtonic.app.domain.settings.UndatedTrackMode
import com.dubtonic.app.data.sync.SyncScheduler
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.playback.AudioLinkFormat
import com.dubtonic.app.playback.AudioOutputMonitor
import com.dubtonic.app.playback.BatteryStyle
import com.dubtonic.app.playback.OutputDeviceProfile
import com.dubtonic.app.playback.toMediaItem
import com.dubtonic.app.ui.chrome.BuiltInThemes
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.image.BackdropStore
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import com.dubtonic.app.ui.image.toStoredPalette
import java.io.File
import java.util.UUID
import com.dubtonic.app.ui.image.AppImageLoader
import com.dubtonic.app.ui.image.renderAppBackdrop
import okhttp3.Cache
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One-shot outcome of "Save current album" in Album Backdrops. */
enum class BackdropMessage {
    NONE,
    NOTHING_PLAYING,
    SAVED,
    FAILED,
}

enum class ServerMessageKind {
    NONE,
    INFO,
    SUCCESS,
    ERROR,
}

data class ServerUiState(
    val baseUrl: String = "",
    val username: String = "",
    val configured: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
    val messageKind: ServerMessageKind = ServerMessageKind.NONE,
    /** OpenSubsonic ping fields, empty when the server does not publish them. */
    val serverType: String = "",
    val serverVersion: String = "",
    val apiVersion: String = "",
    val openSubsonic: Boolean = false,
    /** Read-only scan/folder details from getScanStatus and getMusicFolders. */
    val scanning: Boolean = false,
    val lastScanMs: Long = 0,
    val scanCount: Int? = null,
    val folders: List<String> = emptyList(),
    /** Ids and labels for the folder picker; empty when the server exposes no folder list. */
    val musicFolders: List<ServerFolder> = emptyList(),
)

/** One server music folder, as offered in Settings and used to filter the sync. */
data class ServerFolder(val id: String, val name: String)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val server: ServerUiState = ServerUiState(),
    val syncing: Boolean = false,
    val libraryTracks: Int = 0,
    val syncMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SettingsRepository,
    private val credentials: SubsonicCredentialsStore,
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
    private val syncScheduler: SyncScheduler,
    private val localLibrary: LocalLibraryRepository,
    private val musicRepository: MusicRepository,
    private val connection: PlaybackConnection,
    private val healthMonitor: ServerHealthMonitor,
    private val audioOutput: AudioOutputMonitor,
    private val imageLoader: AppImageLoader,
    private val httpCache: Cache,
    private val cacheEvictor: AudioCacheEvictor,
    private val paletteRepository: AlbumPaletteRepository,
    private val artistProfiles: ArtistProfileRepository,
    private val syncCoordinator: com.dubtonic.app.data.sync.SyncCoordinator,
    private val youtube: YoutubeMusicRepository,
    ffmpeg: FfmpegEngine,
) : ViewModel() {

    /** False on a non-arm64 build or a package without the bundled executable. */
    val ffmpegAvailable: Boolean = ffmpeg.available

    val youtubeConnected: StateFlow<Boolean> = youtube.connected
    val youtubeAccount: StateFlow<String?> = youtube.accountName

    private val _youtubeMessage = MutableStateFlow<String?>(null)
    val youtubeMessage: StateFlow<String?> = _youtubeMessage.asStateFlow()

    /**
     * Stores the pasted music.youtube.com cookies encrypted. A blob copied from two browser
     * profiles contains two sets; [YoutubeMusicRepository.importCookies] validates each one
     * and keeps the first live session.
     */
    fun importYoutubeCookies(raw: String) {
        viewModelScope.launch {
            _youtubeMessage.value = null
            val imported = youtube.importCookies(raw)
            _youtubeMessage.value = if (imported) {
                "YouTube Music connected."
            } else {
                "Those cookies did not sign in. Copy a fresh music.youtube.com cookie export."
            }
        }
    }

    fun clearYoutubeAccount() {
        youtube.clearCookies()
        _youtubeMessage.value = "Signed out of YouTube Music."
    }

    fun dismissYoutubeMessage() {
        _youtubeMessage.value = null
    }

    /** Colours the save-preset dialog would capture right now. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val themePalette: StateFlow<AlbumColors> = combine(
        connection.state.map { it.artworkUri }.distinctUntilChanged(),
        repository.settings.map { it.ui.albumColorMode }.distinctUntilChanged(),
    ) { artwork, mode -> artwork to mode }
        .mapLatest { (artwork, mode) -> paletteRepository.colorsFor(artwork, mode) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlbumColors())

    private val _cacheMessage = MutableStateFlow<String?>(null)
    // Sliders fire on every pixel of a drag. Disk eviction and WorkManager rescheduling are
    // both expensive, so they wait for the finger to settle instead of running per tick.
    private var cacheEvictJob: Job? = null
    private var syncScheduleJob: Job? = null
    val cacheMessage: StateFlow<String?> = _cacheMessage.asStateFlow()

    private val _favoriteMessage = MutableStateFlow<String?>(null)
    val favoriteMessage: StateFlow<String?> = _favoriteMessage.asStateFlow()
    private var favoriteDownloadJob: Job? = null

    /**
     * Download favourites: turning it on immediately pulls every starred track that is not
     * already on the phone, and new favourites are fetched as they are starred.
     */
    fun setDownloadFavorites(enabled: Boolean) {
        update { it.copy(ui = it.ui.copy(downloadFavorites = enabled)) }
        if (!enabled) {
            favoriteDownloadJob?.cancel()
            _favoriteMessage.value = null
            return
        }
        favoriteDownloadJob?.cancel()
        favoriteDownloadJob = viewModelScope.launch {
            _favoriteMessage.value = "Looking for favourites…"
            val pending = withContext(Dispatchers.IO) {
                runCatching { musicRepository.tracksSnapshot() }.getOrDefault(emptyList())
                    .filter { it.isFavorite && !it.isDownloaded && it.localUri == null }
            }
            if (pending.isEmpty()) {
                _favoriteMessage.value = "Favourites are already on this phone"
                return@launch
            }
            var done = 0
            var failed = 0
            pending.forEachIndexed { index, track ->
                if (!isActive) return@launch
                _favoriteMessage.value = "Downloading ${index + 1} of ${pending.size}: ${track.title}"
                when (musicRepository.downloadTrack(track.id)) {
                    is AppResult.Success -> done++
                    is AppResult.Failure -> failed++
                }
            }
            _favoriteMessage.value = buildString {
                append("Downloaded $done of ${pending.size} favourites")
                if (failed > 0) append(" · $failed failed")
            }
        }
    }

    /**
     * Frees the two caches that grow without a user-facing download: Coil's artwork cache
     * and the OkHttp GET cache. Downloads are only trimmed to the configured size/age caps,
     * so a cleanup never deletes music the user chose to keep.
     */
    fun cleanCaches() {
        viewModelScope.launch {
            val freed = withContext(Dispatchers.IO) {
                var bytes = 0L
                runCatching {
                    imageLoader.loader.memoryCache?.clear()
                    paletteRepository.clearCache()
                    imageLoader.loader.diskCache?.let { cache ->
                        bytes += cache.size
                        cache.clear()
                    }
                    bytes += httpCache.size()
                    httpCache.evictAll()
                }
                runCatching { cacheEvictor.evictNow() }
                bytes
            }
            val mb = freed / (1024L * 1024L)
            _cacheMessage.value = if (mb > 0) "Cleared $mb MB" else "Caches cleared"
        }
    }

    /** Output-device profiles, shared with Now Playing through the same singleton. */
    val outputDevice = audioOutput.device
    val deviceProfiles: StateFlow<List<OutputDeviceProfile>> = audioOutput.profiles

    /** Source stream sample rate for the active track, shown beside the Bluetooth link. */
    val streamSampleRateHz: StateFlow<Int?> = connection.state
        .map { it.trackId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(null)
            else musicRepository.observeTrack(id).map { it?.sampleRateHz }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _audioLink = MutableStateFlow<AudioLinkFormat?>(null)
    val audioLink: StateFlow<AudioLinkFormat?> = _audioLink.asStateFlow()

    fun refreshAudioLink() {
        viewModelScope.launch {
            audioOutput.refreshBattery()
            _audioLink.value = runCatching { audioOutput.readBluetoothLink() }.getOrNull()
        }
    }

    fun renameDevice(key: String, name: String) = audioOutput.renameDevice(key, name)

    fun setDeviceImage(key: String, uri: Uri?) = audioOutput.setDeviceImage(key, uri)

    fun setDeviceBatteryStyle(key: String, style: BatteryStyle) =
        audioOutput.setDeviceBatteryStyle(key, style)

    fun setDeviceBattery(key: String, percent: Int?) =
        audioOutput.setDeviceBattery(key, percent)

    fun setDeviceFavorite(key: String, favorite: Boolean) =
        audioOutput.setDeviceFavorite(key, favorite)

    fun deleteDevice(key: String) = audioOutput.deleteDevice(key)

    /** Live server round-trip, shared with Now Playing through the singleton monitor. */
    val serverHealth = healthMonitor.health

    private val server = MutableStateFlow(
        credentials.current().let { session ->
            ServerUiState(
                baseUrl = session?.baseUrl.orEmpty(),
                username = session?.username.orEmpty(),
                configured = session != null,
            )
        }
    )

    private val syncing = MutableStateFlow(false)
    private val syncMessage = MutableStateFlow<String?>(null)

    /** Drives the pill label: no rows means a first sync, rows mean a re-sync. */
    private val libraryTracks = musicRepository.observeTrackCount().stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = 0,
    )

    val state: StateFlow<SettingsUiState> = combine(
        repository.settings,
        server,
        syncing,
        syncMessage,
        libraryTracks,
    ) { settings, server, isSyncing, message, tracks ->
        SettingsUiState(
            settings = settings,
            server = server,
            syncing = isSyncing,
            libraryTracks = tracks,
            syncMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setHintsEnabled(enabled: Boolean) = update {
        it.copy(hints = it.hints.copy(enabled = enabled))
    }

    /** Clears the toured-screen list so hints appear once on every screen again. */
    fun resetHints() = update {
        it.copy(hints = it.hints.copy(enabled = true, visitedScreens = emptyList()))
    }

    /** Reopens the first-run welcome without touching any connection or library data. */
    fun replayWelcome() {
        viewModelScope.launch {
            repository.update { it.copy(onboardingCompleted = false) }
        }
    }

    fun connect(baseUrl: String, username: String, password: String) {
        if (server.value.busy) return
        viewModelScope.launch {
            server.update { it.copy(busy = true, message = null) }

            val saved = runCatching {
                credentials.save(baseUrl, username, password)
            }.getOrNull()

            if (saved == null) {
                server.update {
                    it.copy(busy = false, configured = false, message = "Enter a valid server URL")
                }
                return@launch
            }

            val result = runCatching {
                api.ping(urls.rest("ping")).validated()
            }

            result.onSuccess { pingBody ->
                val negotiated = SubsonicAuth.negotiate(saved.apiVersion, pingBody.version)
                credentials.updateApiVersion(negotiated)
                server.value = ServerUiState(
                    baseUrl = saved.baseUrl,
                    username = saved.username,
                    configured = true,
                    busy = false,
                    message = "Connected ✓",
                    messageKind = ServerMessageKind.SUCCESS,
                    serverType = pingBody.type.orEmpty(),
                    serverVersion = pingBody.serverVersion.orEmpty(),
                    apiVersion = pingBody.version.orEmpty(),
                    openSubsonic = pingBody.openSubsonic == true,
                )
                loadServerDetails()
            }.onFailure { error ->
                // Only a rejected username/password throws the session away. A timeout, a
                // blocked cleartext request or a server that is simply off must not erase
                // credentials the user just entered, or the next launch is signed out.
                val rejected = (error as? SubsonicException)?.code == CODE_WRONG_CREDENTIALS
                if (rejected) {
                    credentials.clear()
                    server.value = ServerUiState(
                        baseUrl = saved.baseUrl,
                        username = saved.username,
                        configured = false,
                        busy = false,
                        message = error.message ?: "Wrong username or password",
                        messageKind = ServerMessageKind.ERROR,
                    )
                } else {
                    server.value = ServerUiState(
                        baseUrl = saved.baseUrl,
                        username = saved.username,
                        configured = true,
                        busy = false,
                        message = "Server unreachable (${error.message ?: "no answer"}). " +
                            "Details are saved; sync and playback retry later.",
                        messageKind = ServerMessageKind.ERROR,
                    )
                }
            }
        }
    }

    fun disconnect() {
        credentials.clear()
        server.value = ServerUiState(message = "Disconnected", messageKind = ServerMessageKind.INFO)
    }

    fun dismissServerMessage() {
        server.update { it.copy(message = null, messageKind = ServerMessageKind.NONE) }
    }

    fun refreshServerHealth() {
        healthMonitor.refresh()
        loadServerDetails()
    }

    /**
     * Reads the things the server can tell us but the library sync does not need: the scan
     * state, the last scan time and the music folders. Read-only, so it is safe on every
     * refresh and never touches the connection state.
     */
    private fun loadServerDetails() {
        if (!server.value.configured || server.value.busy) return
        viewModelScope.launch {
            // Two independent optional endpoints: a server that does not implement
            // getScanStatus must still get its music-folder list.
            val scan = runCatching {
                api.getScanStatus(urls.rest("getScanStatus")).validated().scanStatus
            }.getOrNull()
            val musicFolders = runCatching {
                api.getMusicFolders(urls.rest("getMusicFolders"))
                    .validated()
                    .musicFolders
                    ?.musicFolder
                    .orEmpty()
                    .filter { it.id.isNotBlank() }
                    .map { folder ->
                        ServerFolder(
                            id = folder.id,
                            name = folder.name?.takeIf(String::isNotBlank) ?: "Folder ${folder.id}",
                        )
                    }
            }.getOrDefault(emptyList())
            server.update {
                it.copy(
                    scanning = scan?.scanning == true,
                    lastScanMs = com.dubtonic.app.data.remote.parseTimestamp(scan?.lastScan),
                    scanCount = scan?.count,
                    folders = musicFolders.map { folder -> folder.name },
                    musicFolders = musicFolders,
                )
            }
        }
    }

    /** Folds or unfolds one Settings group; the choice is persisted with the rest of the UI. */
    fun toggleSettingsSection(key: String) = update { current ->
        val collapsed = current.ui.collapsedSettingsSections
        current.copy(
            ui = current.ui.copy(
                collapsedSettingsSections = if (key in collapsed) {
                    collapsed - key
                } else {
                    collapsed + key
                },
            ),
        )
    }

    /**
     * Pulls the whole Subsonic library into Room without leaving Settings. The count flow
     * flips the pill to Re-sync as soon as the rows land, so no extra "done" state is kept.
     */
    fun syncLibrary() {
        syncCoordinator.start()
    }

    fun setBlur(value: Float) = update {
        it.copy(ui = it.ui.copy(blurRadiusDp = value.roundToInt()))
    }

    fun setAlbumArtBackground(enabled: Boolean) = update {
        it.copy(
            ui = it.ui.copy(
                albumArtBackground = enabled,
                // Turning live art on releases a pinned Album Backdrop.
                appBackdropId = if (enabled) null else it.ui.appBackdropId,
            ),
        )
    }

    fun setAlbumColorMode(mode: AlbumColorMode) = update {
        it.copy(ui = it.ui.copy(albumColorMode = mode))
    }

    fun setAnimationScale(value: Float) = update {
        it.copy(ui = it.ui.copy(animationScale = value))
    }

    fun setUiScale(value: Float) = update {
        it.copy(ui = it.ui.copy(uiScale = value.coerceIn(0.80f, 1.20f)))
    }

    fun setCustomBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(context.filesDir, "custom_background.img")
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Image could not be opened")
                    input.use { source -> out.outputStream().use { source.copyTo(it) } }
                    out.absolutePath
                }.getOrNull()
            }
            if (path != null) {
                update { it.copy(ui = it.ui.copy(customBackgroundPath = path)) }
            }
        }
    }

    fun setCustomBackgroundTint(value: Float) = update {
        it.copy(ui = it.ui.copy(customBackgroundTint = value.coerceIn(0f, 0.85f)))
    }

    fun clearCustomBackgroundImage() {
        viewModelScope.launch {
            val old = repository.settings.value.ui.customBackgroundPath
            update { it.copy(ui = it.ui.copy(customBackgroundPath = null)) }
            if (old != null) {
                withContext(Dispatchers.IO) { runCatching { File(old).delete() } }
            }
        }
    }

    fun setGlassAlpha(value: Float) = update {
        it.copy(ui = it.ui.copy(glassAlpha = value))
    }

    fun setStreamLinksEnabled(enabled: Boolean) = update {
        it.copy(streamLinks = it.streamLinks.copy(enabled = enabled))
    }

    fun setStatusBarVisibility(value: com.dubtonic.app.domain.settings.BarVisibility) = update {
        it.copy(systemBars = it.systemBars.copy(statusBar = value))
    }

    fun setNavigationBarVisibility(value: com.dubtonic.app.domain.settings.BarVisibility) = update {
        it.copy(systemBars = it.systemBars.copy(navigationBar = value))
    }

    fun toggleStreamPlatform(platform: com.dubtonic.app.domain.stream.StreamPlatform, on: Boolean) = update {
        val current = it.streamLinks.platforms
        it.copy(streamLinks = it.streamLinks.copy(platforms = if (on) current + platform else current - platform))
    }

    /** Adds or edits a custom artist link. New icon images are copied into app-private storage. */
    fun saveCustomStreamLink(
        id: String?,
        label: String,
        kind: com.dubtonic.app.domain.stream.CustomStreamKind,
        target: String,
        iconUri: Uri?,
    ) {
        val cleanLabel = label.trim().take(48)
        val cleanTarget = target.trim().take(2_048)
        if (cleanLabel.isBlank() || cleanTarget.isBlank()) return
        viewModelScope.launch {
            val resolvedId = id ?: UUID.randomUUID().toString()
            val existing = repository.settings.value.streamLinks.customLinks
                .firstOrNull { it.id == resolvedId }
            var iconPath = if (kind == com.dubtonic.app.domain.stream.CustomStreamKind.APP) {
                null
            } else {
                existing?.iconPath
            }
            if (iconUri != null) {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(context.filesDir, "stream_icons").apply { mkdirs() }
                        val out = File(dir, "$resolvedId.img")
                        val input = context.contentResolver.openInputStream(iconUri)
                            ?: error("Image could not be opened")
                        input.use { source -> out.outputStream().use { source.copyTo(it) } }
                        out.absolutePath
                    }.getOrNull()
                }
                if (saved != null) iconPath = saved
            }
            val link = com.dubtonic.app.domain.stream.CustomStreamLink(
                id = resolvedId,
                label = cleanLabel,
                kind = kind,
                target = cleanTarget,
                iconPath = iconPath,
            )
            update { settings ->
                val current = settings.streamLinks.customLinks
                val next = if (current.any { it.id == resolvedId }) {
                    current.map { if (it.id == resolvedId) link else it }
                } else {
                    (current + link).takeLast(30)
                }
                settings.copy(streamLinks = settings.streamLinks.copy(customLinks = next))
            }
        }
    }

    fun deleteCustomStreamLink(id: String) {
        viewModelScope.launch {
            val removed = repository.settings.value.streamLinks.customLinks
                .firstOrNull { it.id == id }
            update { settings ->
                settings.copy(
                    streamLinks = settings.streamLinks.copy(
                        customLinks = settings.streamLinks.customLinks.filterNot { it.id == id },
                    ),
                )
            }
            val path = removed?.iconPath ?: return@launch
            withContext(Dispatchers.IO) { runCatching { File(path).delete() } }
        }
    }

    fun setLibraryTitle(title: String) = update {
        it.copy(ui = it.ui.copy(libraryTitle = title.take(60)))
    }

    fun setLibraryImagePath(path: String?) = update {
        it.copy(ui = it.ui.copy(libraryImagePath = path))
    }

    fun setPillBlur(value: Float) = update {
        it.copy(ui = it.ui.copy(pillBlurDp = value.roundToInt()))
    }

    fun setPillTransparency(value: Float) = update {
        it.copy(ui = it.ui.copy(pillTransparency = value))
    }

    fun setScrollBlurMode(mode: ScrollBlurMode) = update {
        it.copy(ui = it.ui.copy(scrollBlurMode = mode))
    }

    fun setMotionBlurIntensity(value: Float) = update {
        it.copy(ui = it.ui.copy(motionBlurIntensity = value.roundToInt()))
    }

    fun setAudioCompatibilityMode(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(audioCompatibilityMode = enabled))
    }

    fun setWifiBufferMb(value: Float) = update {
        it.copy(playback = it.playback.copy(
            wifiBuffer = it.playback.wifiBuffer.copy(targetBufferMb = value.roundToInt())
        ))
    }

    fun setCellularBufferMb(value: Float) = update {
        it.copy(playback = it.playback.copy(
            cellularBuffer = it.playback.cellularBuffer.copy(targetBufferMb = value.roundToInt())
        ))
    }

    fun setWifiMinBufferSeconds(value: Float) = update {
        it.copy(playback = it.playback.copy(
            wifiBuffer = it.playback.wifiBuffer.copy(minBufferMs = (value * 1_000).toLong())
        ))
    }

    fun setCrossfadeMs(value: Float) = update {
        it.copy(playback = it.playback.copy(crossfadeMs = value.roundToInt()))
    }


    fun setSkipSilence(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(skipSilence = enabled))
    }

    fun setPauseOnHeadphonesDisconnect(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(pauseOnHeadphonesDisconnect = enabled))
    }

    fun setResumeQueueOnStart(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(resumeQueueOnStart = enabled))
    }

    fun setSwipeToQueue(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(swipeToQueue = enabled))
    }

    fun setReducedMotion(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(reducedMotion = enabled))
    }

    fun setPrivacyKillSwitch(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(privacyKillSwitch = enabled))
    }

    /** Theme preference: SYSTEM (automatic), LIGHT or DARK. */
    fun setThemeMode(mode: String) = update { current ->
        val upper = mode.uppercase()
        val fixed = BuiltInThemes.fixed(current.ui.builtInTheme)
        // Fixed built-in themes own their appearance; switching to Automatic or the opposite
        // mode drops back to Matte Frost instead of showing a mismatched palette.
        val resetBuiltIn = fixed != null &&
            (upper == "SYSTEM" || (upper == "DARK") != fixed.dark)
        current.copy(
            ui = current.ui.copy(
                themeMode = upper,
                builtInTheme = if (resetBuiltIn) {
                    BuiltInTheme.MATTE_FROST
                } else {
                    current.ui.builtInTheme
                },
            ),
        )
    }

    /**
     * Selects a built-in palette. Fixed-appearance themes set the matching light/dark mode
     * and clear any applied preset palette; layout and motion settings are left untouched.
     */
    fun applyBuiltInTheme(theme: BuiltInTheme) = update { current ->
        val spec = BuiltInThemes.fixed(theme)
        current.copy(
            ui = current.ui.copy(
                builtInTheme = theme,
                themeMode = spec?.let { if (it.dark) "DARK" else "LIGHT" }
                    ?: current.ui.themeMode,
                appliedThemePresetId = null,
                forcedPalette = null,
            ),
        )
    }

    fun setListLayout(category: AppListCategory, layout: AppListLayout) = update { current ->
        current.copy(
            ui = current.ui.copy(
                listLayouts = current.ui.listLayouts.withLayout(category, layout),
            ),
        )
    }

    fun setListGridColumns(category: AppListCategory, columns: Int) = update { current ->
        current.copy(
            ui = current.ui.copy(
                listLayouts = current.ui.listLayouts.withGridColumns(category, columns),
            ),
        )
    }

    fun setServiceCredential(service: String, value: String) = update { current ->
        val ui = when (service) {
            "lastfm" -> current.ui.copy(lastFmApiKey = value)
            "listenbrainz" -> current.ui.copy(listenBrainzToken = value)
            "audiodb" -> current.ui.copy(audioDbKey = value)
            // Unknown targets never overwrite another service's key.
            else -> current.ui
        }
        current.copy(ui = ui)
    }

    fun setShowBatteryOutline(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(showBatteryOutline = enabled))
    }

    fun setShadowTint(argb: Int?) = update {
        it.copy(ui = it.ui.copy(shadowTintArgb = argb))
    }

    fun setShadowScale(value: Float) = update {
        it.copy(ui = it.ui.copy(shadowScale = value))
    }

    fun setPulseShadows(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(pulseShadows = enabled))
    }

    fun setPulseStrength(value: Float) = update {
        it.copy(ui = it.ui.copy(pulseStrength = value))
    }

    fun setSwipeRightAction(action: com.dubtonic.app.domain.settings.SwipeRightAction) = update {
        it.copy(ui = it.ui.copy(swipeRightAction = action))
    }

    fun setSwipeLeftAction(action: com.dubtonic.app.domain.settings.SwipeLeftAction) = update {
        it.copy(ui = it.ui.copy(swipeLeftAction = action))
    }

    fun setListenBrainzScrobbling(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(scrobbleListenBrainz = enabled))
    }

    fun setTitleTransparency(value: Float) = update {
        it.copy(ui = it.ui.copy(titleTransparency = value))
    }

    fun setSubtitleTransparency(value: Float) = update {
        it.copy(ui = it.ui.copy(subtitleTransparency = value))
    }

    fun setBackgroundTransparency(value: Float) = update {
        it.copy(ui = it.ui.copy(backgroundTransparency = value))
    }

    /** Light theme canvas whiteness, from the grey wall (0) to paper white (1). */
    fun setLightBackgroundWhite(value: Float) = update {
        it.copy(ui = it.ui.copy(lightBackgroundWhite = value))
    }

    fun setOnlineArtistArtwork(enabled: Boolean) = update {
        it.copy(artwork = it.artwork.copy(onlineArtistArtwork = enabled))
    }

    fun setMetadataProvider(provider: com.dubtonic.app.domain.settings.MetadataProvider) {
        viewModelScope.launch {
            // Old rows would otherwise shadow the new source for up to a month.
            artistProfiles.clearCache()
            update { it.copy(artwork = it.artwork.copy(metadataProvider = provider)) }
        }
    }

    fun setTimeMachineMotion(mode: TimeMachineMotion) = update {
        it.copy(ui = it.ui.copy(timeMachineMotion = mode))
    }

    fun setHomeShelfOrder(order: List<String>) = update {
        it.copy(ui = it.ui.copy(homeShelfOrder = order))
    }

    fun setHomeShelfMode(shelf: String, mode: HomeShelfMode) = update {
        it.copy(ui = it.ui.copy(homeShelfModes = it.ui.homeShelfModes + (shelf to mode.name)))
    }

    fun setReplayGainEnabled(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(replayGain = it.playback.replayGain.copy(enabled = enabled)))
    }

    /** Track or album gain tags. Album mode keeps a record's relative loudness intact. */
    fun setReplayGainMode(mode: com.dubtonic.app.domain.settings.ReplayGainMode) = update {
        it.copy(playback = it.playback.copy(replayGain = it.playback.replayGain.copy(mode = mode)))
    }

    fun setReplayGainPreamp(value: Float) = update {
        it.copy(playback = it.playback.copy(replayGain = it.playback.replayGain.copy(preampDb = value)))
    }

    fun setEqualizerEnabled(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(equalizer = it.playback.equalizer.copy(enabled = enabled)))
    }

    fun setEqualizerPreamp(value: Float) = update {
        it.copy(playback = it.playback.copy(equalizer = it.playback.equalizer.copy(preampDb = value)))
    }

    /** Moves one band's gain; the audio chain picks the change up on its next buffer. */
    fun setEqualizerBandGain(index: Int, gainDb: Float) = update { current ->
        val bands = current.playback.equalizer.bands
        if (index !in bands.indices) {
            current
        } else {
            current.copy(
                playback = current.playback.copy(
                    equalizer = current.playback.equalizer.copy(
                        bands = bands.mapIndexed { bandIndex, band ->
                            if (bandIndex == index) band.copy(gainDb = gainDb) else band
                        },
                    ),
                ),
            )
        }
    }

    /** Replaces all ten band gains in one write (presets, curve drags). */
    fun setEqualizerBands(bands: List<com.dubtonic.app.domain.settings.EqualizerBand>) = update {
        it.copy(
            playback = it.playback.copy(
                equalizer = it.playback.equalizer.copy(bands = bands.take(16)),
            ),
        )
    }

    /** Back to the flat ten-band curve. */
    fun resetEqualizerBands() = update {
        it.copy(
            playback = it.playback.copy(
                equalizer = it.playback.equalizer.copy(
                    bands = com.dubtonic.app.domain.settings.DefaultEqualizerBands,
                ),
            ),
        )
    }

    fun setSyncIntervalMinutes(value: Float) {
        viewModelScope.launch {
            repository.update {
                it.copy(library = it.library.copy(syncIntervalMinutes = value.roundToInt()))
            }
            scheduleSyncAfterDrag()
        }
    }

    fun setSyncOnWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            repository.update { it.copy(library = it.library.copy(syncOnWifiOnly = enabled)) }
            scheduleSyncAfterDrag()
        }
    }

    private fun scheduleSyncAfterDrag() {
        syncScheduleJob?.cancel()
        syncScheduleJob = viewModelScope.launch {
            delay(500)
            syncScheduler.schedule()
        }
    }

    /**
     * Limits the library sync to the chosen server folders. Empty means all folders.
     * Applying a selection starts a sync so the prune of the other folders happens now.
     */
    /** Brings every song hidden from Library back in one tap. */
    fun restoreHiddenSongs() = update {
        it.copy(library = it.library.copy(hiddenTrackKeys = emptySet()))
    }

    fun unhideTrack(key: String) = update {
        it.copy(
            library = it.library.copy(
                hiddenTrackKeys = it.library.hiddenTrackKeys - key,
            ),
        )
    }

    fun setMusicFolderIds(ids: List<String>) {
        viewModelScope.launch {
            repository.update {
                it.copy(library = it.library.copy(musicFolderIds = ids))
            }
            syncCoordinator.start()
        }
    }

    fun setImageCacheMb(value: Float) = update {
        it.copy(cache = it.cache.copy(imageDiskMb = value.roundToInt()))
    }

    fun setAudioCacheMb(value: Float) {
        val target = value.roundToInt()
        update { it.copy(cache = it.cache.copy(audioCacheMb = target)) }
        evictAfterDrag { cacheEvictor.evictNow(limitMb = target) }
    }

    fun setCacheMaxAgeDays(value: Float) {
        val target = value.roundToInt()
        update { it.copy(cache = it.cache.copy(maxAgeDays = target)) }
        evictAfterDrag { cacheEvictor.evictNow(maxAgeDays = target) }
    }

    private fun evictAfterDrag(block: suspend () -> Unit) {
        cacheEvictJob?.cancel()
        cacheEvictJob = viewModelScope.launch {
            delay(500)
            runCatching { block() }
        }
    }

    fun setSmartOfflineBuffer(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(smartOfflineBuffer = enabled))
    }

    fun setTintIntensity(value: Float) = update {
        it.copy(ui = it.ui.copy(tintIntensity = value))
    }

    fun setBackdropBlurRadiusDp(value: Int) = update {
        it.copy(ui = it.ui.copy(backdropBlurRadiusDp = value))
    }

    /** Master switch for the audio-tap visualiser inside the playback pipeline. */
    fun setVisualizerEnabled(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(visualizerEnabled = enabled))
    }

    fun setTimeMachineLens(lens: TimeMachineLens) = update {
        it.copy(ui = it.ui.copy(timeMachineLens = lens))
    }

    fun setUndatedTrackMode(mode: UndatedTrackMode) = update {
        it.copy(ui = it.ui.copy(undatedTrackMode = mode))
    }

    /** Global Streams is opt-in only; nothing is fetched unless this is on. */
    fun setGlobalStreamsOptIn(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(globalStreamsOptIn = enabled))
    }

    fun setRingSpinSensitivity(value: Float) = update {
        it.copy(ui = it.ui.copy(ringSpinSensitivity = value))
    }

    fun setYoutubeEnabled(enabled: Boolean) = update {
        it.copy(youtube = it.youtube.copy(enabled = enabled))
    }

    fun setYoutubePatchedEngine(enabled: Boolean) = update {
        it.copy(youtube = it.youtube.copy(usePatchedEngine = enabled))
    }

    /** Packages offered by the Download button on a YouTube Music song. */
    fun setYoutubeDownloadApps(packages: List<String>) = update {
        it.copy(
            youtube = it.youtube.copy(
                downloadApps = packages.filter { pkg -> pkg.isNotBlank() }.distinct().take(12),
            ),
        )
    }

    fun setAllowMeteredStreaming(enabled: Boolean) = update {
        it.copy(network = it.network.copy(allowMeteredStreaming = enabled))
    }

    fun setPreferLocalCopy(enabled: Boolean) = update {
        it.copy(network = it.network.copy(preferLocalCopy = enabled))
    }

    fun setCellularCodec(codec: AudioCodec) = update {
        val current = it.network.cellularTranscode
        val bitrate = if (codec.isLossless) {
            0
        } else {
            // Keep a sensible value when switching lossy codecs; never inherit 320 kbps Opus.
            codec.coerceBitrate(
                current.maxBitrateKbps.takeIf { saved -> saved > 0 } ?: codec.defaultBitrateKbps,
            )
        }
        it.copy(network = it.network.copy(
            cellularTranscode = current.copy(
                enabled = codec != AudioCodec.ORIGINAL,
                codec = codec,
                maxBitrateKbps = bitrate,
            )
        ))
    }

    fun setCellularBitrate(value: Float) = update {
        val codec = it.network.cellularTranscode.codec
        it.copy(network = it.network.copy(
            cellularTranscode = it.network.cellularTranscode.copy(
                maxBitrateKbps = codec.coerceBitrate(value.roundToInt()),
            )
        ))
    }

    fun setWifiOriginal(enabled: Boolean) = update {
        it.copy(network = it.network.copy(
            wifiTranscode = if (enabled) {
                TranscodeProfile()
            } else {
                // FLAC is bit-exact; a maxBitRate cap would make Navidrome pick a downsample codec.
                TranscodeProfile(enabled = true, codec = AudioCodec.FLAC, maxBitrateKbps = 0)
            }
        ))
    }

    fun setDownloadConversion(enabled: Boolean) = update {
        it.copy(downloads = it.downloads.withConvert(enabled))
    }

    fun setDownloadCodec(codec: AudioCodec) = update {
        it.copy(downloads = it.downloads.withCodec(codec))
    }

    fun setDownloadBitrate(value: Float) = update {
        it.copy(downloads = it.downloads.withBitrate(value.roundToInt()))
    }

    fun setDownloadSampleRate(hz: Int) = update {
        it.copy(downloads = it.downloads.withSampleRate(hz))
    }

    fun setDownloadChannels(channels: Int) = update {
        it.copy(downloads = it.downloads.withChannels(channels))
    }

    fun setDownloadBitDepth(depth: Int) = update {
        it.copy(downloads = it.downloads.withBitDepth(depth))
    }

    val local: StateFlow<LocalLibraryState> = localLibrary.state

    fun addLocalFolder(uri: Uri) = viewModelScope.launch { localLibrary.addFolder(uri) }

    /** Adds a folder by filesystem path, e.g. /Music/SpotifFlac, without the SAF picker. */
    fun addLocalPath(path: String) = viewModelScope.launch { localLibrary.addPath(path) }

    fun removeLocalFolder(uri: String) = viewModelScope.launch {
        localLibrary.removeFolder(uri)
    }

    fun rescanLocal() = viewModelScope.launch { localLibrary.rescan() }

    /** Plays every scanned file, or just one codec group, through the session player. */
    fun playLocal(codec: String? = null) {
        val tracks = local.value.tracks.filter { codec == null || it.codec == codec }
        if (tracks.isEmpty()) return
        connection.play(
            tracks.map { track -> track.toMediaItem() }
        )
    }

    init {
        viewModelScope.launch {
            syncCoordinator.state.collect { status ->
                syncing.value = status.running
                if (status.message != null) syncMessage.value = status.message
            }
        }
        viewModelScope.launch { localLibrary.refreshFolders() }
        if (server.value.configured) loadServerDetails()
    }

    /**
     * Saves the appearance controls currently on screen, optionally pinning the palette that
     * is showing. A preset without colours keeps following each album.
     */
    fun saveThemePreset(name: String, includeColors: Boolean) {
        viewModelScope.launch {
            val ui = repository.settings.first().ui
            val palette = if (includeColors) {
                runCatching {
                    paletteRepository.colorsFor(connection.state.value.artworkUri, ui.albumColorMode)
                }.getOrDefault(AlbumColors())
            } else {
                null
            }
            val preset = ThemePreset(
                id = UUID.randomUUID().toString(),
                name = name.trim().ifBlank { "Theme ${ui.themePresets.size + 1}" },
                createdAtMs = System.currentTimeMillis(),
                colors = palette?.toStoredPalette(),
                tintIntensity = ui.tintIntensity,
                pillTransparency = ui.pillTransparency,
                pillBlurDp = ui.pillBlurDp,
                blurRadiusDp = ui.blurRadiusDp,
                backdropBlurRadiusDp = ui.backdropBlurRadiusDp,
                glassAlpha = ui.glassAlpha,
                albumColorMode = ui.albumColorMode,
                animationScale = ui.animationScale,
                reducedMotion = ui.reducedMotion,
                scrollBlurMode = ui.scrollBlurMode,
                motionBlurIntensity = ui.motionBlurIntensity,
                nowPlayingArtSize = ui.nowPlayingArtSize,
            )
            update { settings ->
                settings.copy(ui = settings.ui.copy(themePresets = settings.ui.themePresets + preset))
            }
        }
    }

    fun applyThemePreset(id: String) {
        viewModelScope.launch {
            val ui = repository.settings.first().ui
            val preset = ui.themePresets.firstOrNull { it.id == id } ?: return@launch
            update { settings ->
                settings.copy(
                    ui = settings.ui.copy(
                        tintIntensity = preset.tintIntensity,
                        pillTransparency = preset.pillTransparency,
                        pillBlurDp = preset.pillBlurDp,
                        blurRadiusDp = preset.blurRadiusDp,
                        backdropBlurRadiusDp = preset.backdropBlurRadiusDp,
                        glassAlpha = preset.glassAlpha,
                        albumColorMode = preset.albumColorMode,
                        animationScale = preset.animationScale,
                        reducedMotion = preset.reducedMotion,
                        scrollBlurMode = preset.scrollBlurMode,
                        motionBlurIntensity = preset.motionBlurIntensity,
                        nowPlayingArtSize = preset.nowPlayingArtSize,
                        forcedPalette = preset.colors,
                        appliedThemePresetId = preset.id,
                        builtInTheme = BuiltInTheme.MATTE_FROST,
                    ),
                )
            }
        }
    }

    fun deleteThemePreset(id: String) {
        update { settings ->
            val ui = settings.ui
            val wasApplied = ui.appliedThemePresetId == id
            settings.copy(
                ui = ui.copy(
                    themePresets = ui.themePresets.filterNot { it.id == id },
                    appliedThemePresetId = if (wasApplied) null else ui.appliedThemePresetId,
                    forcedPalette = if (wasApplied) null else ui.forcedPalette,
                ),
            )
        }
    }

    // --- Album Backdrops ---------------------------------------------------------------

    private val _backdropSaving = MutableStateFlow(false)
    val backdropSaving: StateFlow<Boolean> = _backdropSaving.asStateFlow()

    private val _backdropMessage = MutableStateFlow(BackdropMessage.NONE)
    val backdropMessage: StateFlow<BackdropMessage> = _backdropMessage.asStateFlow()

    /**
     * Renders the playing album's artwork into a screen-sized blurred JPEG and adds it to
     * the Album Backdrops history. The sharp cover is kept as a small badge; nothing is
     * written to the phone's gallery.
     */
    fun saveCurrentAlbumBackdrop() {
        if (_backdropSaving.value) return
        val now = connection.state.value
        val artwork = now.artworkUri
        if (artwork == null) {
            _backdropMessage.value = BackdropMessage.NOTHING_PLAYING
            return
        }
        _backdropMessage.value = BackdropMessage.NONE
        _backdropSaving.value = true
        viewModelScope.launch {
            val entry = runCatching {
                val source = withContext(Dispatchers.IO) {
                    imageLoader.bitmapFor(artwork, 2048)
                } ?: error("Album artwork unavailable")

                val metrics = context.resources.displayMetrics
                val width = metrics.widthPixels.coerceAtLeast(720)
                val height = metrics.heightPixels.coerceAtLeast(width)
                val ui = repository.settings.value.ui
                val blurRadiusPx = ui.backdropBlurRadiusDp.coerceIn(0, 100) * metrics.density
                val id = UUID.randomUUID().toString()

                withContext(Dispatchers.IO) {
                    val rendered = renderAppBackdrop(source, width, height, blurRadiusPx)
                    try {
                        val names = BackdropStore.save(context, id, rendered, source)
                            ?: error("Backdrop could not be written")
                        SavedBackdrop(
                            id = id,
                            backdropFile = names.first,
                            artist = now.artist,
                            album = now.album,
                            title = now.title,
                            savedAtMs = System.currentTimeMillis(),
                            artFile = names.second,
                        )
                    } finally {
                        rendered.recycle()
                    }
                }
            }.getOrNull()

            _backdropSaving.value = false
            if (entry == null) {
                _backdropMessage.value = BackdropMessage.FAILED
                return@launch
            }

            val updated = repository.update { settings ->
                settings.copy(
                    ui = settings.ui.copy(
                        albumBackdrops = (settings.ui.albumBackdrops + entry).takeLast(24),
                    ),
                )
            }
            withContext(Dispatchers.IO) { BackdropStore.prune(context, updated.ui.albumBackdrops) }
            _backdropMessage.value = BackdropMessage.SAVED
        }
    }

    /** Pins a saved backdrop behind the whole app, or null to go back to live art / flat. */
    fun applyAlbumBackdrop(id: String?) = update { settings ->
        settings.copy(
            ui = settings.ui.copy(
                appBackdropId = id,
                // One background source at a time: a pinned backdrop replaces live art.
                albumArtBackground = if (id != null) false else settings.ui.albumArtBackground,
            ),
        )
    }

    /** Selects the old behaviour: the playing album's art, blurred, behind every screen. */
    fun useLiveAlbumArt() = update { settings ->
        settings.copy(
            ui = settings.ui.copy(appBackdropId = null, albumArtBackground = true),
        )
    }

    /** Selects the flat canvas (no artwork behind the app). */
    fun useFlatAlbumBackdrop() = update { settings ->
        settings.copy(
            ui = settings.ui.copy(appBackdropId = null, albumArtBackground = false),
        )
    }

    fun deleteAlbumBackdrop(id: String) {
        val entry = repository.settings.value.ui.albumBackdrops.firstOrNull { it.id == id }
            ?: return
        update { settings ->
            val ui = settings.ui
            settings.copy(
                ui = ui.copy(
                    albumBackdrops = ui.albumBackdrops.filterNot { it.id == id },
                    appBackdropId = if (ui.appBackdropId == id) null else ui.appBackdropId,
                ),
            )
        }
        viewModelScope.launch(Dispatchers.IO) { BackdropStore.delete(context, entry) }
    }

    fun dismissBackdropMessage() {
        _backdropMessage.value = BackdropMessage.NONE
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.update(transform)
        }
    }

    private companion object {
        /** Subsonic error 40: wrong username or password. */
        const val CODE_WRONG_CREDENTIALS = 40
    }
}
