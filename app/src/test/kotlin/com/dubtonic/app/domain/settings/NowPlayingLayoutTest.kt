package com.dubtonic.app.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingLayoutTest {

    @Test
    fun `default order is the shipped screen`() {
        val layout = NowPlayingLayout()
        assertEquals(NowPlayingLayout.DefaultSections, layout.sections)
        assertEquals(listOf("title", "lyrics"), layout.title)
        assertEquals(listOf("quality", "ring", "ping", "info", "share"), layout.badges)
        assertEquals(listOf("edit", "download", "playlist", "device", "more"), layout.actions)
        assertEquals(listOf("queue", "prev", "play", "next", "heart"), layout.transport)
    }

    @Test
    fun `normalizing keeps the saved order and appends new entries`() {
        val layout = NowPlayingLayout(
            sections = listOf("actions", "title", "bogus", "title"),
            title = listOf("lyrics"),
            badges = listOf("info", "quality"),
            actions = listOf("more", "ffmpeg"),
            transport = listOf("heart"),
        ).normalized()

        assertEquals(
            listOf("actions", "title") + NowPlayingLayout.DefaultSections
                .filterNot { it == "actions" || it == "title" },
            layout.sections,
        )
        assertEquals(listOf("lyrics", "title"), layout.title)
        assertEquals(
            listOf("info", "quality", "ring", "ping", "share"),
            layout.badges,
        )
        assertEquals(listOf("more", "edit"), layout.actions)
        assertEquals(listOf("heart"), layout.transport)
    }

    @Test
    fun `action row keeps five and always includes More`() {
        val layout = NowPlayingLayout(
            actions = listOf(
                "ffmpeg", "download", "playlist", "device", "mix", "favorite",
            ),
        ).normalized()

        assertEquals(5, layout.actions.size)
        assertTrue("more" in layout.actions)
        assertEquals(layout.actions.size, layout.actions.distinct().size)
    }

    @Test
    fun `seekbar and favorite styles fall back to their first choice`() {
        val fallback = NowPlayingLayout(seekStyle = "NOPE", favoriteStyle = "NOPE").normalized()
        assertEquals("WAVEFORM", fallback.seekStyle)
        assertEquals("THUMBS_UP", fallback.favoriteStyle)
        assertEquals("THUMBS_UP", NowPlayingLayout().favoriteStyle)

        val chosen = NowPlayingLayout(
            seekStyle = "BARS",
            favoriteStyle = "HEART",
        ).normalized()
        assertEquals("BARS", chosen.seekStyle)
        assertEquals("HEART", chosen.favoriteStyle)
    }

    @Test
    fun `lyrics and download icon styles fall back to their first choice`() {
        val fallback = NowPlayingLayout(
            lyricsIconStyle = "NOPE",
            downloadIconStyle = "NOPE",
        ).normalized()
        assertEquals("LINES_NOTE", fallback.lyricsIconStyle)
        assertEquals("BLUE", fallback.downloadIconStyle)

        val chosen = NowPlayingLayout(
            lyricsIconStyle = "LINES_NOTE_OUTLINE",
            downloadIconStyle = "BLUE_RED",
        ).normalized()
        assertEquals("LINES_NOTE_OUTLINE", chosen.lyricsIconStyle)
        assertEquals("BLUE_RED", chosen.downloadIconStyle)
    }

    @Test
    fun `playlist icon style falls back to the white plus`() {
        val fallback = NowPlayingLayout(playlistIconStyle = "NOPE").normalized()
        assertEquals("WHITE_PLUS", fallback.playlistIconStyle)

        val chosen = NowPlayingLayout(playlistIconStyle = "SPLIT_PLUS").normalized()
        assertEquals("SPLIT_PLUS", chosen.playlistIconStyle)
    }

    @Test
    fun `more icon style falls back to the blue tile`() {
        val fallback = NowPlayingLayout(moreIconStyle = "NOPE").normalized()
        assertEquals("BLUE", fallback.moreIconStyle)

        val chosen = NowPlayingLayout(moreIconStyle = "OUTLINE").normalized()
        assertEquals("OUTLINE", chosen.moreIconStyle)
    }

    @Test
    fun `normalization retires custom icon styles`() {
        // The looks editor only keeps the seekbar and favourite choice now, so every
        // layout normalizes to the default marks.
        assertEquals(true, NowPlayingLayout().normalized().useDefaultIcons)
        assertEquals(true, NowPlayingLayout(useDefaultIcons = false).normalized().useDefaultIcons)
    }
}
