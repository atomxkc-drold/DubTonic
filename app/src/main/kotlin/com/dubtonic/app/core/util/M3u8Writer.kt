package com.dubtonic.app.core.util

import com.dubtonic.app.core.model.PlaylistExportTrack
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Writes an extended M3U playlist (the UTF-8 `.m3u8` flavour). Each entry carries its
 * duration and a "artist - title" display line, followed by the stream URL or local path.
 */
object M3u8Writer {

    fun write(name: String, tracks: List<PlaylistExportTrack>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:${clean(name)}")
        tracks.forEach { track ->
            val seconds = (track.durationMs / 1_000L).coerceAtLeast(0L)
            val label = listOf(track.artist, track.title)
                .map(::clean)
                .filter { it.isNotBlank() }
                .joinToString(" - ")
            appendLine("#EXTINF:$seconds,${label.ifBlank { "Unknown track" }}")
            appendLine(clean(track.location))
        }
    }

    /** Safe file name for the create-document picker. */
    fun fileName(name: String): String {
        val base = name.trim()
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .trim('.', ' ')
            .ifBlank { "playlist" }
            .take(64)
        return "$base.m3u8"
    }

    private fun clean(value: String): String =
        value.replace('\r', ' ').replace('\n', ' ').trim()

    /** Seconds with one decimal, used by callers that want a rounded preview. */
    fun seconds(durationMs: Long): String =
        BigDecimal(durationMs / 1_000.0)
            .setScale(1, RoundingMode.HALF_UP)
            .toPlainString()
}
