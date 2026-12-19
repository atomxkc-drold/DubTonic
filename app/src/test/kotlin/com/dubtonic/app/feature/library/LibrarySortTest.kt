package com.dubtonic.app.feature.library

import com.dubtonic.app.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {

    @Test
    fun sortByTitleIsCaseInsensitive() {
        val tracks = listOf(track("b", "beta"), track("a", "Alpha"), track("c", "gamma"))
        val sorted = sortTracks(tracks, TrackSort.TITLE).map { it.title }
        assertEquals(listOf("Alpha", "beta", "gamma"), sorted)
    }

    @Test
    fun albumOrderUsesDiscThenTrack() {
        val tracks = listOf(
            track("2", "Two", disc = 1, number = 2),
            track("1", "One", disc = 1, number = 1),
            track("3", "Three", disc = 2, number = 1),
        )
        val sorted = albumOrder(tracks).map { it.title }
        assertEquals(listOf("One", "Two", "Three"), sorted)
    }

    private fun track(
        id: String,
        title: String,
        disc: Int = 1,
        number: Int = 1,
    ): Track = Track(
        id = id,
        title = title,
        artist = "Artist",
        album = "Album",
        albumId = "album",
        artistId = "artist",
        durationMs = 1_000,
        trackNumber = number,
        discNumber = disc,
        year = 2000,
        genre = null,
        bitrateKbps = null,
        sampleRateHz = null,
        channels = null,
        format = null,
        sizeBytes = null,
        coverArtId = null,
    )
}
