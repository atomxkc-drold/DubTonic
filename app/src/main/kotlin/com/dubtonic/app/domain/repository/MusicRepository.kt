package com.dubtonic.app.domain.repository

import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.core.model.PlayEvent
import com.dubtonic.app.core.model.PlayStat
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.PlaylistAddOutcome
import com.dubtonic.app.core.model.PlaybackResolution
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.core.result.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class SyncSummary(
    val artists: Int,
    val albums: Int,
    val tracks: Int,
    /** Albums whose detail request failed this run; the next sync retries them. */
    val failedAlbums: Int = 0,
    /** Albums still waiting for their songs after this run. */
    val pendingAlbums: Int = 0,
)

/** The editable fields of a user-created playlist. */
data class PlaylistSpec(
    val name: String,
    val genre: String? = null,
    val autofill: Boolean = false,
    val maxSongs: Int = 0,
)

interface MusicRepository {
    fun observeTracks(): Flow<List<Track>>

    /** One-shot copy for background work that cannot wait for a live subscription. */
    suspend fun tracksSnapshot(): List<Track>

    /** Number of synced track rows, so screens can tell "never synced" from "re-sync". */
    fun observeTrackCount(): Flow<Int>

    /** Songs downloaded into the on-device cache, for the collection dial. */
    fun observeDownloadCount(): Flow<Int>

    /** Bytes held by downloaded songs, the cache slice of the dial. */
    fun observeDownloadBytes(): Flow<Long>

    fun observeAlbums(): Flow<List<Album>>

    fun observeArtists(): Flow<List<Artist>>

    fun observePlaylists(): Flow<List<Playlist>>

    /** Only playlists created on this device, which are valid add-to-playlist targets. */
    fun observeUserPlaylists(): Flow<List<Playlist>>

    fun observePlaylist(playlistId: String): Flow<Playlist?>

    fun observePlaylistTracks(playlistId: String): Flow<List<Track>>

    fun serverConfigured(): Boolean

    /** Creates an empty local playlist and returns its id. */
    suspend fun createPlaylist(spec: PlaylistSpec): String

    /** Updates metadata only. Cover replacement goes through [setPlaylistCover]. */
    suspend fun updatePlaylist(playlistId: String, spec: PlaylistSpec): Boolean

    /**
     * Deletes a local playlist. When [deleteRemote] is true and the playlist is linked,
     * the server copy is removed first; a remote failure still removes the local row and
     * is reported to the caller.
     */
    suspend fun deletePlaylist(playlistId: String, deleteRemote: Boolean): AppResult<Unit>

    suspend fun addTracksToPlaylist(
        playlistId: String,
        trackIds: List<String>,
    ): PlaylistAddOutcome

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    suspend fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int)

    suspend fun setPlaylistCover(playlistId: String, path: String?)

    /** Creates or updates the linked Subsonic playlist and returns its server id. */
    suspend fun pushPlaylist(playlistId: String): AppResult<String>

    /** UTF-8 .m3u8 text for the playlist, with stream links or local file paths. */
    suspend fun exportPlaylistM3u8(playlistId: String): AppResult<String>

    /** Local play counts keyed by track id. */
    fun observePlayCounts(): Flow<Map<String, Int>>

    /** One row per track start since this build started recording the timeline. */
    fun observePlayEvents(): Flow<List<PlayEvent>>

    /** All-time counters and last-played timestamps for every track with history. */
    fun observePlayStats(): Flow<List<PlayStat>>

    /** Tracks ordered by how often they were started, most played first. */
    fun observeTopPlayed(limit: Int): Flow<List<Track>>

    /** Tracks ordered by the last time they were started, newest first. */
    fun observeRecentlyPlayed(limit: Int): Flow<List<Track>>

    /** Tracks that were never started, newest additions first. */
    fun observeNeverPlayed(limit: Int): Flow<List<Track>>

    /** Server songs with the highest rating, best first. */
    fun observeTopRated(limit: Int): Flow<List<Track>>

    /** Counts a track start for History, Top 10 and Discover. */
    suspend fun recordPlay(trackId: String)

    fun search(query: String): Flow<List<Track>>

    suspend fun track(id: String): Track?

    fun observeTrack(id: String): Flow<Track?>

    /** [rating] is 0..5 in half-star steps; 0 clears it. */
    suspend fun setRating(trackId: String, rating: Float)

    /**
     * Resolves a queue media id (canonical, raw Subsonic or raw local URI) to a concrete
     * URI plus the source that was chosen. Preference order lives in the implementation.
     */
    suspend fun resolvePlayback(mediaId: String): AppResult<PlaybackResolution>

    /**
     * Pulls the server library into Room. [onProgress] receives completed albums and the
     * number queued for this run, so a long first crawl can show real progress.
     */
    suspend fun syncLibrary(
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): AppResult<SyncSummary>

    suspend fun toggleFavorite(trackId: String, favorite: Boolean)

    suspend fun downloadTrack(trackId: String): AppResult<String>

    /** Bytes written by the running download, or null when nothing is downloading. */
    val downloadProgress: StateFlow<DownloadProgress?>

    suspend fun removeDownload(trackId: String)

    /** Reports a completed play to the Subsonic server (scrobble). Best effort. */
    suspend fun scrobble(trackId: String)
}
