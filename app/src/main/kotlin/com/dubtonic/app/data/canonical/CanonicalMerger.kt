package com.dubtonic.app.data.canonical

import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.UnifiedTrack

/**
 * Builds the single [UnifiedTrack] projection for a canonical song.
 *
 * Precedence is fixed here so the rule lives in one place:
 * - user-editable, file-level tags (title, artist, album, year, genre) prefer the local file;
 * - artwork prefers the server cover-art id, because embedded art is often missing;
 * - tech details prefer the local file (the actual bits that will play), falling back to
 *   what the server reports.
 */
object CanonicalMerger {

    fun merge(
        canonicalId: String,
        local: SourceLink?,
        subsonic: SourceLink?,
        counters: CanonicalCounters = CanonicalCounters(),
        explicitLinkKey: String? = null,
        resolvedArtworkUri: String? = null,
    ): UnifiedTrack {
        require(local != null || subsonic != null) {
            "A canonical track needs at least one source link"
        }
        val sources = buildSet {
            local?.let { add(AudioSourceType.LOCAL) }
            subsonic?.let { add(AudioSourceType.SUBSONIC) }
        }
        val title = preferred(local?.title, subsonic?.title, "Unknown title")
        val artist = preferred(local?.artist, subsonic?.artist, "Unknown artist")
        val album = preferred(local?.album, subsonic?.album, "Unknown album")

        return UnifiedTrack(
            canonicalId = canonicalId,
            title = title,
            artist = artist,
            album = album,
            albumId = subsonic?.albumId
                ?: UnifiedTrack.localAlbumId(album, artist),
            artistId = subsonic?.artistId
                ?: UnifiedTrack.localArtistId(artist),
            durationMs = positive(local?.durationMs) ?: positive(subsonic?.durationMs) ?: 0L,
            trackNumber = subsonic?.trackNumber,
            discNumber = subsonic?.discNumber,
            year = local?.year ?: subsonic?.year,
            genre = optional(local?.genre, subsonic?.genre),
            sources = sources,
            localContentUri = local?.uri ?: subsonic?.uri,
            localFilePath = local?.filePath ?: subsonic?.filePath,
            localFormat = local?.format,
            subsonicSongId = subsonic?.sourceKey,
            subsonicBitrate = subsonic?.bitrateKbps,
            subsonicSuffix = subsonic?.suffix ?: subsonic?.format,
            artworkUri = resolvedArtworkUri ?: subsonic?.artworkUri ?: local?.artworkUri,
            // On-device files have no server cover, so their cached artwork file stands in.
            coverArtId = subsonic?.coverArtId ?: local?.artworkUri,
            format = local?.format ?: subsonic?.format,
            bitrateKbps = local?.bitrateKbps ?: subsonic?.bitrateKbps,
            sampleRateHz = local?.sampleRateHz ?: subsonic?.sampleRateHz,
            bitsPerSample = local?.bitsPerSample ?: subsonic?.bitsPerSample,
            channels = local?.channels ?: subsonic?.channels,
            sizeBytes = positive(local?.sizeBytes) ?: positive(subsonic?.sizeBytes),
            playCount = counters.playCount,
            lastPlayedEpochMs = counters.lastPlayedEpochMs,
            isFavorite = counters.isFavorite,
            explicitLinkKey = explicitLinkKey,
            addedAtMs = positive(local?.addedAtMs) ?: positive(subsonic?.addedAtMs) ?: 0L,
        )
    }

    /**
     * Merges a Subsonic entity with its canonical projection into the library [Track].
     * The entity stays the owner of server ids, album/artist navigation and download state;
     * canonical state supplies the shared identity, favorite and local availability.
     */
    fun merge(canonical: UnifiedTrack?, entity: Track): Track {
        if (canonical == null) {
            return entity.copy(
                canonicalId = entity.canonicalId ?: entity.id,
                audioSources = entity.audioSources.ifEmpty {
                    setOf(AudioSourceType.SUBSONIC)
                },
            )
        }
        return entity.copy(
            title = canonical.title,
            artist = canonical.artist,
            album = canonical.album,
            // Navigation ids stay with the server row: album/artist screens join on the
            // server ids, and the canonical display name rides along without breaking them.
            albumId = entity.albumId ?: canonical.albumId,
            artistId = entity.artistId ?: canonical.artistId,
            durationMs = canonical.durationMs.takeIf { it > 0L } ?: entity.durationMs,
            trackNumber = canonical.trackNumber ?: entity.trackNumber,
            discNumber = canonical.discNumber ?: entity.discNumber,
            year = canonical.year ?: entity.year,
            genre = canonical.genre ?: entity.genre,
            bitrateKbps = canonical.bitrateKbps ?: entity.bitrateKbps,
            sampleRateHz = canonical.sampleRateHz ?: entity.sampleRateHz,
            channels = canonical.channels ?: entity.channels,
            format = canonical.format ?: entity.format,
            sizeBytes = canonical.sizeBytes ?: entity.sizeBytes,
            coverArtId = canonical.coverArtId ?: entity.coverArtId,
            isFavorite = canonical.isFavorite || entity.isFavorite,
            isDownloaded = entity.isDownloaded ||
                canonical.sources.contains(AudioSourceType.LOCAL) ||
                canonical.localContentUri != null,
            localUri = canonical.localContentUri ?: entity.localUri,
            bitsPerSample = canonical.bitsPerSample ?: entity.bitsPerSample,
            canonicalId = canonical.canonicalId,
            audioSources = canonical.sources,
        )
    }

    private fun preferred(primary: String?, fallback: String?, emptyLabel: String): String {
        val first = primary?.clean()
        val second = fallback?.clean()
        return first ?: second ?: emptyLabel
    }

    private fun optional(primary: String?, fallback: String?): String? =
        primary?.clean() ?: fallback?.clean()

    private fun String.clean(): String? {
        val value = trim()
        if (value.isEmpty()) return null
        if (value.startsWith("Unknown ", ignoreCase = true)) return null
        return value
    }

    private fun positive(value: Long?): Long? = value?.takeIf { it > 0L }
}
