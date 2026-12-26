package com.dubtonic.app.playback

import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dubtonic.app.data.settings.SettingsEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class StoredQueueItem(
    val id: String,
    val title: String? = null,
    val artist: String? = null,
    val artworkUri: String? = null,
)

@Serializable
data class StoredQueue(
    val items: List<StoredQueueItem> = emptyList(),
    val index: Int = 0,
    val positionMs: Long = 0,
)

@Singleton
class PlaybackResumptionStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private data class Snapshot(
        val items: List<MediaItem>,
        val index: Int,
        val positionMs: Long,
    )

    /**
     * Snapshotting up to 1 000 queue items and encoding them to JSON used to happen inside
     * the player listener. It now runs on IO, conflated, so a skip or pause never blocks the
     * frame that triggered it.
     */
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writes = Channel<Snapshot>(Channel.CONFLATED)

    init {
        writeScope.launch {
            for (snapshot in writes) {
                val capped = snapshot.items.take(MAX_ITEMS).map { item ->
                    StoredQueueItem(
                        id = item.mediaId,
                        title = item.mediaMetadata.title?.toString(),
                        artist = item.mediaMetadata.artist?.toString(),
                        // Artwork URIs carry Subsonic auth tokens; never persist credentials on disk.
                        artworkUri = null,
                    )
                }
                val queue = StoredQueue(
                    items = capped,
                    index = snapshot.index.coerceIn(0, capped.lastIndex.coerceAtLeast(0)),
                    positionMs = snapshot.positionMs.coerceAtLeast(0),
                )
                preferences.edit()
                    .putString(
                        KEY_QUEUE,
                        SettingsEngine.json.encodeToString(StoredQueue.serializer(), queue),
                    )
                    .putInt(KEY_INDEX, queue.index)
                    .putLong(KEY_POSITION, queue.positionMs)
                    .apply()
            }
        }
    }

    fun save(items: List<MediaItem>, index: Int, positionMs: Long) {
        writes.trySend(Snapshot(items, index, positionMs))
    }

    /**
     * Lightweight position checkpoint for track changes and the playback ticker: no queue
     * mapping, no JSON encoding, just two numbers in SharedPreferences.
     */
    fun savePosition(index: Int, positionMs: Long) {
        preferences.edit()
            .putInt(KEY_INDEX, index.coerceAtLeast(0))
            .putLong(KEY_POSITION, positionMs.coerceAtLeast(0L))
            .apply()
    }

    fun load(): StoredQueue? {
        val raw = preferences.getString(KEY_QUEUE, null) ?: return null
        return runCatching {
            val decoded = SettingsEngine.json.decodeFromString(StoredQueue.serializer(), raw)
            decoded.copy(
                index = preferences.getInt(KEY_INDEX, decoded.index)
                    .coerceIn(0, decoded.items.lastIndex.coerceAtLeast(0)),
                positionMs = preferences.getLong(KEY_POSITION, decoded.positionMs)
                    .coerceAtLeast(0L),
            )
        }.getOrNull()
    }

    fun toMediaItem(stored: StoredQueueItem): MediaItem = MediaItem.Builder()
        .setMediaId(stored.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(stored.title)
                .setArtist(stored.artist)
                .setArtworkUri(stored.artworkUri?.let { stripAuthParams(it) }?.toUri())
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
        .build()

    /** Removes token/salt query params from artwork URIs persisted by older builds. */
    private fun stripAuthParams(value: String): String? = runCatching {
        val url = value.toUri()
        if (url.getQueryParameter("t") == null && url.getQueryParameter("s") == null) return value
        val builder = url.buildUpon().apply {
            val kept = url.queryParameterNames - setOf("t", "s", "u")
            clearQuery()
            kept.forEach { name -> url.getQueryParameters(name).forEach { appendQueryParameter(name, it) } }
        }
        builder.build().toString()
    }.getOrNull()

    private companion object {
        const val PREFS_NAME = "playback_resumption"
        const val KEY_QUEUE = "queue"
        const val KEY_INDEX = "index"
        const val KEY_POSITION = "position"
        const val MAX_ITEMS = 1_000
    }
}
