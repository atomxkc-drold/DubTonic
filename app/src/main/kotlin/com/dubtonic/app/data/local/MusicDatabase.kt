package com.dubtonic.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dubtonic.app.data.local.dao.AlbumDao
import com.dubtonic.app.data.local.dao.ArtistDao
import com.dubtonic.app.data.local.dao.PlayStatsDao
import com.dubtonic.app.data.local.dao.PlaylistDao
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.AlbumEntity
import com.dubtonic.app.data.local.entity.ArtistEntity
import com.dubtonic.app.data.local.entity.PlayStatsEntity
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.PlaylistEntryEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.entity.TrackFtsEntity

@Database(
    entities = [
        TrackEntity::class,
        TrackFtsEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        PlayStatsEntity::class,
    ],
    version = MusicDatabase.VERSION,
    exportSchema = true,
)
abstract class MusicDatabase : RoomDatabase() {

    abstract fun trackDao(): TrackDao

    abstract fun albumDao(): AlbumDao

    abstract fun artistDao(): ArtistDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun playStatsDao(): PlayStatsDao

    companion object {
        const val VERSION: Int = 6
        const val NAME: String = "harness_music.db"
    }
}
