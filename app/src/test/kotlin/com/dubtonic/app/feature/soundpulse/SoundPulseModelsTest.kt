package com.dubtonic.app.feature.soundpulse

import com.dubtonic.app.core.model.PlayEvent
import com.dubtonic.app.core.model.PlayStat
import com.dubtonic.app.core.model.Track
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundPulseModelsTest {

    private val zone = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-11T12:00:00Z").toEpochMilli()
    private val day = 86_400_000L

    private fun track(id: String, durationMs: Long = 240_000) = Track(
        id = id,
        title = "Song $id",
        artist = "Artist $id",
        album = "Album $id",
        albumId = "album-$id",
        artistId = "artist-$id",
        durationMs = durationMs,
        trackNumber = 1,
        discNumber = 1,
        year = 1999,
        genre = "Dub",
        bitrateKbps = 320,
        sampleRateHz = 44_100,
        channels = 2,
        format = "mp3",
        sizeBytes = 1_000_000,
        coverArtId = "cover-$id",
    )

    private val tracks = listOf(track("a"), track("b"))
    private val events = listOf(
        PlayEvent("a", now - 2 * day),
        PlayEvent("a", now - day),
        PlayEvent("a", now),
        PlayEvent("b", now - 10 * day),
    )
    private val stats = listOf(
        PlayStat("a", playCount = 10, lastPlayedAtMs = now),
        PlayStat("b", playCount = 3, lastPlayedAtMs = now - 120 * day),
    )

    @Test
    fun `all-time plays come from the durable counters`() {
        val snapshot = computeSoundPulse(tracks, events, stats, PulseRange.ALL, now, zone)

        assertEquals(13, snapshot.plays)
        assertEquals(2, snapshot.trackCount)
        // 13 plays at four minutes each.
        assertEquals(52L, snapshot.minutes)
        assertEquals(2, snapshot.artistCount)
        assertEquals(2, snapshot.albumCount)
        assertNull(snapshot.deltaPercent)
        assertTrue(snapshot.hasTimeline)
    }

    @Test
    fun `week window only counts the timeline inside it`() {
        val snapshot = computeSoundPulse(tracks, events, stats, PulseRange.WEEK, now, zone)

        assertEquals(3, snapshot.plays)
        assertEquals(1, snapshot.trackCount)
        assertEquals(3, snapshot.activeDays)
    }

    @Test
    fun `streaks count consecutive days ending today`() {
        val snapshot = computeSoundPulse(tracks, events, stats, PulseRange.WEEK, now, zone)

        assertEquals(3, snapshot.currentStreak)
        assertEquals(3, snapshot.bestStreak)
    }

    @Test
    fun `clock, peak hour and obsession use real timestamps`() {
        val snapshot = computeSoundPulse(tracks, events, stats, PulseRange.ALL, now, zone)

        assertEquals(4, snapshot.clock[12])
        assertEquals(12, snapshot.peakHour)
        assertEquals("Artist a", snapshot.obsession?.track?.artist)
        assertEquals("3 in a row", snapshot.obsession?.headline)
    }

    @Test
    fun `forgotten favourite needs real age and real plays`() {
        val snapshot = computeSoundPulse(tracks, events, stats, PulseRange.ALL, now, zone)

        assertEquals("Song b", snapshot.forgotten?.track?.title)
        assertEquals("3 all-time plays", snapshot.forgotten?.headline)
    }

    @Test
    fun `empty timeline still describes the library`() {
        val snapshot = computeSoundPulse(tracks, emptyList(), emptyList(), PulseRange.WEEK, now, zone)

        assertEquals(0, snapshot.plays)
        assertEquals(2, snapshot.librarySize)
        assertEquals(100, snapshot.decades.sumOf { it.percent })
        assertEquals(100, snapshot.genres.sumOf { it.percent })
        assertTrue(!snapshot.hasTimeline)
    }

    @Test
    fun `listening time and days read like the hero copy`() {
        assertEquals("1H 5M", formatListeningTime(65))
        assertEquals("11H 24M", formatListeningTime(684))
        assertEquals("358H", formatListeningTime(21_480))
        assertEquals("12 AM", hourLabel(0))
        assertEquals("12 PM", hourLabel(12))
        assertEquals("6 PM", hourLabel(18))
        assertEquals("No plays yet", hourLabel(null))
    }
}
