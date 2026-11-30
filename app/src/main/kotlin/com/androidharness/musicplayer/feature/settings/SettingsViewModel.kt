package com.androidharness.musicplayer.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.androidharness.musicplayer.data.local.LocalLibraryRepository
import com.androidharness.musicplayer.data.local.LocalLibraryState
import com.androidharness.musicplayer.feature.player.PlaybackConnection
import com.androidharness.musicplayer.data.remote.SubsonicApi
import com.androidharness.musicplayer.data.remote.SubsonicAuth
import com.androidharness.musicplayer.data.remote.SubsonicCredentialsStore
import com.androidharness.musicplayer.data.remote.SubsonicException
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.data.remote.validated
import com.androidharness.musicplayer.data.settings.AppSettings
import com.androidharness.musicplayer.data.settings.AudioCodec
import com.androidharness.musicplayer.data.settings.CodecDisplayMode
import com.androidharness.musicplayer.data.settings.HomeShelfMode
import com.androidharness.musicplayer.data.settings.TimeMachineLens
import com.androidharness.musicplayer.data.settings.TimeMachineMotion
import com.androidharness.musicplayer.data.settings.TranscodeProfile
import com.androidharness.musicplayer.data.settings.UndatedTrackMode
import com.androidharness.musicplayer.data.sync.SyncScheduler
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerUiState(
    val baseUrl: String = "",
    val username: String = "",
    val configured: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val server: ServerUiState = ServerUiState(),
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val credentials: SubsonicCredentialsStore,
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
    private val syncScheduler: SyncScheduler,
    private val localLibrary: LocalLibraryRepository,
    private val connection: PlaybackConnection,
) : ViewModel() {

    private val server = MutableStateFlow(
        credentials.current().let { session ->
            ServerUiState(
                baseUrl = session?.baseUrl.orEmpty(),
                username = session?.username.orEmpty(),
                configured = session != null,
            )
        }
    )

    val state: StateFlow<SettingsUiState> = combine(repository.settings, server) { settings, server ->
        SettingsUiState(settings = settings, server = server)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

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
                    message = "Connected",
                )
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
                    )
                } else {
                    server.value = ServerUiState(
                        baseUrl = saved.baseUrl,
                        username = saved.username,
                        configured = true,
                        busy = false,
                        message = "Server unreachable (${error.message ?: "no answer"}). " +
                            "Details are saved; sync and playback retry later.",
                    )
                }
            }
        }
    }

    fun disconnect() {
        credentials.clear()
        server.value = ServerUiState(message = "Disconnected")
    }

    fun dismissServerMessage() {
        server.update { it.copy(message = null) }
    }

    fun setBlur(value: Float) = update {
        it.copy(ui = it.ui.copy(blurRadiusDp = value.roundToInt()))
    }

    fun setSaturation(value: Float) = update {
        it.copy(ui = it.ui.copy(saturation = value))
    }

    fun setAnimationScale(value: Float) = update {
        it.copy(ui = it.ui.copy(animationScale = value))
    }

    fun setGlassAlpha(value: Float) = update {
        it.copy(ui = it.ui.copy(glassAlpha = value))
    }

    fun setScrollMotionBlur(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(scrollMotionBlur = enabled))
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

    fun setReducedMotion(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(reducedMotion = enabled))
    }

    fun setPrivacyKillSwitch(enabled: Boolean) = update {
        it.copy(ui = it.ui.copy(privacyKillSwitch = enabled))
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

    fun setEqualizerEnabled(enabled: Boolean) = update {
        it.copy(playback = it.playback.copy(equalizer = it.playback.equalizer.copy(enabled = enabled)))
    }

    fun setEqualizerPreamp(value: Float) = update {
        it.copy(playback = it.playback.copy(equalizer = it.playback.equalizer.copy(preampDb = value)))
    }

    fun setSyncIntervalMinutes(value: Float) {
        viewModelScope.launch {
            repository.update {
                it.copy(library = it.library.copy(syncIntervalMinutes = value.roundToInt()))
            }
            syncScheduler.schedule()
        }
    }

    fun setSyncOnWifiOnly(enabled: Boolean) {
        viewModelScope.launch {
            repository.update { it.copy(library = it.library.copy(syncOnWifiOnly = enabled)) }
            syncScheduler.schedule()
        }
    }

    fun setImageCacheMb(value: Float) = update {
        it.copy(cache = it.cache.copy(imageDiskMb = value.roundToInt()))
    }

    fun setAudioCacheMb(value: Float) = update {
        it.copy(cache = it.cache.copy(audioCacheMb = value.roundToInt()))
    }

    fun setCacheMaxAgeDays(value: Float) = update {
        it.copy(cache = it.cache.copy(maxAgeDays = value.roundToInt()))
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

    fun setCodecDisplayMode(mode: CodecDisplayMode) = update {
        it.copy(ui = it.ui.copy(codecDisplayMode = mode))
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

    fun setAllowMeteredStreaming(enabled: Boolean) = update {
        it.copy(network = it.network.copy(allowMeteredStreaming = enabled))
    }

    fun setPreferLocalCopy(enabled: Boolean) = update {
        it.copy(network = it.network.copy(preferLocalCopy = enabled))
    }

    fun setCellularCodec(codec: AudioCodec) = update {
        it.copy(network = it.network.copy(
            cellularTranscode = it.network.cellularTranscode.copy(
                enabled = codec != AudioCodec.ORIGINAL,
                codec = codec,
                maxBitrateKbps = if (codec == AudioCodec.ORIGINAL) {
                    0
                } else {
                    it.network.cellularTranscode.maxBitrateKbps.coerceAtLeast(96)
                },
            )
        ))
    }

    fun setCellularBitrate(value: Float) = update {
        it.copy(network = it.network.copy(
            cellularTranscode = it.network.cellularTranscode.copy(maxBitrateKbps = value.roundToInt())
        ))
    }

    fun setWifiOriginal(enabled: Boolean) = update {
        it.copy(network = it.network.copy(
            wifiTranscode = if (enabled) {
                TranscodeProfile()
            } else {
                TranscodeProfile(enabled = true, codec = AudioCodec.FLAC, maxBitrateKbps = 1_411)
            }
        ))
    }

    val local: StateFlow<LocalLibraryState> = localLibrary.state

    fun addLocalFolder(uri: Uri) = viewModelScope.launch { localLibrary.addFolder(uri) }

    fun removeLocalFolder(uri: String) = viewModelScope.launch {
        localLibrary.removeFolder(uri)
    }

    fun rescanLocal() = viewModelScope.launch { localLibrary.rescan() }

    /** Plays every scanned file, or just one codec group, through the session player. */
    fun playLocal(codec: String? = null) {
        val tracks = local.value.tracks.filter { codec == null || it.codec == codec }
        if (tracks.isEmpty()) return
        connection.play(
            tracks.map { track ->
                MediaItem.Builder()
                    .setMediaId(track.uri)
                    .setUri(track.uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setAlbumTitle(track.album)
                            .setDurationMs(track.durationMs)
                            .setIsPlayable(true)
                            .setIsBrowsable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                            .build()
                    )
                    .build()
            }
        )
    }

    init {
        viewModelScope.launch { localLibrary.refreshFolders() }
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
