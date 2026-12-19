package com.dubtonic.app.playback

import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaSession
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.MediaItemKeys
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaItemResolver @Inject constructor(
    private val repository: MusicRepository,
    private val resumptionStore: PlaybackResumptionStore,
    private val settings: SettingsRepository,
) {

    /**
     * Converts session media ids into playable URIs. The repository resolves canonical ids,
     * raw Subsonic ids and local URIs alike, and returns the source that actually won, so
     * the extras can carry both the shared identity and the active scrobble target.
     */
    suspend fun toPlayable(items: List<MediaItem>): List<MediaItem> = items.mapNotNull { item ->
        // Files from the on-device folder picker carry their own content/file URI. They can
        // still be resolved (to gain their canonical id and extras), but if the index has
        // never seen one it stays playable as-is instead of being dropped.
        val direct = item.localConfiguration?.uri
        val isDirectFile = direct != null && (direct.scheme == "content" || direct.scheme == "file")
        when (val resolution = repository.resolvePlayback(item.mediaId)) {
            is AppResult.Success -> {
                val value = resolution.value
                val extras = Bundle(item.mediaMetadata.extras ?: Bundle.EMPTY).apply {
                    putString(MediaItemKeys.CANONICAL_ID, value.canonicalId)
                    putString(MediaItemKeys.SOURCE_TYPE, value.resolvedSource.name)
                    value.subsonicSongId?.let { putString(MediaItemKeys.SUBSONIC_SONG_ID, it) }
                    value.localContentUri?.let { putString(MediaItemKeys.LOCAL_CONTENT_URI, it) }
                    AudioSourceType.youtubeVideoId(value.canonicalId)?.let {
                        putString(MediaItemKeys.YOUTUBE_VIDEO_ID, it)
                    }
                }
                val metadata = item.mediaMetadata.buildUpon()
                    .setExtras(extras)
                    .build()
                item.buildUpon()
                    .setMediaId(value.canonicalId)
                    .setUri(value.uri)
                    .setMediaMetadata(metadata)
                    .build()
            }
            is AppResult.Failure -> if (isDirectFile) item else null
        }
    }

    suspend fun lastQueue(): MediaSession.MediaItemsWithStartPosition {
        val resumeQueueOnStart = settings.settings.value.playback.resumeQueueOnStart
        val stored = ResumptionPolicy.resumable(resumptionStore.load(), resumeQueueOnStart)
            ?: return emptyQueue()

        val playable = toPlayable(stored.items.map(resumptionStore::toMediaItem))
        if (playable.isEmpty()) return emptyQueue()

        return MediaSession.MediaItemsWithStartPosition(
            playable,
            stored.index.coerceIn(0, playable.lastIndex),
            stored.positionMs,
        )
    }

    private fun emptyQueue() = MediaSession.MediaItemsWithStartPosition(
        emptyList(),
        C.INDEX_UNSET,
        C.TIME_UNSET,
    )
}
