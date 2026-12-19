package com.dubtonic.app.core.util

import com.dubtonic.app.core.model.PlaylistExportTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class M3u8WriterTest {

    @Test
    fun writesHeaderAndEntriesInOrder() {
        val text = M3u8Writer.write(
            name = "Night drive",
            tracks = listOf(
                PlaylistExportTrack("One", "Artist A", 61_000L, "https://server/one"),
                PlaylistExportTrack("Two", "Artist B", 3_599_000L, "https://server/two"),
            ),
        )
        assertEquals(
            listOf(
                "#EXTM3U",
                "#PLAYLIST:Night drive",
                "#EXTINF:61,Artist A - One",
                "https://server/one",
                "#EXTINF:3599,Artist B - Two",
                "https://server/two",
                "",
            ),
            text.lines(),
        )
    }

    @Test
    fun stripsNewlinesFromMetadataAndLocations() {
        val text = M3u8Writer.write(
            name = "A\nB",
            tracks = listOf(
                PlaylistExportTrack("Title\nTwo", "Artist", 0L, "https://server/x\r\ny"),
            ),
        )
        assertFalse(text.contains("Title\nTwo"))
        assertFalse(text.contains("x\r\ny"))
        assertFalse(text.contains("#PLAYLIST:A\nB"))
    }

    @Test
    fun emptyPlaylistIsStillAValidDocument() {
        val text = M3u8Writer.write("Empty", emptyList())
        assertEquals("#EXTM3U\n#PLAYLIST:Empty\n", text)
    }

    @Test
    fun fileNameIsSafeAndAlwaysM3u8() {
        assertEquals("Night_drive.m3u8", M3u8Writer.fileName("Night/drive"))
        assertEquals("playlist.m3u8", M3u8Writer.fileName("   "))
        assertEquals("Mix.m3u8", M3u8Writer.fileName("Mix"))
    }
}
