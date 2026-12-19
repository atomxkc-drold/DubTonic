package com.dubtonic.app.core.model

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * Keys the media session uses to hand a logical song back to the repository.
 *
 * The queue stores [CANONICAL_ID] as its media id; the active source and the raw ids are
 * carried as extras so a downloaded Subsonic song can still scrobble while it actually
 * played from a local file.
 */
object MediaItemKeys {
    const val CANONICAL_ID = "canonical_id"
    const val SOURCE_TYPE = "source_type"
    const val SUBSONIC_SONG_ID = "subsonic_song_id"
    const val LOCAL_CONTENT_URI = "local_content_uri"
    const val YOUTUBE_VIDEO_ID = "youtube_video_id"
}

/**
 * One logical song, independent of where the bytes live.
 *
 * `sources` is the availability matrix: [AudioSourceType.SUBSONIC] only, LOCAL only, or
 * both (hybrid). There is no `HYBRID` member in [AudioSourceType] because playback always
 * needs a concrete URI; use [isHybrid] for the derived state.
 */
data class UnifiedTrack(
    val canonicalId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String? = null,
    val artistId: String? = null,
    val durationMs: Long = 0L,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val sources: Set<AudioSourceType> = emptySet(),
    val localContentUri: String? = null,
    val localFilePath: String? = null,
    val localFormat: String? = null,
    val subsonicSongId: String? = null,
    val subsonicBitrate: Int? = null,
    val subsonicSuffix: String? = null,
    val artworkUri: String? = null,
    val coverArtId: String? = null,
    val format: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val channels: Int? = null,
    val sizeBytes: Long? = null,
    val playCount: Int = 0,
    val lastPlayedEpochMs: Long = 0L,
    val isFavorite: Boolean = false,
    val explicitLinkKey: String? = null,
    val addedAtMs: Long = 0L,
) {
    /** Derived HYBRID state: the song exists on both a local folder and the server. */
    val isHybrid: Boolean
        get() = sources.contains(AudioSourceType.LOCAL) &&
            sources.contains(AudioSourceType.SUBSONIC)

    /** True when the audio can be opened without the network. */
    val isOfflinePlayable: Boolean
        get() = localContentUri != null || sources.contains(AudioSourceType.LOCAL)

    fun isAvailableOn(source: AudioSourceType): Boolean = sources.contains(source)

    /**
     * Media3 projection for an already resolved source. [resolvedSource] is never hybrid:
     * it is the source whose concrete URI was chosen at play time.
     */
    fun toMediaItem(resolvedUri: String, resolvedSource: AudioSourceType): MediaItem {
        val extras = Bundle().apply {
            putString(MediaItemKeys.CANONICAL_ID, canonicalId)
            putString(MediaItemKeys.SOURCE_TYPE, resolvedSource.name)
            subsonicSongId?.let { putString(MediaItemKeys.SUBSONIC_SONG_ID, it) }
            localContentUri?.let { putString(MediaItemKeys.LOCAL_CONTENT_URI, it) }
        }
        return MediaItem.Builder()
            .setMediaId(canonicalId)
            .setUri(resolvedUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri?.toUri())
                    .setDurationMs(durationMs)
                    .setExtras(extras)
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()
    }

    /**
     * Library-shaped projection for screens and the repository. Subsonic ids stay on
     * [Track.id] so downloads, scrobbles and playlist writes keep targeting the server;
     * [Track.canonicalId] is the stable session identity.
     */
    fun toTrack(): Track = Track(
        id = subsonicSongId ?: localContentUri ?: canonicalId,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId ?: localAlbumId(album, artist),
        artistId = artistId ?: localArtistId(artist),
        durationMs = durationMs,
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        genre = genre,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channels = channels,
        format = format,
        sizeBytes = sizeBytes,
        coverArtId = coverArtId,
        isFavorite = isFavorite,
        isDownloaded = isOfflinePlayable,
        localUri = localContentUri,
        addedAtMs = addedAtMs,
        bitsPerSample = bitsPerSample,
        canonicalId = canonicalId,
        audioSources = sources,
    )

    companion object {
        fun localAlbumId(album: String, artist: String): String =
            "local-album:${album.lowercase()}|${artist.lowercase()}"

        fun localArtistId(artist: String): String = "local-artist:${artist.lowercase()}"
    }
}
