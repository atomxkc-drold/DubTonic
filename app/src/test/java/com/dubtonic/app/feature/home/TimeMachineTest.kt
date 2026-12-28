package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.TimeMachineLens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The Era Dial says its maths lives apart from drawing so it can be checked. These are those
 * checks: the ring must close, every degree must land on exactly one slice, and the quality
 * lens must read the file rather than the server's word for it.
 */
class TimeMachineTest {

    private fun track(
        id: String,
        year: Int? = null,
        genre: String? = null,
        format: String? = null,
        bits: Int? = null,
        rate: Int? = null,
        bitrate: Int? = null,
    ) = Track(
        id = id,
        title = "t-$id",
        artist = "a",
        album = "b",
        albumId = null,
        artistId = null,
        durationMs = 1_000,
        trackNumber = null,
        discNumber = null,
        year = year,
        genre = genre,
        bitrateKbps = bitrate,
        sampleRateHz = rate,
        channels = 2,
        format = format,
        sizeBytes = null,
        coverArtId = null,
    )

    @Test
    fun decadesRoundDownAndRejectImpossibleYears() {
        assertEquals(1990, decadeOf(1997))
        assertEquals(2020, decadeOf(2020))
        assertEquals(1880, decadeOf(1885))
        assertNull(decadeOf(null))
        assertNull(decadeOf(0))
        assertNull(decadeOf(1879))
        assertNull(decadeOf(2100))
    }

    @Test
    fun ringClosesAndEverySliceIsContiguous() {
        val tracks = listOf(
            track("1", year = 1994),
            track("2", year = 1996),
            track("3", year = 2004),
            track("4", year = 2021),
        )
        val buckets = eraBuckets(tracks)

        assertEquals(3, buckets.size)
        assertEquals(4, buckets.sumOf { it.count })

        var cursor = 0f
        buckets.forEach { bucket ->
            assertTrue("slices must start where the last ended", abs(bucket.startDegrees - cursor) < 0.01f)
            assertTrue("every slice needs width", bucket.sweepDegrees > 0f)
            cursor += bucket.sweepDegrees
        }
        assertTrue("a full turn is 360 degrees", abs(cursor - 360f) < 0.01f)
    }

    @Test
    fun undatedTracksNeverGetASlice() {
        val buckets = eraBuckets(listOf(track("1", year = null), track("2", year = 0)))

        assertTrue(buckets.isEmpty())
    }

    @Test
    fun angleLookupWrapsAndFindsOneSlice() {
        val buckets = eraBuckets(
            listOf(track("1", year = 1994), track("2", year = 2004), track("3", year = 2014))
        )
        // One slice is exactly a third of the ring here, so a third in either direction is the
        // same slice — that is what makes the lookup independent of how the ring was scrolled.
        buckets.forEach { bucket ->
            val middle = bucket.startDegrees + bucket.sweepDegrees / 2f
            assertSame(bucket, eraAtAngle(buckets, middle))
            assertSame(bucket, eraAtAngle(buckets, middle + 360f))
            assertSame(bucket, eraAtAngle(buckets, middle - 360f))
        }
        assertSame(buckets.first(), eraAtAngle(buckets, 720f + 10f))
        assertNull(eraAtAngle(emptyList(), 12f))
    }

    @Test
    fun genreSlicesUseTheFirstListedGenre() {
        val buckets = eraBuckets(
            listOf(
                track("1", genre = "Jazz, Fusion"),
                track("2", genre = "Jazz; Soul"),
                track("3", genre = "Jazz"),
                track("4", genre = null),
            ),
            lens = TimeMachineLens.GENRE,
        )

        assertEquals(listOf("Jazz"), buckets.map { it.label })
        assertEquals(3, buckets.single().count)
        assertNull(firstGenre("  ,  ; "))
        assertEquals("Fusion", firstGenre("Fusion / Jazz"))
    }

    @Test
    fun qualityComesFromTheFileNotTheServer() {
        assertEquals("Hi-Res", qualityOf(track("1", format = "flac", bits = 24, rate = 96_000)))
        assertEquals("Lossless", qualityOf(track("1", format = "FLAC", bits = 16, rate = 44_100)))
        assertEquals("Lossy", qualityOf(track("1", format = "mp3", bits = 16, rate = 44_100)))
        // A lossy container claiming depth is still lossy.
        assertEquals("Lossy", qualityOf(track("1", format = "aac", bits = 24, rate = 96_000)))
    }

    @Test
    fun playSlicesCountForwardAndPutNeverLast() {
        assertEquals("plays:0", playKey(-3))
        assertEquals("plays:7", playKey(7))
        assertEquals(7, playsFromKey("plays:7"))
        assertEquals(0, playsFromKey("not a key"))

        val buckets = eraBuckets(
            listOf(track("1"), track("2"), track("3"), track("4")),
            lens = TimeMachineLens.USER_PLAYS,
            localPlays = mapOf("1" to 5, "2" to 1, "3" to 12),
        )
        assertEquals(listOf("12 plays", "5 plays", "1 play", "Never"), buckets.map { it.label })
    }
}
