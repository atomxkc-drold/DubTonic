package com.dubtonic.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The logical song: one row per canonical id, holding shared metadata and counters.
 *
 * Source-specific ids and technical details stay in [TrackSourceLinkEntity], so a song
 * can keep its identity and play history while it moves between local and Subsonic.
 */
@Entity(
    tableName = "canonical_tracks",
    indices = [
        Index(value = ["explicitLinkKey"]),
        Index(value = ["title"]),
    ],
)
data class CanonicalTrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "canonicalId")
    val canonicalId: String,
    val explicitLinkKey: String? = null,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val year: Int? = null,
    val genre: String? = null,
    val coverArtId: String? = null,
    val artworkUri: String? = null,
    val playCount: Int = 0,
    val lastPlayedEpochMs: Long = 0L,
    val isFavorite: Boolean = false,
    val lastScrobbledAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

/**
 * One playable source for a canonical song. The composite key allows exactly one LOCAL
 * and one SUBSONIC link per song, which is what makes HYBRID a two-row state rather than
 * an enum member. [sourceKey] is unique so a file or server id can never point at two songs.
 */
@Entity(
    tableName = "track_source_links",
    primaryKeys = ["canonicalId", "sourceType"],
    indices = [
        Index(value = ["sourceKey"], unique = true),
    ],
)
data class TrackSourceLinkEntity(
    val canonicalId: String,
    val sourceType: String,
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
    val linkedAtMs: Long = 0L,
)
