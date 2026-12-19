package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.dto.AudioDbArtistSearchDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * TheAudioDB v1. The key is a path segment: `123` is their public test key, used only when
 * the user has not entered their own in Settings. A real key lifts the 30 requests/minute
 * limit that the shared test key carries.
 */
interface AudioDbApi {

    @GET("api/v1/json/{key}/search.php")
    suspend fun searchArtist(
        @Path("key") key: String,
        @Query("s") name: String,
    ): AudioDbArtistSearchDto

    @GET("api/v1/json/{key}/artist-mb.php")
    suspend fun artistByMusicBrainzId(
        @Path("key") key: String,
        @Query("i") musicBrainzId: String,
    ): AudioDbArtistSearchDto
}
