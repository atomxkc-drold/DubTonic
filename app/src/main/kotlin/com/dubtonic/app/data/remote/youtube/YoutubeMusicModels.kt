package com.dubtonic.app.data.remote.youtube

import com.dubtonic.app.core.model.AudioSourceType

/** One playable song returned by the YouTube Music InnerTube endpoints. */
data class YoutubeTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val albumBrowseId: String? = null,
    val artistBrowseId: String? = null,
    val explicit: Boolean = false,
) {
    val mediaId: String get() = AudioSourceType.YT_ID_PREFIX + videoId
}

/** A playlist, album or "Liked Music" auto playlist from the YT Music library. */
data class YoutubePlaylist(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val itemCount: Int? = null,
) {
    val isPlaylist: Boolean get() = browseId.startsWith("VL")
}

/** A named group of rows returned by search or a library shelf. */
data class YoutubeShelf(
    val title: String,
    val tracks: List<YoutubeTrack> = emptyList(),
    val playlists: List<YoutubePlaylist> = emptyList(),
)

/** Signed-in Google account name and profile photo from YouTube Music. */
data class YoutubeAccount(
    val name: String?,
    val avatarUrl: String? = null,
)

/** One mood/genre tile from YouTube Music's Explore page. */
data class YoutubeMood(
    val title: String,
    val browseId: String,
    val params: String,
)

/** Everything the Explore tab needs: curated shelves plus the mood/genre chips. */
data class YoutubeExplore(
    val shelves: List<YoutubeShelf> = emptyList(),
    val moods: List<YoutubeMood> = emptyList(),
)

/** A resolved audio stream, ready for ExoPlayer. */
data class YoutubeAudioStream(
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val itag: Int,
    val client: String,
    /** UA of the InnerTube client that produced this URL; googlevideo checks it. */
    val userAgent: String = "",
    /** Reported by the adaptive format; null when the client omits it. */
    val sampleRateHz: Int? = null,
    val channels: Int? = null,
) {
    /**
     * YouTube Music usually serves Opus (itag 251, webm) at the top bitrate, with AAC/MP4
     * as the fallback. Trust the mime type on the stream instead of assuming.
     */
    val codec: String
        get() = when {
            mimeType.contains("opus", ignoreCase = true) -> "OPUS"
            mimeType.contains("mp4a", ignoreCase = true) ||
                mimeType.contains("aac", ignoreCase = true) -> "AAC"
            mimeType.contains("mpeg", ignoreCase = true) ||
                mimeType.contains("mp3", ignoreCase = true) -> "MP3"
            else -> mimeType.substringAfter("audio/", "audio")
                .substringBefore(';')
                .substringBefore('"')
                .uppercase()
        }

    val bitrateKbps: Int get() = (bitrate + 500) / 1000
}
