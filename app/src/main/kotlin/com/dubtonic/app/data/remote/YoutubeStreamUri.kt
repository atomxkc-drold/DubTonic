package com.dubtonic.app.data.remote

import com.dubtonic.app.core.model.AudioSourceType

/**
 * Credential-free queue URI for a YouTube Music track.
 *
 * The real googlevideo URL carries an expiry and a signed query, so it must never be
 * written into a queue, the media session or the resumption store. The queue keeps this
 * stable URI instead and [com.dubtonic.app.playback.StreamUrlResolver] asks the InnerTube
 * player endpoint for a fresh URL at open/seek time.
 */
object YoutubeStreamUri {

    private const val PREFIX = "dubtonic://youtube/"

    fun forVideo(videoId: String): String = PREFIX + videoId

    fun videoIdOf(uri: String): String? {
        if (!uri.startsWith(PREFIX)) return null
        val id = uri.removePrefix(PREFIX).substringBefore('?').substringBefore('#')
        return id.takeIf { it.isNotBlank() }
    }

    fun isYoutube(uri: String): Boolean = videoIdOf(uri) != null

    /** The queue id for a YouTube video, matching the row id used by the repository. */
    fun mediaIdFor(videoId: String): String = AudioSourceType.YT_ID_PREFIX + videoId
}
