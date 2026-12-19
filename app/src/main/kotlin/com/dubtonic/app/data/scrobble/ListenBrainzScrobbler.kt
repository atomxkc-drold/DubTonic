package com.dubtonic.app.data.scrobble

import com.dubtonic.app.BuildConfig
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * ListenBrainz scrobbling with the token baked into the build (local.properties, never the
 * repo). A missing token simply turns the sender off.
 */
@Singleton
class ListenBrainzScrobbler @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val settings: SettingsRepository,
) {

    private val token: String
        get() = settings.settings.value.ui.listenBrainzToken
            .ifBlank { BuildConfig.LISTENBRAINZ_TOKEN }

    val enabled: Boolean get() = token.isNotBlank()

    suspend fun playingNow(title: String, artist: String, album: String) =
        send("playing_now", title, artist, album, listenedAt = null)

    suspend fun submit(title: String, artist: String, album: String, listenedAt: Long) =
        send("single", title, artist, album, listenedAt = listenedAt)

    private suspend fun send(
        listenType: String,
        title: String,
        artist: String,
        album: String,
        listenedAt: Long?,
    ) {
        if (!enabled || title.isBlank() || artist.isBlank()) return
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("listen_type", listenType)
                put(
                    "payload",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                if (listenedAt != null) put("listened_at", listenedAt)
                                putJsonObject("track_metadata") {
                                    put("artist_name", artist)
                                    put("track_name", title)
                                    if (album.isNotBlank()) put("release_name", album)
                                    putJsonObject("additional_info") {
                                        put("media_player", "DubTonic")
                                        put("submission_client", "DubTonic")
                                    }
                                }
                            },
                        )
                    },
                )
            }
            val request = Request.Builder()
                .url("https://api.listenbrainz.org/1/submit-listens")
                .header("Authorization", "Token $token")
                .post(
                    json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body)
                        .toRequestBody("application/json".toMediaType()),
                )
                .build()
            runCatching { client.newCall(request).execute().close() }
        }
    }
}
