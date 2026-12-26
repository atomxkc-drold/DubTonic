package com.dubtonic.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackDedupeTest {

    private fun track(
        id: String,
        title: String = "Song",
        artist: String = "Artist",
        album: String = "Album",
        durationMs: Long = 180_000,
        bitrateKbps: Int? = 320,
        sizeBytes: Long = 5_000_000,
        localUri: String? = null,
        isDownloaded: Boolean = false,
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = "album",
        artistId = "artist",
        durationMs = durationMs,
        trackNumber = 1,
        discNumber = 1,
        year = 2020,
        genre = "Rock",
        bitrateKbps = bitrateKbps,
        sampleRateHz = 44_100,
        channels = 2,
        format = "flac",
        sizeBytes = sizeBytes,
        coverArtId = null,
        isDownloaded = isDownloaded,
        localUri = localUri,
    )

    @Test
    fun exactDuplicatesCollapseAndPreferLocalCopy() {
        val server = track("1", bitrateKbps = 1000)
        val downloaded = track("2", bitrateKbps = 320, localUri = "/downloads/2.flac", isDownloaded = true)
        val result = listOf(server, downloaded).withoutExactDuplicates()
        assertEquals(1, result.size)
        assertEquals("2", result.single().id)
    }

    @Test
    fun differentDurationsOrAlbumsAreNotCollapsed() {
        val original = track("1")
        val longer = track("2", durationMs = 184_000)
        val live = track("3", album = "Live")
        val result = listOf(original, longer, live).withoutExactDuplicates()
        assertEquals(3, result.size)
    }

    @Test
    fun hidingKeyMatchesIdenticalCopies() {
        val a = track("1", bitrateKbps = 320)
        val b = track("2", bitrateKbps = 1411)
        assertTrue(a.exactDuplicateKey == b.exactDuplicateKey)
        assertTrue(a.exactDuplicateKey == exactDuplicateKeyOf("  song ", "ARTIST", "album ", 180_400))
    }
}
