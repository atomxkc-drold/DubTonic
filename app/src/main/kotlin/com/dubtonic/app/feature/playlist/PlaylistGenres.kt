package com.dubtonic.app.feature.playlist

import com.dubtonic.app.core.model.Track

/**
 * Distinct genre names in the library, case-insensitive, keeping the first spelling seen.
 * The list feeds the playlist form, which is also the autofill match set.
 */
fun distinctGenres(tracks: List<Track>): List<String> =
    tracks.asSequence()
        .mapNotNull { track -> track.primaryGenre }
        .distinctBy { it.lowercase() }
        .sortedWith(String.CASE_INSENSITIVE_ORDER)
        .toList()
