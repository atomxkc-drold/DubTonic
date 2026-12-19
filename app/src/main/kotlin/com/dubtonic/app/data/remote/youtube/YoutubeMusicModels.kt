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

/** A resolved audio stream, ready for ExoPlayer. */
data class YoutubeAudioStream(
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val itag: Int,
    val client: String,
)
