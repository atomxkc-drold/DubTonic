package com.dubtonic.app.data.remote.youtube

import com.dubtonic.app.core.model.NetworkType
import com.dubtonic.app.data.connectivity.ConnectivityMonitor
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
 *
 * Cache access is guarded briefly; the network call runs under a striped per-video lock so
 * resolving track B never waits behind a slow resolve of track A, while two concurrent
 * opens of the same video still share one request.
 */
@Singleton
class YoutubeStreamResolver @Inject constructor(
    private val innerTube: YoutubeInnerTube,
    private val connectivity: ConnectivityMonitor,
) {
    private data class Cached(
        val stream: YoutubeAudioStream,
        val resolvedAtMs: Long,
        val network: NetworkType,
    )

    private val cacheMutex = Mutex()
    private val cache = LinkedHashMap<String, Cached>()
    private val stripes = Array(LOCK_STRIPES) { Mutex() }

    private fun stripeFor(videoId: String): Mutex {
        val index = (videoId.hashCode() and Int.MAX_VALUE) % stripes.size
        return stripes[index]
    }

    suspend fun resolve(videoId: String): YoutubeAudioStream {
        fresh(videoId)?.let { return it }
        return stripeFor(videoId).withLock {
            fresh(videoId)?.let { return@withLock it }
            val stream = withTimeout(RESOLVE_TIMEOUT_MS) {
                innerTube.resolveAudio(videoId)
            }
            remember(videoId, stream)
            stream
        }
    }

    /** Warms the next queued song so skipping/auto-advance resolves from memory. */
    suspend fun prefetch(videoId: String) {
        if (fresh(videoId) != null) return
        stripeFor(videoId).withLock {
            if (fresh(videoId) != null) return@withLock
            val stream = runCatching {
                withTimeout(RESOLVE_TIMEOUT_MS) { innerTube.resolveAudio(videoId) }
            }.getOrNull() ?: return@withLock
            remember(videoId, stream)
        }
    }

    private suspend fun remember(videoId: String, stream: YoutubeAudioStream) {
        val resolvedAt = System.currentTimeMillis()
        cacheMutex.withLock {
            cache[videoId] = Cached(stream, resolvedAt, connectivity.current())
            pruneLocked(resolvedAt)
        }
    }

    private suspend fun fresh(videoId: String): YoutubeAudioStream? = cacheMutex.withLock {
        val cached = cache[videoId] ?: return@withLock null
        // A googlevideo URL is tied to the client IP/route it was issued for. After a
        // Wi-Fi <-> cellular handover, resolve again instead of handing ExoPlayer a URL
        // that the new network will reject.
        val network = connectivity.current()
        if (System.currentTimeMillis() - cached.resolvedAtMs < CACHE_TTL_MS &&
            cached.network == network
        ) {
            cached.stream
        } else {
            cache.remove(videoId)
            null
        }
    }

    private fun pruneLocked(now: Long) {
        val iterator = cache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value.resolvedAtMs >= CACHE_TTL_MS) iterator.remove()
        }
        while (cache.size > MAX_CACHE_ENTRIES) {
            val oldest = cache.entries.minByOrNull { it.value.resolvedAtMs }?.key ?: break
            cache.remove(oldest)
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
        runBlocking { cacheMutex.withLock { cache.remove(videoId) } }
    }

    private companion object {
        const val CACHE_TTL_MS = 20 * 60 * 1000L
        const val RESOLVE_TIMEOUT_MS = 20_000L
        const val MAX_CACHE_ENTRIES = 64
        const val LOCK_STRIPES = 16
    }
}
