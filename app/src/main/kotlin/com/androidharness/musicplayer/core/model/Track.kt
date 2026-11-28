package com.androidharness.musicplayer.core.model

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
    val rating: Int = 0,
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
) {
    val isLocal: Boolean get() = localUri != null

    /** CD depth when the server stays silent; keeps older callers total. */
    val bitDepth: Int get() = bitsPerSample ?: 16

    /** True when the source itself is 24-bit or deeper, whatever the container. */
    val isHighBitDepth: Boolean get() = (bitsPerSample ?: 0) >= 24
}
