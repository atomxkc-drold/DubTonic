package com.dubtonic.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "albums",
    indices = [Index(value = ["id"], unique = true), Index(value = ["artistId"])],
)
data class AlbumEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Long,
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val coverArtId: String?,
    val songCount: Int,
    val durationMs: Long,
    val year: Int?,
    val addedAtMs: Long = 0,
    val lastSyncedAtMs: Long = 0,
    val isFavorite: Boolean = false,
)

@Entity(
    tableName = "artists",
    indices = [Index(value = ["id"], unique = true)],
)
data class ArtistEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowId: Long,
    val id: String,
    val name: String,
    val albumCount: Int,
    val coverArtId: String?,
    val isFavorite: Boolean = false,
    val musicBrainzId: String? = null,
)

/**
 * Cached TheAudioDB record for one artist: artwork URLs, biography and a few facts.
 *
 * A row is written even when the lookup found nothing ([status] = [STATUS_MISS]) so an
 * obscure artist is not re-queried on every visit; the rate limit is the scarce resource.
 */
@Entity(
    tableName = "artist_profiles",
    indices = [Index(value = ["nameKey"]), Index(value = ["fetchedAtMs"])],
)
data class ArtistProfileEntity(
    @PrimaryKey
    val artistId: String,
    val nameKey: String,
    val status: String,
    val sourceId: String? = null,
    val sourceName: String? = null,
    val thumbUrl: String? = null,
    val cutoutUrl: String? = null,
    val fanartUrl: String? = null,
    val bio: String? = null,
    val country: String? = null,
    val members: Int? = null,
    val genre: String? = null,
    val fetchedAtMs: Long = 0,
) {
    companion object {
        const val STATUS_FOUND: String = "found"
        const val STATUS_MISS: String = "miss"
    }
}
