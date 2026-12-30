package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.youtube.YoutubeArtwork
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.TranscodeProfile
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

@Singleton
class SubsonicUrls @Inject constructor(
    private val sessionProvider: SubsonicSessionProvider,
) {

    fun rest(method: String): String = "${baseUrl()}/rest/$method.view"

    fun streamUrl(trackId: String, profile: TranscodeProfile): String {
        val session = requireSession()
        val builder = "${baseUrl()}/rest/stream.view".toHttpUrl().newBuilder()
            .addQueryParameter("id", trackId)

        if (profile.enabled && profile.codec != AudioCodec.ORIGINAL) {
            builder.addQueryParameter("format", profile.codec.parameterValue())
            if (profile.maxBitrateKbps > 0) {
                builder.addQueryParameter("maxBitRate", profile.maxBitrateKbps.toString())
            }
        }

        return builder.withAuth(session).build().toString()
    }

    fun downloadUrl(trackId: String): String {
        val session = requireSession()
        return "${baseUrl()}/rest/download.view".toHttpUrl().newBuilder()
            .addQueryParameter("id", trackId)
            .withAuth(session)
            .build()
            .toString()
    }

    /**
     * Cover art URL without credentials. The image stack authenticates at request time
     * through [SubsonicAuthInterceptor], so the URL stays stable across salt rotations and
     * can be persisted (queue resumption, MediaItem metadata) without leaking a token.
     */
    fun coverArtUrl(coverArtId: String, size: Int? = null): String {
        // On-device artwork is already a cached file; it must never become a server request.
        if (coverArtId.startsWith("file:") || coverArtId.startsWith("content:")) return coverArtId
        // YouTube Music stores the thumbnail URL itself in coverArtId. Rewrite its size
        // options to the sharp square variant (including rows saved before the upgrade),
        // so every art call site gets the same high-resolution cover.
        if (coverArtId.startsWith("http://") || coverArtId.startsWith("https://")) {
            return YoutubeArtwork.highRes(coverArtId)
        }
        val builder = "${baseUrl()}/rest/getCoverArt.view".toHttpUrl().newBuilder()
            .addQueryParameter("id", coverArtId)
        if (size != null) builder.addQueryParameter("size", size.toString())
        return builder.build().toString()
    }

    private fun baseUrl(): String =
        sessionProvider.current()?.baseUrl?.trimEnd('/')
            ?: throw SubsonicNotConfiguredException()

    private fun requireSession(): SubsonicSession =
        sessionProvider.current() ?: throw SubsonicNotConfiguredException()

    private fun HttpUrl.Builder.withAuth(
        session: SubsonicSession,
    ): HttpUrl.Builder = apply {
        SubsonicAuth.applyParams(this, session)
    }
}

private fun AudioCodec.parameterValue(): String = when (this) {
    AudioCodec.ORIGINAL -> "raw"
    AudioCodec.MP3 -> "mp3"
    AudioCodec.AAC -> "aac"
    AudioCodec.OPUS -> "opus"
    AudioCodec.FLAC -> "flac"
    AudioCodec.WAV -> "wav"
}
