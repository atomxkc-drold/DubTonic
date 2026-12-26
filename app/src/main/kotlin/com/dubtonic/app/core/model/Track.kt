package com.dubtonic.app.core.model

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val artistId: String?,
    val durationMs: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val channels: Int?,
    val format: String?,
    val sizeBytes: Long?,
    val coverArtId: String?,
    val isFavorite: Boolean = false,
    /**
     * The listener's own rating, 0 to 5 in half-star steps. 0 means unrated. The Subsonic
     * server only stores whole stars, so a .5 lives on this device and survives a sync as
     * long as the server still agrees on the whole part.
     */
    val rating: Float = 0f,
    val serverPlayCount: Int = 0,
    val isDownloaded: Boolean = false,
    val localUri: String? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val addedAtMs: Long = 0,
    val lastSyncedAtMs: Long = 0,
    /**
     * Bit depth published by the server (`bitsPerSample`). Null when the server does not
     * report it, so 24-bit detection never fabricates a depth from a default.
     */
    val bitsPerSample: Int? = null,
    /**
     * Identity of the logical song across sources. Subsonic rows, downloaded copies and
     * matching files from a granted folder all share this id, which is what the media
     * session uses as [androidx.media3.common.MediaItem.mediaId]. Null until the canonical
     * index has seen the track, so older call sites keep working with [id].
     */
    val canonicalId: String? = null,
    /** Sources that hold this song. Two entries means the track is hybrid. */
    val audioSources: Set<AudioSourceType> = emptySet(),
    /** OpenSubsonic extras kept for the info dialog; null when the server omitted them. */
    val bpm: Float? = null,
    val comment: String? = null,
    /** Comma-joined `moods` list from OpenSubsonic. */
    val moods: String? = null,
    /** Comma-joined `genres` list from OpenSubsonic, which can differ from [genre]. */
    val genres: String? = null,
    val musicBrainzId: String? = null,
    val isrc: String? = null,
    val displayArtist: String? = null,
    /** Release date as the server wrote it (YYYY-MM-DD or similar). */
    val releaseDate: String? = null,
    val explicitStatus: String? = null,
    val discSubtitle: String? = null,
) {
    companion object {
        /** MediaItem tag key carrying the track format across the playback session. */
        const val FORMAT_KEY = "com.dubtonic.app.track.format"
    }

    val isLocal: Boolean get() = localUri != null

    /** An on-device file: its id is its own content URI, so it is never a download to evict. */
    val isOnDevice: Boolean get() = localUri != null && localUri == id

    /**
     * Best available genre label, preferring the classic `genre` field and falling back to
     * the first entry of the OpenSubsonic `genres` list. Server rows synced from a server
     * that only fills `genres` still show up in genre lenses, playlists and details.
     */
    val primaryGenre: String?
        get() = genre?.trim()?.takeIf { it.isNotBlank() }
            ?: genres?.split(',', ';', '/')
                ?.asSequence()
                ?.map { it.trim() }
                ?.firstOrNull { it.isNotBlank() }

    /** A YouTube Music row; its audio is resolved lazily from the video id. */
    val isYoutubeMusic: Boolean get() = AudioSourceType.isYoutubeId(id)

    val youtubeVideoId: String? get() = AudioSourceType.youtubeVideoId(id)

    /** True when the same song is available both on this device and on Subsonic. */
    val isHybrid: Boolean
        get() = audioSources.contains(AudioSourceType.LOCAL) &&
            audioSources.contains(AudioSourceType.SUBSONIC)

    /**
     * Identity for identical copies of the same recording: title, artist, album and
     * whole-second duration, case/whitespace insensitive. Used to collapse duplicate rows
     * and to hide one logical song.
     */
    val exactDuplicateKey: String
        get() = exactDuplicateKeyOf(title, artist, album, durationMs)

    /** Server id for this song, or null for a device file or a YouTube Music row. */
    val subsonicId: String?
        get() = id.takeIf {
            it.isNotBlank() &&
                !it.startsWith("content://") &&
                !it.startsWith("file://") &&
                !it.startsWith("/") &&
                !it.startsWith("canon-") &&
                !AudioSourceType.isYoutubeId(it)
        }

    /** Stable media-session identity; falls back to the source id before indexing. */
    val playbackId: String get() = canonicalId ?: id

    /** Whether a session media id refers to this track, canonical or raw. */
    fun isPlayedAs(mediaId: String): Boolean =
        mediaId == id || (canonicalId != null && mediaId == canonicalId)

    /** CD depth when the server stays silent; keeps older callers total. */
    val bitDepth: Int get() = bitsPerSample ?: 16

    /** True when the source itself is 24-bit or deeper, whatever the container. */
    val isHighBitDepth: Boolean get() = (bitsPerSample ?: 0) >= 24
}

/** Identity string shared by identical copies of a recording; used for collapse and hiding. */
fun exactDuplicateKeyOf(
    title: String,
    artist: String,
    album: String,
    durationMs: Long,
): String = buildString(96) {
    append(title.trim().lowercase()).append('\u0000')
    append(artist.trim().lowercase()).append('\u0000')
    append(album.trim().lowercase()).append('\u0000')
    append((durationMs / 1_000L).coerceAtLeast(0L))
}

/**
 * Collapses exact duplicate rows in a library listing. The best copy survives: a downloaded
 * or local file over a remote stream, then higher bitrate, then larger file. Order of first
 * appearance is preserved so lists stay stable.
 */
fun List<Track>.withoutExactDuplicates(): List<Track> {
    if (size < 2) return this
    val kept = LinkedHashMap<String, Track>(size)
    for (track in this) {
        val key = track.exactDuplicateKey
        val current = kept[key]
        if (current == null) {
            kept[key] = track
        } else if (track.isBetterDuplicateThan(current)) {
            kept[key] = track
        }
    }
    return if (kept.size == size) this else kept.values.toList()
}

private fun Track.isBetterDuplicateThan(other: Track): Boolean {
    val thisLocal = isDownloaded || isLocal || isOnDevice
    val otherLocal = other.isDownloaded || other.isLocal || other.isOnDevice
    if (thisLocal != otherLocal) return thisLocal
    val thisRate = bitrateKbps ?: 0
    val otherRate = other.bitrateKbps ?: 0
    if (thisRate != otherRate) return thisRate > otherRate
    val thisSize = sizeBytes ?: 0L
    val otherSize = other.sizeBytes ?: 0L
    if (thisSize != otherSize) return thisSize > otherSize
    // Prefer a server row over a YouTube row when everything else matches; otherwise keep
    // the first row seen so ordering is deterministic.
    return !isYoutubeMusic && other.isYoutubeMusic
}
