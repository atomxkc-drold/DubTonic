package com.dubtonic.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Last.fm 2.0 artist responses. Images come back as `{"#text", "size"}` objects. */
@Serializable
data class LastFmArtistInfoDto(
    val artist: LastFmArtistDto? = null,
)

@Serializable
data class LastFmArtistSearchDto(
    val results: LastFmResultsDto? = null,
)

@Serializable
data class LastFmResultsDto(
    val artistmatches: LastFmArtistMatchesDto? = null,
)

@Serializable
data class LastFmArtistMatchesDto(
    val artist: List<LastFmArtistDto> = emptyList(),
)

@Serializable
data class LastFmArtistDto(
    val name: String? = null,
    val mbid: String? = null,
    val url: String? = null,
    val image: List<LastFmImageDto> = emptyList(),
    val bio: LastFmBioDto? = null,
    val tags: LastFmTagsDto? = null,
)

@Serializable
data class LastFmImageDto(
    @SerialName("#text") val text: String? = null,
    val size: String? = null,
)

@Serializable
data class LastFmBioDto(
    val summary: String? = null,
    val content: String? = null,
)

@Serializable
data class LastFmTagsDto(
    val tag: List<LastFmTagDto> = emptyList(),
)

@Serializable
data class LastFmTagDto(
    val name: String? = null,
)
