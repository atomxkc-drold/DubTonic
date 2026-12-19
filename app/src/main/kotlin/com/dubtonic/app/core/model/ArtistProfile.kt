package com.dubtonic.app.core.model

/**
 * Artist artwork and biography from an external metadata source (currently TheAudioDB).
 *
 * Every field is optional: the source may know an artist but have no portrait, or have a
 * portrait and no biography. [heroUrl] and [backdropUrl] fall back through the available
 * sizes so callers never have to know which one the source had.
 */
data class ArtistProfile(
    val artistId: String,
    val sourceId: String? = null,
    val sourceName: String? = null,
    val thumbUrl: String? = null,
    val cutoutUrl: String? = null,
    val fanartUrl: String? = null,
    val bio: String? = null,
    val country: String? = null,
    val members: Int? = null,
    val genre: String? = null,
    val fetchedAtMs: Long = 0,
) {
    /** Square image for the circular hero: the transparent cutout reads best, then the thumb. */
    val heroUrl: String?
        get() = cutoutUrl?.takeIf(String::isNotBlank)
            ?: thumbUrl?.takeIf(String::isNotBlank)

    /** Wide image for the page backdrop. */
    val backdropUrl: String?
        get() = fanartUrl?.takeIf(String::isNotBlank)
            ?: thumbUrl?.takeIf(String::isNotBlank)

    val hasAnything: Boolean
        get() = heroUrl != null || backdropUrl != null || !bio.isNullOrBlank()
}
