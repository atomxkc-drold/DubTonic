package com.dubtonic.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.dubtonic.app.data.local.entity.CanonicalTrackEntity
import com.dubtonic.app.data.local.entity.TrackSourceLinkEntity

/** Persistence for the canonical identity layer. */
@Dao
interface CanonicalDao {

    @Query("SELECT * FROM canonical_tracks")
    suspend fun all(): List<CanonicalTrackEntity>

    @Query("SELECT * FROM canonical_tracks WHERE canonicalId = :canonicalId LIMIT 1")
    suspend fun byId(canonicalId: String): CanonicalTrackEntity?

    @Query("SELECT * FROM track_source_links")
    suspend fun allLinks(): List<TrackSourceLinkEntity>

    @Query("SELECT * FROM track_source_links WHERE canonicalId = :canonicalId")
    suspend fun linksFor(canonicalId: String): List<TrackSourceLinkEntity>

    @Query("SELECT * FROM track_source_links WHERE sourceKey = :sourceKey LIMIT 1")
    suspend fun linkForSource(sourceKey: String): TrackSourceLinkEntity?

    @Upsert
    suspend fun upsertAll(tracks: List<CanonicalTrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<TrackSourceLinkEntity>)

    @Query("DELETE FROM track_source_links")
    suspend fun deleteAllLinks()

    @Query(
        "DELETE FROM track_source_links " +
            "WHERE canonicalId = :canonicalId AND sourceType = :sourceType"
    )
    suspend fun deleteLink(canonicalId: String, sourceType: String)

    @Query("DELETE FROM canonical_tracks WHERE canonicalId = :canonicalId")
    suspend fun deleteTrack(canonicalId: String)

    @Query(
        "DELETE FROM canonical_tracks " +
            "WHERE canonicalId NOT IN (SELECT canonicalId FROM track_source_links)"
    )
    suspend fun deleteOrphanTracks()

    @Query("UPDATE canonical_tracks SET isFavorite = :favorite WHERE canonicalId = :canonicalId")
    suspend fun setFavorite(canonicalId: String, favorite: Boolean)

    @Query(
        "UPDATE canonical_tracks " +
            "SET playCount = playCount + 1, lastPlayedEpochMs = :nowMs " +
            "WHERE canonicalId = :canonicalId"
    )
    suspend fun bumpPlay(canonicalId: String, nowMs: Long): Int

    @Query(
        "UPDATE canonical_tracks SET lastScrobbledAtMs = :nowMs " +
            "WHERE canonicalId = :canonicalId"
    )
    suspend fun markScrobbled(canonicalId: String, nowMs: Long)

    @Query(
        "UPDATE canonical_tracks SET explicitLinkKey = :linkKey " +
            "WHERE canonicalId = :canonicalId"
    )
    suspend fun setExplicitLinkKey(canonicalId: String, linkKey: String?)
}
