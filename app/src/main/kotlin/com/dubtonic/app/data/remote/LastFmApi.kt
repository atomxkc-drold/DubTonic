package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.dto.LastFmArtistInfoDto
import com.dubtonic.app.data.remote.dto.LastFmArtistSearchDto
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Last.fm Web Services 2.0. One endpoint, dispatched by `method`; the API key comes from
 * local.properties and never ships in the repo.
 */
interface LastFmApi {

    @GET("2.0/")
    suspend fun artistSearch(
        @Query("method") method: String = "artist.search",
        @Query("artist") artist: String,
        @Query("api_key") apiKey: String,
        @Query("format") format: String = "json",
        @Query("limit") limit: Int = 5,
    ): LastFmArtistSearchDto

    @GET("2.0/")
    suspend fun artistInfo(
        @Query("method") method: String = "artist.getinfo",
        @Query("artist") artist: String,
        @Query("api_key") apiKey: String,
        @Query("format") format: String = "json",
    ): LastFmArtistInfoDto
}
