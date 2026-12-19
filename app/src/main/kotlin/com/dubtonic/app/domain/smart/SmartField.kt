package com.dubtonic.app.domain.smart

import com.dubtonic.app.data.smart.SmartRow
import java.util.Calendar
import kotlinx.serialization.Serializable

/**
 * Collects SQL bind arguments in the order their placeholders are written, so the compiler
 * never has to keep two lists in step by hand.
 */
class SqlBinder(val nowMs: Long) {
    val args: MutableList<Any> = mutableListOf()

    fun bind(value: Any): String {
        args += value
        return "?"
    }
}

/**
 * Every filterable field. [sql] works on the subquery alias `r` produced by
 * [com.dubtonic.app.data.smart.SmartMixCompiler] and yields either text or a number.
 * [read] mirrors it in Kotlin for the regex post-filter, so both paths must agree.
 *
 * NULL rules: a missing text value compares as an empty string. A missing number never
 * matches a comparison, so "Less Than 30" will not pick up tracks with no duration.
 */
@Serializable
enum class SmartField(
    val label: String,
    val kind: FieldKind,
    val alias: String,
    val sql: (SqlBinder) -> String,
    val read: (SmartRow, Long) -> Any?,
) {
    TITLE(
        label = "Title",
        kind = FieldKind.TEXT,
        alias = "title",
        sql = { normalizedText("r.title") },
        read = { row, _ -> row.title },
    ),
    ARTIST(
        label = "Artist",
        kind = FieldKind.TEXT,
        alias = "artist",
        sql = { normalizedText("r.artist") },
        read = { row, _ -> row.artist },
    ),
    ALBUM(
        label = "Album",
        kind = FieldKind.TEXT,
        alias = "album",
        sql = { normalizedText("r.album") },
        read = { row, _ -> row.album },
    ),
    GENRE(
        label = "Genre",
        kind = FieldKind.TEXT,
        alias = "genre",
        sql = { normalizedText("r.genre") },
        read = { row, _ -> row.genre },
    ),
    FORMAT(
        label = "Format",
        kind = FieldKind.TEXT,
        alias = "format",
        sql = { normalizedText("r.format") },
        read = { row, _ -> row.format },
    ),
    PATH(
        label = "File path",
        kind = FieldKind.TEXT,
        alias = "path",
        sql = { normalizedText("r.localUri") },
        read = { row, _ -> row.localUri },
    ),
    ORIGIN(
        label = "Origin",
        kind = FieldKind.TEXT,
        alias = "origin",
        sql = { "LOWER(r.origin)" },
        read = { row, _ -> row.origin.lowercase() },
    ),
    YEAR(
        label = "Release year",
        kind = FieldKind.NUMBER,
        alias = "year",
        sql = { "r.year" },
        read = { row, _ -> row.year },
    ),
    LEAP_YEAR(
        label = "Leap year (1 = yes)",
        kind = FieldKind.NUMBER,
        alias = "leap",
        sql = {
            "CASE WHEN (r.year % 4 = 0 AND r.year % 100 <> 0) OR r.year % 400 = 0 THEN 1 ELSE 0 END"
        },
        read = { row, _ -> row.year?.let { y -> if (isLeap(y)) 1 else 0 } },
    ),
    YEARS_SINCE_RELEASE(
        label = "Years since release",
        kind = FieldKind.NUMBER,
        alias = "age",
        sql = { b ->
            "(CAST(strftime('%Y', ${b.bind(b.nowMs / 1000)}, 'unixepoch') AS INTEGER) - r.year)"
        },
        read = { row, nowMs -> row.year?.let { yearOf(nowMs) - it } },
    ),
    DURATION_SECONDS(
        label = "Duration (seconds)",
        kind = FieldKind.NUMBER,
        alias = "seconds",
        sql = { "(r.durationMs / 1000.0)" },
        read = { row, _ -> row.durationMs / 1000.0 },
    ),
    TRACK_NUMBER(
        label = "Track number",
        kind = FieldKind.NUMBER,
        alias = "track",
        sql = { "r.trackNumber" },
        read = { row, _ -> row.trackNumber },
    ),
    IS_ALBUM_OPENER(
        label = "Album opener (track 1)",
        kind = FieldKind.NUMBER,
        alias = "opener",
        sql = { "CASE WHEN r.trackNumber = 1 THEN 1 ELSE 0 END" },
        read = { row, _ -> if (row.trackNumber == 1) 1 else 0 },
    ),
    IS_ALBUM_CLOSER(
        label = "Album closer (last track)",
        kind = FieldKind.NUMBER,
        alias = "closer",
        sql = {
            "CASE WHEN r.trackNumber IS NOT NULL AND r.trackNumber = r.albumMaxTrack THEN 1 ELSE 0 END"
        },
        read = { row, _ ->
            if (row.trackNumber != null && row.trackNumber == row.albumMaxTrack) 1 else 0
        },
    ),
    IS_MID_ALBUM(
        label = "Mid-album track (1 = yes)",
        kind = FieldKind.NUMBER,
        alias = "mid",
        sql = {
            "CASE WHEN r.trackNumber > 1 AND r.trackNumber < r.albumMaxTrack THEN 1 ELSE 0 END"
        },
        read = { row, _ ->
            val n = row.trackNumber
            val max = row.albumMaxTrack
            if (n != null && max != null && n > 1 && n < max) 1 else 0
        },
    ),
    ALBUM_TRACK_COUNT(
        label = "Tracks in album",
        kind = FieldKind.NUMBER,
        alias = "albumsize",
        sql = { "r.albumTrackCount" },
        read = { row, _ -> row.albumTrackCount },
    ),
    PLAY_COUNT(
        label = "Play count",
        kind = FieldKind.NUMBER,
        alias = "plays",
        sql = { "r.playCount" },
        read = { row, _ -> row.playCount },
    ),
    DAYS_SINCE_PLAYED(
        label = "Days since last played",
        kind = FieldKind.NUMBER,
        alias = "idle",
        sql = { b ->
            val now = b.bind(b.nowMs)
            "CASE WHEN r.lastPlayedAtMs IS NULL OR r.lastPlayedAtMs = 0 THEN NULL " +
                "ELSE ($now - r.lastPlayedAtMs) / 86400000 END"
        },
        read = { row, nowMs ->
            row.lastPlayedAtMs?.takeIf { it > 0 }?.let { (nowMs - it) / 86_400_000L }
        },
    ),
    PLAYLIST_COUNT(
        label = "Number of playlists",
        kind = FieldKind.NUMBER,
        alias = "inlists",
        sql = { "r.playlistCount" },
        read = { row, _ -> row.playlistCount },
    ),
    BITRATE_KBPS(
        label = "Bitrate (kbps)",
        kind = FieldKind.NUMBER,
        alias = "kbps",
        sql = { "r.bitrateKbps" },
        read = { row, _ -> row.bitrateKbps },
    ),
    SAMPLE_RATE_HZ(
        label = "Sample rate (Hz)",
        kind = FieldKind.NUMBER,
        alias = "hz",
        sql = { "r.sampleRateHz" },
        read = { row, _ -> row.sampleRateHz },
    ),
    BIT_DEPTH(
        label = "Bit depth",
        kind = FieldKind.NUMBER,
        alias = "bits",
        sql = { "r.bitsPerSample" },
        read = { row, _ -> row.bitsPerSample },
    ),
    IS_LOSSLESS(
        label = "Lossless (1 = yes)",
        kind = FieldKind.NUMBER,
        alias = "lossless",
        sql = {
            "CASE WHEN LOWER(r.format) IN ('flac','wav','wave','alac','aiff','aif','ape','wv') " +
                "THEN 1 ELSE 0 END"
        },
        read = { row, _ ->
            if (row.format?.lowercase() in LOSSLESS_FORMATS) 1 else 0
        },
    ),
    ;

    /** Shorthand key used by the token input, e.g. `artist:^A`. */
    val shorthand: String get() = alias

    companion object {
        val LOSSLESS_FORMATS = setOf("flac", "wav", "wave", "alac", "aiff", "aif", "ape", "wv")

        /** Shorthand keys are lower-case. Lookup is case-insensitive. */
        fun byShorthand(key: String): SmartField? =
            entries.firstOrNull { it.alias.equals(key, ignoreCase = true) || it.name.equals(key, true) }
    }
}

/**
 * Text normalisation shared by SQL and Kotlin: case-folds ASCII, strips apostrophes, dots
 * and commas, and turns dashes into spaces, so "Don't Stop" and "dont stop." compare equal.
 */
fun normalizeText(value: String): String =
    value.lowercase()
        .replace("'", "")
        .replace("\u2019", "")
        .replace(".", "")
        .replace(",", "")
        .replace("-", " ")

private fun normalizedText(column: String): String =
    "LOWER(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(COALESCE($column, ''), '''', ''), " +
        "'\u2019', ''), '.', ''), ',', ''), '-', ' '))"

private fun isLeap(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

private fun yearOf(nowMs: Long): Int =
    Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.YEAR)
