package com.dubtonic.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["remoteId"], unique = true)],
)
data class PlaylistEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val owner: String?,
    val songCount: Int = 0,
    val durationMs: Long = 0,
    val isPublic: Boolean = false,
    val updatedAtMs: Long = 0,
    /** Autofill genre; null means every genre. */
    val genre: String? = null,
    @ColumnInfo(defaultValue = "0")
    val autofill: Boolean = false,
    /** 0 means no limit. */
    @ColumnInfo(defaultValue = "0")
    val maxSongs: Int = 0,
    /** App-private file for a user-chosen cover; null means collage. */
    val coverImagePath: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isUserCreated: Boolean = false,
    /** Subsonic playlist id once this local playlist has been pushed. */
    val remoteId: String? = null,
    @ColumnInfo(defaultValue = "0")
    val createdAtMs: Long = 0,
    @ColumnInfo(defaultValue = "0")
    val lastPushedAtMs: Long = 0,
)

@Entity(
    tableName = "playlist_entries",
    primaryKeys = ["playlistId", "position"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["trackId"])],
)
data class PlaylistEntryEntity(
    val playlistId: String,
    val trackId: String,
    val position: Int,
    @ColumnInfo(defaultValue = "0")
    val addedAtMs: Long = 0,
)
