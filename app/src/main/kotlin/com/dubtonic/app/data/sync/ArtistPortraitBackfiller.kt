package com.dubtonic.app.data.sync

import com.dubtonic.app.domain.repository.ArtistProfileRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Fills in artist portraits and bios in the background, a small batch at a time.
 *
 * The periodic sync worker used to be the only caller of [ArtistProfileRepository.backfill],
 * which meant a library of a thousand artists needed days before the Artists tab and Home
 * rail had pictures. This runs a bounded pass on app start and after every sync while the
 * repository's own per-provider gate keeps the request rate inside each service's limit.
 */
@Singleton
class ArtistPortraitBackfiller @Inject constructor(
    private val profiles: ArtistProfileRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var running: Job? = null

    /** Starts a pass unless one is already running; safe to call from any screen. */
    fun start() {
        if (running?.isActive == true) return
        running = scope.launch {
            mutex.withLock {
                var processed = 0
                while (processed < MAX_PER_PASS && isActive) {
                    val done = runCatching { profiles.backfill(BATCH) }.getOrDefault(0)
                    processed += done
                    if (done < BATCH) break
                    delay(PAUSE_BETWEEN_BATCHES_MS)
                }
            }
        }
    }

    private companion object {
        const val BATCH = 20
        const val MAX_PER_PASS = 120
        const val PAUSE_BETWEEN_BATCHES_MS = 1_500L
    }
}
