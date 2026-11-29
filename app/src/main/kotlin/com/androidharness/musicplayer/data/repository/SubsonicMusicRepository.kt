package com.androidharness.musicplayer.data.repository

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.androidharness.musicplayer.core.model.Album
import com.androidharness.musicplayer.core.model.Artist
import com.androidharness.musicplayer.core.model.DownloadProgress
import com.androidharness.musicplayer.core.model.Playlist
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.core.result.AppError
import com.androidharness.musicplayer.core.result.AppResult
import com.androidharness.musicplayer.data.cache.AudioCacheEvictor
import com.androidharness.musicplayer.data.connectivity.ConnectivityMonitor
import com.androidharness.musicplayer.data.local.dao.AlbumDao
import com.androidharness.musicplayer.data.local.dao.ArtistDao
import com.androidharness.musicplayer.data.local.dao.PlayStatsDao
import com.androidharness.musicplayer.data.local.dao.PlaylistDao
import com.androidharness.musicplayer.data.local.dao.TrackDao
import com.androidharness.musicplayer.data.local.entity.PlayStatsEntity
import com.androidharness.musicplayer.data.local.toEntity
import com.androidharness.musicplayer.data.local.toModel
import com.androidharness.musicplayer.data.remote.SubsonicApi
import com.androidharness.musicplayer.data.remote.SubsonicCredentialsStore
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.data.remote.StreamUri
import com.androidharness.musicplayer.data.remote.dto.AlbumDto
import com.androidharness.musicplayer.data.remote.dto.ArtistDto
import com.androidharness.musicplayer.data.remote.subsonicCall
import com.androidharness.musicplayer.data.remote.toAlbum
import com.androidharness.musicplayer.data.remote.toArtist
import com.androidharness.musicplayer.data.remote.toPlaylist
import com.androidharness.musicplayer.data.remote.toTrack
import com.androidharness.musicplayer.data.remote.validated
import com.androidharness.musicplayer.domain.repository.MusicRepository
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import com.androidharness.musicplayer.domain.repository.SyncSummary
import com.androidharness.musicplayer.feature.player.DownloadNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class SubsonicMusicRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val albumDao: AlbumDao,
    private val artistDao: ArtistDao,
    private val playlistDao: PlaylistDao,
    private val playStatsDao: PlayStatsDao,
    private val api: SubsonicApi,
    private val urls: SubsonicUrls,
    private val credentials: SubsonicCredentialsStore,
    private val settings: SettingsRepository,
    private val connectivity: ConnectivityMonitor,
    private val httpClient: OkHttpClient,
    private val evictor: AudioCacheEvictor,
    private val downloadNotifier: DownloadNotifier,
) : MusicRepository {

    private val _downloadProgress = MutableStateFlow<DownloadProgress?>(null)

    override val downloadProgress: StateFlow<DownloadProgress?> = _downloadProgress.asStateFlow()

    override fun observeTracks(): Flow<List<Track>> =
        trackDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observeAlbums(): Flow<List<Album>> =
        albumDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observeArtists(): Flow<List<Artist>> =
        artistDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observePlaylists(): Flow<List<Playlist>> =
        playlistDao.observeAll().map { entities -> entities.map { it.toModel() } }

    override fun observePlaylistTracks(playlistId: String): Flow<List<Track>> =
        playlistDao.observeTracks(playlistId).map { entities -> entities.map { it.toModel() } }

    override fun observePlayCounts(): Flow<Map<String, Int>> =
        playStatsDao.observeAll().map { rows -> rows.associate { it.trackId to it.playCount } }

    override fun observeTopPlayed(limit: Int): Flow<List<Track>> =
        playStatsDao.observeTopPlayed(limit).map { entities -> entities.map { it.toModel() } }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        playStatsDao.observeRecentlyPlayed(limit).map { entities -> entities.map { it.toModel() } }

    override fun observeNeverPlayed(limit: Int): Flow<List<Track>> =
        playStatsDao.observeUnplayed(limit).map { entities -> entities.map { it.toModel() } }

    override suspend fun recordPlay(trackId: String) {
        if (trackId.isBlank()) return
        val now = System.currentTimeMillis()
        if (playStatsDao.bump(trackId, now) == 0) {
            playStatsDao.insert(PlayStatsEntity(trackId = trackId, playCount = 1, lastPlayedAtMs = now))
        }
    }

    override fun search(query: String): Flow<List<Track>> {
        val ftsQuery = query.toFtsQuery()
        if (ftsQuery.isBlank()) return flowOf(emptyList())
        return trackDao.search(ftsQuery).map { entities -> entities.map { it.toModel() } }
    }

    override suspend fun track(id: String): Track? = trackDao.byId(id)?.toModel()

    override fun observeTrack(id: String): Flow<Track?> =
        trackDao.observeById(id).map { it?.toModel() }

    override suspend fun playableUri(track: Track): AppResult<String> {
        val network = connectivity.current()
        val networkSettings = settings.settings.value.network
        PlaybackSource
            .localFor(track.localUri, networkSettings.preferLocalCopy)
            ?.let { localUri ->
                // LRU hint: a played download must survive the next eviction pass.
                evictor.touch(localUri)
                return AppResult.Success(localUri)
            }

        if (network.isMetered && !networkSettings.allowMeteredStreaming) {
            return AppResult.Failure(
                AppError.NotConfigured("Metered streaming is disabled in settings")
            )
        }
        // A stable, credential-free URI: the request itself is built at playback time from
        // the network profile in force when the song opens, not when it was queued.
        return AppResult.Success(StreamUri.forTrack(track.id))
    }

    override suspend fun syncLibrary(): AppResult<SyncSummary> {
        if (settings.settings.value.ui.privacyKillSwitch) {
            return AppResult.Failure(AppError.Network("Privacy mode blocks library metadata sync"))
        }
        val now = System.currentTimeMillis()
        return subsonicCall {
            credentials.require()

            val indexedArtists = fetchAllArtists()

            // Albums come from the flat, genuinely paged listing (getAlbumList2) instead of
            // one getArtist call per artist. It is the only Subsonic endpoint with real
            // offset/size support, and it also returns albums whose artist is missing from
            // the getArtists index, which is what left libraries "partial" before.
            val albumList = fetchAlbumList()
            val albumSources = if (albumList.isNotEmpty()) {
                albumList
            } else {
                // Very old servers without getAlbumList2: per-artist listing, still one
                // failed artist away from a partial result rather than a dead sync.
                albumsPerArtist(indexedArtists)
            }

            // An album can name an artist the index never returned. Materialise those rows,
            // otherwise their albums can never be opened from the Artists tab.
            val indexedIds = indexedArtists.mapTo(HashSet()) { it.id }
            val impliedArtists = albumSources
                .mapNotNull { album ->
                    val id = album.artistId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    if (id in indexedIds) return@mapNotNull null
                    val name = album.artist?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    ArtistDto(id = id, name = name)
                }
                .distinctBy { it.id }

            val allArtists = indexedArtists + impliedArtists
            allArtists.chunked(UPSERT_CHUNK_SIZE).forEach { chunk ->
                runCatching { artistDao.upsertAll(chunk.map { it.toArtist().toEntity() }) }
            }

            var albumCount = 0
            var trackCount = 0
            val seenAlbums = HashSet<String>()

            albumSources.forEach { album ->
                if (!seenAlbums.add(album.id)) return@forEach

                // One album that cannot be read (deleted folder, permissions, timeout) is
                // skipped and counted; it must not abort the other few thousand.
                runCatching { albumDao.upsertAll(listOf(album.toAlbum(now).toEntity())) }
                    .onSuccess { albumCount++ }

                val detail = try {
                    api.getAlbum(urls.rest("getAlbum"), album.id).validated().album
                } catch (error: Exception) {
                    null
                } ?: return@forEach

                val songs = detail.song
                    .filter { it.isDir != true }
                    .distinctBy { it.id }
                if (songs.isEmpty()) return@forEach

                runCatching { trackDao.upsertSynced(songs.map { it.toTrack(now).toEntity() }) }
                    .onSuccess { trackCount += songs.size }
            }

            syncPlaylists()

            SyncSummary(
                artists = allArtists.size,
                albums = albumCount,
                tracks = trackCount,
            )
        }
    }

    /**
     * getArtists is not a paged endpoint: a server either returns the full index or honours
     * the window. Page only while a request actually adds new ids, and stop after that, so
     * a server that ignores `offset` can never spin this loop forever.
     */
    private suspend fun fetchAllArtists(): List<ArtistDto> {
        val collected = LinkedHashMap<String, ArtistDto>()
        var offset = 0
        var pages = 0
        while (pages < MAX_ARTIST_PAGES) {
            pages++
            val body = try {
                api.getArtistsPage(
                    urls.rest("getArtists"),
                    size = ARTIST_PAGE_SIZE,
                    offset = offset,
                ).validated()
            } catch (error: Exception) {
                // Whatever arrived before the failure is still a usable library.
                if (collected.isNotEmpty()) break
                throw error
            }
            val page = body.artists?.index.orEmpty()
                .flatMap { it.artist }
                .filter { it.id.isNotBlank() && it.name.isNotBlank() }

            val before = collected.size
            page.forEach { artist -> collected.putIfAbsent(artist.id, artist) }
            val added = collected.size - before

            if (page.isEmpty() || added == 0 || page.size < ARTIST_PAGE_SIZE) break
            offset += ARTIST_PAGE_SIZE
        }
        return collected.values.toList()
    }

    /**
     * getAlbumList2 is the endpoint that actually supports offset/size, so a library of any
     * size is covered page by page. Returns an empty list when the server does not offer it,
     * so the caller can fall back to per-artist listings.
     */
    private suspend fun fetchAlbumList(): List<AlbumDto> {
        val collected = LinkedHashMap<String, AlbumDto>()
        var offset = 0
        var pages = 0
        while (pages < MAX_ALBUM_PAGES) {
            pages++
            val body = try {
                api.getAlbumList2(
                    urls.rest("getAlbumList2"),
                    type = "alphabeticalByName",
                    size = ALBUM_PAGE_SIZE,
                    offset = offset,
                ).validated()
            } catch (error: Exception) {
                return collected.values.toList()
            }
            val page = body.albumList2?.album.orEmpty().filter { it.id.isNotBlank() }

            val before = collected.size
            page.forEach { album -> collected.putIfAbsent(album.id, album) }
            val added = collected.size - before

            // End on a short page, an empty page, a page that only repeats ids already held
            // (server ignoring offset), or the page cap.
            if (page.isEmpty() || added == 0 || page.size < ALBUM_PAGE_SIZE) {
                return collected.values.toList()
            }
            offset += ALBUM_PAGE_SIZE
        }
        return collected.values.toList()
    }

    private suspend fun albumsPerArtist(artists: List<ArtistDto>): List<AlbumDto> {
        val collected = LinkedHashMap<String, AlbumDto>()
        artists.forEach { artist ->
            val detail = try {
                api.getArtist(urls.rest("getArtist"), artist.id).validated().artist
            } catch (error: Exception) {
                null
            } ?: return@forEach
            detail.album
                .filter { it.id.isNotBlank() }
                .forEach { album ->
                    val attributed = album.copy(artistId = album.artistId ?: artist.id)
                    collected.putIfAbsent(attributed.id, attributed)
                }
        }
        return collected.values.toList()
    }

    private suspend fun syncPlaylists() {
        val playlists = try {
            api.getPlaylists(urls.rest("getPlaylists")).validated().playlists?.playlist.orEmpty()
        } catch (error: Exception) {
            // A playlist endpoint that is disabled or slow must not sink the song sync.
            return
        }
        runCatching { playlistDao.upsertAll(playlists.map { it.toPlaylist().toEntity() }) }

        playlists.forEach { playlist ->
            val entries = try {
                api.getPlaylist(urls.rest("getPlaylist"), playlist.id)
                    .validated()
                    .playlist
                    ?.entry
                    .orEmpty()
                    .map { it.id }
            } catch (error: Exception) {
                return@forEach
            }
            runCatching { playlistDao.replaceEntries(playlist.id, entries) }
        }
    }

    override suspend fun toggleFavorite(trackId: String, favorite: Boolean) {
        trackDao.setFavorite(trackId, favorite)
    }

    override suspend fun setRating(trackId: String, rating: Int) {
        trackDao.setRating(trackId, rating.coerceIn(0, 5))
    }

    override suspend fun downloadTrack(trackId: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            if (settings.settings.value.ui.privacyKillSwitch) {
                return@withContext AppResult.Failure(
                    AppError.Network("Privacy mode blocks external audio downloads")
                )
            }
            val track = trackDao.byId(trackId)?.toModel()
                ?: return@withContext AppResult.Failure(
                    AppError.Subsonic(70, "Track not found")
                )

            // Announce the transfer before the first byte so the pill and the notification
            // appear immediately instead of after the response headers arrive.
            publishProgress(DownloadProgress(trackId = trackId, title = track.title), force = true)

            try {
                val request = Request.Builder().url(urls.downloadUrl(trackId)).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        downloadNotifier.fail(track.title, "HTTP ${response.code}")
                        return@withContext AppResult.Failure(
                            AppError.Http(response.code, "Download failed")
                        )
                    }
                    val body = response.body
                        ?: return@withContext AppResult.Failure(
                            AppError.Parse("Empty download body")
                        )

                    val directory = evictor.downloadsDir.apply { mkdirs() }
                    val extension = track.format?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "audio"
                    val target = File(directory, "${trackId.safeFileName()}.$extension")
                    val temporary = File(directory, "${trackId.safeFileName()}.part")
                    val expectedBytes = body.contentLength()

                    try {
                        copyWithProgress(
                            trackId = trackId,
                            title = track.title,
                            input = body.byteStream(),
                            target = temporary,
                            totalBytes = expectedBytes,
                        )
                        if (expectedBytes >= 0 && temporary.length() != expectedBytes) {
                            downloadNotifier.fail(track.title, "truncated transfer")
                            return@withContext AppResult.Failure(
                                AppError.Network("Download truncated: expected $expectedBytes bytes")
                            )
                        }
                        if (!temporary.renameTo(target)) {
                            temporary.copyTo(target, overwrite = true)
                        }
                    } finally {
                        temporary.delete()
                    }

                    val uri = Uri.fromFile(target).toString()
                    trackDao.markDownloaded(trackId, uri)
                    evictor.evictNow()
                    _downloadProgress.value = null
                    downloadNotifier.complete(track.title)
                    AppResult.Success(uri)
                }
            } catch (error: IOException) {
                downloadNotifier.fail(track.title, error.message ?: "network error")
                AppResult.Failure(AppError.Network(error.message ?: "Download failed", error))
            } finally {
                _downloadProgress.value = null
            }
        }

    /** Streams the body in small chunks so progress is real, not one jump at the end. */
    private fun copyWithProgress(
        trackId: String,
        title: String,
        input: java.io.InputStream,
        target: File,
        totalBytes: Long,
    ) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        var written = 0L
        var lastPublishedAtMs = 0L
        input.use { source ->
            target.outputStream().use { sink ->
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    sink.write(buffer, 0, read)
                    written += read
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPublishedAtMs >= PROGRESS_INTERVAL_MS) {
                        lastPublishedAtMs = now
                        publishProgress(
                            DownloadProgress(
                                trackId = trackId,
                                title = title,
                                bytesDownloaded = written,
                                totalBytes = totalBytes.coerceAtLeast(0),
                            )
                        )
                    }
                }
            }
        }
        publishProgress(
            DownloadProgress(
                trackId = trackId,
                title = title,
                bytesDownloaded = written,
                totalBytes = totalBytes.coerceAtLeast(0),
                active = false,
            )
        )
    }

    private fun publishProgress(progress: DownloadProgress, force: Boolean = false) {
        _downloadProgress.value = progress
        downloadNotifier.show(progress, force = force)
    }

    override suspend fun scrobble(trackId: String) {
        if (settings.settings.value.ui.privacyKillSwitch) return
        runCatching {
            subsonicCall {
                api.scrobble(urls.rest("scrobble"), trackId, submission = true).validated()
            }
        }
    }

    override suspend fun removeDownload(trackId: String) {
        val entity = trackDao.byId(trackId) ?: return
        val path = entity.localUri?.let { Uri.parse(it).path }
        if (path != null) File(path).delete()
        trackDao.markNotDownloaded(trackId)
    }

    private fun String.safeFileName(): String =
        replace(Regex("[^A-Za-z0-9._-]"), "_").take(120)

    private companion object {
        const val ARTIST_PAGE_SIZE = 500
        const val ALBUM_PAGE_SIZE = 500
        const val MAX_ARTIST_PAGES = 20
        const val MAX_ALBUM_PAGES = 200
        const val UPSERT_CHUNK_SIZE = 500
        const val COPY_BUFFER_BYTES = 64 * 1024
        const val PROGRESS_INTERVAL_MS = 200L
    }
}

internal fun String.toFtsQuery(): String =
    trim()
        .split(Regex("\\s+"))
        .asSequence()
        .filter { it.isNotBlank() }
        .map { token -> "\"" + token.replace("\"", "") + "\"*" }
        .joinToString(" ")
