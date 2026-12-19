package com.dubtonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import com.dubtonic.app.data.local.entity.PlayStatsEntity
import com.dubtonic.app.data.local.entity.PlaylistEntryEntity
import com.dubtonic.app.data.local.entity.SmartPlaylistEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.smart.SmartRow
import kotlinx.coroutines.flow.Flow

@Dao
interface SmartPlaylistDao {

    @Query("SELECT * FROM smart_playlists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<SmartPlaylistEntity>>

    @Query("SELECT * FROM smart_playlists WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): SmartPlaylistEntity?

    @Upsert
    suspend fun upsert(playlist: SmartPlaylistEntity)

    @Query("DELETE FROM smart_playlists WHERE id = :id")
    suspend fun delete(id: String)

    /**
     * Runs a compiled mix query built by [com.dubtonic.app.data.smart.SmartMixCompiler].
     * Observed tables cover everything a rule can read, so the preview refreshes when a
     * play is recorded or a track is added to a playlist.
     */
    @RawQuery(
        observedEntities = [
            TrackEntity::class,
            PlayStatsEntity::class,
            PlaylistEntryEntity::class,
        ],
    )
    fun observeRows(query: SupportSQLiteQuery): Flow<List<SmartRow>>

    @RawQuery(
        observedEntities = [
            TrackEntity::class,
            PlayStatsEntity::class,
            PlaylistEntryEntity::class,
        ],
    )
    suspend fun fetchRows(query: SupportSQLiteQuery): List<SmartRow>
}
