package com.dubtonic.app.core.model

/**
 * The concrete playback decision for one logical song.
 *
 * [uri] is what ExoPlayer opens; [resolvedSource] is the source of those bytes, never
 * hybrid. [canonicalId] and [subsonicSongId] travel back to the session as extras so a
 * track playing from a local file can still scrobble and keep its shared identity.
 */
data class PlaybackResolution(
    val uri: String,
    val resolvedSource: AudioSourceType,
    val canonicalId: String,
    val subsonicSongId: String? = null,
    val localContentUri: String? = null,
)
