package com.dubtonic.app.data.canonical

import androidx.room.withTransaction
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.UnifiedTrack
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.data.local.MusicDatabase
import com.dubtonic.app.data.local.toModel
import com.dubtonic.app.data.local.dao.CanonicalDao
import com.dubtonic.app.data.local.dao.PlayStatsDao
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.CanonicalTrackEntity
import com.dubtonic.app.data.local.entity.TrackSourceLinkEntity
import com.dubtonic.app.data.remote.SubsonicUrls
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * In-memory view of the canonical identity layer, backed by Room.
 *
 * The links are rebuilt on a library sync or a folder scan and persisted immediately, so
 * cold starts and MediaItemResolver lookups only read a map instead of re-matching every
 * song. Scan/sync work is serialized; readers always see the last complete snapshot.
 */
data class CanonicalIndex(
    val tracks: Map<String, UnifiedTrack> = emptyMap(),
    val rawToCanonical: Map<String, String> = emptyMap(),
    val canonicalToSubsonic: Map<String, String> = emptyMap(),
    val canonicalToLocal: Map<String, String> = emptyMap(),
) {
    fun canonicalOf(id: String): String? =
        rawToCanonical[id] ?: id.takeIf { tracks.containsKey(it) }

    fun unifiedFor(id: String): UnifiedTrack? = canonicalOf(id)?.let(tracks::get)

    fun subsonicIdOf(canonicalId: String): String? = canonicalToSubsonic[canonicalId]

    /** On-device source key (its content URI) linked to a canonical id, if any. */
    fun localSourceKeyOf(canonicalId: String): String? = canonicalToLocal[canonicalId]
}

@Singleton
class CanonicalLibrary @Inject constructor(
    private val database: MusicDatabase,
    private val canonicalDao: CanonicalDao,
    private val trackDao: TrackDao,
    private val playStatsDao: PlayStatsDao,
    private val urls: SubsonicUrls,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadGate = Mutex()
    private val indexGate = Mutex()

    private val _index = MutableStateFlow(CanonicalIndex())
    val index: StateFlow<CanonicalIndex> = _index.asStateFlow()

    @Volatile
    private var loaded = false

    init {
        scope.launch { runCatching { ensureLoaded() } }
    }

    suspend fun ensureLoaded() {
        if (loaded) return
        loadGate.withLock {
            if (!loaded) {
                rebuildSnapshot()
                loaded = true
            }
        }
    }

    fun unifiedFor(id: String): UnifiedTrack? = _index.value.unifiedFor(id)

    fun canonicalOf(id: String): String? = _index.value.canonicalOf(id)

    /**
     * Rebuilds every LOCAL link from the current folder scan and re-matches both sources.
     * Returns local URI to canonical id so the scanner can stamp its in-memory rows.
     */
    suspend fun indexLocal(tracks: List<LocalTrack>): Map<String, String> {
        ensureLoaded()
        val links = tracks.map { it.toSourceLink() }
        val assigned = reindex(localLinks = links, subsonicLinks = null)
        return assigned.filter { it.link.sourceType == AudioSourceType.LOCAL }
            .associate { it.link.sourceKey to it.canonicalId }
    }

    /**
     * Rebuilds every SUBSONIC link from the synced track table. Call after a successful
     * sync (never on a failed one, so an offline start does not erase the server half).
     */
    suspend fun indexSubsonic(): Map<String, String> {
        ensureLoaded()
        val tracks = trackDao.all().map { it.toModelForIndex() }
        val links = tracks.map { it.toSourceLink() }
        val assigned = reindex(localLinks = null, subsonicLinks = links)
        return assigned.filter { it.link.sourceType == AudioSourceType.SUBSONIC }
            .associate { it.link.sourceKey to it.canonicalId }
    }

    suspend fun setFavorite(canonicalId: String, favorite: Boolean) {
        canonicalDao.setFavorite(canonicalId, favorite)
        _index.update { snapshot ->
            val track = snapshot.tracks[canonicalId] ?: return@update snapshot
            snapshot.copy(tracks = snapshot.tracks + (canonicalId to track.copy(isFavorite = favorite)))
        }
    }

    suspend fun recordPlay(canonicalId: String, nowMs: Long = System.currentTimeMillis()) {
        if (canonicalDao.bumpPlay(canonicalId, nowMs) == 0) return
        _index.update { snapshot ->
            val track = snapshot.tracks[canonicalId] ?: return@update snapshot
            snapshot.copy(
                tracks = snapshot.tracks + (
                    canonicalId to track.copy(
                        playCount = track.playCount + 1,
                        lastPlayedEpochMs = nowMs,
                    )
                    )
            )
        }
    }

    suspend fun markScrobbled(canonicalId: String, nowMs: Long = System.currentTimeMillis()) {
        canonicalDao.markScrobbled(canonicalId, nowMs)
    }

    /**
     * Forces two already-indexed sources together. The explicit key is persisted on the
     * canonical row and re-applied on every later index, so a false positive can be fixed
     * once instead of after each sync.
     */
    suspend fun linkSources(
        localSourceKey: String,
        subsonicSourceKey: String,
        linkKey: String = "manual:${CanonicalKeys.hash("$localSourceKey|$subsonicSourceKey")}",
    ): Boolean {
        ensureLoaded()
        return indexGate.withLock {
            val local = canonicalDao.linkForSource(localSourceKey)
                ?.takeIf { it.sourceType == AudioSourceType.LOCAL.name }
                ?: return@withLock false
            val subsonic = canonicalDao.linkForSource(subsonicSourceKey)
                ?.takeIf { it.sourceType == AudioSourceType.SUBSONIC.name }
                ?: return@withLock false

            val target = preferredTarget(local.canonicalId, subsonic.canonicalId)
            database.withTransaction {
                canonicalDao.deleteLink(local.canonicalId, AudioSourceType.LOCAL.name)
                canonicalDao.deleteLink(subsonic.canonicalId, AudioSourceType.SUBSONIC.name)
                // The target may already own a link of either type; REPLACE would also work,
                // but deleting first keeps the intent explicit.
                canonicalDao.deleteLink(target, AudioSourceType.LOCAL.name)
                canonicalDao.deleteLink(target, AudioSourceType.SUBSONIC.name)
                canonicalDao.insertLinks(
                    listOf(
                        local.copy(canonicalId = target),
                        subsonic.copy(canonicalId = target),
                    )
                )
                canonicalDao.setExplicitLinkKey(target, linkKey)
                canonicalDao.deleteOrphanTracks()
            }
            rebuildSnapshot()
            true
        }
    }

    suspend fun setExplicitLinkKey(canonicalId: String, linkKey: String?) {
        canonicalDao.setExplicitLinkKey(canonicalId, linkKey)
        rebuildSnapshot()
    }

    private suspend fun preferredTarget(first: String, second: String): String {
        if (first == second) return first
        val rows = canonicalDao.all().associateBy { it.canonicalId }
        val firstCount = rows[first]?.playCount ?: 0
        val secondCount = rows[second]?.playCount ?: 0
        return if (firstCount >= secondCount) first else second
    }

    private suspend fun reindex(
        localLinks: List<SourceLink>?,
        subsonicLinks: List<SourceLink>?,
    ): List<AssignedSource> = indexGate.withLock {
        val existingRows = canonicalDao.all().associateBy { it.canonicalId }
        val existingLinks = canonicalDao.allLinks()
        val newLocal = localLinks
            ?: existingLinks.filter { it.sourceType == AudioSourceType.LOCAL.name }
                .map { it.toSourceLink() }
        val newSubsonic = subsonicLinks
            ?: existingLinks.filter { it.sourceType == AudioSourceType.SUBSONIC.name }
                .map { it.toSourceLink() }

        val previousCanonical = existingLinks.associate { it.sourceKey to it.canonicalId }
        val explicitKeys = existingRows.mapValues { it.value.explicitLinkKey }
        val matchSources = (newLocal + newSubsonic).map { link ->
            val previous = previousCanonical[link.sourceKey]
            CanonicalMatcher.MatchSource(
                sourceType = link.sourceType,
                sourceKey = link.sourceKey,
                title = link.title,
                artist = link.artist,
                album = link.album,
                durationMs = link.durationMs,
                year = link.year,
                existingCanonicalId = previous,
                explicitLinkKey = previous?.let(explicitKeys::get),
            )
        }

        val assigned = CanonicalMatcher.assign(matchSources).entries.map { (ref, canonicalId) ->
            val link = (newLocal + newSubsonic).first {
                it.sourceType == ref.sourceType && it.sourceKey == ref.sourceKey
            }
            AssignedSource(canonicalId, link)
        }

        val now = System.currentTimeMillis()
        val grouped = assigned.groupBy { it.canonicalId }
        val subsonicIds = assigned
            .filter { it.link.sourceType == AudioSourceType.SUBSONIC }
            .map { it.link.sourceKey }
        val entities = if (subsonicIds.isEmpty()) emptyMap() else
            trackDao.byIds(subsonicIds).associateBy { it.id }
        val stats = if (subsonicIds.isEmpty()) emptyMap() else
            playStatsDao.byIds(subsonicIds).associateBy { it.trackId }

        val rows = grouped.map { (canonicalId, sources) ->
            val local = sources.firstOrNull { it.link.sourceType == AudioSourceType.LOCAL }?.link
            val subsonic = sources.firstOrNull { it.link.sourceType == AudioSourceType.SUBSONIC }?.link
            val previous = existingRows[canonicalId]
            // A merged group can absorb rows that used to stand alone (for example a local
            // file that just matched a server song), so keep the best counter from every
            // member instead of only the target row.
            val previousRows = sources.mapNotNull { existingRows[it.canonicalId] }
            val seededPlayCount = subsonic?.let { stats[it.sourceKey]?.playCount ?: 0 } ?: 0
            val seededLastPlayed = subsonic?.let { stats[it.sourceKey]?.lastPlayedAtMs ?: 0L } ?: 0L
            val seededFavorite = subsonic?.let { entities[it.sourceKey]?.isFavorite == true } ?: false
            val counters = CanonicalCounters(
                playCount = maxOf(previousRows.maxOfOrNull { it.playCount } ?: 0, seededPlayCount),
                lastPlayedEpochMs = maxOf(
                    previousRows.maxOfOrNull { it.lastPlayedEpochMs } ?: 0L,
                    seededLastPlayed,
                ),
                isFavorite = previousRows.any { it.isFavorite } || seededFavorite,
                lastScrobbledAtMs = previousRows.maxOfOrNull { it.lastScrobbledAtMs } ?: 0L,
            )
            val artwork = subsonic?.coverArtId?.let(::coverArtUri)
                ?: previous?.artworkUri
                ?: local?.artworkUri
            val track = CanonicalMerger.merge(
                canonicalId = canonicalId,
                local = local,
                subsonic = subsonic,
                counters = counters,
                explicitLinkKey = previous?.explicitLinkKey,
                resolvedArtworkUri = artwork,
            )
            track.toEntity(now, lastScrobbledAtMs = previousRows.maxOfOrNull { it.lastScrobbledAtMs } ?: 0L)
        }

        val linkRows = assigned.map { it.link.toEntity(it.canonicalId, now) }
        database.withTransaction {
            canonicalDao.deleteAllLinks()
            canonicalDao.insertLinks(linkRows)
            canonicalDao.upsertAll(rows)
            canonicalDao.deleteOrphanTracks()
        }
        rebuildSnapshot()
        assigned
    }

    private suspend fun rebuildSnapshot() {
        val rows = canonicalDao.all()
        val links = canonicalDao.allLinks()
        val linksByCanonical = links.groupBy { it.canonicalId }
        val tracks = LinkedHashMap<String, UnifiedTrack>()
        rows.forEach { row ->
            val sources = linksByCanonical[row.canonicalId].orEmpty()
            val local = sources.firstOrNull { it.sourceType == AudioSourceType.LOCAL.name }
                ?.toSourceLink()
            val subsonic = sources.firstOrNull { it.sourceType == AudioSourceType.SUBSONIC.name }
                ?.toSourceLink()
            if (local == null && subsonic == null) return@forEach
            val artwork = subsonic?.coverArtId?.let(::coverArtUri)
                ?: row.artworkUri
                ?: local?.artworkUri
                ?: subsonic?.artworkUri
            tracks[row.canonicalId] = CanonicalMerger.merge(
                canonicalId = row.canonicalId,
                local = local,
                subsonic = subsonic,
                counters = CanonicalCounters(
                    playCount = row.playCount,
                    lastPlayedEpochMs = row.lastPlayedEpochMs,
                    isFavorite = row.isFavorite,
                    lastScrobbledAtMs = row.lastScrobbledAtMs,
                ),
                explicitLinkKey = row.explicitLinkKey,
                resolvedArtworkUri = artwork,
            )
        }

        _index.value = CanonicalIndex(
            tracks = tracks,
            rawToCanonical = links.associate { it.sourceKey to it.canonicalId },
            canonicalToSubsonic = links
                .filter { it.sourceType == AudioSourceType.SUBSONIC.name }
                .associate { it.canonicalId to it.sourceKey },
            canonicalToLocal = links
                .filter { it.sourceType == AudioSourceType.LOCAL.name }
                .associate { it.canonicalId to it.sourceKey },
        )
    }

    private fun coverArtUri(coverArtId: String): String? =
        runCatching { urls.coverArtUrl(coverArtId, size = 512) }.getOrNull()

    private fun LocalTrack.toSourceLink(): SourceLink = SourceLink(
        sourceType = AudioSourceType.LOCAL,
        sourceKey = uri,
        uri = uri,
        filePath = null,
        format = codec,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        bitsPerSample = bitsPerSample,
        channels = null,
        suffix = codec.lowercase(),
        sizeBytes = sizeBytes,
        coverArtId = null,
        artworkUri = artworkUri,
        albumId = UnifiedTrack.localAlbumId(album, artist),
        artistId = UnifiedTrack.localArtistId(artist),
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        year = year,
        genre = genre,
        addedAtMs = 0L,
    )

    private fun com.dubtonic.app.data.local.entity.TrackEntity.toModelForIndex(): Track =
        toModel()

    private fun Track.toSourceLink(): SourceLink = SourceLink(
        sourceType = AudioSourceType.SUBSONIC,
        sourceKey = id,
        uri = localUri,
        filePath = filePathOf(localUri),
        format = format,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        bitsPerSample = bitsPerSample,
        channels = channels,
        suffix = format,
        sizeBytes = sizeBytes,
        coverArtId = coverArtId,
        artworkUri = null,
        albumId = albumId,
        artistId = artistId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        year = year,
        genre = genre,
        trackNumber = trackNumber,
        discNumber = discNumber,
        addedAtMs = addedAtMs,
    )

    private fun TrackSourceLinkEntity.toSourceLink(): SourceLink = SourceLink(
        sourceType = runCatching { AudioSourceType.valueOf(this.sourceType) }
            .getOrDefault(AudioSourceType.SUBSONIC),
        sourceKey = sourceKey,
        uri = uri,
        filePath = filePath,
        format = format,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        bitsPerSample = bitsPerSample,
        channels = channels,
        suffix = suffix,
        sizeBytes = sizeBytes,
        coverArtId = coverArtId,
        artworkUri = artworkUri,
        albumId = albumId,
        artistId = artistId,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        year = year,
        genre = genre,
        trackNumber = trackNumber,
        discNumber = discNumber,
        addedAtMs = addedAtMs,
    )

    private fun SourceLink.toEntity(canonicalId: String, nowMs: Long): TrackSourceLinkEntity =
        TrackSourceLinkEntity(
            canonicalId = canonicalId,
            sourceType = sourceType.name,
            sourceKey = sourceKey,
            uri = uri,
            filePath = filePath,
            format = format,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitsPerSample = bitsPerSample,
            channels = channels,
            suffix = suffix,
            sizeBytes = sizeBytes,
            coverArtId = coverArtId,
            artworkUri = artworkUri,
            albumId = albumId,
            artistId = artistId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            year = year,
            genre = genre,
            trackNumber = trackNumber,
            discNumber = discNumber,
            addedAtMs = addedAtMs,
            linkedAtMs = nowMs,
        )

    private fun UnifiedTrack.toEntity(
        nowMs: Long,
        lastScrobbledAtMs: Long = 0L,
    ): CanonicalTrackEntity =
        CanonicalTrackEntity(
            canonicalId = canonicalId,
            explicitLinkKey = explicitLinkKey,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            year = year,
            genre = genre,
            coverArtId = coverArtId,
            artworkUri = artworkUri,
            playCount = playCount,
            lastPlayedEpochMs = lastPlayedEpochMs,
            isFavorite = isFavorite,
            lastScrobbledAtMs = lastScrobbledAtMs,
            updatedAtMs = nowMs,
        )

    private fun filePathOf(uri: String?): String? {
        if (uri.isNullOrBlank()) return null
        return when {
            uri.startsWith("file://") -> runCatching { File(java.net.URI(uri)).path }.getOrNull()
            uri.startsWith("/") -> uri
            else -> null
        }
    }
}
