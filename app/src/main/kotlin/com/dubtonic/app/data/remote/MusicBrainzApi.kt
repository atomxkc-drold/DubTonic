package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.dto.MusicBrainzArtistDto
import com.dubtonic.app.data.remote.dto.MusicBrainzArtistSearchDto
import com.dubtonic.app.data.remote.dto.WikipediaSummaryDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * MusicBrainz WS/2. No key, but a descriptive User-Agent is mandatory and the service asks
 * for at most one request a second, which the repository enforces.
 */
interface MusicBrainzApi {

    @GET("ws/2/artist")
    suspend fun search(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 5,
    ): MusicBrainzArtistSearchDto

    @GET("ws/2/release-group")
    suspend fun searchReleaseGroups(
        @Query("query") query: String,
        @Query("fmt") format: String = "json",
        @Query("limit") limit: Int = 5,
    ): ReleaseGroupSearchDto

    @GET("ws/2/artist/{id}")
    suspend fun artist(
        @Path("id") id: String,
        @Query("inc") include: String = "url-rels+tags",
        @Query("fmt") format: String = "json",
    ): MusicBrainzArtistDto
}

/** Wikipedia's keyless REST API, used for the summary and lead image behind a MusicBrainz link. */
interface WikipediaApi {

    @GET
    suspend fun summary(@Url url: String): WikipediaSummaryDto
}
