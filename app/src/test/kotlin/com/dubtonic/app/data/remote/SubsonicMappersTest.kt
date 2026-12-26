package com.dubtonic.app.data.remote

import com.dubtonic.app.data.remote.dto.SongDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubsonicMappersTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test
    fun openSubsonicGenresObjectsParseAndPopulateGenre() {
        val dto = json.decodeFromString<SongDto>(
            """
            {
              "id": "s1",
              "title": "Song",
              "artist": "Artist",
              "album": "Album",
              "genres": [{"name": "Hip-Hop"}, {"name": "East coast"}],
              "isrc": ["US1234567890", "US0987654321"]
            }
            """.trimIndent(),
        )
        val track = dto.toTrack(syncedAtMs = 42L)
        assertEquals("Hip-Hop", track.genre)
        assertEquals("Hip-Hop, East coast", track.genres)
        assertEquals("US1234567890, US0987654321", track.isrc)
        assertTrue(dto.hasGenreMetadata())
    }

    @Test
    fun legacyGenreStringWinsAsPrimaryGenre() {
        val dto = json.decodeFromString<SongDto>(
            """
            {
              "id": "s2",
              "title": "Song",
              "genre": "Rock",
              "genres": [{"name": "Alternative"}]
            }
            """.trimIndent(),
        )
        val track = dto.toTrack()
        assertEquals("Rock", track.genre)
        assertEquals("Alternative", track.genres)
        assertTrue(dto.hasGenreMetadata())
    }

    @Test
    fun plainStringGenresAndIsrcStillParse() {
        val dto = json.decodeFromString<SongDto>(
            """
            {
              "id": "s3",
              "title": "Song",
              "genres": ["Jazz", "Fusion"],
              "isrc": "GB1234567890"
            }
            """.trimIndent(),
        )
        val track = dto.toTrack()
        assertEquals("Jazz", track.genre)
        assertEquals("Jazz, Fusion", track.genres)
        assertEquals("GB1234567890", track.isrc)
    }

    @Test
    fun missingGenresReportNoGenreMetadata() {
        val dto = json.decodeFromString<SongDto>(
            """
            {"id": "s4", "title": "Song"}
            """.trimIndent(),
        )
        val track = dto.toTrack()
        assertEquals(null, track.genre)
        assertEquals(null, track.genres)
        assertFalse(dto.hasGenreMetadata())
    }
}
