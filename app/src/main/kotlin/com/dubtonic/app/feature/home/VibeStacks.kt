package com.dubtonic.app.feature.home

import com.dubtonic.app.core.model.Track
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

fun buildVibeStacks(
    tracks: List<Track>,
    limit: Int = 6,
    minSize: Int = 3,
    seed: Long = 0L,
): List<VibeStack> {
    if (tracks.isEmpty() || limit <= 0) return emptyList()

    val groups = LinkedHashMap<Pair<Int, String>, MutableList<Track>>()
    // Seeded shuffle: every launch deals a different hand. Undated files never form a
    // stack, so the rail can no longer show an "Undated" title.
    tracks.distinctBy { it.canonicalId ?: it.id }.shuffled(Random(seed)).forEach { track ->
        val decade = decadeOf(track.year) ?: return@forEach
        val key = decade to normalizeGenre(track.primaryGenre)
        groups.getOrPut(key) { mutableListOf() } += track
    }

    return groups.entries
        .filter { it.value.size >= minSize.coerceAtLeast(1) }
        .shuffled(Random(seed xor 0x5DEECE66DL))
        .map { (key, members) ->
            val decadeLabel = eraLabel(key.first)
            val genre = if (key.second.isEmpty()) UNTITLED_GENRE else displayGenre(key.second)
            val ordered = members
            val duration = ordered.sumOf { it.durationMs }
            VibeStack(
                id = "${key.first}-${key.second.ifEmpty { "mixed" }}",
                title = "$decadeLabel · $genre",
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
