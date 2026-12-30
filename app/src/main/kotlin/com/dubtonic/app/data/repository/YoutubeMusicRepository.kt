package com.dubtonic.app.data.repository

import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.preserveLocalTrackState
import com.dubtonic.app.data.local.toEntity
import com.dubtonic.app.data.local.toModel
import com.dubtonic.app.data.remote.youtube.YoutubeArtwork
import com.dubtonic.app.data.remote.youtube.YoutubeInnerTube
import com.dubtonic.app.data.remote.youtube.YoutubePlaylist
import com.dubtonic.app.data.remote.youtube.YoutubeCookiesStore
import com.dubtonic.app.data.remote.CoverArtArchiveApi
import com.dubtonic.app.data.remote.ItunesApi
import com.dubtonic.app.data.remote.MusicBrainzApi
import com.dubtonic.app.data.remote.youtube.YoutubeAudioStream
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val musicBrainz: MusicBrainzApi,
    private val coverArt: CoverArtArchiveApi,
    private val itunes: ItunesApi,
    private val settings: SettingsRepository,
) {
    val connected: StateFlow<Boolean> = cookies.connected
    val accountName: StateFlow<String?> = cookies.accountName
    val accountAvatar: StateFlow<String?> = cookies.accountAvatar
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val pinnedPlaylists: StateFlow<List<String>> = settings.settings
        .map { it.youtube.pinnedPlaylists }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, settings.settings.value.youtube.pinnedPlaylists)
    /** One MusicBrainz lookup a second, as their API policy asks, and a per-album cache. */
    private val coverGate = Mutex()
    private var lastCoverLookupAt = 0L
    private val coverCache = HashMap<String, String?>()

    init {
        cookies.importDropFileIfPresent()
    }

    suspend fun search(query: String, limit: Int = 40, force: Boolean = false): List<YoutubeTrack> {
        if (query.isBlank()) return emptyList()
        return innerTube.searchSongs(query.trim(), limit, force)
    }

    suspend fun home(force: Boolean = false) = innerTube.home(force)

    suspend fun explore(force: Boolean = false) = innerTube.explore(force)

    suspend fun moodPlaylists(
        mood: com.dubtonic.app.data.remote.youtube.YoutubeMood,
        force: Boolean = false,
    ) = innerTube.moodPlaylists(mood, force)

    suspend fun library(force: Boolean = false): List<YoutubePlaylist> {
        if (!cookies.hasSession()) return emptyList()
        // Empty YT Music playlists (0 songs) should stay out of the library entirely.
        return innerTube.library(force).filter { it.itemCount != 0 }
    }

    suspend fun playlist(browseId: String, force: Boolean = false): List<YoutubeTrack> =
        innerTube.playlistTracks(browseId, force = force)

    /** Pins or unpins a YT Music library playlist. Returns false if 5 are already pinned. */
    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = pinnedPlaylists.value
        if (browseId !in current && current.size >= MAX_PINNED_PLAYLISTS) return false
        scope.launch {
            settings.update { all ->
                val pins = all.youtube.pinnedPlaylists
                val next = when {
                    browseId in pins -> pins - browseId
                    pins.size >= MAX_PINNED_PLAYLISTS -> pins
                    else -> pins + browseId
                }
                all.copy(youtube = all.youtube.copy(pinnedPlaylists = next))
            }
        }
        return true
    }

    companion object {
        const val MAX_PINNED_PLAYLISTS = 5

        private val PARENTHETICAL = Regex("\\s*\\([^)]*\\)")
        private val NON_ALPHANUMERIC = Regex("[^a-z0-9 ]")
        private val WHITESPACE_RUN = Regex("\\s+")
    }

    /**
     * Imports a cookie export. A paste copied from two browser profiles contains two sets;
     * each is validated against Google and the first live one is stored encrypted.
     */
    suspend fun importCookies(raw: String): Boolean {
        val candidates = cookies.cookieCandidates(raw)
        for (candidate in candidates) {
            val account = runCatching { innerTube.validate(candidate) }.getOrNull() ?: continue
            cookies.save(candidate, account.name, account.avatarUrl)
            innerTube.clearCache()
            return true
        }
        return false
    }

    suspend fun refreshAccountName() {
        if (!cookies.hasSession()) return
        val profile = runCatching { innerTube.accountProfile() }.getOrNull() ?: return
        if (!profile.name.isNullOrBlank() || !profile.avatarUrl.isNullOrBlank()) {
            cookies.saveAccountProfile(profile.name, profile.avatarUrl)
        }
    }

    fun clearCookies() {
        cookies.clear()
        innerTube.clearCache()
    }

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
                // A resolved release cover (MusicBrainz/iTunes) must survive list refreshes;
                // only fall back to the thumbnail when the row has no better artwork yet.
                val keptCover = current.coverArtId
                    ?.takeIf { it.isNotBlank() && !it.isYoutubeThumbnail() }
                merged.copy(
                    addedAtMs = if (current.addedAtMs > 0L) current.addedAtMs else now,
                    coverArtId = keptCover ?: fresh.coverArtId ?: current.coverArtId,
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
            .flowOn(Dispatchers.Default)

    /** Recently played YouTube songs, for the "Jump back in" shelf on the YT Music home. */
    fun observeRecentlyPlayedTracks(limit: Int = 12): kotlinx.coroutines.flow.Flow<List<YoutubeTrack>> =
        trackDao.observeYoutubeRecentlyPlayed(limit)
            .map { rows -> rows.mapNotNull { it.toYoutubeTrack() } }
            .flowOn(Dispatchers.Default)

    /** Liked YouTube songs, for the Liked Songs shelf on the YT Music home. */
    fun observeFavoriteTracks(limit: Int = 12): kotlinx.coroutines.flow.Flow<List<YoutubeTrack>> =
        trackDao.observeYoutubeFavorites(limit)
            .map { rows -> rows.mapNotNull { it.toYoutubeTrack() } }
            .flowOn(Dispatchers.Default)

    private fun TrackEntity.toYoutubeTrack(): YoutubeTrack? {
        val videoId = AudioSourceType.youtubeVideoId(id) ?: return null
        return YoutubeTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            // Old rows may still hold the small 544px thumbnail; upgrade on the way out.
            thumbnailUrl = coverArtId?.let(YoutubeArtwork::highRes),
        )
    }

    suspend fun setFavorite(mediaId: String, favorite: Boolean) {
        trackDao.setFavorite(mediaId, favorite)
    }

    /**
     * Replaces the video thumbnail of a YouTube row with the release cover from MusicBrainz
     * (Cover Art Archive), falling back to the keyless iTunes Search API when MusicBrainz
     * throttles or has no match. Runs after the row exists and never blocks playback.
     */
    fun enrichCoverFor(mediaId: String) {
        if (!AudioSourceType.isYoutubeId(mediaId)) return
        scope.launch {
            val current = settings.settings.value
            if (current.ui.privacyKillSwitch || !current.artwork.onlineArtistArtwork) return@launch
            val row = trackDao.byId(mediaId) ?: return@launch
            val existing = row.coverArtId
            if (!existing.isNullOrBlank() && !existing.isYoutubeThumbnail()) return@launch
            val cover = findCover(row.artist, row.album, row.title) ?: return@launch
            trackDao.updateCoverArt(mediaId, cover)
        }
    }

    private fun String.isYoutubeThumbnail(): Boolean =
        contains("ytimg.com", true) ||
            contains("googleusercontent.com", true) ||
            contains("ggpht.com", true) ||
            contains("yt3.", true)

    private suspend fun findCover(artist: String, album: String, title: String): String? {
        val artistName = artist.trim()
        val titleName = title.trim()
        val albumName = album.trim().takeUnless {
            it.isBlank() || it.equals("YouTube Music", ignoreCase = true)
        }
        if (artistName.isBlank() || (albumName == null && titleName.isBlank())) return null
        val key = artistName.lowercase() + "|" + (albumName ?: titleName).lowercase()
        if (coverCache.containsKey(key)) return coverCache[key]
        return coverGate.withLock {
            if (coverCache.containsKey(key)) return@withLock coverCache[key]
            val wait = 1_100L - (System.currentTimeMillis() - lastCoverLookupAt)
            if (wait > 0) delay(wait)
            // A real album name resolves cleanly by release group / album search. Singles and
            // YouTube rows that only carry a track title go through iTunes song search instead,
            // because an album query for a song title almost never returns a matching release.
            val fromMusicBrainz = runCatching {
                if (albumName != null) musicBrainzCover(artistName, albumName) else null
            }.getOrNull()
            val fromItunes = runCatching {
                if (albumName != null) {
                    itunesCover(artistName, albumName) ?: itunesSongCover(artistName, titleName)
                } else {
                    itunesSongCover(artistName, titleName)
                }
            }.getOrNull()
            val found = fromMusicBrainz ?: fromItunes
            lastCoverLookupAt = System.currentTimeMillis()
            coverCache[key] = found
            found
        }
    }

    private suspend fun musicBrainzCover(artist: String, release: String): String? {
        val query = "releasegroup:\"${escapeMb(release)}\" AND artist:\"${escapeMb(artist)}\""
        val groups = runCatching { musicBrainz.searchReleaseGroups(query).releaseGroups }
            .getOrDefault(emptyList())
        val best = groups.firstOrNull { group ->
            similar(group.title, release) &&
                (group.artistCredit.isEmpty() ||
                    group.artistCredit.any { credit -> similar(credit.name, artist) })
        } ?: groups.firstOrNull { similar(it.title, release) } ?: return null
        val cover = runCatching { coverArt.releaseGroup(best.id) }.getOrNull() ?: return null
        val image = cover.images.firstOrNull { it.front } ?: cover.images.firstOrNull()
        // Cover Art Archive exposes a 1200px thumbnail next to the 500px "large" one; keep
        // the original image as the final fallback for releases without thumbnails.
        return image?.thumbnails?.large1200 ?: image?.thumbnails?.large ?: image?.image
    }

    private suspend fun itunesCover(artist: String, release: String): String? {
        val album = runCatching {
            itunes.searchAlbums("$artist $release").results
        }.getOrDefault(emptyList())
            .firstOrNull { result ->
                similar(result.collectionName, release) &&
                    (result.artistName.isNullOrBlank() || similar(result.artistName, artist))
            } ?: return null
        return upscaleItunesArtwork(album.artworkUrl100)
    }

    /** iTunes song search: returns the release artwork of the matching track. */
    private suspend fun itunesSongCover(artist: String, title: String): String? {
        if (title.isBlank()) return null
        val song = runCatching {
            itunes.searchSongs("$artist $title").results
        }.getOrDefault(emptyList())
            .firstOrNull { result ->
                similar(result.trackName, title) &&
                    (result.artistName.isNullOrBlank() || similar(result.artistName, artist))
            } ?: return null
        return upscaleItunesArtwork(song.artworkUrl100)
    }

    private fun upscaleItunesArtwork(url: String?): String? =
        url?.replace("100x100bb", "1000x1000bb")
            ?.replace("100x100", "1000x1000")

    private fun similar(a: String?, b: String): Boolean {
        val left = normalize(a)
        val right = normalize(b)
        if (left.isBlank() || right.isBlank()) return false
        return left == right || left.contains(right) || right.contains(left)
    }

    private fun normalize(value: String?): String =
        value.orEmpty()
            .lowercase()
            .replace(PARENTHETICAL, "")
            .replace(NON_ALPHANUMERIC, " ")
            .replace(WHITESPACE_RUN, " ")
            .trim()

    private fun escapeMb(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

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
