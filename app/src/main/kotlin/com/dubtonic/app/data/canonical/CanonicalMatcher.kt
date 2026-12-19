package com.dubtonic.app.data.canonical

import com.dubtonic.app.core.model.AudioSourceType
import kotlin.math.abs

/**
 * Groups local files and Subsonic rows into canonical songs.
 *
 * Pure and deterministic: the repository can run it on every scan/sync, and tests can pin
 * its behaviour without a database. Existing assignments are passed in so a source keeps
 * its canonical id across re-indexes; only genuinely new songs get a fresh id.
 */
object CanonicalMatcher {

    data class MatchSource(
        val sourceType: AudioSourceType,
        val sourceKey: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val year: Int? = null,
        val existingCanonicalId: String? = null,
        val explicitLinkKey: String? = null,
    ) {
        val ref: SourceRef get() = SourceRef(sourceType, sourceKey)
        val normalizedArtist: String get() = CanonicalKeys.normalize(artist)
        val normalizedTitle: String get() = CanonicalKeys.normalize(title)
        val normalizedAlbum: String get() = CanonicalKeys.normalize(album)
    }

    private class Group(
        val canonicalId: String,
        val members: MutableList<MatchSource>,
    ) {
        val anchor: MatchSource get() = members.first()

        fun hasSource(source: AudioSourceType): Boolean =
            members.any { it.sourceType == source }
    }

    /**
     * Returns every input source mapped to a canonical id. Sources with the same explicit
     * link key always share one id; otherwise a source joins a compatible group that does
     * not already hold that source type, preferring its previous assignment.
     */
    fun assign(sources: List<MatchSource>): Map<SourceRef, String> {
        val result = LinkedHashMap<SourceRef, String>()
        val groupsById = HashMap<String, MutableList<Group>>()
        val groupsByKey = HashMap<String, MutableList<Group>>()
        val usedIds = HashSet<String>()

        fun register(group: Group) {
            groupsById.getOrPut(group.canonicalId) { mutableListOf() } += group
            groupsByKey.getOrPut(matchKey(group.anchor)) { mutableListOf() } += group
        }

        sources.filter { !it.explicitLinkKey.isNullOrBlank() }
            .groupBy { CanonicalKeys.normalizeLinkKey(it.explicitLinkKey) }
            .toSortedMap()
            .forEach { (key, members) ->
                val preferredId = members.firstNotNullOfOrNull { it.existingCanonicalId }
                    ?: CanonicalKeys.linkedIdFor(key)
                members.sortedWith(sourceOrder).forEach { source ->
                    val existing = groupsById[preferredId]
                        ?.firstOrNull { !it.hasSource(source.sourceType) }
                    val group = if (existing != null) {
                        existing.members.add(source)
                        existing
                    } else {
                        Group(uniqueId(preferredId, source, usedIds), mutableListOf(source))
                            .also(::register)
                    }
                    result[source.ref] = group.canonicalId
                }
            }

        sources.filter { it.explicitLinkKey.isNullOrBlank() }
            .sortedWith(sourceOrder)
            .forEach { source ->
                // Only songs with the same normalized artist and title can match, so the
                // bucket keeps this linear instead of scanning the whole library.
                val candidates = groupsByKey[matchKey(source)].orEmpty().filter { group ->
                    !group.hasSource(source.sourceType) && compatible(group.anchor, source)
                }
                val chosen = candidates
                    .filter { it.canonicalId == source.existingCanonicalId }
                    .minByOrNull { matchScore(it.anchor, source) }
                    ?: candidates.minByOrNull { matchScore(it.anchor, source) }

                if (chosen != null) {
                    chosen.members += source
                    result[source.ref] = chosen.canonicalId
                } else {
                    val base = source.existingCanonicalId ?: CanonicalKeys.canonicalIdFor(
                        artist = source.artist,
                        title = source.title,
                        durationMs = source.durationMs,
                    )
                    val canonicalId = uniqueId(base, source, usedIds)
                    register(Group(canonicalId, mutableListOf(source)))
                    result[source.ref] = canonicalId
                }
            }

        return result
    }

    private fun matchKey(source: MatchSource): String =
        source.normalizedArtist + "\u0000" + source.normalizedTitle

    /**
     * Same normalized artist and title, duration inside the tolerance. When either side has
     * no duration the album must match instead, so a failed metadata read cannot merge two
     * unrelated songs that happen to share a name.
     */
    fun compatible(first: MatchSource, second: MatchSource): Boolean {
        if (first.normalizedArtist != second.normalizedArtist) return false
        if (first.normalizedTitle != second.normalizedTitle) return false
        return if (first.durationMs > 0L && second.durationMs > 0L) {
            CanonicalKeys.durationsCompatible(first.durationMs, second.durationMs)
        } else {
            first.normalizedAlbum.isNotBlank() &&
                first.normalizedAlbum == second.normalizedAlbum
        }
    }

    /** Lower is a better match: duration first, then album and year agreement. */
    fun matchScore(first: MatchSource, second: MatchSource): Long {
        val duration = if (first.durationMs > 0L && second.durationMs > 0L) {
            abs(first.durationMs - second.durationMs)
        } else {
            CanonicalKeys.DURATION_TOLERANCE_MS
        }
        val albumPenalty = if (
            first.normalizedAlbum.isNotBlank() &&
            second.normalizedAlbum.isNotBlank() &&
            first.normalizedAlbum != second.normalizedAlbum
        ) {
            3_000L
        } else {
            0L
        }
        val yearPenalty = if (
            first.year != null && second.year != null && first.year != second.year
        ) {
            500L
        } else {
            0L
        }
        return duration + albumPenalty + yearPenalty
    }

    private fun uniqueId(base: String, source: MatchSource, usedIds: MutableSet<String>): String {
        if (usedIds.add(base)) return base
        val suffixed = "$base-${CanonicalKeys.hash(source.sourceKey).take(6)}"
        if (usedIds.add(suffixed)) return suffixed
        var index = 2
        while (!usedIds.add("$suffixed-$index")) index++
        return "$suffixed-$index"
    }

    private val sourceOrder: Comparator<MatchSource> =
        compareBy<MatchSource> { it.sourceType.ordinal }.thenBy { it.sourceKey }
}
