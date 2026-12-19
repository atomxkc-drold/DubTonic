package com.dubtonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.dubtonic.app.core.model.PlaylistAddOutcome
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.PlaylistEntryEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

/** One cover-art id belonging to a playlist entry, used to build the cover collage. */
data class PlaylistCoverRow(
    val playlistId: String,
    val coverArtId: String,
)

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observeById(playlistId: String): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun byId(playlistId: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE isUserCreated = 1 ORDER BY name COLLATE NOCASE")
    fun observeUserPlaylists(): Flow<List<PlaylistEntity>>

    @Upsert
    suspend fun upsert(playlist: PlaylistEntity)

    @Upsert
    suspend fun upsertAll(playlists: List<PlaylistEntity>)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun delete(playlistId: String)

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun clearEntries(playlistId: String)

    @Upsert
    suspend fun upsertEntries(entries: List<PlaylistEntryEntity>)

    @Query(
        """
        SELECT t.* FROM tracks t
        JOIN playlist_entries e ON e.trackId = t.id
        WHERE e.playlistId = :playlistId
        ORDER BY e.position
        """
    )
    fun observeTracks(playlistId: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        JOIN playlist_entries e ON e.trackId = t.id
        WHERE e.playlistId = :playlistId
        ORDER BY e.position
        """
    )
    suspend fun tracks(playlistId: String): List<TrackEntity>

    /** Cover-art ids for every playlist, so the UI never runs one query per list. */
    @Query(
        """
        SELECT e.playlistId AS playlistId, t.coverArtId AS coverArtId
        FROM playlist_entries e
        JOIN tracks t ON t.id = e.trackId
        WHERE t.coverArtId IS NOT NULL AND TRIM(t.coverArtId) <> ''
        ORDER BY e.playlistId, e.position
        """
    )
    fun observeCoverRows(): Flow<List<PlaylistCoverRow>>

    @Query("SELECT id FROM tracks WHERE id IN (:ids)")
    suspend fun existingTrackIds(ids: List<String>): List<String>

    @Query("SELECT trackId FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position")
    suspend fun entryTrackIds(playlistId: String): List<String>

    @Query("SELECT * FROM playlist_entries WHERE playlistId = :playlistId ORDER BY position")
    suspend fun entries(playlistId: String): List<PlaylistEntryEntity>

    @Query("SELECT COUNT(*) FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun entryCount(playlistId: String): Int

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_entries WHERE playlistId = :playlistId")
    suspend fun maxPosition(playlistId: String): Int

    @Query(
        """
        UPDATE playlists SET
            songCount = (
                SELECT COUNT(*) FROM playlist_entries WHERE playlistId = :playlistId
            ),
            durationMs = (
                SELECT COALESCE(SUM(t.durationMs), 0)
                FROM playlist_entries e
                JOIN tracks t ON t.id = e.trackId
                WHERE e.playlistId = :playlistId
            ),
            updatedAtMs = :now
        WHERE id = :playlistId
        """
    )
    suspend fun refreshStats(playlistId: String, now: Long)

    /**
     * Adds tracks in order, skipping duplicates and respecting the playlist's max song
     * limit. Both the count check and the insert run in one transaction, so two rapid
     * adds cannot overshoot the limit.
     */
    @Transaction
    suspend fun addTracks(playlistId: String, trackIds: List<String>): PlaylistAddOutcome {
        val playlist = byId(playlistId)
            ?: return PlaylistAddOutcome(missingPlaylist = true)
        val existing = entryTrackIds(playlistId).toMutableSet()
        var current = existing.size
        var position = maxPosition(playlistId) + 1
        val now = System.currentTimeMillis()
        val additions = mutableListOf<PlaylistEntryEntity>()
        var duplicates = 0
        var blocked = 0
        val requested = trackIds.distinct().filter { it.isNotBlank() }
        if (requested.isEmpty()) return PlaylistAddOutcome()
        val knownTracks = existingTrackIds(requested).toHashSet()

        requested.forEach { trackId ->
            // A stale id (removed from the library) is skipped rather than failing the FK.
            if (trackId !in knownTracks) return@forEach
            if (!existing.add(trackId)) {
                duplicates++
                return@forEach
            }
            if (playlist.maxSongs > 0 && current >= playlist.maxSongs) {
                blocked++
                return@forEach
            }
            additions += PlaylistEntryEntity(
                playlistId = playlistId,
                trackId = trackId,
                position = position++,
                addedAtMs = now,
            )
            current++
        }

        if (additions.isNotEmpty()) {
            upsertEntries(additions)
            refreshStats(playlistId, now)
        }
        return PlaylistAddOutcome(
            added = additions.size,
            duplicates = duplicates,
            blockedByLimit = blocked,
        )
    }

    @Query("DELETE FROM playlist_entries WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun deleteTrackEntry(playlistId: String, trackId: String)

    @Transaction
    suspend fun removeTrack(playlistId: String, trackId: String) {
        deleteTrackEntry(playlistId, trackId)
        refreshStats(playlistId, System.currentTimeMillis())
    }

    /** Rewrites positions from an already-ordered id list, preserving each entry's added time. */
    @Transaction
    suspend fun reorder(playlistId: String, orderedTrackIds: List<String>) {
        val addedAt = entries(playlistId).associate { it.trackId to it.addedAtMs }
        val now = System.currentTimeMillis()
        clearEntries(playlistId)
        upsertEntries(
            orderedTrackIds.mapIndexed { index, trackId ->
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = index,
                    addedAtMs = addedAt.getOrDefault(trackId, now),
                )
            }
        )
        refreshStats(playlistId, now)
    }

    @Transaction
    suspend fun replaceEntries(playlistId: String, trackIds: List<String>) {
        clearEntries(playlistId)
        val now = System.currentTimeMillis()
        upsertEntries(
            trackIds.mapIndexed { index, trackId ->
                PlaylistEntryEntity(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = index,
                    addedAtMs = now,
                )
            }
        )
    }

    @Query("UPDATE playlists SET coverImagePath = :path, updatedAtMs = :now WHERE id = :playlistId")
    suspend fun updateCover(playlistId: String, path: String?, now: Long)

    @Query(
        """
        UPDATE playlists
        SET remoteId = :remoteId, lastPushedAtMs = :pushedAtMs
        WHERE id = :playlistId
        """
    )
    suspend fun updateRemote(playlistId: String, remoteId: String, pushedAtMs: Long)

    /** Server playlists already linked to a local playlist are not mirrored a second time. */
    @Query("SELECT remoteId FROM playlists WHERE remoteId IS NOT NULL")
    suspend fun linkedRemoteIds(): List<String>

    @Query(
        """
        SELECT * FROM playlists
        WHERE isUserCreated = 1 AND autofill = 1 AND maxSongs > 0
        ORDER BY name COLLATE NOCASE
        """
    )
    suspend fun autofillPlaylists(): List<PlaylistEntity>

    /**
     * Best unplayed-first candidates for autofill: most played first, then newest additions.
     * Genre matching is case-insensitive; a null genre matches everything.
     */
    @Query(
        """
        SELECT t.* FROM tracks t
        LEFT JOIN play_stats p ON p.trackId = t.id
        WHERE (:genre IS NULL OR LOWER(TRIM(COALESCE(t.genre, ''))) = LOWER(TRIM(:genre)))
          AND t.id NOT IN (
              SELECT e.trackId FROM playlist_entries e WHERE e.playlistId = :playlistId
          )
        ORDER BY COALESCE(p.playCount, 0) DESC, t.addedAtMs DESC
        LIMIT :limit
        """
    )
    suspend fun autofillCandidates(
        playlistId: String,
        genre: String?,
        limit: Int,
    ): List<TrackEntity>
}
