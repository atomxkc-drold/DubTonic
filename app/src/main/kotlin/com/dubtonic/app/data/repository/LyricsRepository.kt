package com.dubtonic.app.data.repository

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.LrclibApi
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

data class LyricWord(val timeMs: Long, val text: String)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    /** Non-empty for enhanced LRC that carries `<mm:ss.xx>` word timestamps. */
    val words: List<LyricWord> = emptyList(),
)

/** [text] is the plain fallback; [lines] is populated when the source has timing tags. */
data class TrackLyrics(
    val text: String,
    val lines: List<LyricLine> = emptyList(),
    val wordSynced: Boolean = false,
) {
    val synced: Boolean get() = lines.isNotEmpty()
}

/**
 * Fetches lyrics for any source from LRCLIB. Keyless, no account, and gated by the privacy
 * kill-switch. The cache is in-memory: a lyric that failed once is not retried on every
 * recomposition, but the next app launch gets a fresh chance.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val api: LrclibApi,
    private val settings: SettingsRepository,
) {
    private val cache = HashMap<String, TrackLyrics?>()

    suspend fun forTrack(track: Track): TrackLyrics? {
        if (settings.settings.value.ui.privacyKillSwitch) return null
        if (track.title.isBlank() || track.artist.isBlank()) return null
        val key = "${track.artist.trim().lowercase()}|" +
            "${track.title.trim().lowercase()}|${track.durationMs / 1_000L}"
        if (cache.containsKey(key)) return cache[key]
        val response = runCatching {
            api.get(
                artist = track.artist,
                title = track.title,
                album = track.album.takeIf { it.isNotBlank() && it != "YouTube Music" },
                durationSeconds = (track.durationMs / 1_000L).toInt().takeIf { it > 0 },
            )
        }.getOrNull()
        val plain = response?.plainLyrics?.takeIf { it.isNotBlank() }
        val syncedRaw = response?.syncedLyrics?.takeIf { it.isNotBlank() }
        val parsed = syncedRaw?.let(::parseSynced).orEmpty()
        val lyrics = when {
            parsed.isNotEmpty() -> TrackLyrics(
                text = plain ?: syncedRaw.orEmpty(),
                lines = parsed,
                wordSynced = parsed.any { line -> line.words.isNotEmpty() },
            )
            plain != null -> TrackLyrics(plain)
            else -> null
        }
        cache[key] = lyrics
        return lyrics
    }

    private val lineStamp = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val wordStamp = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    /**
     * Parses LRC. One physical line can carry several timestamps (repeated chorus), and
     * enhanced LRC carries `<...>` tags inside the line. Both are handled; anything without
     * a timestamp is metadata and is skipped.
     */
    private fun parseSynced(raw: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val lineTimes = lineStamp.findAll(line).map { it.toMs() }.toList()
            if (lineTimes.isEmpty()) return@forEach
            val words = wordStamp.findAll(line).toList().mapIndexed { index, match ->
                val end = wordStamp.findAll(line).elementAtOrNull(index + 1)?.range?.first
                    ?: line.length
                LyricWord(
                    timeMs = match.toMs(),
                    text = line.substring(match.range.last + 1, end),
                )
            }.filter { it.text.isNotBlank() }
            val text = line.replace(lineStamp, "").replace(wordStamp, "").trim()
            if (text.isEmpty()) return@forEach
            lineTimes.forEach { time ->
                out += LyricLine(timeMs = time, text = text, words = words)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    private fun MatchResult.toMs(): Long {
        val minutes = groupValues[1].toLongOrNull() ?: 0L
        val seconds = groupValues[2].toLongOrNull() ?: 0L
        val fraction = groupValues.getOrNull(3).orEmpty()
        val millis = when (fraction.length) {
            1 -> fraction.toLongOrNull()?.times(100) ?: 0L
            2 -> fraction.toLongOrNull()?.times(10) ?: 0L
            3 -> fraction.toLongOrNull() ?: 0L
            else -> 0L
        }
        return minutes * 60_000L + seconds * 1_000L + millis
    }
}
