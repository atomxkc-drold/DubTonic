package com.dubtonic.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One page of release-group search results, used to find a YouTube album's real cover. */
@Serializable
data class ReleaseGroupSearchDto(
    @SerialName("release-groups")
    val releaseGroups: List<ReleaseGroupDto> = emptyList(),
)

@Serializable
data class ReleaseGroupDto(
    val id: String,
    val title: String? = null,
    val score: Int? = null,
    @SerialName("primary-type")
    val primaryType: String? = null,
    @SerialName("artist-credit")
    val artistCredit: List<ReleaseGroupArtistDto> = emptyList(),
)

@Serializable
data class ReleaseGroupArtistDto(
    val name: String? = null,
)
