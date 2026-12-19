package com.dubtonic.app.feature.soundpulse

import android.net.Uri
import com.dubtonic.app.core.model.PlayEvent
import com.dubtonic.app.core.model.PlayStat
import com.dubtonic.app.core.model.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** The four windows SoundPulse can report over. */
enum class PulseRange(val label: String, val title: String) {
    WEEK("7D", "Last 7 days"),
    MONTH("30D", "Last 30 days"),
    YEAR("YTD", "Year to date"),
    ALL("ALL", "All-time history"),
}

/** A labelled bar in the decade, genre or format breakdown. */
data class PulseBar(
    val label: String,
    val value: Int,
    val percent: Int,
)

/** One line in a top-artists / top-tracks / top-albums list. */
data class PulseRank(
    val key: String,
    val title: String,
    val subtitle: String,
    val plays: Int,
    val artUri: Uri?,
    /** Song, artist or album id the row opens, when the library knows one. */
    val targetId: String? = null,
)

/** One spoke of the listening-profile radar. */
data class PulseMetric(val label: String, val value: Int)

/** A cover and two lines: the latest spin, an obsession or a forgotten favourite. */
data class PulseHighlight(
    val track: Track,
    val headline: String,
    val detail: String,
    val artUri: Uri?,
)

data class SoundPulseSnapshot(
    val range: PulseRange,
    val plays: Int,
    val minutes: Long,
    val trackCount: Int,
    val artistCount: Int,
    val albumCount: Int,
    val activeDays: Int,
    val currentStreak: Int,
    val bestStreak: Int,
    val discoveryPercent: Int,
    val repeatPercent: Int,
    val deltaPercent: Int?,
    val clock: List<Int>,
    val peakHour: Int?,
    val peakDay: String?,
    val topArtists: List<PulseRank>,
    val topTracks: List<PulseRank>,
    val topAlbums: List<PulseRank>,
    val decades: List<PulseBar>,
    val genres: List<PulseBar>,
    val formats: List<PulseBar>,
    val radar: List<PulseMetric>,
    val avgTrackAgeYears: Int?,
    val peakYear: Int?,
    val hiResPercent: Int,
    val losslessPercent: Int,
    val avgBitrateKbps: Int?,
    val latest: PulseHighlight?,
    val obsession: PulseHighlight?,
    val forgotten: PulseHighlight?,
    val librarySize: Int,
    val hasTimeline: Boolean,
)

private const val DAY_MS = 86_400_000L

/**
 * Builds the whole SoundPulse page from the library and the locally stored play timeline.
 * Pure so the maths can be tested without Android or Room.
 *
 * All-time plays come from the durable play_stats counters (which predate the timeline);
 * the shorter windows use the play_events timeline. When the timeline has no rows yet the
 * page still shows the library breakdown and the all-time baseline, and the UI explains
 * that the clock starts with the first new play.
 */
fun computeSoundPulse(
    tracks: List<Track>,
    events: List<PlayEvent>,
    stats: List<PlayStat>,
    range: PulseRange,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    artUri: (String?) -> Uri? = { null },
): SoundPulseSnapshot {
    val byId = tracks.associateBy { it.id }
    val statById = stats.associateBy { it.trackId }
    val sortedEvents = events.sortedBy { it.playedAtMs }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    val currentYear = today.year
    val start: Long
    val prevStart: Long
    val prevEnd: Long
    when (range) {
        PulseRange.WEEK -> {
            start = now - 7 * DAY_MS
            prevStart = now - 14 * DAY_MS
            prevEnd = start
        }
        PulseRange.MONTH -> {
            start = now - 30 * DAY_MS
            prevStart = now - 60 * DAY_MS
            prevEnd = start
        }
        PulseRange.YEAR -> {
            start = today.withDayOfYear(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val lastYear = today.minusYears(1)
            prevStart = lastYear.withDayOfYear(1).atStartOfDay(zone).toInstant().toEpochMilli()
            // The previous window closes exactly where the current one opens.
            prevEnd = start
        }
        PulseRange.ALL -> {
            start = Long.MIN_VALUE
            prevStart = Long.MIN_VALUE
            prevEnd = Long.MIN_VALUE
        }
    }

    val rangeEvents = when (range) {
        PulseRange.ALL -> sortedEvents
        else -> sortedEvents.filter { it.playedAtMs >= start && it.playedAtMs <= now }
    }
    val previousEvents = when (range) {
        PulseRange.ALL -> emptyList()
        else -> sortedEvents.filter { it.playedAtMs >= prevStart && it.playedAtMs < prevEnd }
    }

    // Play weights per track: durable counters for all-time, the timeline for the rest.
    val weights: Map<String, Int> = when (range) {
        PulseRange.ALL -> {
            val fromStats = stats
                .filter { byId.containsKey(it.trackId) && it.playCount > 0 }
                .associate { it.trackId to it.playCount }
            if (fromStats.isNotEmpty()) fromStats
            else rangeEvents.groupingBy { it.trackId }.eachCount()
        }
        else -> rangeEvents.groupingBy { it.trackId }.eachCount()
    }.filterKeys { byId.containsKey(it) }

    val playedTracks = weights.keys.mapNotNull { byId[it] }
    val plays = weights.values.sum()
    val minutes = playedTracks.sumOf { track ->
        val count = weights[track.id] ?: 0
        (count.toLong() * track.durationMs.coerceAtLeast(0L)) / 60_000L
    }
    val artistCount = playedTracks.map { it.artistKey() }.distinct().size
    val albumCount = playedTracks.map { it.albumKey() }.distinct().size

    // Discovery: on a window it is the share of tracks whose first logged start lands in
    // that window; all-time has no "before", so it reads the one-time spins in the durable
    // counters instead.
    val discovery = if (playedTracks.isEmpty()) {
        0
    } else if (range == PulseRange.ALL) {
        val oneTime = playedTracks.count { (statById[it.id]?.playCount ?: 0) <= 1 }
        (oneTime * 100) / playedTracks.size
    } else {
        val firstPlayed = sortedEvents.groupBy { it.trackId }
            .mapValues { (_, rows) -> rows.minOf { it.playedAtMs } }
        val newTracks = playedTracks.count { track ->
            val first = firstPlayed[track.id] ?: return@count false
            first >= start
        }
        (newTracks * 100) / playedTracks.size
    }
    val repeat = 100 - discovery

    val delta = if (range == PulseRange.ALL) {
        null
    } else {
        val currentPlays = rangeEvents.size
        val previousPlays = previousEvents.size
        when {
            previousPlays == 0 -> null
            else -> (((currentPlays - previousPlays) * 100) / previousPlays).coerceIn(-999, 999)
        }
    }

    val playDays = sortedEvents
        .map { Instant.ofEpochMilli(it.playedAtMs).atZone(zone).toLocalDate() }
        .distinct()
        .sorted()
    val (currentStreak, bestStreak) = streaks(playDays, today)

    val clock = MutableList(24) { 0 }
    rangeEvents.forEach { event ->
        val hour = Instant.ofEpochMilli(event.playedAtMs).atZone(zone).hour
        clock[hour] = clock[hour] + 1
    }
    val peakHour = clock.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.index
    val peakDay = rangeEvents
        .groupingBy { Instant.ofEpochMilli(it.playedAtMs).atZone(zone).dayOfWeek }
        .eachCount()
        .maxByOrNull { it.value }
        ?.takeIf { it.value > 0 }
        ?.key
        ?.let { day -> day.getDisplayName(TextStyle.FULL, Locale.getDefault()) + "s" }

    val activeDays = rangeEvents
        .map { Instant.ofEpochMilli(it.playedAtMs).atZone(zone).toLocalDate() }
        .distinct()
        .size

    val topTracks = weights.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(5)
        .mapNotNull { (id, count) ->
            val track = byId[id] ?: return@mapNotNull null
            PulseRank(
                key = track.id,
                title = track.title,
                subtitle = track.artist.ifBlank { "Unknown artist" },
                plays = count,
                artUri = artUri(track.coverArtId),
                targetId = track.id,
            )
        }

    val topArtists = weights.entries
        .mapNotNull { (id, count) -> byId[id]?.let { it to count } }
        .groupBy { it.first.artistKey() }
        .map { (key, rows) ->
            val art = rows.firstNotNullOfOrNull { artUri(it.first.coverArtId) }
            val name = rows.first().first.artist.ifBlank { "Unknown artist" }
            PulseRank(
                key = key,
                title = name,
                subtitle = "${rows.map { it.first.albumKey() }.distinct().size} albums",
                plays = rows.sumOf { it.second },
                artUri = art,
                targetId = rows.firstNotNullOfOrNull { it.first.artistId?.takeIf(String::isNotBlank) },
            )
        }
        .sortedWith(compareByDescending<PulseRank> { it.plays }.thenBy { it.title.lowercase() })
        .take(5)

    val topAlbums = weights.entries
        .mapNotNull { (id, count) -> byId[id]?.let { it to count } }
        .groupBy { it.first.albumKey() }
        .map { (key, rows) ->
            val album = rows.first().first
            PulseRank(
                key = key,
                title = album.album.ifBlank { album.title },
                subtitle = album.artist.ifBlank { "Unknown artist" },
                plays = rows.sumOf { it.second },
                artUri = rows.firstNotNullOfOrNull { artUri(it.first.coverArtId) },
                targetId = rows.firstNotNullOfOrNull { it.first.albumId?.takeIf(String::isNotBlank) },
            )
        }
        .sortedWith(compareByDescending<PulseRank> { it.plays }.thenBy { it.title.lowercase() })
        .take(4)

    // Audio DNA describes the collection itself, so it stays the same whichever range is
    // selected: one weight per track in the library.
    val dnaWeights = tracks.associate { it.id to 1 }
    val weightTotal = dnaWeights.size.coerceAtLeast(1)

    val decades = dnaWeights.entries
        .mapNotNull { (id, count) -> byId[id]?.year?.let { year -> (year / 10 * 10) to count } }
        .groupBy({ it.first }, { it.second })
        .map { (decade, counts) ->
            val value = counts.sum()
            PulseBar(
                label = "${decade}s",
                value = value,
                percent = (value * 100 / weightTotal).coerceIn(0, 100),
            )
        }
        .sortedBy { it.label }
        .takeLast(6)

    val genres = dnaWeights.entries
        .mapNotNull { (id, count) ->
            val genre = byId[id]?.genre?.trim()?.takeIf { it.isNotBlank() } ?: "Unknown"
            genre to count
        }
        .groupBy({ it.first }, { it.second })
        .map { (genre, counts) ->
            val value = counts.sum()
            PulseBar(
                label = genre,
                value = value,
                percent = (value * 100 / weightTotal).coerceIn(0, 100),
            )
        }
        .sortedByDescending { it.value }
        .take(5)

    val formats = dnaWeights.entries
        .mapNotNull { (id, count) ->
            val format = byId[id]?.format?.trim()?.takeIf { it.isNotBlank() }?.uppercase()
                ?: "UNKNOWN"
            format to count
        }
        .groupBy({ it.first }, { it.second })
        .map { (format, counts) ->
            val value = counts.sum()
            PulseBar(
                label = format,
                value = value,
                percent = (value * 100 / weightTotal).coerceIn(0, 100),
            )
        }
        .sortedByDescending { it.value }
        .take(4)

    val perDayMinutes = if (activeDays == 0) 0.0 else minutes.toDouble() / activeDays
    val variety = if (playedTracks.isEmpty()) 0 else (artistCount * 100) / playedTracks.size
    val depth = if (tracks.isEmpty() || playedTracks.isEmpty()) 0
    else (playedTracks.size * 100) / tracks.size
    val intensity = ((perDayMinutes / 240.0) * 100).roundToInt().coerceIn(0, 100)
    val radar = listOf(
        PulseMetric("VARIETY", variety.coerceIn(0, 100)),
        PulseMetric("DISCOVERY", discovery.coerceIn(0, 100)),
        PulseMetric("LOYALTY", repeat.coerceIn(0, 100)),
        PulseMetric("DEPTH", depth.coerceIn(0, 100)),
        PulseMetric("INTENSITY", intensity),
    )

    val datedTracks = tracks.filter { it.year != null }
    val avgTrackAge = datedTracks.takeIf { it.isNotEmpty() }?.let { rows ->
        rows.sumOf { (currentYear - it.year!!).coerceAtLeast(0) } / rows.size
    }
    val peakYear = datedTracks
        .groupingBy { it.year!! }
        .eachCount()
        .maxByOrNull { it.value }
        ?.takeIf { it.value > 0 }
        ?.key

    val hiRes = tracks.count { it.isHighBitDepth || (it.sampleRateHz ?: 0) > 48_000 }
    val lossless = tracks.count { track ->
        track.format?.lowercase(Locale.US) in LOSSLESS_FORMATS
    }
    val bitrates = tracks.mapNotNull { it.bitrateKbps }.filter { it > 0 }
    val hiResPercent = if (tracks.isEmpty()) 0 else (hiRes * 100) / tracks.size
    val losslessPercent = if (tracks.isEmpty()) 0 else (lossless * 100) / tracks.size
    val avgBitrate = bitrates.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

    val latestEvent = rangeEvents.lastOrNull()
    val latestTrack = latestEvent?.let { byId[it.trackId] }
    val latest = latestTrack?.let { track ->
        PulseHighlight(
            track = track,
            headline = relativeTime(now, latestEvent.playedAtMs, zone),
            detail = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
            artUri = artUri(track.coverArtId),
        )
    }

    val obsession = backToBackTrack(rangeEvents, byId)?.let { (track, run, count) ->
        PulseHighlight(
            track = track,
            headline = "$run in a row",
            detail = "$count plays in ${range.title.lowercase()}",
            artUri = artUri(track.coverArtId),
        )
    }

    val forgotten = stats
        .filter { it.playCount > 0 }
        .mapNotNull { stat -> byId[stat.trackId]?.let { it to stat } }
        .filter { (_, stat) -> stat.lastPlayedAtMs in 1 until (now - 90 * DAY_MS) }
        .maxByOrNull { (_, stat) -> stat.playCount }
        ?.let { (track, stat) ->
            PulseHighlight(
                track = track,
                headline = "${stat.playCount} all-time plays",
                detail = "last played ${relativeTime(now, stat.lastPlayedAtMs, zone).lowercase()}",
                artUri = artUri(track.coverArtId),
            )
        }

    return SoundPulseSnapshot(
        range = range,
        plays = plays,
        minutes = minutes,
        trackCount = playedTracks.size,
        artistCount = artistCount,
        albumCount = albumCount,
        activeDays = activeDays,
        currentStreak = currentStreak,
        bestStreak = bestStreak,
        discoveryPercent = discovery,
        repeatPercent = repeat,
        deltaPercent = delta,
        clock = clock,
        peakHour = peakHour,
        peakDay = peakDay,
        topArtists = topArtists,
        topTracks = topTracks,
        topAlbums = topAlbums,
        decades = decades,
        genres = genres,
        formats = formats,
        radar = radar,
        avgTrackAgeYears = avgTrackAge,
        peakYear = peakYear,
        hiResPercent = hiResPercent,
        losslessPercent = losslessPercent,
        avgBitrateKbps = avgBitrate,
        latest = latest,
        obsession = obsession,
        forgotten = forgotten,
        librarySize = tracks.size,
        hasTimeline = sortedEvents.isNotEmpty(),
    )
}

private val LOSSLESS_FORMATS = setOf("flac", "alac", "wav", "aiff", "aif", "dsf", "dff", "ape")

private fun Track.artistKey(): String =
    artist.trim().lowercase(Locale.US).ifBlank { "unknown artist" }

private fun Track.albumKey(): String =
    (album.trim().ifBlank { title }).lowercase(Locale.US) + "|" + artistKey()

private fun streaks(days: List<LocalDate>, today: LocalDate): Pair<Int, Int> {
    if (days.isEmpty()) return 0 to 0
    var best = 1
    var run = 1
    for (index in 1 until days.size) {
        run = if (days[index] == days[index - 1].plusDays(1)) run + 1 else 1
        best = max(best, run)
    }
    val set = days.toSet()
    var current = 0
    var cursor = when {
        set.contains(today) -> today
        set.contains(today.minusDays(1)) -> today.minusDays(1)
        else -> null
    }
    while (cursor != null && set.contains(cursor)) {
        current++
        cursor = cursor.minusDays(1)
    }
    return current to best
}

/** Longest run of the same track back to back, plus that track's play count. */
private fun backToBackTrack(
    events: List<PlayEvent>,
    byId: Map<String, Track>,
): Triple<Track, Int, Int>? {
    if (events.isEmpty()) return null
    var bestTrackId: String? = null
    var bestRun = 0
    var runTrackId: String? = null
    var run = 0
    events.forEach { event ->
        if (event.trackId == runTrackId) {
            run++
        } else {
            runTrackId = event.trackId
            run = 1
        }
        if (run > bestRun) {
            bestRun = run
            bestTrackId = event.trackId
        }
    }
    val track = bestTrackId?.let { byId[it] } ?: return null
    val total = events.count { it.trackId == track.id }
    return Triple(track, bestRun, total)
}

private fun relativeTime(now: Long, then: Long, zone: ZoneId): String {
    val delta = (now - then).coerceAtLeast(0L)
    val minutes = delta / 60_000L
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 1440 -> "${minutes / 60}h ago"
        minutes < 2880 -> "Yesterday"
        minutes < 43_200 -> "${minutes / 1440} days ago"
        else -> {
            val date = Instant.ofEpochMilli(then).atZone(zone).toLocalDate()
            "${date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${date.dayOfMonth}"
        }
    }
}

/** Hours with the most plays, used by the clock caption. */
fun hourLabel(hour: Int?): String = when {
    hour == null -> "No plays yet"
    hour == 0 -> "12 AM"
    hour < 12 -> "$hour AM"
    hour == 12 -> "12 PM"
    else -> "${hour - 12} PM"
}

/** Compact listening time for the hero: 11H 24M, 358H, or 1,974H. */
fun formatListeningTime(minutes: Long): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}H ${mins}M"
        hours > 0 -> "${hours}H"
        else -> "${mins}M"
    }
}

/** Days are useful once the total is more than a day; otherwise keep minutes. */
fun formatDays(minutes: Long): String {
    val days = minutes / 1440.0
    return if (days < 0.1) "<1 day" else String.format(Locale.US, "%.1f days", days)
}
