package com.dubtonic.app.data.canonical

import com.dubtonic.app.core.model.AudioSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalMatcherTest {

    private fun local(
        key: String,
        title: String,
        artist: String = "Nils Frahm",
        album: String = "Spaces",
        durationMs: Long = 200_000L,
        existing: String? = null,
        explicit: String? = null,
    ) = CanonicalMatcher.MatchSource(
        sourceType = AudioSourceType.LOCAL,
        sourceKey = key,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        existingCanonicalId = existing,
        explicitLinkKey = explicit,
    )

    private fun server(
        key: String,
        title: String,
        artist: String = "Nils Frahm",
        album: String = "Spaces",
        durationMs: Long = 200_000L,
        existing: String? = null,
        explicit: String? = null,
    ) = CanonicalMatcher.MatchSource(
        sourceType = AudioSourceType.SUBSONIC,
        sourceKey = key,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        existingCanonicalId = existing,
        explicitLinkKey = explicit,
    )

    @Test
    fun `local and server copies share one canonical id inside the window`() {
        val result = CanonicalMatcher.assign(
            listOf(
                local("content://music/1", "Says"),
                server("42", "Says", durationMs = 201_500L),
            )
        )
        assertEquals(result[SourceRef(AudioSourceType.LOCAL, "content://music/1")],
            result[SourceRef(AudioSourceType.SUBSONIC, "42")])
    }

    @Test
    fun `versions outside two seconds stay separate`() {
        val result = CanonicalMatcher.assign(
            listOf(
                local("content://music/1", "Says"),
                server("42", "Says", durationMs = 210_000L),
            )
        )
        assertNotEquals(
            result[SourceRef(AudioSourceType.LOCAL, "content://music/1")],
            result[SourceRef(AudioSourceType.SUBSONIC, "42")],
        )
    }

    @Test
    fun `two local files never collapse into one canonical song`() {
        val result = CanonicalMatcher.assign(
            listOf(
                local("content://music/1", "Says"),
                local("content://music/2", "Says"),
            )
        )
        assertNotEquals(
            result[SourceRef(AudioSourceType.LOCAL, "content://music/1")],
            result[SourceRef(AudioSourceType.LOCAL, "content://music/2")],
        )
    }

    @Test
    fun `explicit link key forces different titles together`() {
        val result = CanonicalMatcher.assign(
            listOf(
                local("content://music/1", "Says (Remastered)", explicit = "mix-7"),
                server("42", "Says - Live", explicit = "mix-7"),
            )
        )
        assertEquals(result[SourceRef(AudioSourceType.LOCAL, "content://music/1")],
            result[SourceRef(AudioSourceType.SUBSONIC, "42")])
    }

    @Test
    fun `previous assignment is reused across reindexes`() {
        val result = CanonicalMatcher.assign(
            listOf(
                server("42", "Says", existing = "canon-existing"),
            )
        )
        assertEquals("canon-existing", result[SourceRef(AudioSourceType.SUBSONIC, "42")])
    }

    @Test
    fun `normalization ignores case accents features and remaster tags`() {
        assertEquals("bjork joga", CanonicalKeys.normalize("Björk - Jóga (feat. Someone)"))
        assertEquals("song", CanonicalKeys.normalize("Song [2011 Remastered]"))
        assertTrue(
            CanonicalMatcher.compatible(
                local("a", "Jóga", artist = "Björk"),
                server("b", "JOGA", artist = "Björk"),
            )
        )
        assertFalse(
            CanonicalMatcher.compatible(
                local("a", "Jóga"),
                server("b", "Joga", artist = "Someone Else"),
            )
        )
    }
}
