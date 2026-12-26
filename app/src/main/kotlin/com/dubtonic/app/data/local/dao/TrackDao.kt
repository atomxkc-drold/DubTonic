package com.dubtonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.preserveLocalTrackState
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<TrackEntity>>

    /** One-shot snapshot for the canonical indexer after a sync. */
    @Query("SELECT * FROM tracks")
    suspend fun all(): List<TrackEntity>

    /** Row count only: the sync pill needs to know a library exists, not the rows themselves. */
    @Query("SELECT COUNT(*) FROM tracks")
    fun observeCount(): Flow<Int>

    /** YouTube rows the user marked as a favourite, for the heart in the YT lists. */
    @Query("SELECT id FROM tracks WHERE id LIKE 'yt:%' AND isFavorite = 1")
    fun observeYoutubeFavoriteIds(): Flow<List<String>>

    /** Recently played YouTube Music songs, newest first, for the YT Music home shelves. */
    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN play_stats s ON s.trackId = t.id
        WHERE t.id LIKE 'yt:%' AND s.lastPlayedAtMs > 0
        ORDER BY s.lastPlayedAtMs DESC
        LIMIT :limit
        """
    )
    fun observeYoutubeRecentlyPlayed(limit: Int): Flow<List<TrackEntity>>

    /** Favourite YouTube Music songs, for the Liked Songs shelf on the YT home. */
    @Query(
        """
        SELECT * FROM tracks
        WHERE id LIKE 'yt:%' AND isFavorite = 1
        ORDER BY title COLLATE NOCASE
        LIMIT :limit
        """
    )
    fun observeYoutubeFavorites(limit: Int): Flow<List<TrackEntity>>

    /** Downloads live under filesDir/downloads; this is the "cache" share of the dial. */
    @Query("SELECT COUNT(*) FROM tracks WHERE localUri LIKE '%/downloads/%'")
    fun observeDownloadCount(): Flow<Int>

    /** Total server-reported bytes of the downloaded cache, for the dial readout. */
    @Query(
        "SELECT COALESCE(SUM(sizeBytes), 0) FROM tracks " +
            "WHERE localUri LIKE '%/downloads/%'"
    )
    fun observeDownloadBytes(): Flow<Long>

    /** Server songs the user rated, highest first. On-device files are skipped: their rating stays on this phone. */
    @Query(
        """
        SELECT * FROM tracks
        WHERE rating > 0 AND (localUri IS NULL OR localUri <> id)
        ORDER BY rating DESC, title COLLATE NOCASE
        LIMIT :limit
        """
    )
    fun observeTopRated(limit: Int): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE localUri IS NOT NULL")
    suspend fun byLocalUriIsNotNull(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE localUri = :uri LIMIT 1")
    suspend fun byLocalUri(uri: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<TrackEntity>

    /**
     * ftsQuery must already be sanitized into a valid FTS4 expression, for example
     * `"dark"* "side"*`. Wildcards and quoting are applied by the repository.
     */
    @Query(
        """
        SELECT t.* FROM tracks t
        JOIN tracks_fts fts ON t.rowid = fts.rowid
        WHERE tracks_fts MATCH :ftsQuery
        ORDER BY t.title COLLATE NOCASE
        LIMIT :limit
        """
    )
    fun search(ftsQuery: String, limit: Int = 200): Flow<List<TrackEntity>>

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Transaction
    suspend fun upsertSynced(tracks: List<TrackEntity>) {
        tracks.chunked(500).forEach { chunk ->
            val existing = byIds(chunk.map { it.id }).associateBy { it.id }
            upsertAll(chunk.map { preserveLocalTrackState(it, existing[it.id]) })
        }
    }

    @Query("UPDATE tracks SET rating = :ratingHalves WHERE id = :id")
    suspend fun setRating(id: String, ratingHalves: Int)

    @Query("UPDATE tracks SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE tracks SET isDownloaded = 1, localUri = :localUri WHERE id = :id")
    suspend fun markDownloaded(id: String, localUri: String)

    /** Rewrites the codec facts after the bundled FFmpeg produced an offline copy. */
    @Query(
        "UPDATE tracks SET format = :format, bitrateKbps = :kbps, sizeBytes = :sizeBytes, " +
            "sampleRateHz = COALESCE(:sampleRate, sampleRateHz), " +
            "channels = COALESCE(:channels, channels), " +
            "bitsPerSample = COALESCE(:bitsPerSample, bitsPerSample) WHERE id = :id"
    )
    suspend fun updateDownloadedAudioInfo(
        id: String,
        format: String,
        kbps: Int?,
        sizeBytes: Long,
        sampleRate: Int?,
        channels: Int?,
        bitsPerSample: Int?,
    )

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    /** Drops pure server rows for removed albums; downloads and local files stay. */
    @Query("DELETE FROM tracks WHERE albumId IN (:ids) AND localUri IS NULL")
    suspend fun deleteServerTracksByAlbumIds(ids: List<String>)

    @Query("SELECT COUNT(*) FROM tracks WHERE albumId = :albumId")
    suspend fun countByAlbum(albumId: String): Int

    /** Replaces a YouTube video thumbnail with a release cover from MusicBrainz/iTunes. */
    @Query("UPDATE tracks SET coverArtId = :coverUrl WHERE id = :id")
    suspend fun updateCoverArt(id: String, coverUrl: String)

    /** Fills the real codec facts from the resolved YouTube adaptive stream. */
    @Query(
        "UPDATE tracks SET format = :format, bitrateKbps = :kbps, " +
            "sampleRateHz = COALESCE(:sampleRate, sampleRateHz), " +
            "channels = COALESCE(:channels, channels) WHERE id = :id"
    )
    suspend fun updateYoutubeStreamInfo(
        id: String,
        format: String,
        kbps: Int,
        sampleRate: Int?,
        channels: Int?,
    )

    @Query("UPDATE tracks SET isDownloaded = 0, localUri = NULL WHERE id = :id")
    suspend fun markNotDownloaded(id: String)

}
