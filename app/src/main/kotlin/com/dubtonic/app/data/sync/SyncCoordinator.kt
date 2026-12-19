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
            _state.value = SyncState(running = true, message = "Syncing library…")
            val result = runCatching {
                repository.syncLibrary { done, total ->
                    _state.value = SyncState(
                        running = true,
                        message = "Syncing library… $done/$total albums",
                    )
                }
            }
            val message = result.fold(
                onSuccess = { outcome ->
                    when (outcome) {
                        is AppResult.Success -> {
                            val failed = outcome.value.failedAlbums
                            "Synced ${outcome.value.tracks} tracks from " +
                                "${outcome.value.albums} albums" +
                                if (failed > 0) {
                                    " · ${failed} albums will retry next sync"
                                } else {
                                    ""
                                }
                        }
                        is AppResult.Failure -> outcome.error.message
                    }
                },
                onFailure = { it.message ?: "Sync failed" },
            )
            _state.value = SyncState(running = false, message = message)
            delay(DONE_VISIBLE_MS)
            if (_state.value.message == message) {
                _state.value = SyncState(running = false, message = null)
            }
        }
    }

    private companion object {
        const val DONE_VISIBLE_MS = 5_000L
    }
}
