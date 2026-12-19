package com.dubtonic.app.data.canonical

import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.UnifiedTrack

/** Counters that live on the logical song, not on one of its sources. */
data class CanonicalCounters(
    val playCount: Int = 0,
    val lastPlayedEpochMs: Long = 0L,
    val isFavorite: Boolean = false,
    val lastScrobbledAtMs: Long = 0L,
)

/** One source's view of a song, before or after canonical assignment. */
data class SourceLink(
    val sourceType: AudioSourceType,
    val sourceKey: String,
    val uri: String? = null,
    val filePath: String? = null,
    val format: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    val channels: Int? = null,
    val suffix: String? = null,
    val sizeBytes: Long? = null,
    val coverArtId: String? = null,
    val artworkUri: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val year: Int? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val addedAtMs: Long = 0L,
)

/** A source paired with the canonical song it belongs to. */
data class AssignedSource(
    val canonicalId: String,
    val link: SourceLink,
)

/** Stable source identity used by the matcher. */
data class SourceRef(
    val sourceType: AudioSourceType,
    val sourceKey: String,
)

