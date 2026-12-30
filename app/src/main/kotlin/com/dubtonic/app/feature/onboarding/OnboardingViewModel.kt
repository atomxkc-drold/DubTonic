package com.dubtonic.app.feature.onboarding

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalLibraryRepository
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.data.remote.SubsonicApi
import com.dubtonic.app.data.remote.SubsonicAuth
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.SubsonicException
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.remote.validated
import com.dubtonic.app.data.repository.YoutubeMusicRepository
import com.dubtonic.app.data.sync.SyncCoordinator
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class OnboardingNotice {
    NONE,
    INFO,
    SUCCESS,
    ERROR,
}

data class OnboardingUiState(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val serverBusy: Boolean = false,
    val serverConnected: Boolean = false,
    val serverNotice: String? = null,
    val serverNoticeKind: OnboardingNotice = OnboardingNotice.NONE,
    val youtubeCookie: String = "",
    val youtubeBusy: Boolean = false,
    val youtubeNotice: String? = null,
    val youtubeNoticeKind: OnboardingNotice = OnboardingNotice.NONE,
    val finishing: Boolean = false,
)

/**
 * The blurred cover behind the welcome screen and the credit line for it.
 *
 * [url] is null for the bundled fallback, which is itself a heavily blurred album cover.
 * Every other value is a cover-art URL loaded through the same authenticated image stack
 * as the rest of the app.
 */
data class OnboardingBackdrop(
    val url: String?,
    val title: String,
    val artist: String,
    val album: String,
) {
    companion object {
        /** Bundled blurred cover, used until the library has an album to draw from. */
        val Fallback = OnboardingBackdrop(
            url = null,
            title = "Mesmerize Me",
            artist = "The Unlikely Candidates",
            album = "Steady As It Gets",
        )
    }
}

/**
 * First-run setup. Connection work is deliberately small and mirrors Settings: the same
 * salted token, the same ping validation, and the same local-folder and YouTube stores, so
 * nothing connects here that cannot also be managed later in Settings.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val credentials: SubsonicCredentialsStore,
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
    private val localLibrary: LocalLibraryRepository,
    private val youtube: YoutubeMusicRepository,
    private val syncCoordinator: SyncCoordinator,
    private val music: MusicRepository,
) : ViewModel() {

    private val session = credentials.current()

    private val _state = MutableStateFlow(
        OnboardingUiState(
            serverUrl = session?.baseUrl.orEmpty(),
            username = session?.username.orEmpty(),
            serverConnected = session != null,
        ),
    )
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    val localState: StateFlow<LocalLibraryState> = localLibrary.state
    val youtubeConnected: StateFlow<Boolean> = youtube.connected
    val youtubeAccount: StateFlow<String?> = youtube.accountName

    private val _backdrop = MutableStateFlow(OnboardingBackdrop.Fallback)
    val backdrop: StateFlow<OnboardingBackdrop> = _backdrop.asStateFlow()

    init {
        viewModelScope.launch {
            // The track flow starts empty and fills from Room moments later. Wait briefly
            // for a real library, then pick one album for this visit to the welcome screen.
            val tracks = runCatching {
                withTimeoutOrNull(3_000) {
                    music.observeTracks()
                        .filter { list ->
                            list.any { it.album.isNotBlank() && !it.coverArtId.isNullOrBlank() }
                        }
                        .first()
                }
            }.getOrNull() ?: return@launch

            val picked = withContext(Dispatchers.Default) {
                val albums = tracks
                    .filter { it.album.isNotBlank() && !it.coverArtId.isNullOrBlank() }
                    .distinctBy { it.backdropKey() }

                // Resolve every candidate first: a stale server id or a cleared session
                // should drop that cover, not make the whole splash fall back.
                val covers = albums.mapNotNull { track ->
                    runCatching {
                        urls.coverArtUrl(track.coverArtId!!, size = 512)
                    }.getOrNull()?.let { track to it }
                }
                if (covers.isEmpty()) return@withContext null

                // Avoid dealing the same cover twice in a row when the welcome screen is
                // replayed from Settings in the same app session.
                covers
                    .filterNot { it.first.backdropKey() == lastBackdropKey }
                    .ifEmpty { covers }
                    .random()
            } ?: return@launch

            lastBackdropKey = picked.first.backdropKey()
            _backdrop.value = OnboardingBackdrop(
                url = picked.second,
                title = picked.first.title,
                artist = picked.first.artist,
                album = picked.first.album,
            )
        }
    }

    fun setServerUrl(value: String) {
        _state.update { it.copy(serverUrl = value, serverNotice = null) }
    }

    fun setUsername(value: String) {
        _state.update { it.copy(username = value, serverNotice = null) }
    }

    fun setPassword(value: String) {
        _state.update { it.copy(password = value, serverNotice = null) }
    }

    fun setYoutubeCookie(value: String) {
        _state.update { it.copy(youtubeCookie = value, youtubeNotice = null) }
    }

    fun connectServer() {
        val current = _state.value
        if (current.serverBusy) return
        if (current.serverUrl.isBlank() ||
            current.username.isBlank() ||
            current.password.isBlank()
        ) {
            _state.update {
                it.copy(
                    serverNotice = "Enter the server address, username and password.",
                    serverNoticeKind = OnboardingNotice.ERROR,
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    serverBusy = true,
                    serverNotice = "Checking the server…",
                    serverNoticeKind = OnboardingNotice.INFO,
                )
            }

            val saved = runCatching {
                credentials.save(current.serverUrl, current.username, current.password)
            }.getOrNull()

            if (saved == null) {
                _state.update {
                    it.copy(
                        serverBusy = false,
                        serverConnected = false,
                        serverNotice = "That address is not a valid server URL.",
                        serverNoticeKind = OnboardingNotice.ERROR,
                    )
                }
                return@launch
            }

            runCatching {
                api.ping(urls.rest("ping")).validated()
            }.onSuccess { ping ->
                val negotiated = SubsonicAuth.negotiate(saved.apiVersion, ping.version)
                credentials.updateApiVersion(negotiated)
                val name = ping.type?.takeIf { it.isNotBlank() } ?: "your server"
                _state.update {
                    it.copy(
                        serverBusy = false,
                        serverConnected = true,
                        serverUrl = saved.baseUrl,
                        username = saved.username,
                        password = "",
                        serverNotice = "Connected to $name.",
                        serverNoticeKind = OnboardingNotice.SUCCESS,
                    )
                }
                // Fill the library now instead of waiting for the periodic worker.
                syncCoordinator.start()
            }.onFailure { error ->
                // Only rejected credentials are thrown away. A server that is simply off
                // keeps the values so the user can retry without typing them again.
                val rejected = (error as? SubsonicException)?.code == CODE_WRONG_CREDENTIALS
                if (rejected) {
                    credentials.clear()
                }
                _state.update {
                    it.copy(
                        serverBusy = false,
                        serverConnected = false,
                        serverNotice = if (rejected) {
                            error.message ?: "Wrong username or password."
                        } else {
                            "Server did not answer. The details are saved; try again later."
                        },
                        serverNoticeKind = OnboardingNotice.ERROR,
                    )
                }
            }
        }
    }

    fun importYoutube() {
        val raw = _state.value.youtubeCookie.trim()
        if (raw.isBlank() || _state.value.youtubeBusy) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    youtubeBusy = true,
                    youtubeNotice = "Checking the Google session…",
                    youtubeNoticeKind = OnboardingNotice.INFO,
                )
            }
            val imported = runCatching { youtube.importCookies(raw) }.getOrDefault(false)
            _state.update {
                it.copy(
                    youtubeBusy = false,
                    youtubeCookie = if (imported) "" else it.youtubeCookie,
                    youtubeNotice = if (imported) {
                        "YouTube Music connected."
                    } else {
                        "Those cookies did not sign in. Copy a fresh export and try again."
                    },
                    youtubeNoticeKind = if (imported) {
                        OnboardingNotice.SUCCESS
                    } else {
                        OnboardingNotice.ERROR
                    },
                )
            }
        }
    }

    fun addLocalFolder(uri: Uri) {
        viewModelScope.launch { localLibrary.addFolder(uri) }
    }

    /** Writes the one flag that moves MainActivity from the welcome screen to the app. */
    fun completeOnboarding() {
        if (_state.value.finishing) return
        _state.update { it.copy(finishing = true) }
        viewModelScope.launch {
            runCatching {
                settings.update { it.copy(onboardingCompleted = true) }
            }.onFailure {
                _state.update { current -> current.copy(finishing = false) }
            }
        }
    }

    private companion object {
        const val CODE_WRONG_CREDENTIALS = 40
        var lastBackdropKey: String? = null
    }
}

/** One key per logical album, so a 20-track record does not outweigh a single-track one. */
private fun Track.backdropKey(): String =
    albumId ?: "${artist.lowercase()}\u0000${album.lowercase()}"
