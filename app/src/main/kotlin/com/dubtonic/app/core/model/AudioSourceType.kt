package com.dubtonic.app.core.model

/**
 * A concrete source ExoPlayer can open a song from.
 *
 * This enum deliberately contains only playable sources. `HYBRID` is not a source: it is
 * the state of a [UnifiedTrack] that has both a [LOCAL] and a [SUBSONIC] link, and
 * playback must always resolve it to one of those before building a URI.
 *
 * [YT_MUSIC] is a real playback source now that YouTube Music resolves its own audio
 * streams through the InnerTube player endpoint. Its queue URI is resolved lazily, just
 * like a Subsonic stream, so an expiring googlevideo URL never lands in a saved queue.
 */
enum class AudioSourceType {
    LOCAL,
    SUBSONIC,
    YT_MUSIC;

    companion object {
        /** Prefix used by every YouTube Music row and queue item. */
        const val YT_ID_PREFIX: String = "yt:"

        fun isYoutubeId(id: String?): Boolean =
            id != null && id.startsWith(YT_ID_PREFIX)

        fun youtubeVideoId(id: String?): String? =
            id?.takeIf { it.startsWith(YT_ID_PREFIX) }
                ?.removePrefix(YT_ID_PREFIX)
                ?.takeIf { it.isNotBlank() }
    }
}
