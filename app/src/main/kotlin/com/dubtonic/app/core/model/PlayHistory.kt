package com.dubtonic.app.core.model

/** One track start, with the wall-clock time it happened. */
data class PlayEvent(
    val trackId: String,
    val playedAtMs: Long,
)

/** All-time counters for a track. Kept apart from the track row so sync cannot reset them. */
data class PlayStat(
    val trackId: String,
    val playCount: Int,
    val lastPlayedAtMs: Long,
)
