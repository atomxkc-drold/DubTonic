package com.dubtonic.app.data.local

import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.entity.AlbumEntity
import com.dubtonic.app.data.local.entity.ArtistEntity
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.TrackEntity

fun TrackEntity.toModel(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    artistId = artistId,
    durationMs = durationMs,
    trackNumber = trackNumber,
    discNumber = discNumber,
    year = year,
    genre = genre,
    bitrateKbps = bitrateKbps,
    sampleRateHz = sampleRateHz,
    bitsPerSample = bitsPerSample,
    channels = channels,
    format = format,
    sizeBytes = sizeBytes,
    coverArtId = coverArtId,
    isFavorite = isFavorite,
    rating = rating,
    serverPlayCount = serverPlayCount,
    isDownloaded = isDownloaded,
    localUri = localUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
)

fun Track.toEntity(rowId: Long = stableRowId(id)): TrackEntity = TrackEntity(
    rowId = rowId,
    id = id,
    title = title,
    artist = artist,
    album = album,
    albumId = albumId,
    artistId = artistId,
    durationMs = durationMs,
    trackNumber = trackNumber,
    discNumber = discNumber,
    year = year,
    genre = genre,
    bitrateKbps = bitrateKbps,
    sampleRateHz = sampleRateHz,
    bitsPerSample = bitsPerSample,
    channels = channels,
    format = format,
    sizeBytes = sizeBytes,
    coverArtId = coverArtId,
    isFavorite = isFavorite,
    rating = rating,
    serverPlayCount = serverPlayCount,
    isDownloaded = isDownloaded,
    localUri = localUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
)

internal fun preserveLocalTrackState(incoming: TrackEntity, current: TrackEntity?): TrackEntity =
    if (current == null) incoming else incoming.copy(
        isFavorite = current.isFavorite,
        rating = current.rating,
        serverPlayCount = maxOf(incoming.serverPlayCount, current.serverPlayCount),
        isDownloaded = current.isDownloaded,
        localUri = current.localUri,
        replayGainTrackDb = current.replayGainTrackDb,
        replayGainAlbumDb = current.replayGainAlbumDb,
        addedAtMs = current.addedAtMs,
    )

fun AlbumEntity.toModel(): Album = Album(
    id = id,
    name = name,
    artist = artist,
    artistId = artistId,
    coverArtId = coverArtId,
    songCount = songCount,
    durationMs = durationMs,
    year = year,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
    isFavorite = isFavorite,
)

fun Album.toEntity(rowId: Long = stableRowId(id)): AlbumEntity = AlbumEntity(
    rowId = rowId,
    id = id,
    name = name,
    artist = artist,
    artistId = artistId,
    coverArtId = coverArtId,
    songCount = songCount,
    durationMs = durationMs,
    year = year,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
    isFavorite = isFavorite,
)

fun ArtistEntity.toModel(): Artist = Artist(
    id = id,
    name = name,
    albumCount = albumCount,
    coverArtId = coverArtId,
    isFavorite = isFavorite,
)

fun Artist.toEntity(rowId: Long = stableRowId(id)): ArtistEntity = ArtistEntity(
    rowId = rowId,
    id = id,
    name = name,
    albumCount = albumCount,
    coverArtId = coverArtId,
    isFavorite = isFavorite,
)

fun PlaylistEntity.toModel(): Playlist = Playlist(
    id = id,
    name = name,
    owner = owner,
    songCount = songCount,
    durationMs = durationMs,
    isPublic = isPublic,
    updatedAtMs = updatedAtMs,
)

fun Playlist.toEntity(): PlaylistEntity = PlaylistEntity(
    id = id,
    name = name,
    owner = owner,
    songCount = songCount,
    durationMs = durationMs,
    isPublic = isPublic,
    updatedAtMs = updatedAtMs,
)
