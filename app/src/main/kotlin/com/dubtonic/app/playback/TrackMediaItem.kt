package com.dubtonic.app.playback

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.MediaItemKeys
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.data.local.toTrack

/**
 * Single builder for every queue item.
 *
 * The media id is the canonical song id, so the same song keeps its queue identity when it
 * moves between a local file and the server. Raw source ids ride along as extras; the
 * resolver rewrites `source_type` once it has chosen the concrete URI.
 */
fun Track.toMediaItem(
    artworkUri: Uri? = null,
    resolvedSource: AudioSourceType? = null,
): MediaItem {
    val extras = Bundle().apply {
        putString(MediaItemKeys.CANONICAL_ID, canonicalId ?: id)
        resolvedSource?.let { putString(MediaItemKeys.SOURCE_TYPE, it.name) }
        subsonicId?.let { putString(MediaItemKeys.SUBSONIC_SONG_ID, it) }
        localUri?.let { putString(MediaItemKeys.LOCAL_CONTENT_URI, it) }
        youtubeVideoId?.let { putString(MediaItemKeys.YOUTUBE_VIDEO_ID, it) }
    }
    val builder = MediaItem.Builder()
        .setMediaId(canonicalId ?: id)
        .setTag(bundleOf(Track.FORMAT_KEY to format))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(artworkUri)
                .setDurationMs(durationMs)
                .setExtras(extras)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build()
        )
    if (resolvedSource == AudioSourceType.LOCAL) {
        localUri?.let { builder.setUri(it) }
    }
    return builder.build()
}

/** Local files are always opened directly; no repository lookup is needed for the URI. */
fun LocalTrack.toMediaItem(): MediaItem =
    toTrack().toMediaItem(
        artworkUri = artworkUri?.let { runCatching { it.toUri() }.getOrNull() },
        resolvedSource = AudioSourceType.LOCAL,
    )
