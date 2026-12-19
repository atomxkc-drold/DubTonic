package com.dubtonic.app.data.remote.youtube

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * Resolves the expiring googlevideo URL for a YouTube Music video.
 *
 * ExoPlayer may reopen the same item several times (initial open, seek, cache fill), so a
 * short in-memory cache avoids one InnerTube round trip per range request. It is
 * deliberately shorter than the URL lifetime: a stale URL is worse than a fresh request.
 */
@Singleton
class YoutubeStreamResolver @Inject constructor(
    private val innerTube: YoutubeInnerTube,
) {
    private data class Cached(val stream: YoutubeAudioStream, val resolvedAtMs: Long)

    private val mutex = Mutex()
    private val cache = HashMap<String, Cached>()

    suspend fun resolve(videoId: String): YoutubeAudioStream = withTimeout(RESOLVE_TIMEOUT_MS) {
        mutex.withLock {
            cache[videoId]?.let { cached ->
                if (System.currentTimeMillis() - cached.resolvedAtMs < CACHE_TTL_MS) {
                    return@withLock cached.stream
                }
                cache.remove(videoId)
            }
            val stream = innerTube.resolveAudio(videoId)
            cache[videoId] = Cached(stream, System.currentTimeMillis())
            stream
        }
    }

    /**
     * Media3's ResolvingDataSource resolver is synchronous; it runs on a loader thread, so
     * blocking for one network round trip is the expected cost of a stream that expired.
     */
    fun resolveBlocking(videoId: String): YoutubeAudioStream = runBlocking(Dispatchers.IO) {
        resolve(videoId)
    }

    fun forget(videoId: String) {
        runBlocking { mutex.withLock { cache.remove(videoId) } }
    }

    private companion object {
        const val CACHE_TTL_MS = 20 * 60 * 1000L
        const val RESOLVE_TIMEOUT_MS = 20_000L
    }
}
