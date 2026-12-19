package com.dubtonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.dubtonic.app.data.local.entity.AlbumEntity
import com.dubtonic.app.data.local.entity.ArtistEntity
import com.dubtonic.app.data.local.entity.ArtistProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumDao {

    @Query("SELECT * FROM albums ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): AlbumEntity?

    /** Every album id, used to prune folders the user no longer includes. */
    @Query("SELECT id FROM albums")
    suspend fun allIds(): List<String>

    @Upsert
    suspend fun upsertAll(albums: List<AlbumEntity>)

    @Query("DELETE FROM albums WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface ArtistDao {

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): ArtistEntity?

    @Upsert
    suspend fun upsertAll(artists: List<ArtistEntity>)

    @Query("DELETE FROM artists WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)
}

@Dao
interface ArtistProfileDao {

    @Query("SELECT * FROM artist_profiles WHERE artistId = :artistId LIMIT 1")
    suspend fun byId(artistId: String): ArtistProfileEntity?

    @Query("SELECT * FROM artist_profiles WHERE artistId = :artistId LIMIT 1")
    fun observe(artistId: String): Flow<ArtistProfileEntity?>

    @Query("SELECT * FROM artist_profiles WHERE artistId IN (:ids)")
    suspend fun byIds(ids: List<String>): List<ArtistProfileEntity>

    @Query("SELECT * FROM artist_profiles WHERE status = 'found'")
    fun observeAllFound(): Flow<List<ArtistProfileEntity>>

    @Upsert
    suspend fun upsert(profile: ArtistProfileEntity)

    @Query("DELETE FROM artist_profiles WHERE artistId IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    /** Drops every cached profile, used when the metadata source changes. */
    @Query("DELETE FROM artist_profiles")
    suspend fun clear()
}
