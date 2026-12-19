package com.dubtonic.app.core.model

/**
 * Where the bytes currently playing came from, for source-coded UI.
 *
 * [AudioSourceType] intentionally lists only playback engines; YouTube Music normally stays
 * outside it as a catalog-only web surface. The UI still needs one label for all three
 * sources (the ring on the mini player takes its colour from here), so this enum carries the
 * catalog source as well and is never used to resolve a stream.
 */
enum class PlaybackSource {
    LOCAL,
    SUBSONIC,
    YT_MUSIC,
}
