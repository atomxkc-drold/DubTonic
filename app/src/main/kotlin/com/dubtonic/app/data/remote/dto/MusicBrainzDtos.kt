package com.dubtonic.app.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * MusicBrainz artist search and lookup. Search results carry identity only, so the lookup
 * call is the one that brings `relations` (the Wikipedia link) and tags.
 */
@Serializable
data class MusicBrainzArtistSearchDto(
    val artists: List<MusicBrainzArtistDto> = emptyList(),
)

@Serializable
data class MusicBrainzArtistDto(
    val id: String? = null,
    val name: String? = null,
    @SerialName("sort-name") val sortName: String? = null,
    val country: String? = null,
    val disambiguation: String? = null,
    val type: String? = null,
    @SerialName("life-span") val lifeSpan: MusicBrainzLifeSpanDto? = null,
    val tags: List<MusicBrainzTagDto> = emptyList(),
    val relations: List<MusicBrainzRelationDto> = emptyList(),
)

@Serializable
data class MusicBrainzLifeSpanDto(
    val begin: String? = null,
    val end: String? = null,
    val ended: Boolean? = null,
)

@Serializable
data class MusicBrainzTagDto(
    val name: String? = null,
    val count: Int? = null,
)

@Serializable
data class MusicBrainzRelationDto(
    val type: String? = null,
    val url: MusicBrainzUrlDto? = null,
)

@Serializable
data class MusicBrainzUrlDto(
    val resource: String? = null,
)

/** Wikipedia's REST summary: a plain-text extract plus the lead portrait. */
@Serializable
data class WikipediaSummaryDto(
    val title: String? = null,
    val description: String? = null,
    val extract: String? = null,
    val thumbnail: WikipediaImageDto? = null,
    @SerialName("originalimage") val originalImage: WikipediaImageDto? = null,
)

@Serializable
data class WikipediaImageDto(
    val source: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)
