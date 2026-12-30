package com.dubtonic.app.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import android.os.SystemClock
import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.DownloadPhase
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.core.model.PlayEvent
import com.dubtonic.app.core.model.PlayStat
import com.dubtonic.app.core.model.PlaybackResolution
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.PlaylistAddOutcome
import com.dubtonic.app.core.model.PlaylistExportTrack
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.model.UnifiedTrack
import com.dubtonic.app.core.model.withoutExactDuplicates
import com.dubtonic.app.core.result.AppError
import com.dubtonic.app.core.result.AppResult
import com.dubtonic.app.core.util.M3u8Writer
import com.dubtonic.app.data.audio.FfmpegEngine
import com.dubtonic.app.data.cache.AudioCacheEvictor
import com.dubtonic.app.data.canonical.CanonicalKeys
import com.dubtonic.app.data.canonical.CanonicalLibrary
import com.dubtonic.app.data.canonical.CanonicalMerger
import com.dubtonic.app.data.connectivity.ConnectivityMonitor
import com.dubtonic.app.data.local.dao.AlbumDao
import com.dubtonic.app.data.local.dao.ArtistDao
import com.dubtonic.app.data.local.dao.PlayStatsDao
import com.dubtonic.app.data.local.dao.PlaylistCoverRow
import com.dubtonic.app.data.local.dao.PlaylistDao
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.PlayEventEntity
import com.dubtonic.app.data.local.entity.PlayStatsEntity
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.ratingToHalves
import com.dubtonic.app.data.local.ratingToServerStars
import com.dubtonic.app.data.local.toEntity
import com.dubtonic.app.data.local.toModel
import com.dubtonic.app.data.playlist.PlaylistCoverStore
import com.dubtonic.app.data.remote.SubsonicApi
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.SubsonicException
import retrofit2.HttpException
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.data.remote.StreamUri
import com.dubtonic.app.data.remote.dto.AlbumDto
import com.dubtonic.app.data.remote.dto.AlbumWithSongsDto
import com.dubtonic.app.data.remote.dto.SongDto
import com.dubtonic.app.data.remote.dto.ArtistDto
import com.dubtonic.app.data.remote.subsonicCall
import com.dubtonic.app.data.remote.toAlbum
import com.dubtonic.app.data.remote.toArtist
import com.dubtonic.app.data.remote.toPlaylist
import com.dubtonic.app.data.remote.hasGenreMetadata
import com.dubtonic.app.data.remote.toTrack
import com.dubtonic.app.data.remote.validated
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.PlaylistSpec
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.domain.repository.SyncSummary
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.DownloadAudioSettings
import com.dubtonic.app.domain.settings.TranscodeProfile
import com.dubtonic.app.feature.player.DownloadNotifier
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
@OptIn(FlowPreview::class)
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
    private val playlistCovers: PlaylistCoverStore,
    private val canonicalLibrary: CanonicalLibrary,
    private val ffmpeg: FfmpegEngine,
) : MusicRepository {
    /** One sync at a time: the periodic worker and a manual sync used to overlap. */
    private val syncMutex = Mutex()
    private val detailFailuresLogged = java.util.concurrent.atomic.AtomicInteger()

    private val libraryScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * The full library, mapped once and shared by Home, Library, Now Playing, the detail
     * screens and the playback tree. Each of those used to run its own `SELECT *`, decode a
     * separate list of entities and merge it with the canonical index; on a 10k-track library
     * that was several copies of the same objects and several times the work.
     */
    private val hiddenTrackKeys: Flow<Set<String>> =
        settings.settings
            .map { it.library.hiddenTrackKeys }
            .distinctUntilChanged()

    /** Builds the library view: canonical merge, collapse exact copies, then drop hidden. */
    private fun List<TrackEntity>.toVisibleTracks(
        index: com.dubtonic.app.data.canonical.CanonicalIndex,
        hidden: Set<String>,
    ): List<Track> = map { entity ->
        val track = entity.toModel()
        CanonicalMerger.merge(index.unifiedFor(track.id), track)
    }.withoutExactDuplicates().filterNot {
        it.id in hidden || it.exactDuplicateKey in hidden
    }

    private val tracksFlow: StateFlow<List<Track>> =
        combine(
            // A sync writes one album at a time; without the debounce every chunk re-emitted
            // the whole table and remapped every track. 120 ms coalesces the burst.
            trackDao.observeAll().debounce(120),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden ->
            entities.toVisibleTracks(index, hidden)
        }.stateIn(libraryScope, SharingStarted.Eagerly, emptyList())

    private val _downloadProgress = MutableStateFlow<DownloadProgress?>(null)

    override val downloadProgress: StateFlow<DownloadProgress?> = _downloadProgress.asStateFlow()

    override fun observeTracks(): Flow<List<Track>> = tracksFlow

    override suspend fun tracksSnapshot(): List<Track> {
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        return trackDao.all().toVisibleTracks(
            index,
            settings.settings.value.library.hiddenTrackKeys,
        )
    }

    override fun observeTrackCount(): Flow<Int> = trackDao.observeCount()

    override fun observeDownloadCount(): Flow<Int> = trackDao.observeDownloadCount()

    override fun observeDownloadBytes(): Flow<Long> = trackDao.observeDownloadBytes()

    override fun observeAlbums(): Flow<List<Album>> =
        albumDao.observeAll()
            .map { entities -> entities.map { it.toModel() } }
            .flowOn(Dispatchers.Default)

    override fun observeArtists(): Flow<List<Artist>> =
        artistDao.observeAll()
            .map { entities -> entities.map { it.toModel() } }
            .flowOn(Dispatchers.Default)

    override fun observePlaylists(): Flow<List<Playlist>> =
        combine(playlistDao.observeAll(), playlistDao.observeCoverRows()) { entities, covers ->
            withCovers(entities, covers)
        }.flowOn(Dispatchers.Default)

    override fun observeUserPlaylists(): Flow<List<Playlist>> =
        combine(
            playlistDao.observeUserPlaylists(),
            playlistDao.observeCoverRows(),
        ) { entities, covers ->
            withCovers(entities, covers)
        }.flowOn(Dispatchers.Default)

    override fun observePlaylist(playlistId: String): Flow<Playlist?> =
        combine(
            playlistDao.observeById(playlistId),
            playlistDao.observeCoverRows(),
        ) { entity, covers ->
            entity?.toModel(
                covers.filter { it.playlistId == playlistId }
                    .take(PLAYLIST_COVER_LIMIT)
                    .map { it.coverArtId }
            )
        }.flowOn(Dispatchers.Default)

    override fun serverConfigured(): Boolean = credentials.current() != null

    override suspend fun createPlaylist(spec: PlaylistSpec): String {
        val id = "local-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val entity = PlaylistEntity(
            id = id,
            name = spec.name.trim(),
            owner = null,
            updatedAtMs = now,
            genre = spec.genre?.trim()?.takeIf { it.isNotBlank() },
            autofill = spec.autofill,
            maxSongs = spec.maxSongs.coerceAtLeast(0),
            isUserCreated = true,
            createdAtMs = now,
        )
        playlistDao.upsert(entity)
        runCatching { topUpAutofill(entity) }
        return id
    }

    override suspend fun updatePlaylist(playlistId: String, spec: PlaylistSpec): Boolean {
        val current = playlistDao.byId(playlistId) ?: return false
        if (!current.isUserCreated) return false
        val updated = current.copy(
            name = spec.name.trim(),
            genre = spec.genre?.trim()?.takeIf { it.isNotBlank() },
            autofill = spec.autofill,
            maxSongs = spec.maxSongs.coerceAtLeast(0),
            updatedAtMs = System.currentTimeMillis(),
        )
        playlistDao.upsert(updated)
        runCatching { topUpAutofill(updated) }
        return true
    }

    override suspend fun deletePlaylist(
        playlistId: String,
        deleteRemote: Boolean,
    ): AppResult<Unit> {
        val current = playlistDao.byId(playlistId)
            ?: return AppResult.Success(Unit)
        if (!current.isUserCreated) {
            return AppResult.Failure(
                AppError.Subsonic(70, "Imported server playlists are read-only")
            )
        }
        var remoteError: AppError? = null
        if (deleteRemote && !current.remoteId.isNullOrBlank()) {
            val result = deleteRemotePlaylist(current.remoteId)
            if (result is AppResult.Failure) remoteError = result.error
        }
        playlistDao.delete(playlistId)
        playlistCovers.delete(current.coverImagePath)
        return remoteError?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
    }

    override suspend fun addTracksToPlaylist(
        playlistId: String,
        trackIds: List<String>,
    ): PlaylistAddOutcome {
        // The UI can hand over canonical ids now; playlist entries are keyed by a concrete
        // tracks-table row, so translate first: server id when the song is on the server,
        // otherwise the on-device file's own row id.
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val resolved = trackIds.mapNotNull { id ->
            resolveSubsonicId(id)
                ?: index.canonicalOf(id)?.let(index::localSourceKeyOf)?.takeIf { trackDao.byId(it) != null }
                ?: id.takeIf { trackDao.byId(it) != null }
        }.distinct()
        if (playlistDao.byId(playlistId) == null) {
            return PlaylistAddOutcome(missingPlaylist = true)
        }
        return playlistDao.addTracks(playlistId, resolved)
    }

    override suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val resolved = resolveRowId(trackId) ?: trackId
        playlistDao.removeTrack(playlistId, resolved)
    }

    override suspend fun movePlaylistTrack(
        playlistId: String,
        fromIndex: Int,
        toIndex: Int,
    ) {
        val ids = playlistDao.entryTrackIds(playlistId).toMutableList()
        if (fromIndex !in ids.indices || toIndex !in ids.indices || fromIndex == toIndex) return
        val moved = ids.removeAt(fromIndex)
        ids.add(toIndex, moved)
        playlistDao.reorder(playlistId, ids)
    }

    override suspend fun setPlaylistCover(playlistId: String, path: String?) {
        val current = playlistDao.byId(playlistId) ?: return
        if (current.coverImagePath != path) {
            playlistCovers.delete(current.coverImagePath)
        }
        playlistDao.updateCover(playlistId, path, System.currentTimeMillis())
    }

    override suspend fun pushPlaylist(playlistId: String): AppResult<String> = subsonicCall {
        credentials.require()
        val playlist = playlistDao.byId(playlistId)
            ?: throw SubsonicException(70, "Playlist not found")
        if (!playlist.isUserCreated) {
            throw SubsonicException(70, "Imported server playlists are read-only")
        }
        val trackIds = playlistDao.entryTrackIds(playlistId)
        val remoteId = playlist.remoteId?.takeIf { it.isNotBlank() }
        val pushedId = if (remoteId == null) {
            createRemotePlaylist(playlist.name, trackIds)
        } else {
            val existing = runCatching {
                api.getPlaylist(urls.rest("getPlaylist"), remoteId).validated().playlist
            }.getOrNull()
            if (existing == null) {
                createRemotePlaylist(playlist.name, trackIds)
            } else {
                // Full replace keeps the server order identical to the local one.
                if (existing.entry.isNotEmpty()) {
                    existing.entry.indices.reversed().toList()
                        .chunked(REMOTE_CHUNK_SIZE)
                        .forEach { indices ->
                            api.updatePlaylist(
                                urls.rest("updatePlaylist"),
                                playlistId = remoteId,
                                removeIndices = indices,
                            ).validated()
                        }
                }
                api.updatePlaylist(
                    urls.rest("updatePlaylist"),
                    playlistId = remoteId,
                    name = playlist.name,
                ).validated()
                trackIds.chunked(REMOTE_CHUNK_SIZE).forEach { chunk ->
                    api.updatePlaylist(
                        urls.rest("updatePlaylist"),
                        playlistId = remoteId,
                        songIds = chunk,
                    ).validated()
                }
                remoteId
            }
        }
        playlistDao.updateRemote(playlistId, pushedId, System.currentTimeMillis())
        pushedId
    }

    override suspend fun exportPlaylistM3u8(playlistId: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            val playlist = playlistDao.byId(playlistId)
                ?: return@withContext AppResult.Failure(
                    AppError.Subsonic(70, "Playlist not found")
                )
            val tracks = playlistDao.tracks(playlistId)
            val sessionConfigured = credentials.current() != null
            val rows = mutableListOf<PlaylistExportTrack>()
            tracks.forEach { track ->
                val location = localFilePath(track.localUri)
                    ?: if (sessionConfigured) {
                        runCatching {
                            urls.streamUrl(track.id, TranscodeProfile())
                        }.getOrNull()
                    } else {
                        null
                    }
                if (location.isNullOrBlank()) {
                    return@withContext AppResult.Failure(
                        AppError.NotConfigured(
                            "Connect to your server to save stream links for this playlist"
                        )
                    )
                }
                rows += PlaylistExportTrack(
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    location = location,
                )
            }
            AppResult.Success(M3u8Writer.write(playlist.name, rows))
        }

    private fun withCovers(
        entities: List<PlaylistEntity>,
        covers: List<PlaylistCoverRow>,
    ): List<Playlist> {
        val byPlaylist = covers.groupBy { it.playlistId }
        return entities.map { entity ->
            entity.toModel(
                byPlaylist[entity.id].orEmpty()
                    .take(PLAYLIST_COVER_LIMIT)
                    .map { it.coverArtId }
            )
        }
    }

    private suspend fun createRemotePlaylist(name: String, trackIds: List<String>): String {
        val firstChunk = trackIds.take(REMOTE_CHUNK_SIZE)
        val response = api.createPlaylist(
            urls.rest("createPlaylist"),
            name = name,
            songIds = firstChunk,
        ).validated()
        val createdId = response.playlist?.id
            ?: api.getPlaylists(urls.rest("getPlaylists"))
                .validated()
                .playlists
                ?.playlist
                .orEmpty()
                .lastOrNull { it.name == name }
                ?.id
        if (createdId.isNullOrBlank()) {
            throw SubsonicException(-1, "Server did not return the new playlist")
        }
        trackIds.drop(REMOTE_CHUNK_SIZE).chunked(REMOTE_CHUNK_SIZE).forEach { chunk ->
            api.updatePlaylist(
                urls.rest("updatePlaylist"),
                playlistId = createdId,
                songIds = chunk,
            ).validated()
        }
        return createdId
    }

    private suspend fun deleteRemotePlaylist(remoteId: String): AppResult<Unit> = subsonicCall {
        api.deletePlaylist(urls.rest("deletePlaylist"), remoteId).validated()
    }

    private suspend fun topUpAutofillPlaylists() {
        playlistDao.autofillPlaylists().forEach { playlist ->
            runCatching { topUpAutofill(playlist) }
        }
    }

    private suspend fun topUpAutofill(playlist: PlaylistEntity) {
        if (!playlist.autofill || playlist.maxSongs <= 0) return
        val current = playlistDao.entryCount(playlist.id)
        val remaining = playlist.maxSongs - current
        if (remaining <= 0) return
        val candidates = playlistDao.autofillCandidates(
            playlistId = playlist.id,
            genre = playlist.genre?.takeIf { it.isNotBlank() },
            limit = remaining,
        )
        if (candidates.isNotEmpty()) {
            playlistDao.addTracks(playlist.id, candidates.map { it.id })
        }
    }

    private fun localFilePath(localUri: String?): String? {
        if (localUri.isNullOrBlank()) return null
        return when {
            localUri.startsWith("file://") -> Uri.parse(localUri).path
            localUri.startsWith("/") -> localUri
            else -> null
        }
    }

    override fun observePlaylistTracks(playlistId: String): Flow<List<Track>> =
        combine(
            playlistDao.observeTracks(playlistId),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden ->
            entities.map { entity ->
                val track = entity.toModel()
                CanonicalMerger.merge(index.unifiedFor(track.id), track)
            }.filterNot { it.id in hidden || it.exactDuplicateKey in hidden }
        }.flowOn(Dispatchers.Default)

    override fun observePlayCounts(): Flow<Map<String, Int>> =
        playStatsDao.observeAll()
            .map { rows -> rows.associate { it.trackId to it.playCount } }
            .flowOn(Dispatchers.Default)

    override fun observePlayEvents(): Flow<List<PlayEvent>> =
        playStatsDao.observeEvents().map { rows ->
            rows.map { PlayEvent(trackId = it.trackId, playedAtMs = it.playedAtMs) }
        }.flowOn(Dispatchers.Default)

    override fun observePlayStats(): Flow<List<PlayStat>> =
        playStatsDao.observeAll().map { rows ->
            rows.map { PlayStat(it.trackId, it.playCount, it.lastPlayedAtMs) }
        }.flowOn(Dispatchers.Default)

    override fun observeTopPlayed(limit: Int): Flow<List<Track>> =
        combine(
            playStatsDao.observeTopPlayed(limit),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden -> entities.toVisibleTracks(index, hidden) }
            .flowOn(Dispatchers.Default)

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        combine(
            playStatsDao.observeRecentlyPlayed(limit),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden -> entities.toVisibleTracks(index, hidden) }
            .flowOn(Dispatchers.Default)

    override fun observeTopRated(limit: Int): Flow<List<Track>> =
        combine(
            trackDao.observeTopRated(limit),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden -> entities.toVisibleTracks(index, hidden) }
            .flowOn(Dispatchers.Default)

    override fun observeNeverPlayed(limit: Int): Flow<List<Track>> =
        combine(
            playStatsDao.observeUnplayed(limit),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden -> entities.toVisibleTracks(index, hidden) }
            .flowOn(Dispatchers.Default)

    override suspend fun recordPlay(trackId: String) {
        if (trackId.isBlank()) return
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(trackId)
        val subsonicId = canonicalId?.let(index::subsonicIdOf)
            ?: trackId.takeIf { it.isSubsonicSourceKey() }
        // History tables stay keyed by the raw source id so the existing shelves and the
        // play timeline keep joining against the tracks table.
        val rawId = subsonicId
            ?: canonicalId?.let { index.tracks[it]?.localContentUri }
            ?: trackId
        val now = System.currentTimeMillis()
        if (playStatsDao.bump(rawId, now) == 0) {
            playStatsDao.insert(PlayStatsEntity(trackId = rawId, playCount = 1, lastPlayedAtMs = now))
        }
        playStatsDao.insertEvent(PlayEventEntity(trackId = rawId, playedAtMs = now))
        if (canonicalId != null) canonicalLibrary.recordPlay(canonicalId, now)
    }

    override fun search(query: String): Flow<List<Track>> {
        val ftsQuery = query.toFtsQuery()
        if (ftsQuery.isBlank()) return flowOf(emptyList())
        return combine(
            trackDao.search(ftsQuery),
            canonicalLibrary.index,
            hiddenTrackKeys,
        ) { entities, index, hidden ->
            entities.toVisibleTracks(index, hidden)
        }
    }

    override suspend fun track(id: String): Track? {
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(id)
        val subsonicId = canonicalId?.let(index::subsonicIdOf)
            ?: id.takeIf { it.isSubsonicSourceKey() }
        val unified = canonicalId?.let(index.tracks::get)
        val entity = subsonicId?.let { trackDao.byId(it) }
            ?: trackDao.byId(id)
        return when {
            entity != null -> CanonicalMerger.merge(unified, entity.toModel())
            unified != null -> unified.toTrack()
            else -> null
        }
    }

    override fun observeTrack(id: String): Flow<Track?> =
        canonicalLibrary.index.flatMapLatest { index ->
            val canonicalId = index.canonicalOf(id)
            val unified = canonicalId?.let(index.tracks::get)
            val subsonicId = canonicalId?.let(index::subsonicIdOf)
            val rawId = if (unified == null) id else subsonicId
            if (rawId != null) {
                trackDao.observeById(rawId).map { entity ->
                    entity?.toModel()?.let { CanonicalMerger.merge(unified, it) }
                }
            } else {
                flowOf(unified?.toTrack())
            }
        }

    override suspend fun resolvePlayback(mediaId: String): AppResult<PlaybackResolution> {
        // YouTube Music: the queue stores a stable video id, and the resolver asks the
        // InnerTube player endpoint for a fresh, expiring audio URL when ExoPlayer opens it.
        // Connectivity (offline, metered, privacy) is checked at open time in StreamUrlResolver
        // so a queued video still lands in the player; an offline start parks and resumes
        // when the network returns instead of disappearing from the queue.
        AudioSourceType.youtubeVideoId(mediaId)?.let { videoId ->
            return AppResult.Success(
                PlaybackResolution(
                    uri = com.dubtonic.app.data.remote.YoutubeStreamUri.forVideo(videoId),
                    resolvedSource = AudioSourceType.YT_MUSIC,
                    canonicalId = mediaId,
                    subsonicSongId = null,
                    localContentUri = null,
                )
            )
        }
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(mediaId)
        val unified: UnifiedTrack? = canonicalId?.let(index.tracks::get)
        val track = track(mediaId)
        val resolvedCanonical = unified?.canonicalId
            ?: canonicalId
            ?: track?.canonicalId
            ?: mediaId
        val localUri = unified?.localContentUri ?: track?.localUri
        val subsonicSongId = unified?.subsonicSongId
            ?: track?.subsonicId
            ?: canonicalId?.let(index::subsonicIdOf)

        val network = connectivity.current()
        val networkSettings = settings.settings.value.network
        val offline = !connectivity.isOnline()
        val meteredBlocked = network.isMetered && !networkSettings.allowMeteredStreaming
        // An on-device file is the only copy there is, so it plays locally whatever the setting.
        val prefersLocal = networkSettings.preferLocalCopy || offline || meteredBlocked ||
            track?.isOnDevice == true

        val local = PlaybackSource.localFor(localUri, prefersLocal)
        if (local != null) {
            // LRU hint: a played download must survive the next eviction pass.
            evictor.touch(local)
            return AppResult.Success(
                PlaybackResolution(
                    uri = local,
                    resolvedSource = AudioSourceType.LOCAL,
                    canonicalId = resolvedCanonical,
                    subsonicSongId = subsonicSongId,
                    localContentUri = localUri,
                )
            )
        }

        if (subsonicSongId != null) {
            if (offline) {
                return AppResult.Failure(
                    AppError.NotConfigured("Track is offline and has no local copy")
                )
            }
            if (meteredBlocked) {
                return AppResult.Failure(
                    AppError.NotConfigured("Metered streaming is disabled in settings")
                )
            }
            return AppResult.Success(
                PlaybackResolution(
                    uri = StreamUri.forTrack(subsonicSongId),
                    resolvedSource = AudioSourceType.SUBSONIC,
                    canonicalId = resolvedCanonical,
                    subsonicSongId = subsonicSongId,
                    localContentUri = null,
                )
            )
        }

        if (localUri != null) {
            return AppResult.Success(
                PlaybackResolution(
                    uri = localUri,
                    resolvedSource = AudioSourceType.LOCAL,
                    canonicalId = resolvedCanonical,
                    subsonicSongId = null,
                    localContentUri = localUri,
                )
            )
        }

        return AppResult.Failure(AppError.NotConfigured("No playable source for this track"))
    }

    override suspend fun syncLibrary(
        onProgress: (done: Int, total: Int) -> Unit,
    ): AppResult<SyncSummary> = syncMutex.withLock {
        if (settings.settings.value.ui.privacyKillSwitch) {
            return@withLock AppResult.Failure(
                AppError.Network("Privacy mode blocks library metadata sync"),
            )
        }
        val now = System.currentTimeMillis()
        return@withLock subsonicCall {
            credentials.require()

            val indexedArtists = fetchAllArtists()

            // Albums come from the flat, genuinely paged listing (getAlbumList2) instead of
            // one getArtist call per artist. It is the only Subsonic endpoint with real
            // offset/size support, and it also returns albums whose artist is missing from
            // the getArtists index, which is what left libraries "partial" before.
            val folderIds = settings.settings.value.library.musicFolderIds
            val albumFetch = fetchAlbumList(folderIds)
            val albumList = albumFetch.albums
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
            var failedAlbums = 0
            val uniqueAlbums = albumSources.distinctBy { it.id }
            // Songs first when the server can page a whole search. This is one request per
            // 500 songs instead of one getAlbum per album, so a large library no longer
            // trips a request-rate limit. Only a complete listing is trusted.
            val bulk = runCatching { fetchBulkSongs() }
                .getOrDefault(SongBulk(emptyList(), complete = false))
            // Only trust the bulk listing if it actually carries genre data. Some Subsonic
            // servers return songs from search3 without the genre field; in that case fall
            // back to the per-album getAlbum crawl which always returns full song metadata.
            val bulkHasGenre = bulk.songs.any { it.hasGenreMetadata() }
            if (bulk.complete && bulk.songs.isNotEmpty() && bulkHasGenre) {
                bulk.songs.chunked(UPSERT_CHUNK_SIZE).forEach { chunk ->
                    trackDao.upsertSynced(chunk.map { it.toTrack(now).toEntity() })
                }
                // The bulk path fills the song table in one pass; the album index still has
                // to be written from the server's album list, otherwise Albums stays empty.
                val knownAlbums = runCatching { albumDao.all().associateBy { it.id } }
                    .getOrDefault(emptyMap())
                uniqueAlbums.chunked(UPSERT_CHUNK_SIZE).forEach { chunk ->
                    runCatching {
                        albumDao.upsertAll(chunk.map { album ->
                            val previous = knownAlbums[album.id]
                            album.toAlbum(now).toEntity().copy(
                                lastSyncedAtMs = now,
                                isFavorite = previous?.isFavorite ?: false,
                            )
                        })
                    }
                }
                trackCount = bulk.songs.size
                albumCount = uniqueAlbums.size
                runCatching { albumDao.markAllSynced(now) }
            } else {
            // A server whose search3 omits genres may already have albums stamped as
            // synced from an earlier bulk pass. Clear those stamps once per server so the
            // crawl below backfills genre on every existing song immediately.
            if (bulk.complete && bulk.songs.isNotEmpty()) backfillGenresOnce()
            // A row in `albums` is metadata, not proof that its songs ever arrived. Mark
            // track-less albums as unsynced so an interrupted crawl resumes next run.
            runCatching { albumDao.resetAlbumsWithoutTracks() }
            val existingAlbums = runCatching { albumDao.all().associateBy { it.id } }
                .getOrDefault(emptyMap())
            val refreshCutoff = now - ALBUM_REFRESH_MS
            val recentlySynced = existingAlbums.values
                .filter { it.lastSyncedAtMs >= refreshCutoff }
                .mapTo(HashSet()) { it.id }
            val pending = uniqueAlbums.filter { it.id !in recentlySynced }
            // Keep one run inside the server's comfort zone; the coordinator queues the
            // next batch while the library still has albums without songs.
            val albumsToFetch = pending.take(ALBUM_BATCH)
            // Upsert the whole album index first, but keep each row's "details synced" stamp.
            uniqueAlbums.chunked(UPSERT_CHUNK_SIZE).forEach { chunk ->
                runCatching {
                    albumDao.upsertAll(chunk.map { album ->
                        val previous = existingAlbums[album.id]
                        album.toAlbum(now).toEntity().copy(
                            lastSyncedAtMs = previous?.lastSyncedAtMs ?: 0L,
                            isFavorite = previous?.isFavorite ?: false,
                        )
                    })
                }
            }
            // Album details are independent requests. Two at a time is gentler on the
            // reverse proxy than four, while the gap keeps a big first crawl from looking
            // like a burst. A failed album stays unsynced and is retried next time.
            val albumGate = Semaphore(ALBUM_FETCH_CONCURRENCY)
            val albumsDone = AtomicInteger()
            val tracksDone = AtomicInteger()
            val albumsFailed = AtomicInteger()
            coroutineScope {
                albumsToFetch.map { album ->
                    launch(Dispatchers.IO) {
                        val detail = fetchAlbumDetail(album.id, albumGate)
                        val songs = detail?.song.orEmpty()
                            .filter { it.isDir != true }
                            .distinctBy { it.id }
                        if (songs.isEmpty()) {
                            val done = albumsDone.get() + albumsFailed.incrementAndGet()
                            if (done % 8 == 0 || done >= albumsToFetch.size) {
                                onProgress(done, albumsToFetch.size)
                            }
                            return@launch
                        }
                        // Only now is the album row considered synced; a failed or empty
                        // response leaves it eligible for the next run.
                        runCatching {
                            albumDao.upsertAll(
                                listOf(
                                    album.toAlbum(now).toEntity().copy(lastSyncedAtMs = now),
                                ),
                            )
                        }
                        runCatching {
                            trackDao.upsertSynced(songs.map { it.toTrack(now).toEntity() })
                        }.onSuccess {
                            tracksDone.addAndGet(songs.size)
                            val done = albumsDone.incrementAndGet() + albumsFailed.get()
                            if (done % 8 == 0 || done >= albumsToFetch.size) {
                                onProgress(done, albumsToFetch.size)
                            }
                        }
                    }
                }.joinAll()
            }
            albumCount = albumsDone.get()
            trackCount = tracksDone.get()
            failedAlbums = albumsFailed.get()
            }
            // Two server folders can expose the same file under different song and album
            // ids. Keep the best copy so the library lists one row per track.
            runCatching { dedupeServerTracks() }
            syncPlaylists()
            runCatching { topUpAutofillPlaylists() }
            // Rebuild the canonical links once per sync from the fresh track table. Local
            // links are preserved by the indexer, so a folder scan and a server sync never
            // overwrite each other.
            runCatching { canonicalLibrary.indexSubsonic() }

            SyncSummary(
                artists = allArtists.size,
                albums = albumCount,
                tracks = trackCount,
                failedAlbums = failedAlbums,
                pendingAlbums = runCatching { albumDao.countUnsynced() }.getOrDefault(0),
            )
        }
    }


    /**
     * One album's songs, retried only for the two throttling signals a Subsonic server or a
     * reverse proxy can send. Anything else is a miss for this run; the album stays
     * unsynced and the next run picks it up.
     */

    private data class SongBulk(val songs: List<SongDto>, val complete: Boolean)

    /**
     * Clears album sync stamps once per server when the bulk song listing has no genres.
     * The normal ALBUM_REFRESH_MS window would otherwise leave previously bulk-synced
     * albums without genres for up to six hours. The stamp is per base URL so switching
     * servers runs the backfill for the new catalog too.
     */
    private suspend fun backfillGenresOnce() {
        val baseUrl = runCatching { credentials.current()?.baseUrl }.getOrNull() ?: "default"
        val prefs = context.getSharedPreferences(SYNC_PREFS_NAME, Context.MODE_PRIVATE)
        val key = "genre_backfill_v1_$baseUrl"
        if (prefs.getBoolean(key, false)) return
        runCatching { albumDao.resetAllSynced() }
        prefs.edit().putBoolean(key, true).apply()
    }

    /**
     * Paged `search3` with an empty query: Navidrome/OpenSubsonic returns the whole song
     * table. If the server does not support an empty query or ignores `songOffset`, the
     * result is marked incomplete and the caller falls back to the per-album crawl.
     */
    private suspend fun fetchBulkSongs(): SongBulk {
        val collected = LinkedHashMap<String, SongDto>()
        var offset = 0
        repeat(MAX_SONG_PAGES) {
            val body = api.search3(
                urls.rest("search3"),
                query = "",
                songCount = SONG_PAGE_SIZE,
                albumCount = 0,
                artistCount = 0,
                songOffset = offset,
            ).validated()
            val page = body.searchResult3?.song.orEmpty()
                .filter { it.id.isNotBlank() && it.isDir != true }
            val before = collected.size
            page.forEach { song -> collected.putIfAbsent(song.id, song) }
            val added = collected.size - before
            if (page.isEmpty() || page.size < SONG_PAGE_SIZE) {
                return SongBulk(collected.values.toList(), complete = true)
            }
            if (added == 0) {
                // The server ignored songOffset: one page is not the library.
                return SongBulk(collected.values.toList(), complete = false)
            }
            offset += SONG_PAGE_SIZE
        }
        return SongBulk(collected.values.toList(), complete = false)
    }
    private suspend fun fetchAlbumDetail(albumId: String, gate: Semaphore): AlbumWithSongsDto? {
        repeat(ALBUM_DETAIL_ATTEMPTS) { attempt ->
            try {
                return gate.withPermit {
                    if (ALBUM_REQUEST_GAP_MS > 0) delay(ALBUM_REQUEST_GAP_MS)
                    api.getAlbum(urls.rest("getAlbum"), albumId).validated().album
                }
            } catch (error: Exception) {
                if (detailFailuresLogged.getAndIncrement() < 6) {
                    Log.w(
                        "DubTonicSync",
                        "getAlbum $albumId failed: ${error::class.simpleName}: ${error.message}",
                        error,
                    )
                }
                val throttled = (error as? SubsonicException)?.code == 50 ||
                    (error as? HttpException)?.code() == 429 ||
                    (error as? HttpException)?.code() == 503
                if (!throttled || attempt == ALBUM_DETAIL_ATTEMPTS - 1) return null
                delay(ALBUM_RETRY_BASE_MS * (attempt + 1))
            }
        }
        return null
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

    /** One paged album listing plus whether every page arrived. */
    private data class AlbumFetch(val albums: List<AlbumDto>, val complete: Boolean)

    /**
     * getAlbumList2 is the endpoint that actually supports offset/size, so a library of any
     * size is covered page by page. With folders selected, each folder is paged separately
     * because Subsonic accepts a single `musicFolderId` per request.
     */
    private suspend fun fetchAlbumList(folderIds: List<String>): AlbumFetch {
        if (folderIds.isEmpty()) return fetchAlbumPages(null)
        val collected = LinkedHashMap<String, AlbumDto>()
        var complete = true
        folderIds.forEach { folderId ->
            val part = fetchAlbumPages(folderId)
            part.albums.forEach { album -> collected.putIfAbsent(album.id, album) }
            if (!part.complete) complete = false
        }
        return AlbumFetch(collected.values.toList(), complete)
    }

    private suspend fun fetchAlbumPages(folderId: String?): AlbumFetch {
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
                    musicFolderId = folderId,
                ).validated()
            } catch (error: Exception) {
                return AlbumFetch(collected.values.toList(), complete = false)
            }
            val page = body.albumList2?.album.orEmpty().filter { it.id.isNotBlank() }
            val before = collected.size
            page.forEach { album -> collected.putIfAbsent(album.id, album) }
            val added = collected.size - before
            // End on a short page, an empty page, a page that only repeats ids already held
            // (server ignoring offset), or the page cap.
            if (page.isEmpty() || added == 0 || page.size < ALBUM_PAGE_SIZE) {
                return AlbumFetch(collected.values.toList(), complete = true)
            }
            offset += ALBUM_PAGE_SIZE
        }
        // Hitting the cap means the listing is not complete; never prune from it.
        return AlbumFetch(collected.values.toList(), complete = false)
    }

    /**
     * Removes albums (and their pure server tracks) that are no longer in the selected
     * folders. Downloads keep their rows and files, and local files are never touched.
     */
    private suspend fun pruneAlbumsOutside(keep: Set<String>) {
        val existing = albumDao.allIds()
        val stale = existing.filterNot { it in keep }
        stale.chunked(UPSERT_CHUNK_SIZE).forEach { chunk ->
            runCatching { trackDao.deleteServerTracksByAlbumIds(chunk) }
            runCatching { albumDao.deleteByIds(chunk) }
        }
    }


    /**
     * Collapses server-side duplicates that arrive under different ids (typically the same
     * album scanned from two folders). Metadata is the identity: title, artist, album and
     * whole-second duration. A downloaded copy outranks a stream, then bitrate and size.
     * Local files are never touched.
     */
    private suspend fun dedupeServerTracks() {
        // YouTube rows are a separate source, not a duplicate of the same server file.
        val serverTracks = trackDao.all().filter {
            it.localUri == null && !com.dubtonic.app.core.model.AudioSourceType.isYoutubeId(it.id)
        }
        if (serverTracks.size < 2) return
        val keepers = HashMap<String, TrackEntity>()
        val dropped = ArrayList<TrackEntity>()
        serverTracks.forEach { track ->
            val key = listOf(
                track.title.trim().lowercase(),
                track.artist.trim().lowercase(),
                track.album.trim().lowercase(),
                (track.durationMs / 1_000L).toString(),
            ).joinToString("\u0000")
            val current = keepers[key]
            if (current == null) {
                keepers[key] = track
            } else if (isBetterCopy(track, current)) {
                dropped += current
                keepers[key] = track
            } else {
                dropped += track
            }
        }
        if (dropped.isEmpty()) return
        val albumIds = HashSet<String>()
        dropped.forEach { track ->
            runCatching { trackDao.deleteById(track.id) }
            track.albumId?.let(albumIds::add)
        }
        albumIds.forEach { albumId ->
            runCatching {
                if (trackDao.countByAlbum(albumId) == 0) albumDao.deleteByIds(listOf(albumId))
            }
        }
    }

    private fun isBetterCopy(candidate: TrackEntity, current: TrackEntity): Boolean {
        val candidateDownloaded = candidate.localUri != null
        val currentDownloaded = current.localUri != null
        if (candidateDownloaded != currentDownloaded) return candidateDownloaded
        val candidateRate = candidate.bitrateKbps ?: 0
        val currentRate = current.bitrateKbps ?: 0
        if (candidateRate != currentRate) return candidateRate > currentRate
        return (candidate.sizeBytes ?: 0L) > (current.sizeBytes ?: 0L)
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
        // A pushed local playlist and its server twin share a remote id. Mirroring the server
        // copy would make it appear twice, so linked local playlists win.
        val linked = runCatching { playlistDao.linkedRemoteIds().toSet() }.getOrDefault(emptySet())
        val mirrors = playlists.filterNot { it.id in linked }
        runCatching { playlistDao.upsertAll(mirrors.map { it.toPlaylist().toEntity() }) }

        // Same bounded parallelism as albums: playlist entries are independent reads and
        // Room serialises the writes for us.
        val gate = Semaphore(PLAYLIST_FETCH_CONCURRENCY)
        coroutineScope {
            mirrors.map { playlist ->
                launch(Dispatchers.IO) {
                    val entries = try {
                        gate.withPermit {
                            api.getPlaylist(urls.rest("getPlaylist"), playlist.id)
                                .validated()
                                .playlist
                                ?.entry
                                .orEmpty()
                                .map { it.id }
                        }
                    } catch (error: Exception) {
                        return@launch
                    }
                    runCatching { playlistDao.replaceEntries(playlist.id, entries) }
                }
            }.joinAll()
        }
    }

    override suspend fun toggleFavorite(trackId: String, favorite: Boolean) {
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(trackId)
        // Resolve the actual tracks-table row: server row for server songs, the local file's
        // own row for on-device songs (even when the caller handed over the canonical id).
        val rowId = resolveRowId(trackId)
        if (rowId != null) trackDao.setFavorite(rowId, favorite) else trackDao.setFavorite(trackId, favorite)
        if (canonicalId != null) canonicalLibrary.setFavorite(canonicalId, favorite)
        // Download-favourites: a starred song is kept on the phone without a second tap.
        if (favorite && settings.settings.value.ui.downloadFavorites) {
            libraryScope.launch {
                runCatching { downloadTrack(trackId) }
            }
        }
    }

    override suspend fun setRating(trackId: String, rating: Float) {
        val halves = ratingToHalves(rating)
        val subsonicId = resolveSubsonicId(trackId)
        if (subsonicId == null) {
            // On-device files exist only on this phone, so their rating stays local.
            trackDao.setRating(resolveRowId(trackId) ?: trackId, halves)
            return
        }
        val previous = trackDao.byId(subsonicId)?.rating ?: 0
        trackDao.setRating(subsonicId, halves)
        val pushed = subsonicCall {
            api.setRating(urls.rest("setRating"), subsonicId, ratingToServerStars(halves)).validated()
        }
        // Keep the screen honest: if the server did not take it, show the old rating again.
        if (pushed is AppResult.Failure) trackDao.setRating(subsonicId, previous)
    }

    override suspend fun downloadTrack(trackId: String): AppResult<String> =
        withContext(Dispatchers.IO) {
            if (settings.settings.value.ui.privacyKillSwitch) {
                return@withContext AppResult.Failure(
                    AppError.Network("Privacy mode blocks external audio downloads")
                )
            }
            val downloadId = resolveSubsonicId(trackId)
                ?: return@withContext AppResult.Failure(
                    AppError.Subsonic(70, "Track not found")
                )
            val track = trackDao.byId(downloadId)?.toModel()
                ?: return@withContext AppResult.Failure(
                    AppError.Subsonic(70, "Track not found")
                )

            // Announce the transfer before the first byte so the pill and the notification
            // appear immediately instead of after the response headers arrive.
            publishProgress(DownloadProgress(trackId = trackId, title = track.title), force = true)

            try {
                val request = Request.Builder().url(urls.downloadUrl(downloadId)).build()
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
                    val extension = track.format?.takeIf { it.matches(SAFE_EXTENSION) } ?: "audio"
                    val target = File(directory, "${downloadId.safeFileName()}.$extension")
                    val temporary = File(directory, "${downloadId.safeFileName()}.part")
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
                        val conversion = settings.settings.value.downloads
                        val converted = if (
                            conversion.convert &&
                            conversion.codec != AudioCodec.ORIGINAL &&
                            ffmpeg.available
                        ) {
                            convertDownload(
                                trackId = trackId,
                                downloadId = downloadId,
                                track = track,
                                temporary = temporary,
                                directory = directory,
                                settings = conversion,
                            )
                        } else {
                            null
                        }
                        val finalTarget = converted?.file ?: target
                        if (converted == null) {
                            if (!temporary.renameTo(finalTarget)) {
                                temporary.copyTo(finalTarget, overwrite = true)
                            }
                        }
                        if (converted != null) {
                            trackDao.updateDownloadedAudioInfo(
                                id = downloadId,
                                format = converted.format,
                                kbps = converted.kbps,
                                sizeBytes = converted.sizeBytes,
                                sampleRate = converted.sampleRate,
                                channels = converted.channels,
                                bitsPerSample = converted.bitDepth,
                            )
                        }
                        val uri = Uri.fromFile(finalTarget).toString()
                        trackDao.markDownloaded(downloadId, uri)
                        // A re-download can switch extension (e.g. .flac -> .m4a); remove the
                        // old copy so the cache dial and eviction do not count a ghost.
                        track.localUri
                            ?.let(Uri::parse)
                            ?.path
                            ?.takeIf { it != finalTarget.absolutePath }
                            ?.let { File(it).delete() }
                        evictor.evictNow()
                        _downloadProgress.value = null
                        downloadNotifier.complete(track.title)
                        AppResult.Success(uri)
                    } finally {
                        temporary.delete()
                    }
                }
            } catch (error: IOException) {
                downloadNotifier.fail(track.title, error.message ?: "network error")
                AppResult.Failure(AppError.Network(error.message ?: "Download failed", error))
            } finally {
                _downloadProgress.value = null
            }
        }

    /** Facts about a converted download, written back to the track row. */
    private data class ConvertedAudio(
        val file: File,
        val format: String,
        val kbps: Int?,
        val sizeBytes: Long,
        val sampleRate: Int?,
        val channels: Int?,
        val bitDepth: Int?,
    )

    /**
     * Re-encodes the just-downloaded bytes. Returns null when FFmpeg is missing, the file is
     * already in the requested shape, or the encode failed; the caller then keeps the
     * original download instead of losing the song.
     */
    private suspend fun convertDownload(
        trackId: String,
        downloadId: String,
        track: Track,
        temporary: File,
        directory: File,
        settings: DownloadAudioSettings,
    ): ConvertedAudio? {
        val staging = File(directory, "${downloadId.safeFileName()}.converting")
        publishProgress(
            DownloadProgress(
                trackId = trackId,
                title = track.title,
                phase = DownloadPhase.CONVERTING,
            ),
            force = true,
        )
        return try {
            val outcome = ffmpeg.convert(
                input = temporary,
                output = staging,
                settings = settings,
                sourceFormat = track.format,
                sourceBitrateKbps = track.bitrateKbps,
                sourceSampleRateHz = track.sampleRateHz,
                sourceChannels = track.channels,
                sourceBitDepth = track.bitsPerSample,
                durationMs = track.durationMs,
            )
            if (outcome !is FfmpegEngine.Outcome.Success) {
                if (outcome is FfmpegEngine.Outcome.Failure) {
                    Log.w(TAG, "Download conversion failed for ${track.title}: ${outcome.message}")
                }
                return null
            }
            val target = File(
                directory,
                "${downloadId.safeFileName()}.${ffmpeg.extensionFor(settings.codec)}",
            )
            if (!staging.renameTo(target)) {
                staging.copyTo(target, overwrite = true)
            }
            ConvertedAudio(
                file = target,
                format = settings.codec.name.lowercase(),
                kbps = measuredKbps(target, track.durationMs),
                sizeBytes = target.length(),
                sampleRate = settings.sampleRateHz.takeIf { it > 0 } ?: track.sampleRateHz,
                channels = settings.channels.takeIf { it > 0 } ?: track.channels,
                bitDepth = settings.targetBitDepth(track.bitsPerSample),
            )
        } finally {
            staging.delete()
        }
    }

    /** Actual average bitrate of the saved file; used for lossless rows too. */
    private fun measuredKbps(file: File, durationMs: Long): Int? {
        if (durationMs <= 0L) return null
        return ((file.length() * 8L) / durationMs).toInt().takeIf { it > 0 }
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
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(trackId)
        val subsonicId = canonicalId?.let(index::subsonicIdOf)
            ?: trackId.takeIf { it.isSubsonicSourceKey() }
            ?: return
        // A local-only song has nothing to report. An offline server call would only fail,
        // so skip it and leave the scrobble timestamp untouched.
        if (!connectivity.isOnline()) return
        runCatching {
            subsonicCall {
                api.scrobble(urls.rest("scrobble"), subsonicId, submission = true).validated()
            }
        }
        if (canonicalId != null) canonicalLibrary.markScrobbled(canonicalId)
    }

    override suspend fun removeDownload(trackId: String) {
        val downloadId = resolveSubsonicId(trackId) ?: return
        val entity = trackDao.byId(downloadId) ?: return
        val path = entity.localUri?.let { Uri.parse(it).path }
        if (path != null) File(path).delete()
        trackDao.markNotDownloaded(downloadId)
    }

    private suspend fun resolveSubsonicId(trackId: String): String? {
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(trackId)
        return canonicalId?.let(index::subsonicIdOf)
            ?: trackId.takeIf { it.isSubsonicSourceKey() }
    }

    /**
     * Resolves a raw or canonical id to the concrete tracks-table row: server row first,
     * then a linked on-device file's own row, then a direct row id (YouTube/local/YTM rows).
     */
    private suspend fun resolveRowId(trackId: String): String? {
        canonicalLibrary.ensureLoaded()
        val index = canonicalLibrary.index.value
        val canonicalId = index.canonicalOf(trackId)
        return canonicalId?.let(index::subsonicIdOf)
            ?: canonicalId?.let(index::localSourceKeyOf)?.takeIf { trackDao.byId(it) != null }
            ?: trackId.takeIf { it.isSubsonicSourceKey() }
            ?: trackId.takeIf { trackDao.byId(it) != null }
    }

    private fun String.isSubsonicSourceKey(): Boolean =
        isNotBlank() &&
            !startsWith("content://") &&
            !startsWith("file://") &&
            !startsWith("/") &&
            !startsWith(CanonicalKeys.ID_PREFIX) &&
            !AudioSourceType.isYoutubeId(this)

    private fun String.safeFileName(): String = replace(UNSAFE_FILENAME, "_").take(120)

    private companion object {
        const val TAG = "DubTonicDownload"
        const val SYNC_PREFS_NAME = "subsonic_sync"
        const val ARTIST_PAGE_SIZE = 500
        const val ALBUM_PAGE_SIZE = 500
        const val MAX_ARTIST_PAGES = 20
        const val MAX_ALBUM_PAGES = 200
        const val UPSERT_CHUNK_SIZE = 500
        const val ALBUM_FETCH_CONCURRENCY = 1
        /** Details for an album are refreshed at most this often. */
        const val ALBUM_REFRESH_MS = 6L * 60L * 60L * 1_000L
        /** Roughly 66 album requests a minute, under a typical 100/min proxy limit. */
        const val ALBUM_REQUEST_GAP_MS = 900L
        const val ALBUM_DETAIL_ATTEMPTS = 2
        const val ALBUM_RETRY_BASE_MS = 8_000L
        /** Albums per run, sized to finish inside a WorkManager window. */
        const val ALBUM_BATCH = 450
        const val SONG_PAGE_SIZE = 500
        const val MAX_SONG_PAGES = 400
        const val PLAYLIST_FETCH_CONCURRENCY = 3
        const val COPY_BUFFER_BYTES = 256 * 1024
        const val PROGRESS_INTERVAL_MS = 200L
        const val PLAYLIST_COVER_LIMIT = 4
        const val REMOTE_CHUNK_SIZE = 200
        val SAFE_EXTENSION = Regex("[A-Za-z0-9]{1,8}")
        val UNSAFE_FILENAME = Regex("[^A-Za-z0-9._-]")
    }
}

private val WHITESPACE_SPLIT = Regex("\\s+")

internal fun String.toFtsQuery(): String =
    trim()
        .split(WHITESPACE_SPLIT)
        .asSequence()
        .filter { it.isNotBlank() }
        .map { token -> "\"" + token.replace("\"", "") + "\"*" }
        .joinToString(" ")
