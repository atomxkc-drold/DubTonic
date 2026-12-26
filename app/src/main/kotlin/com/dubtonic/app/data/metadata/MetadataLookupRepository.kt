package com.dubtonic.app.data.metadata

import com.dubtonic.app.data.remote.ItunesApi
import com.dubtonic.app.data.remote.MusicBrainzApi
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One online metadata match the user can apply to a local file's tags. */
data class MetadataCandidate(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val track: String = "",
    val disc: String = "",
    val artworkUrl: String? = null,
)

/**
 * Online metadata lookup for the editor. Reuses the existing keyless iTunes Search API
 * first, then MusicBrainz release-groups as a fallback when iTunes returns nothing.
 */
@Singleton
class MetadataLookupRepository @Inject constructor(
    private val itunes: ItunesApi,
    private val musicBrainz: MusicBrainzApi,
) {
    private val musicBrainzGate = Mutex()
    private var lastMusicBrainzAt = 0L

    suspend fun search(query: String, limit: Int = 8): List<MetadataCandidate> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val fromItunes = runCatching { itunes.searchSongs(trimmed, limit = limit) }
            .getOrNull()
            ?.results
            .orEmpty()
            .mapNotNull { item ->
                val title = item.trackName?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MetadataCandidate(
                    title = title,
                    artist = item.artistName.orEmpty().trim(),
                    album = item.collectionName.orEmpty().trim(),
                    albumArtist = item.artistName.orEmpty().trim(),
                    year = item.releaseDate.orEmpty().take(4).takeIf { digits ->
                        digits.length == 4 && digits.all(Char::isDigit)
                    }.orEmpty(),
                    genre = item.primaryGenreName.orEmpty().trim(),
                    track = buildRange(item.trackNumber, item.trackCount),
                    disc = buildRange(item.discNumber, item.discCount),
                    artworkUrl = item.artworkUrl100
                        ?.replace("100x100bb", "600x600bb")
                        ?.replace("100x100", "600x600"),
                )
            }
            .distinctBy { listOf(it.title, it.artist, it.album).joinToString("|").lowercase() }
        if (fromItunes.isNotEmpty()) return fromItunes

        return runCatching {
            musicBrainzGate.withLock {
                val wait = 1_050L - (System.currentTimeMillis() - lastMusicBrainzAt)
                if (wait > 0) delay(wait)
                lastMusicBrainzAt = System.currentTimeMillis()
                musicBrainz.searchReleaseGroups(trimmed, limit = limit)
            }.releaseGroups.mapNotNull { group ->
                val title = group.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = group.artistCredit
                    .mapNotNull { it.name?.takeIf(String::isNotBlank) }
                    .joinToString(", ")
                MetadataCandidate(
                    title = title,
                    artist = artist,
                    album = title,
                    albumArtist = artist,
                    artworkUrl = "https://coverartarchive.org/release-group/${group.id}/front-500",
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun buildRange(number: Int?, total: Int?): String = when {
        number == null || number <= 0 -> ""
        total != null && total > 0 -> "$number/$total"
        else -> number.toString()
    }
}
