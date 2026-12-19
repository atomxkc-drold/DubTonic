package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistFactsTest {

    @Test
    fun blankArtistYieldsNoKicker() {
        assertNull(artistKicker("  ", "1", listOf(track("1", "Radiohead"))))
    }

    @Test
    fun unknownArtistYieldsNoKicker() {
        assertNull(artistKicker("Bjork", "1", listOf(track("1", "Radiohead"))))
    }

    @Test
    fun kickerUsesOwnedTrackCount() {
        val library = listOf(
            track("1", "Radiohead", album = "OK Computer"),
            track("2", "Radiohead", album = "Kid A"),
        )
        val kicker = artistKicker("radiohead", "1", library)
        assertNotNull(kicker)
        assertEquals("Radiohead", kicker!!.artist)
        assertTrue(kicker.line.startsWith("RADIOHEAD · "))
        assertTrue(kicker.fact.isNotBlank())
    }

    private fun track(
        id: String,
        artist: String,
        album: String = "Album",
    ): Track = Track(
        id = id,
        title = "Song $id",
        artist = artist,
        album = album,
        albumId = album,
        artistId = artist,
        durationMs = 180_000,
        trackNumber = 1,
        discNumber = 1,
        year = 1997,
        genre = "Rock",
        bitrateKbps = 320,
        sampleRateHz = 44_100,
        channels = 2,
        format = "flac",
        sizeBytes = 1_000,
        coverArtId = null,
    )
}
