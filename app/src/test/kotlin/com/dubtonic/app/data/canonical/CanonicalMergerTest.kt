package com.dubtonic.app.data.canonical

import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalMergerTest {

    private fun localLink(
        title: String = "Says",
        album: String = "Spaces",
        year: Int = 2013,
        genre: String = "Ambient",
        format: String = "FLAC",
        durationMs: Long = 200_000L,
    ) = SourceLink(
        sourceType = AudioSourceType.LOCAL,
        sourceKey = "content://music/1",
        uri = "content://music/1",
        format = format,
        bitrateKbps = 900,
        bitsPerSample = 24,
        title = title,
        artist = "Nils Frahm",
        album = album,
        durationMs = durationMs,
        year = year,
        genre = genre,
    )

    private fun serverLink(
        title: String = "Says (Server)",
        album: String = "Spaces (Deluxe)",
        year: Int = 2012,
        genre: String = "Modern Classical",
        durationMs: Long = 201_000L,
    ) = SourceLink(
        sourceType = AudioSourceType.SUBSONIC,
        sourceKey = "42",
        format = "MP3",
        bitrateKbps = 320,
        coverArtId = "cover-42",
        albumId = "album-42",
        artistId = "artist-42",
        title = title,
        artist = "Nils Frahm",
        album = album,
        durationMs = durationMs,
        year = year,
        genre = genre,
    )

    @Test
    fun `local tags win and server artwork fills the gap`() {
        val unified = CanonicalMerger.merge(
            canonicalId = "canon-1",
            local = localLink(),
            subsonic = serverLink(),
            resolvedArtworkUri = "https://server/cover/42",
        )
        assertEquals("Says", unified.title)
        assertEquals("Spaces", unified.album)
        assertEquals(2013, unified.year)
        assertEquals("Ambient", unified.genre)
        assertEquals("https://server/cover/42", unified.artworkUri)
        assertEquals("cover-42", unified.coverArtId)
        assertEquals("FLAC", unified.format)
        assertTrue(unified.isHybrid)
        assertEquals(setOf(AudioSourceType.LOCAL, AudioSourceType.SUBSONIC), unified.sources)
    }

    @Test
    fun `hybrid state is derived and single-source tracks stay single`() {
        val localOnly = CanonicalMerger.merge("canon-2", localLink(), null)
        assertFalse(localOnly.isHybrid)
        assertEquals(setOf(AudioSourceType.LOCAL), localOnly.sources)
        assertNull(localOnly.subsonicSongId)
    }

    @Test
    fun `library projection keeps server ids and shared canonical identity`() {
        val unified = CanonicalMerger.merge(
            "canon-3",
            localLink(),
            serverLink(),
            counters = CanonicalCounters(playCount = 9, isFavorite = true),
        )
        val entity = Track(
            id = "42",
            title = "Old",
            artist = "Nils Frahm",
            album = "Old Album",
            albumId = "album-42",
            artistId = "artist-42",
            durationMs = 201_000L,
            trackNumber = 4,
            discNumber = 1,
            year = null,
            genre = null,
            bitrateKbps = 320,
            sampleRateHz = 44_100,
            channels = 2,
            format = "MP3",
            sizeBytes = null,
            coverArtId = null,
        )
        val merged = CanonicalMerger.merge(unified, entity)
        assertEquals("42", merged.id)
        assertEquals("canon-3", merged.canonicalId)
        assertEquals("Says", merged.title)
        assertEquals("content://music/1", merged.localUri)
        assertTrue(merged.isFavorite)
        assertTrue(merged.isDownloaded)
        assertTrue(merged.isHybrid)
        assertEquals("FLAC", merged.format)
    }
}
