package com.dubtonic.app.data.sync

import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns library sync for the whole process. The work used to live in whichever ViewModel
 * started it, so leaving that screen cancelled the sync; now it runs in its own scope and
 * every screen can watch the same state.
 */
@Singleton
class SyncCoordinator @Inject constructor(
    private val repository: MusicRepository,
    private val portraits: ArtistPortraitBackfiller,
) {

    data class SyncState(
        val running: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        if (_state.value.running) return
        scope.launch {
            var finalMessage: String? = null
            while (true) {
                _state.value = SyncState(running = true, message = "Syncing library…")
                val result = runCatching {
                    repository.syncLibrary { done, total ->
                        _state.value = SyncState(
                            running = true,
                            message = "Syncing library… $done/$total albums",
                        )
                    }
                }
                val outcome = result.getOrNull()
                val summary = (outcome as? AppResult.Success)?.value
                finalMessage = result.fold(
                    onSuccess = { value ->
                        when (value) {
                            is AppResult.Success -> {
                                val failed = value.value.failedAlbums
                                "Synced ${value.value.tracks} tracks from " +
                                    "${value.value.albums} albums" +
                                    if (failed > 0) {
                                        " · ${failed} albums will retry next sync"
                                    } else {
                                        ""
                                    }
                            }
                            is AppResult.Failure -> value.error.message
                        }
                    },
                    onFailure = { it.message ?: "Sync failed" },
                )
                // More albums are waiting and this batch had no failures: keep going.
                if (summary != null && summary.pendingAlbums > 0 && summary.failedAlbums == 0) {
                    _state.value = SyncState(
                        running = true,
                        message = "$finalMessage · ${summary.pendingAlbums} albums left",
                    )
                    delay(2_000)
                    continue
                }
                _state.value = SyncState(running = false, message = finalMessage)
                if (summary != null) portraits.start()
                break
            }
            delay(DONE_VISIBLE_MS)
            if (_state.value.message == finalMessage) {
                _state.value = SyncState(running = false, message = null)
            }
        }
    }
    private companion object {
        const val DONE_VISIBLE_MS = 5_000L
    }
}
