package com.dubtonic.app.data.remote.youtube

/**
 * YouTube Music artwork helpers shared by the parser and the render-time URL builder.
 *
 * InnerTube returns small thumbnails (often `=w60-h60-l90-rj` for the entries earlier in
 * the list, and `=w544-h544-l90-rj` at best). Google's image CDN serves arbitrary sizes of
 * the same image by rewriting the trailing `=...` options, so asking for a 1080px square
 * keeps album art sharp on Now Playing and blurred backdrops without storing a different
 * file or changing the database schema. Older rows already hold a `googleusercontent.com`
 * URL, so applying this at render time upgrades them too.
 */
object YoutubeArtwork {

    const val HIGH_RES_SIZE = 1080

    private val GOOGLE_HOSTS = listOf(
        "googleusercontent.com",
        "ggpht.com",
        "yt3.",
    )
    private val SIZE_OPTIONS = Regex("=[^/?#]+(?=$|[?#])")

    /**
     * Upgrades a YouTube-hosted image URL to a [size]px square. Non-YouTube URLs (Covers
     * from MusicBrainz, iTunes, Subsonic or local files) are returned untouched.
     */
    fun highRes(url: String, size: Int = HIGH_RES_SIZE): String {
        if (url.isBlank()) return url
        val host = hostOf(url) ?: return url
        if (GOOGLE_HOSTS.none { host.contains(it, ignoreCase = true) }) return url
        val queryIndex = url.indexOf('?')
        val path = if (queryIndex >= 0) url.substring(0, queryIndex) else url
        val query = if (queryIndex >= 0) url.substring(queryIndex) else ""
        val options = "=w${size}-h${size}-l90-rj"
        val upgraded = if (SIZE_OPTIONS.containsMatchIn(path)) {
            SIZE_OPTIONS.replace(path, options)
        } else {
            path + options
        }
        return upgraded + query
    }

    private fun hostOf(url: String): String? {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return null
        val start = schemeEnd + 3
        val end = url.indexOf('/', start).let { if (it < 0) url.length else it }
        return url.substring(start, end).substringBefore('@').substringBefore(':')
    }
}
