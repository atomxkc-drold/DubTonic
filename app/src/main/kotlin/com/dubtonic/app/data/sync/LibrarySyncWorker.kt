package com.dubtonic.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dubtonic.app.core.result.AppError
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.data.cache.AudioCacheEvictor
import com.dubtonic.app.data.cache.SmartOfflineBuffer
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class LibrarySyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: MusicRepository,
    private val evictor: AudioCacheEvictor,
    private val smartOfflineBuffer: SmartOfflineBuffer,
    private val artistProfiles: ArtistProfileRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Housekeeping first: it is local, cheap and must happen even when the sync fails.
        runCatching {
            evictor.reconcile()
            evictor.evictNow()
        }

        runCatching { smartOfflineBuffer.pinIfEnabled() }

        return when (val result = repository.syncLibrary()) {
            is AppResult.Success -> {
                // Portraits and bios for artists that have none yet. The source allows 30
                // requests a minute, so this is a small batch per sync, not a full crawl.
                runCatching { artistProfiles.backfill(ARTIST_PROFILE_BATCH) }
                Result.success()
            }
            is AppResult.Failure -> when (val error = result.error) {
                is AppError.Subsonic -> Result.failure()
                is AppError.NotConfigured -> Result.failure()
                is AppError.Http ->
                    if (error.code >= 500 && runAttemptCount < MAX_ATTEMPTS) {
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                else ->
                    if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val ARTIST_PROFILE_BATCH = 40
    }
}
