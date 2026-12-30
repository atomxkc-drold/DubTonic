package com.dubtonic.app.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.dubtonic.app.data.connectivity.ConnectivityMonitor
import com.dubtonic.app.data.remote.PrivacyGateInterceptor
import com.dubtonic.app.data.remote.StreamUri
import com.dubtonic.app.data.remote.SubsonicNotConfiguredException
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.settings.TranscodeProfile
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.playback.audio.AudioDiagnostics
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a queued [StreamUri] into a real Subsonic request at open time.
 *
 * Resolution here, and not when the item is queued, is what makes the network profile
 * apply to the song that is starting right now: a queue built on WiFi switches to the
 * cellular transcode and buffer settings as soon as mobile data is the active network.
 *
 * The explicit cache key keeps read-through cache entries per track *and* per profile, so
 * a lossless copy cached on WiFi is never served as if it were the transcoded stream.
 */
@OptIn(UnstableApi::class)
@Singleton
class StreamUrlResolver @Inject constructor(
    private val urls: SubsonicUrls,
    private val settings: SettingsRepository,
    private val connectivity: ConnectivityMonitor,
    private val fallback: StreamPlaybackFallback,
    private val youtube: com.dubtonic.app.data.remote.youtube.YoutubeStreamResolver,
    private val youtubeMusic: com.dubtonic.app.data.repository.YoutubeMusicRepository,
) : ResolvingDataSource.Resolver {

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        com.dubtonic.app.data.remote.YoutubeStreamUri.videoIdOf(dataSpec.uri.toString())
            ?.let { videoId -> return resolveYoutube(dataSpec, videoId) }
        val trackId = StreamUri.trackIdOf(dataSpec.uri.toString()) ?: return dataSpec
        if (privacyBlocksNetwork()) {
            throw IOException(PrivacyGateInterceptor.PRIVACY_MESSAGE)
        }
        val profile = profile()
        // Logged so a track that misbehaves can be tied to the exact codec and bitrate that
        // were requested for it, instead of guessing after the fact.
        AudioDiagnostics.record(
            "stream $trackId codec=${if (profile.enabled) profile.codec.name else "ORIGINAL"} " +
                "bitrate=${profile.maxBitrateKbps} network=${connectivity.current()}",
        )
        val streamUrl = try {
            urls.streamUrl(trackId, profile)
        } catch (error: SubsonicNotConfiguredException) {
            throw IOException("Music server is not configured", error)
        }
        return dataSpec.buildUpon()
            .setUri(streamUrl)
            .setKey(cacheKey(trackId, profile))
            .build()
    }

    /** Transcode profile that applies to the network the phone is on right now. */
    fun profile(): TranscodeProfile {
        if (fallback.preferOriginal) return TranscodeProfile()
        return settings.settings.value.network.transcodeFor(connectivity.current())
    }

    /**
     * YouTube Music streams are resolved per open, never queued. The stable `dubtonic://`
     * URI keeps expiring googlevideo URLs out of the saved queue, and this call also gives
     * the media cache a key that is independent of the URL's signed query.
     */
    private fun resolveYoutube(dataSpec: DataSpec, videoId: String): DataSpec {
        if (privacyBlocksNetwork()) {
            throw IOException(PrivacyGateInterceptor.PRIVACY_MESSAGE)
        }
        if (!connectivity.isOnline()) {
            throw IOException("No internet connection for YouTube Music")
        }
        if (connectivity.current().isMetered &&
            !settings.settings.value.network.allowMeteredStreaming
        ) {
            throw IOException("Metered streaming is disabled in settings")
        }
        val stream = try {
            youtube.resolveBlocking(videoId)
        } catch (error: Exception) {
            throw IOException(
                error.message ?: "YouTube Music could not resolve this video",
                error,
            )
        }
        AudioDiagnostics.record(
            "yt $videoId client=${stream.client} itag=${stream.itag} " +
                "mime=${stream.mimeType} bitrate=${stream.bitrate}",
        )
        youtubeMusic.noteStream(videoId, stream)
        val resolved = dataSpec.buildUpon()
            .setUri(stream.url)
            .setKey("dubtonic-yt|$videoId|${stream.itag}")
            .build()
        // googlevideo ties the signed URL to the client that requested it. The player's
        // datasource used to send the generic "DubTonic" agent, which the CDN answers with
        // 500; send the matching InnerTube client agent and the Music referer instead.
        val headers = buildMap {
            if (stream.userAgent.isNotBlank()) put("User-Agent", stream.userAgent)
            put("Referer", "https://music.youtube.com/")
            put("Origin", "https://music.youtube.com")
        }
        return resolved.withRequestHeaders(headers)
    }

    /**
     * A queued stream still resolves when privacy mode is on, but only to a track that is
     * already downloaded: the request never leaves the phone.
     */
    fun privacyBlocksNetwork(): Boolean = settings.settings.value.ui.privacyKillSwitch

    private fun cacheKey(trackId: String, profile: TranscodeProfile): String {
        val codec = if (profile.enabled) profile.codec.name else "ORIGINAL"
        return "dubtonic-stream|$trackId|$codec|${profile.maxBitrateKbps}"
    }
}

/**
 * One-shot switch that asks the next stream request for the untranscoded file.
 *
 * Set by [PlaybackEngine] when a transcoded stream keeps failing, so a single track the
 * server cannot transcode does not end the queue on mobile data.
 */
@Singleton
class StreamPlaybackFallback @Inject constructor() {

    @Volatile
    var preferOriginal: Boolean = false
}
