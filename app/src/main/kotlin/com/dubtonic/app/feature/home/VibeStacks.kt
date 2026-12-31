package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.RadioMixMode
import kotlin.random.Random

/**
 * Vibe Stacks folds the library into a small set of named mixes: a decade crossed
 * with a primary genre ("1990s · Trip hop"). They are derived, not curated, and the
 * shuffle is seeded by the session, so each launch deals different titles and covers
 * instead of the same six stacks.
 */
data class VibeStack(
    val id: String,
    val title: String,
    val subtitle: String,
    val accentIndex: Int,
    val coverArtIds: List<String>,
    val trackIds: List<String>,
    val totalDurationMs: Long,
)

private const val ACCENT_COUNT = 5
private const val MAX_COVERS = 3
private const val UNTITLED_GENRE = "Mixed"

fun displayGenre(genre: String?): String {
    val normalized = normalizeGenre(genre)
    if (normalized.isEmpty()) return UNTITLED_GENRE
    return normalized.split(' ', '-')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word -> word.replaceFirstChar { char -> char.uppercase() } }
}

/** Short labels for the Radio from your shelf dropdown. */
val RadioMixMode.label: String
    get() = when (this) {
        RadioMixMode.DECADE_GENRE -> "Vibe"
        RadioMixMode.QUALITY -> "Quality"
        RadioMixMode.MOST_PLAYED -> "Played"
        RadioMixMode.DATE -> "Date"
        RadioMixMode.GENRE -> "Genre"
        RadioMixMode.FORMAT -> "Format"
    }

private val RadioMixMode.idPrefix: String
    get() = when (this) {
        RadioMixMode.DECADE_GENRE -> "vibe"
        RadioMixMode.QUALITY -> "quality"
        RadioMixMode.MOST_PLAYED -> "played"
        RadioMixMode.DATE -> "date"
        RadioMixMode.GENRE -> "genre"
        RadioMixMode.FORMAT -> "format"
    }

/** Reads the mix mode back out of a stack id so the detail page rebuilds the same deck. */
fun radioMixModeFromId(id: String): RadioMixMode =
    RadioMixMode.entries.firstOrNull { id.startsWith("${it.idPrefix}:") }
        ?: RadioMixMode.DECADE_GENRE

private data class MixGroup(val key: String, val title: String)

/**
 * Groups one track for [mode]. Null means the track has no place in that mode's mixes
 * (for example an undated track in the decade + genre deck).
 */
private fun mixGroup(track: Track, mode: RadioMixMode, localPlays: Map<String, Int>): MixGroup? =
    when (mode) {
        RadioMixMode.DECADE_GENRE -> {
            val decade = decadeOf(track.year) ?: return null
            val genre = normalizeGenre(track.primaryGenre)
            MixGroup(
                key = "${decade}-${genre.ifEmpty { "mixed" }}",
                title = "${eraLabel(decade)} · ${if (genre.isEmpty()) UNTITLED_GENRE else displayGenre(genre)}",
            )
        }
        RadioMixMode.QUALITY -> {
            val quality = qualityOf(track)
            MixGroup(key = quality.lowercase(), title = quality)
        }
        RadioMixMode.MOST_PLAYED -> {
            val plays = maxOf(localPlays[track.id] ?: 0, track.serverPlayCount)
            when {
                plays >= 5 -> MixGroup("heavy", "Heavy rotation")
                plays >= 2 -> MixGroup("warm", "In rotation")
                plays == 1 -> MixGroup("once", "Tried once")
                else -> MixGroup("never", "Never played")
            }
        }
        RadioMixMode.DATE -> {
            val decade = decadeOf(track.year)
            if (decade != null) {
                MixGroup("y$decade", eraLabel(decade))
            } else {
                MixGroup("undated", "Undated")
            }
        }
        RadioMixMode.GENRE -> {
            val genre = normalizeGenre(track.primaryGenre)
            MixGroup(
                key = genre.ifEmpty { "mixed" },
                title = if (genre.isEmpty()) UNTITLED_GENRE else displayGenre(genre),
            )
        }
        RadioMixMode.FORMAT -> {
            val format = track.format?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            when {
                format != null -> MixGroup(format.lowercase(), format)
                track.id.startsWith("yt:") -> MixGroup("ytmusic", "YT Music")
                else -> MixGroup("unknown", "Unknown")
            }
        }
    }

fun buildVibeStacks(
    tracks: List<Track>,
    mode: RadioMixMode = RadioMixMode.DECADE_GENRE,
    limit: Int = 6,
    minSize: Int = 3,
    seed: Long = 0L,
    localPlays: Map<String, Int> = emptyMap(),
): List<VibeStack> {
    if (tracks.isEmpty() || limit <= 0) return emptyList()

    val labels = HashMap<String, String>()
    val groups = LinkedHashMap<String, MutableList<Track>>()
    // Seeded shuffle: every launch deals a different hand. Undated files never form a
    // stack in the original deck, so the rail can no longer show an "Undated" title there.
    tracks.distinctBy { it.canonicalId ?: it.id }.shuffled(Random(seed)).forEach { track ->
        val group = mixGroup(track, mode, localPlays) ?: return@forEach
        groups.getOrPut(group.key) { mutableListOf() } += track
        if (group.key !in labels) labels[group.key] = group.title
    }

    // The original deck keeps its minimum size so tiny unplayed corners stay out. The other
    // lenses are already coarse (Quality has three shelves), so even a small shelf shows.
    val effectiveMinSize = if (mode == RadioMixMode.DECADE_GENRE) minSize.coerceAtLeast(1) else 1
    val prefix = "${mode.idPrefix}:"

    return groups.entries
        .filter { it.value.size >= effectiveMinSize }
        .shuffled(Random(seed xor 0x5DEECE66DL))
        .map { (key, members) ->
            val title = labels.getValue(key)
            val ordered = members
            val duration = ordered.sumOf { it.durationMs }
            VibeStack(
                id = "$prefix$key",
                title = title,
                subtitle = "${ordered.size} ${if (ordered.size == 1) "track" else "tracks"}" +
                    " · ${formatListenTime(duration)}",
                accentIndex = 0,
                coverArtIds = ordered.mapNotNull { it.coverArtId }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .take(MAX_COVERS),
                trackIds = ordered.map { it.id },
                totalDurationMs = duration,
            )
        }
        .take(limit)
        .mapIndexed { index, stack -> stack.copy(accentIndex = index % ACCENT_COUNT) }
}
