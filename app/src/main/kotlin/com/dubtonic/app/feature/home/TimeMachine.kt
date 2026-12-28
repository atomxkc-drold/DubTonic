package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.TimeMachineLens

/**
 * The Era Dial: the library folded into slices laid out as one ring.
 * Pure maths only, so the hit test and the layout can be unit tested.
 */
data class EraBucket(
    /** Stable identity of the slice; the ring, the art and the selection all key on this. */
    val id: String,
    /** 0 marks undated tracks. Non-year lenses use [NON_YEAR_KEY]. */
    val startYear: Int,
    val label: String,
    val count: Int,
    val share: Float,
    val startDegrees: Float,
    val sweepDegrees: Float,
) {
    val endDegrees: Float get() = startDegrees + sweepDegrees
    val isUndated: Boolean get() = startYear == UNDATED_ERA

    /** Quality lens slices get the badge artwork instead of a plain chip. */
    val isQualitySlice: Boolean get() = id.startsWith("quality:")
}

const val UNDATED_ERA: Int = 0

/** Buckets that are not years (genre, play tiers) carry this so they are never "undated". */
const val NON_YEAR_KEY: Int = -1

private const val MIN_YEAR = 1880
private const val MAX_YEAR = 2100

/** Play-count slices. The User Plays lens groups by the exact count, never a range. */
internal fun playKey(plays: Int): String = "plays:${plays.coerceAtLeast(0)}"

/** "Never", "1 play", "12 plays" — the exact number the slice stands for. */
internal fun playLabel(plays: Int): String = when {
    plays <= 0 -> "Never"
    plays == 1 -> "1 play"
    else -> "$plays plays"
}

/** Plays stored in a `plays:N` slice key; 0 for anything else. */
internal fun playsFromKey(key: String): Int =
    key.removePrefix("plays:").toIntOrNull()?.coerceAtLeast(0) ?: 0

fun decadeOf(year: Int?): Int? {
    val value = year ?: return null
    if (value < MIN_YEAR || value >= MAX_YEAR) return null
    return value / 10 * 10
}

fun eraLabel(decade: Int): String =
    if (decade == UNDATED_ERA) "Undated" else "${decade}s"

/**
 * Which slices the dial shows for [lens]. Undated tracks never form a slice here; the song-year
 * page reports their total on its own.
 */
fun eraBuckets(
    tracks: List<Track>,
    lens: TimeMachineLens = TimeMachineLens.SONG_YEAR,
    localPlays: Map<String, Int> = emptyMap(),
): List<EraBucket> {
    if (tracks.isEmpty()) return emptyList()

    val groups = LinkedHashMap<String, Int>()

    tracks.forEach { track ->
        // Undated tracks never form a slice: the song-year page reports their total
        // separately, and the other lenses always have something to group by.
        val key = groupKey(track, lens, localPlays) ?: return@forEach
        groups.merge(key, 1, Int::plus)
    }

    if (groups.isEmpty()) return emptyList()

    val total = groups.values.sum().toFloat()
    var cursor = 0f
    val ordered = groups.entries
        .sortedWith(compareBy<MutableMap.MutableEntry<String, Int>> { sortRank(it.key, lens) }
            .thenByDescending { it.value })

    return ordered.map { (key, count) ->
        val share = count / total
        val sweep = share * 360f
        val bucket = EraBucket(
            id = key,
            startYear = yearKeyOf(key, lens),
            label = labelOf(key, lens),
            count = count,
            share = share,
            startDegrees = cursor,
            sweepDegrees = sweep,
        )
        cursor += sweep
        bucket
    }
}

private fun groupKey(
    track: Track,
    lens: TimeMachineLens,
    localPlays: Map<String, Int>,
): String? = when (lens) {
    TimeMachineLens.SONG_YEAR -> decadeOf(track.year)?.let { "year:$it" }

    TimeMachineLens.GENRE -> firstGenre(track.primaryGenre)?.let { "genre:$it" }

    TimeMachineLens.USER_PLAYS -> playKey(localPlays[track.id] ?: 0)

    TimeMachineLens.QUALITY -> "quality:${qualityOf(track)}"
}

/**
 * The first genre in a tag like "Jazz, Fusion" or "Jazz; Fusion". Servers hand back
 * multi-genre strings, and grouping on the whole string fragments one genre into a slice
 * per combination — the dial should show "Jazz", not "Jazz, Fusion" beside "Jazz".
 */
internal fun firstGenre(raw: String?): String? =
    raw?.split(',', ';', '/')
        ?.asSequence()
        ?.map { it.trim() }
        ?.firstOrNull { it.isNotBlank() }

/** Lossless, Hi-Res or Lossy, from the file's own container and depth. */
fun qualityOf(track: Track): String {
    val format = track.format?.lowercase()
    val lossless = format in LOSSLESS_FORMATS
    if (!lossless) return "Lossy"
    val hiRes = (track.bitsPerSample ?: 0) >= 24 || (track.bitrateKbps ?: 0) > 2_500 ||
        (track.sampleRateHz ?: 0) > 48_000
    return if (hiRes) "Hi-Res" else "Lossless"
}

private val LOSSLESS_FORMATS = setOf(
    "flac", "alac", "wav", "wave", "aiff", "aif", "ape", "wv", "dsf", "dff", "dsd",
)

private fun yearKeyOf(key: String, lens: TimeMachineLens): Int = when (lens) {
    TimeMachineLens.SONG_YEAR -> key.removePrefix("year:").toIntOrNull() ?: UNDATED_ERA
    else -> NON_YEAR_KEY
}

private fun labelOf(key: String, lens: TimeMachineLens): String = when (lens) {
    TimeMachineLens.SONG_YEAR -> eraLabel(key.removePrefix("year:").toIntOrNull() ?: UNDATED_ERA)
    TimeMachineLens.GENRE -> key.removePrefix("genre:")
    TimeMachineLens.USER_PLAYS -> playLabel(playsFromKey(key))
    TimeMachineLens.QUALITY -> key.removePrefix("quality:")
}

private fun sortRank(key: String, lens: TimeMachineLens): Int = when (lens) {
    TimeMachineLens.SONG_YEAR -> key.removePrefix("year:").toIntOrNull() ?: Int.MAX_VALUE
    TimeMachineLens.QUALITY -> QUALITY_ORDER.indexOf(key.removePrefix("quality:"))
        .let { if (it < 0) Int.MAX_VALUE else it }
    TimeMachineLens.GENRE -> 0
    TimeMachineLens.USER_PLAYS ->
        playsFromKey(key).let { plays -> if (plays <= 0) Int.MAX_VALUE else -plays }
}

/** Local calendar year of an added-at timestamp, or null when it is unknown. */

/** Which slice sits under the given angle. Any input angle is wrapped into one turn. */
fun eraAtAngle(buckets: List<EraBucket>, degrees: Float): EraBucket? {
    if (buckets.isEmpty()) return null
    val normalized = ((degrees % 360f) + 360f) % 360f
    buckets.forEach { bucket ->
        if (normalized >= bucket.startDegrees && normalized < bucket.endDegrees) return bucket
    }
    // A full turn can end a hair under 360 because of float error.
    return buckets.lastOrNull()?.takeIf { normalized >= it.startDegrees }
}

fun tracksInEra(
    tracks: List<Track>,
    bucket: EraBucket,
    lens: TimeMachineLens = TimeMachineLens.SONG_YEAR,
    localPlays: Map<String, Int> = emptyMap(),
): List<Track> = tracks.filter { track ->
    if (bucket.isUndated) {
        groupKey(track, lens, localPlays) == null
    } else {
        groupKey(track, lens, localPlays) == bucket.id
    }
}

/** Short chip label for the lens selector. */
val TimeMachineLens.label: String
    get() = when (this) {
        TimeMachineLens.SONG_YEAR -> "Song year"
        TimeMachineLens.GENRE -> "Genre"
        TimeMachineLens.USER_PLAYS -> "User plays"
        TimeMachineLens.QUALITY -> "Quality"
    }

private val QUALITY_ORDER = listOf("Lossless", "Hi-Res", "Lossy")
