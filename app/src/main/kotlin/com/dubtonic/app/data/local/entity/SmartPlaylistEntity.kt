package com.dubtonic.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A saved Playlist Maker mix. The whole rule tree lives in [definitionJson] so new fields
 * and operators do not need a schema migration each time.
 */
@Entity(tableName = "smart_playlists")
data class SmartPlaylistEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val definitionJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)
