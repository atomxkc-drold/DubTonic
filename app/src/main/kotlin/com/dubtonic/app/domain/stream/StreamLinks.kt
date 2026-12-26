package com.dubtonic.app.domain.stream

import java.net.URLEncoder
import kotlinx.serialization.Serializable

/** Streaming services an artist page can link to. Order is the order the icons show. */
@Serializable
enum class StreamPlatform(val label: String) {
    SPOTIFY("Spotify"),
    APPLE_MUSIC("Apple Music"),
    DEEZER("Deezer"),
    YOUTUBE_MUSIC("YouTube Music"),
    AMAZON_MUSIC("Amazon Music"),
}

/** What the icon opens on the chosen service. */
enum class StreamDestination(val label: String, val searchSuffix: String) {
    POPULAR("Most popular songs", "top songs"),
    PROFILE("Artist profile", ""),
    ALBUMS("Albums", "albums"),
    PLAYLISTS("Playlists", "playlist"),
}

/** Kind of user-added artist link: an installed app or a custom web service. */
@Serializable
enum class CustomStreamKind { APP, WEB }

/** One user-added artist link. APP stores a package name; WEB stores a URL template. */
@Serializable
data class CustomStreamLink(
    val id: String,
    val label: String,
    val kind: CustomStreamKind,
    val target: String,
    val iconPath: String? = null,
)

/**
 * Search links built from the artist name. Services do not share artist ids, so each link
 * lands on that service's search for the artist, narrowed by the destination.
 */
fun streamUrl(platform: StreamPlatform, destination: StreamDestination, artist: String): String {
    val query = listOf(artist, destination.searchSuffix).filter { it.isNotBlank() }.joinToString(" ")
    val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
    return when (platform) {
        StreamPlatform.SPOTIFY -> "https://open.spotify.com/search/$encoded"
        StreamPlatform.APPLE_MUSIC -> "https://music.apple.com/search?term=$encoded"
        StreamPlatform.DEEZER -> "https://www.deezer.com/search/$encoded"
        StreamPlatform.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$encoded"
        StreamPlatform.AMAZON_MUSIC -> "https://music.amazon.com/search/$encoded"
    }
}

/**
 * Builds a custom link URL. `{artist}` is replaced with the URL-encoded artist name; a
 * template without the token opens as written.
 */
fun customStreamUrl(template: String, artist: String): String {
    val encoded = URLEncoder.encode(artist, Charsets.UTF_8.name())
    val resolved = template.replace("{artist}", encoded)
    return if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
        resolved
    } else {
        "https://$resolved"
    }
}
