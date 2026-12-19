package com.dubtonic.app.core.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dubtonic.app.data.local.MusicDatabase
import com.dubtonic.app.data.local.dao.AlbumDao
import com.dubtonic.app.data.local.dao.ArtistDao
import com.dubtonic.app.data.local.dao.ArtistProfileDao
import com.dubtonic.app.data.local.dao.CanonicalDao
import com.dubtonic.app.data.local.dao.PlayStatsDao
import com.dubtonic.app.data.local.dao.PlaylistDao
import com.dubtonic.app.data.local.dao.SmartPlaylistDao
import com.dubtonic.app.data.local.dao.TrackDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /** v2 adds per-track star rating; keeps downloads, favorites and playlists. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN rating INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** v3 indexes the download columns used by eviction and offline lookups. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS index_tracks_localUri ON tracks (localUri)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_tracks_isDownloaded ON tracks (isDownloaded)"
            )
        }
    }

    /** v4 adds the play history table that feeds History, Top 10 and Discover. */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `play_stats` (" +
                    "`trackId` TEXT NOT NULL, " +
                    "`playCount` INTEGER NOT NULL, " +
                    "`lastPlayedAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`trackId`))"
            )
        }
    }

    /** v5 caches the server play count used by the User Plays Music Dial lens. */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN serverPlayCount INTEGER NOT NULL DEFAULT 0")
        }
    }

    /** v6 stores the source bit depth so 24-bit Hi-Res detection survives a sync. */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN bitsPerSample INTEGER")
        }
    }

    /**
     * v7 adds MusicBrainz ids for exact metadata lookups and the cached artist profile
     * table (portrait, fanart, biography) that keeps artist pages instant and offline.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE artists ADD COLUMN musicBrainzId TEXT")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `artist_profiles` (" +
                    "`artistId` TEXT NOT NULL, " +
                    "`nameKey` TEXT NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`sourceId` TEXT, " +
                    "`sourceName` TEXT, " +
                    "`thumbUrl` TEXT, " +
                    "`cutoutUrl` TEXT, " +
                    "`fanartUrl` TEXT, " +
                    "`bio` TEXT, " +
                    "`country` TEXT, " +
                    "`members` INTEGER, " +
                    "`genre` TEXT, " +
                    "`fetchedAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`artistId`))"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_artist_profiles_nameKey " +
                    "ON artist_profiles (nameKey)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_artist_profiles_fetchedAtMs " +
                    "ON artist_profiles (fetchedAtMs)"
            )
        }
    }

    /**
     * v8 makes playlists user-editable: genre/autofill/limit/custom cover metadata and the
     * optional Subsonic link. Existing rows stay server mirrors (isUserCreated = 0).
     */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE playlists ADD COLUMN genre TEXT")
            db.execSQL("ALTER TABLE playlists ADD COLUMN autofill INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE playlists ADD COLUMN maxSongs INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE playlists ADD COLUMN coverImagePath TEXT")
            db.execSQL("ALTER TABLE playlists ADD COLUMN isUserCreated INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE playlists ADD COLUMN remoteId TEXT")
            db.execSQL("ALTER TABLE playlists ADD COLUMN createdAtMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE playlists ADD COLUMN lastPushedAtMs INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_playlists_remoteId " +
                    "ON playlists (remoteId)"
            )
        }
    }

    /**
     * v9 adds the play timeline SoundPulse reads. Existing play_stats counters stay as the
     * all-time baseline; the new table starts recording from this build onward.
     */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `play_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`trackId` TEXT NOT NULL, " +
                    "`playedAtMs` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_play_events_trackId` " +
                    "ON `play_events` (`trackId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_play_events_playedAtMs` " +
                    "ON `play_events` (`playedAtMs`)"
            )
        }
    }

    /**
     * v10 adds the canonical identity layer: one row per logical song plus one link row per
     * playable source. Existing Subsonic rows are indexed lazily on the next sync/scan, so
     * the migration only creates the empty tables.
     */
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `canonical_tracks` (" +
                    "`canonicalId` TEXT NOT NULL, " +
                    "`explicitLinkKey` TEXT, " +
                    "`title` TEXT NOT NULL, " +
                    "`artist` TEXT NOT NULL, " +
                    "`album` TEXT NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`year` INTEGER, " +
                    "`genre` TEXT, " +
                    "`coverArtId` TEXT, " +
                    "`artworkUri` TEXT, " +
                    "`playCount` INTEGER NOT NULL, " +
                    "`lastPlayedEpochMs` INTEGER NOT NULL, " +
                    "`isFavorite` INTEGER NOT NULL, " +
                    "`lastScrobbledAtMs` INTEGER NOT NULL, " +
                    "`updatedAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`canonicalId`))"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_canonical_tracks_explicitLinkKey` " +
                    "ON `canonical_tracks` (`explicitLinkKey`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_canonical_tracks_title` " +
                    "ON `canonical_tracks` (`title`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `track_source_links` (" +
                    "`canonicalId` TEXT NOT NULL, " +
                    "`sourceType` TEXT NOT NULL, " +
                    "`sourceKey` TEXT NOT NULL, " +
                    "`uri` TEXT, " +
                    "`filePath` TEXT, " +
                    "`format` TEXT, " +
                    "`bitrateKbps` INTEGER, " +
                    "`sampleRateHz` INTEGER, " +
                    "`bitsPerSample` INTEGER, " +
                    "`channels` INTEGER, " +
                    "`suffix` TEXT, " +
                    "`sizeBytes` INTEGER, " +
                    "`coverArtId` TEXT, " +
                    "`artworkUri` TEXT, " +
                    "`albumId` TEXT, " +
                    "`artistId` TEXT, " +
                    "`title` TEXT NOT NULL, " +
                    "`artist` TEXT NOT NULL, " +
                    "`album` TEXT NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`year` INTEGER, " +
                    "`genre` TEXT, " +
                    "`trackNumber` INTEGER, " +
                    "`discNumber` INTEGER, " +
                    "`addedAtMs` INTEGER NOT NULL, " +
                    "`linkedAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`canonicalId`, `sourceType`))"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_track_source_links_sourceKey` " +
                    "ON `track_source_links` (`sourceKey`)"
            )
        }
    }

    /** v11 adds saved Playlist Maker mixes as JSON definitions. */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `smart_playlists` (" +
                    "`id` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`definitionJson` TEXT NOT NULL, " +
                    "`createdAtMs` INTEGER NOT NULL, " +
                    "`updatedAtMs` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
        }
    }

    /**
     * v12 re-scales `tracks.rating` into half-star units (0..10, 9 = 4.5 stars) so a song can
     * carry a half star. Only the stored values change — the column keeps its INTEGER type,
     * so no table rebuild and no FTS trigger churn is needed.
     */
    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("UPDATE tracks SET rating = rating * 2 WHERE rating > 0")
            db.execSQL("UPDATE tracks SET rating = 0 WHERE rating < 0 OR rating > 10")
        }
    }

    /**
     * v13 caches the extra OpenSubsonic song metadata (BPM, moods, MusicBrainz/ISRC ids,
     * release date, display artist, explicit flag) so the track info dialog can show it
     * offline instead of re-fetching every song.
     */
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tracks ADD COLUMN bpm REAL")
            db.execSQL("ALTER TABLE tracks ADD COLUMN comment TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN moods TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN genres TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN musicBrainzId TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN isrc TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN displayArtist TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN releaseDate TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN explicitStatus TEXT")
            db.execSQL("ALTER TABLE tracks ADD COLUMN discSubtitle TEXT")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): MusicDatabase = Room.databaseBuilder(
        context,
        MusicDatabase::class.java,
        MusicDatabase.NAME,
    )
        .addMigrations(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
        )
        .addCallback(
            object : RoomDatabase.Callback() {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    // Refresh the planner's statistics after a large sync. Cheap, and it keeps
                    // the FTS and rating queries from falling back to scans on big libraries.
                    runCatching { db.execSQL("PRAGMA optimize") }
                }
            },
        )
        .build()

    @Provides
    fun provideTrackDao(database: MusicDatabase): TrackDao = database.trackDao()

    @Provides
    fun provideAlbumDao(database: MusicDatabase): AlbumDao = database.albumDao()

    @Provides
    fun provideArtistDao(database: MusicDatabase): ArtistDao = database.artistDao()

    @Provides
    fun provideArtistProfileDao(database: MusicDatabase): ArtistProfileDao =
        database.artistProfileDao()

    @Provides
    fun providePlaylistDao(database: MusicDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun providePlayStatsDao(database: MusicDatabase): PlayStatsDao = database.playStatsDao()

    @Provides
    fun provideCanonicalDao(database: MusicDatabase): CanonicalDao = database.canonicalDao()

    @Provides
    fun provideSmartPlaylistDao(database: MusicDatabase): SmartPlaylistDao =
        database.smartPlaylistDao()
}
