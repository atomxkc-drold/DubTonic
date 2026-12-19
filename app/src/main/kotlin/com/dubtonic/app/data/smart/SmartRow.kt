package com.dubtonic.app.data.smart

import com.dubtonic.app.core.model.Track

/**
 * One row of the smart-mix base query: the track plus the derived columns that rules can
 * filter on. Room maps raw query columns onto these property names, so keep them in step
 * with [SmartMixCompiler.BASE_SQL].
 */
data class SmartRow(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String?,
    val format: String?,
    val year: Int?,
    val durationMs: Long,
    val trackNumber: Int?,
    val sampleRateHz: Int?,
    val bitsPerSample: Int?,
    val bitrateKbps: Int?,
    val localUri: String?,
    val origin: String,
    val playCount: Int,
    val lastPlayedAtMs: Long?,
    val playlistCount: Int,
    val albumMaxTrack: Int?,
    val albumTrackCount: Int,
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = null,
        artistId = null,
        durationMs = durationMs,
        trackNumber = trackNumber,
        discNumber = null,
        year = year,
        genre = genre,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channels = null,
        format = format,
        sizeBytes = null,
        coverArtId = null,
        isDownloaded = localUri != null,
        localUri = localUri,
        bitsPerSample = bitsPerSample,
    )
}
