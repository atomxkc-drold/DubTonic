package com.dubtonic.app.feature.playlist

import com.dubtonic.app.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistGenresTest {

    @Test
    fun distinctGenresIgnoreCaseAndBlanks() {
        val genres = distinctGenres(
            listOf(
                track("1", "Rock"),
                track("2", " rock "),
                track("3", "Jazz"),
                track("4", null),
                track("5", "   "),
                track("6", "Hip-Hop"),
            )
        )
        assertEquals(listOf("Hip-Hop", "Jazz", "Rock"), genres)
    }

    private fun track(id: String, genre: String?): Track = Track(
        id = id,
        title = "Title $id",
        artist = "Artist",
        album = "Album",
        albumId = "album",
        artistId = "artist",
        durationMs = 1_000,
        trackNumber = 1,
        discNumber = 1,
        year = 2000,
        genre = genre,
        bitrateKbps = null,
        sampleRateHz = null,
        channels = null,
        format = null,
        sizeBytes = null,
        coverArtId = null,
    )
}
