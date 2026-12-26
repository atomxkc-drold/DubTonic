package com.dubtonic.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Fallback album-art lookup. MusicBrainz rate-limits shared IPs hard; the iTunes Search API
 * needs no key and returns a square release cover for the same artist/album pair.
 */
interface ItunesApi {

    @GET("search")
    suspend fun searchAlbums(
        @Query("term") term: String,
        @Query("entity") entity: String = "album",
        @Query("limit") limit: Int = 5,
    ): ItunesSearchDto

    @GET("search")
    suspend fun searchSongs(
        @Query("term") term: String,
        @Query("entity") entity: String = "song",
        @Query("limit") limit: Int = 8,
    ): ItunesSearchDto
}

@Serializable
data class ItunesSearchDto(
    val results: List<ItunesAlbumDto> = emptyList(),
)

@Serializable
data class ItunesAlbumDto(
    @SerialName("artistName") val artistName: String? = null,
    @SerialName("collectionName") val collectionName: String? = null,
    @SerialName("artworkUrl100") val artworkUrl100: String? = null,
    @SerialName("trackName") val trackName: String? = null,
    @SerialName("releaseDate") val releaseDate: String? = null,
    @SerialName("primaryGenreName") val primaryGenreName: String? = null,
    @SerialName("trackNumber") val trackNumber: Int? = null,
    @SerialName("trackCount") val trackCount: Int? = null,
    @SerialName("discNumber") val discNumber: Int? = null,
    @SerialName("discCount") val discCount: Int? = null,
)
