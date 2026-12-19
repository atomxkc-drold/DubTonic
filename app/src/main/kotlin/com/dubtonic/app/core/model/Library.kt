package com.dubtonic.app.core.model

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val coverArtId: String?,
    val songCount: Int,
    val durationMs: Long,
    val year: Int?,
    val addedAtMs: Long = 0,
    val lastSyncedAtMs: Long = 0,
    val isFavorite: Boolean = false,
)

data class Artist(
    val id: String,
    val name: String,
    val albumCount: Int,
    val coverArtId: String? = null,
    val isFavorite: Boolean = false,
    /** MusicBrainz artist id from OpenSubsonic, used for exact metadata lookups. */
    val musicBrainzId: String? = null,
)

data class Playlist(
    val id: String,
    val name: String,
    val owner: String? = null,
    val songCount: Int = 0,
    val durationMs: Long = 0,
    val isPublic: Boolean = false,
    val updatedAtMs: Long = 0,
    /** Autofill genre; null means every genre. */
    val genre: String? = null,
    val autofill: Boolean = false,
    /** 0 means no limit. */
    val maxSongs: Int = 0,
    /** App-private file for a user-chosen cover; null means build a collage from entries. */
    val coverImagePath: String? = null,
    /** True for playlists created on this device, false for server mirrors. */
    val isUserCreated: Boolean = false,
    /** Subsonic playlist id once this local playlist has been pushed. */
    val remoteId: String? = null,
    val createdAtMs: Long = 0,
    val lastPushedAtMs: Long = 0,
    /** Up to four cover-art ids from the playlist entries, in playlist order. */
    val coverArtIds: List<String> = emptyList(),
) {
    val needsServerPush: Boolean
        get() = remoteId != null && updatedAtMs > lastPushedAtMs

    val isFull: Boolean
        get() = maxSongs > 0 && songCount >= maxSongs
}

/** Result of adding one or more tracks to a playlist. */
data class PlaylistAddOutcome(
    val added: Int = 0,
    val duplicates: Int = 0,
    val blockedByLimit: Int = 0,
    val missingPlaylist: Boolean = false,
) {
    val changed: Boolean get() = added > 0
}

/** Track row prepared for an .m3u8 export. */
data class PlaylistExportTrack(
    val title: String,
    val artist: String,
    val durationMs: Long,
    /** Stream URL or local file path. */
    val location: String,
)
