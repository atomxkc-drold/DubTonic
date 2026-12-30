package com.dubtonic.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * Cover Art Archive, the artwork half of MusicBrainz. Keyless, one request per release
 * group; the JSON form is used because `/front-500` returns a redirect that cannot be
 * validated without downloading the image.
 */
interface CoverArtArchiveApi {

    @GET("release-group/{mbid}")
    suspend fun releaseGroup(@Path("mbid") mbid: String): CoverArtDto
}

@Serializable
data class CoverArtDto(
    val images: List<CoverArtImageDto> = emptyList(),
)

@Serializable
data class CoverArtImageDto(
    val front: Boolean = false,
    val image: String? = null,
    val thumbnails: CoverArtThumbnailsDto? = null,
)

@Serializable
data class CoverArtThumbnailsDto(
    @SerialName("1200") val large1200: String? = null,
    val large: String? = null,
    val small: String? = null,
)
