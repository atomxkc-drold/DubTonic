package com.dubtonic.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Responses from TheAudioDB v1 API (`/api/v1/json/123/...`).
 *
 * A miss is `{"artists": null}` rather than an empty list, and the free key returns at most
 * one artist per search, so [artists] is nullable on purpose.
 */
@Serializable
data class AudioDbArtistSearchDto(
    val artists: List<AudioDbArtistDto>? = null,
)

/**
 * One artist record. Most fields are strings even when they look numeric (`intMembers`,
 * `intFormedYear`), and missing artwork is simply absent rather than an empty string.
 */
@Serializable
data class AudioDbArtistDto(
    val idArtist: String? = null,
    val strArtist: String? = null,
    val strArtistAlternate: String? = null,
    val strMusicBrainzID: String? = null,
    val strArtistThumb: String? = null,
    val strArtistCutout: String? = null,
    val strArtistFanart: String? = null,
    val strArtistFanart2: String? = null,
    val strArtistFanart3: String? = null,
    val strArtistFanart4: String? = null,
    val strArtistWideThumb: String? = null,
    val strBiography: String? = null,
    val strCountry: String? = null,
    val strGenre: String? = null,
    val intMembers: String? = null,
)
