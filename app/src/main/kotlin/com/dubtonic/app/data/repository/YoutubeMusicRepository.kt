package com.dubtonic.app.data.repository

import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.preserveLocalTrackState
import com.dubtonic.app.data.local.toEntity
import com.dubtonic.app.data.local.toModel
import com.dubtonic.app.data.remote.youtube.YoutubeInnerTube
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
import com.dubtonic.app.data.remote.youtube.YoutubeCookiesStore
import com.dubtonic.app.data.remote.youtube.YoutubeAudioStream
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * YouTube Music as a first-class catalogue.
 *
 * Rows are written into the same `tracks` table as Subsonic songs and local files. That is
 * what makes a YT song behave like any other track: the queue, mini player, Now Playing,
 * favourites, ratings, play history, palette extraction and local playlists already work
 * on a [Track]. The only difference is the `yt:` id prefix, which routes audio resolution
 * to [com.dubtonic.app.data.remote.youtube.YoutubeStreamResolver] instead of Subsonic.
 */
@Singleton
class YoutubeMusicRepository @Inject constructor(
    private val innerTube: YoutubeInnerTube,
    private val cookies: YoutubeCookiesStore,
    private val trackDao: TrackDao,
) {
    val connected: StateFlow<Boolean> = cookies.connected
    val accountName: StateFlow<String?> = cookies.accountName
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        cookies.importDropFileIfPresent()
    }

    suspend fun search(query: String, limit: Int = 40): List<YoutubeTrack> {
        if (query.isBlank()) return emptyList()
        return innerTube.searchSongs(query.trim(), limit)
    }

    suspend fun library(): List<YoutubePlaylist> {
        if (!cookies.hasSession()) return emptyList()
        return innerTube.library()
    }

    suspend fun playlist(browseId: String): List<YoutubeTrack> = innerTube.playlistTracks(browseId)

    /**
     * Imports a cookie export. A paste copied from two browser profiles contains two sets;
     * each is validated against Google and the first live one is stored encrypted.
     */
    suspend fun importCookies(raw: String): Boolean {
        val candidates = cookies.cookieCandidates(raw)
        for (candidate in candidates) {
            val name = runCatching { innerTube.validate(candidate) }.getOrNull() ?: continue
            cookies.save(candidate, name)
            return true
        }
        return false
    }

    suspend fun refreshAccountName() {
        if (!cookies.hasSession()) return
        val name = runCatching { innerTube.accountName() }.getOrNull()
        if (!name.isNullOrBlank()) cookies.saveAccountName(name)
    }

    fun clearCookies() = cookies.clear()

    /** Writes the catalogue rows to Room and returns the unified [Track]s, in order. */
    suspend fun rememberAll(items: List<YoutubeTrack>): List<Track> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val existing = trackDao.byIds(items.map { it.mediaId }).associateBy { it.id }
        val entities = items.distinctBy { it.videoId }.map { item ->
            val fresh = toTrack(item, now).toEntity()
            val current = existing[fresh.id]
            if (current == null) {
                fresh
            } else {
                val merged = preserveLocalTrackState(fresh, current)
                merged.copy(
                    addedAtMs = if (current.addedAtMs > 0L) current.addedAtMs else now,
                    coverArtId = fresh.coverArtId ?: current.coverArtId,
                )
            }
        }
        trackDao.upsertAll(entities)
        entities.map { it.toModel() }
    }

    suspend fun remember(item: YoutubeTrack): Track = rememberAll(listOf(item)).first()

    /** Favourite ids among remembered YouTube rows, so lists can draw a filled heart. */
    fun observeFavoriteIds(): kotlinx.coroutines.flow.Flow<Set<String>> =
        trackDao.observeYoutubeFavoriteIds().map { it.toSet() }

    suspend fun setFavorite(mediaId: String, favorite: Boolean) {
        trackDao.setFavorite(mediaId, favorite)
    }

    /**
     * Persists the codec, bitrate and sample rate of the stream that actually started.
     * YouTube Music normally serves Opus (webm/itag 251) at the top adaptive bitrate and
     * falls back to AAC, so the row reflects the real stream rather than a guess.
     */
    fun noteStream(videoId: String, stream: YoutubeAudioStream) {
        scope.launch {
            runCatching {
                trackDao.updateYoutubeStreamInfo(
                    id = AudioSourceType.YT_ID_PREFIX + videoId,
                    format = stream.codec,
                    kbps = stream.bitrateKbps,
                    sampleRate = stream.sampleRateHz,
                    channels = stream.channels,
                )
            }
        }
    }

    fun toTrack(item: YoutubeTrack, now: Long = System.currentTimeMillis()): Track = Track(
        id = item.mediaId,
        title = item.title,
        artist = item.artist,
        album = item.album.ifBlank { "YouTube Music" },
        albumId = item.albumBrowseId,
        artistId = item.artistBrowseId,
        durationMs = item.durationMs,
        trackNumber = null,
        discNumber = null,
        year = null,
        genre = null,
        bitrateKbps = null,
        sampleRateHz = null,
        channels = 2,
        format = null,
        sizeBytes = null,
        coverArtId = item.thumbnailUrl,
        isFavorite = false,
        serverPlayCount = 0,
        isDownloaded = false,
        localUri = null,
        addedAtMs = now,
        lastSyncedAtMs = now,
        canonicalId = item.mediaId,
        audioSources = setOf(AudioSourceType.YT_MUSIC),
        bitsPerSample = null,
    )
}
