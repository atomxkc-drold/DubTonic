package com.dubtonic.app.data.local

import com.dubtonic.app.data.local.entity.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class RatingScaleTest {

    private fun entity(ratingHalves: Int) = TrackEntity(
        rowId = 1L,
        id = "42",
        title = "Says",
        artist = "Nils Frahm",
        album = "Spaces",
        albumId = "album-1",
        artistId = "artist-1",
        durationMs = 200_000L,
        trackNumber = 1,
        discNumber = 1,
        year = 2013,
        genre = "Ambient",
        bitrateKbps = 900,
        sampleRateHz = 44_100,
        bitsPerSample = 24,
        channels = 2,
        format = "FLAC",
        sizeBytes = 1L,
        coverArtId = null,
        rating = ratingHalves,
    )

    @Test
    fun `stars map onto the half-step grid`() {
        assertEquals(0, ratingToHalves(0f))
        assertEquals(1, ratingToHalves(0.5f))
        assertEquals(9, ratingToHalves(4.5f))
        assertEquals(9, ratingToHalves(4.4f))
        assertEquals(10, ratingToHalves(5f))
        assertEquals(10, ratingToHalves(7f))
        assertEquals(0, ratingToHalves(-1f))
    }

    @Test
    fun `half units read back as stars`() {
        assertEquals(0f, ratingFromHalves(0), 0f)
        assertEquals(0.5f, ratingFromHalves(1), 0f)
        assertEquals(4.5f, ratingFromHalves(9), 0f)
        assertEquals(5f, ratingFromHalves(10), 0f)
    }

    @Test
    fun `the server only receives whole stars and never rounds a half up`() {
        assertEquals(0, ratingToServerStars(0))
        assertEquals(0, ratingToServerStars(1))
        assertEquals(4, ratingToServerStars(9))
        assertEquals(5, ratingToServerStars(10))
    }

    @Test
    fun `a local half survives a sync that agrees on the whole part`() {
        val incomingWholeFour = entity(ratingHalves = 8)
        val localFourAndHalf = entity(ratingHalves = 9)
        assertEquals(
            9,
            preserveLocalTrackState(incomingWholeFour, localFourAndHalf).rating,
        )
    }

    @Test
    fun `the server wins when it no longer agrees`() {
        val localFourAndHalf = entity(ratingHalves = 9)
        assertEquals(
            10,
            preserveLocalTrackState(entity(ratingHalves = 10), localFourAndHalf).rating,
        )
        assertEquals(
            0,
            preserveLocalTrackState(entity(ratingHalves = 0), localFourAndHalf).rating,
        )
    }

    @Test
    fun `a locally written half is not clobbered by an equal sync`() {
        // incoming odd values can only come from a local write; keep them.
        assertEquals(
            7,
            preserveLocalTrackState(entity(ratingHalves = 7), entity(ratingHalves = 6)).rating,
        )
    }
}
