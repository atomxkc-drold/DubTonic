package com.dubtonic.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["id"], unique = true),
        Index(value = ["albumId"]),
        Index(value = ["artistId"]),
        Index(value = ["title"]),
        Index(value = ["isFavorite"]),
        Index(value = ["localUri"]),
        Index(value = ["isDownloaded"]),
    ],
)
data class TrackEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Long,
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
    val bitsPerSample: Int? = null,
    val channels: Int?,
    val format: String?,
    val sizeBytes: Long?,
    val coverArtId: String?,
    val isFavorite: Boolean = false,
    /**
     * Rating in **half stars**: 0 to 10, where 9 is 4.5 stars. Keeping the column an INTEGER
     * (instead of a REAL) avoids a table rebuild, and the doubled scale is exact for the
     * half-step grid the UI uses. [com.dubtonic.app.core.model.Track.rating] is the 0f..5f
     * view of the same number.
     */
    val rating: Int = 0,
    val serverPlayCount: Int = 0,
    val isDownloaded: Boolean = false,
    val localUri: String? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val addedAtMs: Long = 0,
    val lastSyncedAtMs: Long = 0,
    /** OpenSubsonic metadata, cached so the info dialog works offline too. */
    val bpm: Float? = null,
    val comment: String? = null,
    val moods: String? = null,
    val genres: String? = null,
    val musicBrainzId: String? = null,
    val isrc: String? = null,
    val displayArtist: String? = null,
    val releaseDate: String? = null,
    val explicitStatus: String? = null,
    val discSubtitle: String? = null,
)

/**
 * FTS4 content table. Room keeps this table in sync with [TrackEntity] through triggers.
 * rowid must match the content entity primary key.
 */
@Fts4(
    contentEntity = TrackEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
)
@Entity(tableName = "tracks_fts")
data class TrackFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Long,
    val title: String,
    val artist: String,
    val album: String,
)
