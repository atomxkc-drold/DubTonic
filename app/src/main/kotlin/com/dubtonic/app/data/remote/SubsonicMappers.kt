package com.dubtonic.app.data.remote

import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.dto.AlbumDto
import com.dubtonic.app.data.remote.dto.ArtistDto
import com.dubtonic.app.data.remote.dto.PlaylistDto
import com.dubtonic.app.data.remote.dto.SongDto
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Reads the OpenSubsonic `genres` field regardless of shape: an array of
 * `{ "name": "..." }` objects (the spec), an array of strings (older servers), or a
 * single string. Blank entries are dropped and duplicates removed in order.
 */
fun JsonElement?.subsonicGenreNames(): List<String> {
    val element = this ?: return emptyList()
    val values = when (element) {
        is JsonArray -> element.mapNotNull { item -> item.genreName() }
        else -> listOfNotNull(element.genreName())
    }
    return values
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }
}

private fun JsonElement.genreName(): String? = when (this) {
    is JsonPrimitive -> contentOrNull
    is JsonObject -> (this["name"] ?: this["value"] ?: this["text"])
        ?.let { (it as? JsonPrimitive)?.contentOrNull }
    else -> null
}

/** OpenSubsonic `isrc` is an array of strings; some servers send one plain string. */
fun JsonElement?.subsonicIsrc(): String? {
    val element = this ?: return null
    val values = when (element) {
        is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        is JsonPrimitive -> listOfNotNull(element.contentOrNull)
        else -> emptyList()
    }
    return values
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(", ")
        .takeIf { it.isNotEmpty() }
}

/** True when the server sent at least one usable genre for this song. */
fun SongDto.hasGenreMetadata(): Boolean =
    !genre.isNullOrBlank() || genres.subsonicGenreNames().isNotEmpty()

fun SongDto.toTrack(syncedAtMs: Long = System.currentTimeMillis()): Track {
    val genreNames = genres.subsonicGenreNames()
    val primaryGenre = genre?.trim()?.takeIf { it.isNotBlank() } ?: genreNames.firstOrNull()
    return Track(
        id = id,
        title = title?.takeIf { it.isNotBlank() } ?: "Unknown title",
        artist = artist?.takeIf { it.isNotBlank() } ?: "Unknown artist",
        album = album?.takeIf { it.isNotBlank() } ?: "Unknown album",
        albumId = parent,
        artistId = artistId,
        durationMs = (duration ?: 0).toLong() * 1_000L,
        trackNumber = track,
        discNumber = discNumber,
        year = year,
        genre = primaryGenre,
        bitrateKbps = bitRate,
        sampleRateHz = samplingRate,
        bitsPerSample = bitsPerSample?.takeIf { it > 0 },
        channels = channelCount,
        format = suffix,
        sizeBytes = size,
        coverArtId = coverArt,
        rating = userRating?.coerceIn(0, 5)?.toFloat() ?: 0f,
        serverPlayCount = playCount?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0,
        replayGainTrackDb = replayGain?.trackGain,
        replayGainAlbumDb = replayGain?.albumGain,
        addedAtMs = parseTimestamp(created),
        lastSyncedAtMs = syncedAtMs,
        bpm = bpm,
        comment = comment,
        moods = moods.takeIf { it.isNotEmpty() }?.joinToString(", "),
        genres = genreNames.takeIf { it.isNotEmpty() }?.joinToString(", "),
        musicBrainzId = musicBrainzId,
        isrc = isrc.subsonicIsrc(),
        displayArtist = displayArtist,
        releaseDate = (originalReleaseDate ?: releaseDate)?.takeIf { it.isNotBlank() },
        explicitStatus = explicitStatus,
        discSubtitle = discSubtitle,
    )
}

fun AlbumDto.toAlbum(syncedAtMs: Long = System.currentTimeMillis()): Album = Album(
    id = id,
    name = name,
    artist = artist?.takeIf { it.isNotBlank() } ?: "Unknown artist",
    artistId = artistId,
    coverArtId = coverArt,
    songCount = songCount ?: 0,
    durationMs = (duration ?: 0).toLong() * 1_000L,
    year = year,
    addedAtMs = parseTimestamp(created),
    lastSyncedAtMs = syncedAtMs,
)

fun ArtistDto.toArtist(): Artist = Artist(
    id = id,
    name = name,
    albumCount = albumCount ?: 0,
    coverArtId = coverArt,
    musicBrainzId = musicBrainzId,
)

fun PlaylistDto.toPlaylist(): Playlist = Playlist(
    id = id,
    name = name,
    owner = owner,
    songCount = songCount ?: 0,
    durationMs = (duration ?: 0).toLong() * 1_000L,
    isPublic = public == true,
    updatedAtMs = parseTimestamp(changed),
)

internal fun parseTimestamp(value: String?): Long {
    if (value.isNullOrBlank()) return 0
    return try {
        Instant.parse(value).toEpochMilli()
    } catch (_: DateTimeParseException) {
        0
    }
}
