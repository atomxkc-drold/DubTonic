package com.dubtonic.app.data.remote

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/** LRCLIB: a keyless, community lyrics database with plain and synced lyrics. */
interface LrclibApi {

    @GET("api/get")
    suspend fun get(
        @Query("artist_name") artist: String,
        @Query("track_name") title: String,
        @Query("album_name") album: String? = null,
        @Query("duration") durationSeconds: Int? = null,
    ): LrclibSongDto
}

@Serializable
data class LrclibSongDto(
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val instrumental: Boolean = false,
)
