package com.dubtonic.app.data.local

import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.ArtistProfile
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.entity.AlbumEntity
import com.dubtonic.app.data.local.entity.ArtistEntity
import com.dubtonic.app.data.local.entity.ArtistProfileEntity
import com.dubtonic.app.data.local.entity.PlaylistEntity
import com.dubtonic.app.data.local.entity.TrackEntity
import kotlin.math.roundToInt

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
    rating = ratingFromHalves(rating),
    serverPlayCount = serverPlayCount,
    isDownloaded = isDownloaded,
    localUri = localUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
    bpm = bpm,
    comment = comment,
    moods = moods,
    genres = genres,
    musicBrainzId = musicBrainzId,
    isrc = isrc,
    displayArtist = displayArtist,
    releaseDate = releaseDate,
    explicitStatus = explicitStatus,
    discSubtitle = discSubtitle,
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
    rating = ratingToHalves(rating),
    serverPlayCount = serverPlayCount,
    isDownloaded = isDownloaded,
    localUri = localUri,
    replayGainTrackDb = replayGainTrackDb,
    replayGainAlbumDb = replayGainAlbumDb,
    addedAtMs = addedAtMs,
    lastSyncedAtMs = lastSyncedAtMs,
    bpm = bpm,
    comment = comment,
    moods = moods,
    genres = genres,
    musicBrainzId = musicBrainzId,
    isrc = isrc,
    displayArtist = displayArtist,
    releaseDate = releaseDate,
    explicitStatus = explicitStatus,
    discSubtitle = discSubtitle,
)

internal fun preserveLocalTrackState(incoming: TrackEntity, current: TrackEntity?): TrackEntity =
    if (current == null) incoming else incoming.copy(
        isFavorite = current.isFavorite,
        rating = preservedRating(incoming.rating, current.rating),
        serverPlayCount = maxOf(incoming.serverPlayCount, current.serverPlayCount),
        isDownloaded = current.isDownloaded,
        localUri = current.localUri,
        replayGainTrackDb = current.replayGainTrackDb,
        replayGainAlbumDb = current.replayGainAlbumDb,
        addedAtMs = current.addedAtMs,
    )

/** Half-star units (0..10) to the 0f..5f value the model and the UI use. */
fun ratingFromHalves(halves: Int): Float = halves.coerceIn(0, RATING_HALVES_MAX) / 2f

/** Whole/half star value back to half units, snapped to the half grid. */
fun ratingToHalves(rating: Float): Int =
    if (rating <= 0f) 0 else (rating * 2).roundToInt().coerceIn(0, RATING_HALVES_MAX)

/**
 * Whole stars for the Subsonic `setRating` endpoint, which only understands 1..5 (0 clears).
 * The floor, never the round: a local 4.5 must mirror as 4 so the half survives the next
 * sync instead of being rounded up to 5 and lost.
 */
fun ratingToServerStars(halves: Int): Int = (halves / 2).coerceIn(0, 5)

const val RATING_HALVES_MAX: Int = 10

/**
 * The server only knows whole stars, so a synced value always arrives even. A local half
 * (odd units) survives as long as the server still agrees on the whole part; anything else
 * the server says wins.
 */
internal fun preservedRating(incoming: Int, current: Int): Int = when {
    incoming % 2 == 1 -> incoming
    current % 2 == 1 && current / 2 == incoming / 2 -> current
    else -> incoming
}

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
    musicBrainzId = musicBrainzId,
)

fun Artist.toEntity(rowId: Long = stableRowId(id)): ArtistEntity = ArtistEntity(
    rowId = rowId,
    id = id,
    name = name,
    albumCount = albumCount,
    coverArtId = coverArtId,
    isFavorite = isFavorite,
    musicBrainzId = musicBrainzId,
)

fun ArtistProfileEntity.toModel(): ArtistProfile = ArtistProfile(
    artistId = artistId,
    sourceId = sourceId,
    sourceName = sourceName,
    thumbUrl = thumbUrl,
    cutoutUrl = cutoutUrl,
    fanartUrl = fanartUrl,
    bio = bio,
    country = country,
    members = members,
    genre = genre,
    fetchedAtMs = fetchedAtMs,
)

fun PlaylistEntity.toModel(coverArtIds: List<String> = emptyList()): Playlist = Playlist(
    id = id,
    name = name,
    owner = owner,
    songCount = songCount,
    durationMs = durationMs,
    isPublic = isPublic,
    updatedAtMs = updatedAtMs,
    genre = genre,
    autofill = autofill,
    maxSongs = maxSongs,
    coverImagePath = coverImagePath,
    isUserCreated = isUserCreated,
    remoteId = remoteId,
    createdAtMs = createdAtMs,
    lastPushedAtMs = lastPushedAtMs,
    coverArtIds = coverArtIds,
)

fun Playlist.toEntity(): PlaylistEntity = PlaylistEntity(
    id = id,
    name = name,
    owner = owner,
    songCount = songCount,
    durationMs = durationMs,
    isPublic = isPublic,
    updatedAtMs = updatedAtMs,
    genre = genre,
    autofill = autofill,
    maxSongs = maxSongs,
    coverImagePath = coverImagePath,
    isUserCreated = isUserCreated,
    remoteId = remoteId,
    createdAtMs = createdAtMs,
    lastPushedAtMs = lastPushedAtMs,
)
