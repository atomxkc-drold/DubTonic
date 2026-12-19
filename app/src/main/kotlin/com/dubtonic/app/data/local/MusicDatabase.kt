package com.dubtonic.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dubtonic.app.data.local.dao.AlbumDao
import com.dubtonic.app.data.local.dao.ArtistDao
import com.dubtonic.app.data.local.dao.ArtistProfileDao
import com.dubtonic.app.data.local.dao.CanonicalDao
import com.dubtonic.app.data.local.dao.PlayStatsDao
import com.dubtonic.app.data.local.dao.PlaylistDao
import com.dubtonic.app.data.local.dao.SmartPlaylistDao
import com.dubtonic.app.data.local.dao.TrackDao
import com.dubtonic.app.data.local.entity.AlbumEntity
import com.dubtonic.app.data.local.entity.ArtistEntity
import com.dubtonic.app.data.local.entity.ArtistProfileEntity
import com.dubtonic.app.data.local.entity.CanonicalTrackEntity
import com.dubtonic.app.data.local.entity.PlayEventEntity
import com.dubtonic.app.data.local.entity.PlayStatsEntity
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.PlaylistEntryEntity
import com.dubtonic.app.data.local.entity.SmartPlaylistEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import com.dubtonic.app.data.local.entity.TrackFtsEntity
import com.dubtonic.app.data.local.entity.TrackSourceLinkEntity

@Database(
    entities = [
        TrackEntity::class,
        TrackFtsEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        ArtistProfileEntity::class,
        PlaylistEntity::class,
        PlaylistEntryEntity::class,
        PlayStatsEntity::class,
        PlayEventEntity::class,
        CanonicalTrackEntity::class,
        TrackSourceLinkEntity::class,
        SmartPlaylistEntity::class,
    ],
    version = MusicDatabase.VERSION,
    exportSchema = true,
)
abstract class MusicDatabase : RoomDatabase() {

    abstract fun trackDao(): TrackDao

    abstract fun albumDao(): AlbumDao

    abstract fun artistDao(): ArtistDao

    abstract fun artistProfileDao(): ArtistProfileDao

    abstract fun playlistDao(): PlaylistDao

    abstract fun playStatsDao(): PlayStatsDao

    abstract fun canonicalDao(): CanonicalDao

    abstract fun smartPlaylistDao(): SmartPlaylistDao

    companion object {
        const val VERSION: Int = 13
        const val NAME: String = "harness_music.db"
    }
}
