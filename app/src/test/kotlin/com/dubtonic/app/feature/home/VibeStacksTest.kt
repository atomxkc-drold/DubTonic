package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.RadioMixMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VibeStacksTest {

    private fun track(id: String, year: Int, genre: String) = Track(
        id = id,
        title = "Song $id",
        artist = "Artist $id",
        album = "Album $id",
        albumId = "album-$id",
        artistId = "artist-$id",
        durationMs = 180_000,
        trackNumber = 1,
        discNumber = 1,
        year = year,
        genre = genre,
        bitrateKbps = 320,
        sampleRateHz = 44_100,
        channels = 2,
        format = "mp3",
        sizeBytes = 1_000_000,
        coverArtId = "cover-$id",
    )

    private val library = listOf(
        track("a1", 1991, "trip hop"),
        track("a2", 1994, "trip hop"),
        track("a3", 1997, "trip hop"),
        track("b1", 2001, "indie rock"),
        track("b2", 2003, "indie rock"),
        track("b3", 2008, "indie rock"),
        track("c1", 1985, "synth pop"),
        track("c2", 1987, "synth pop"),
        track("c3", 1989, "synth pop"),
        track("d1", 2012, "ambient"),
        track("d2", 2014, "ambient"),
        track("d3", 2016, "ambient"),
    )

    @Test
    fun mixPageFindsTheSameMixHomeShowed() {
        val seed = 42L
        val rail = buildVibeStacks(library, limit = 6, seed = seed)
        assertTrue(rail.isNotEmpty())

        // The mix page rebuilds the full set with the same seed, as MixViewModel does.
        val all = buildVibeStacks(library, limit = Int.MAX_VALUE, seed = seed)
        val first = rail.first()
        val reopened = all.firstOrNull { it.id == first.id }

        assertNotNull(reopened)
        assertEquals(first.title, reopened!!.title)
        assertEquals(first.subtitle, reopened.subtitle)
        assertEquals(first.trackIds, reopened.trackIds)
    }

    @Test
    fun mixIdsSurviveADifferentDeal() {
        val firstDeal = buildVibeStacks(library, limit = 6, seed = 1L)
        val secondDeal = buildVibeStacks(library, limit = 6, seed = 2L)
        val secondIds = secondDeal.map { it.id }.toSet()

        // A card still resolves by id when the library is re-dealt; only the order changes.
        assertTrue(firstDeal.isNotEmpty())
        assertTrue(firstDeal.any { it.id in secondIds })
    }

    @Test
    fun everyMixStartsAtItsFirstTrack() {
        val stacks = buildVibeStacks(library, limit = Int.MAX_VALUE, seed = 42L)
        val firstTrackId = stacks.first().trackIds.first()
        assertTrue(library.any { it.id == firstTrackId })
    }

    @Test
    fun modeIsCarriedInTheIdAndRebuilt() {
        val tracks = listOf(
            track("q1", 2020, "rock").copy(format = "flac", bitrateKbps = 1000),
            track("q2", 2021, "rock").copy(format = "flac", bitrateKbps = 1000),
            track("q3", 2022, "rock").copy(format = "mp3", bitrateKbps = 320),
        )
        val stacks = buildVibeStacks(tracks, mode = RadioMixMode.QUALITY, seed = 7L)
        assertEquals(2, stacks.size)
        assertEquals(RadioMixMode.QUALITY, radioMixModeFromId(stacks.first().id))
        assertEquals(
            stacks.map { it.trackIds.toSet() }.toSet(),
            buildVibeStacks(tracks, mode = RadioMixMode.QUALITY, seed = 7L)
                .map { it.trackIds.toSet() }.toSet(),
        )
    }

    @Test
    fun formatAndPlayedModesGroupByTheirOwnField() {
        val tracks = listOf(
            track("f1", 2010, "jazz").copy(format = "flac"),
            track("f2", 2011, "jazz").copy(format = "FLAC"),
            track("f3", 2012, "jazz").copy(format = "mp3"),
            track("f4", 2013, "jazz").copy(format = "mp3"),
        )
        val byFormat = buildVibeStacks(tracks, mode = RadioMixMode.FORMAT, seed = 1L)
        assertEquals(setOf("FLAC", "MP3"), byFormat.map { it.title }.toSet())

        val byPlays = buildVibeStacks(
            tracks,
            mode = RadioMixMode.MOST_PLAYED,
            seed = 1L,
            localPlays = mapOf("f1" to 8, "f2" to 2, "f3" to 1, "f4" to 0),
        )
        assertEquals(
            setOf("Heavy rotation", "In rotation", "Tried once", "Never played"),
            byPlays.map { it.title }.toSet(),
        )
    }
}
