package com.dubtonic.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One row per track start. The play_stats table only knows how many times a track was
 * started and when it last happened; SoundPulse needs the timeline itself to build a
 * listening clock, streaks and per-period charts.
 */
@Entity(
    tableName = "play_events",
    indices = [
        Index(value = ["trackId"]),
        Index(value = ["playedAtMs"]),
    ],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val trackId: String,
    val playedAtMs: Long,
)
