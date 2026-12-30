package com.dubtonic.app.data.remote.youtube

import android.util.Log
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.core.di.NetworkModule
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Raised when YouTube refuses a video (region, age, removed, or a bot check). */
class YoutubeUnavailableException(message: String) : IllegalStateException(message)

/**
 * YouTube Music's own InnerTube API, used directly instead of scraping the web player.
 *
 * Two different clients are needed:
 *  - `WEB_REMIX` with the user's signed-in cookies answers search, library and playlist
 *    requests, so the app sees the same library as music.youtube.com.
 *  - `VISIONOS` / `IOS_PRODUCER` answer the player request and return direct audio URLs
 *    without a JavaScript signature solve. They are deliberately called without cookies:
 *    the web session triggers a bot check on those clients.
 */
@Singleton
class YoutubeInnerTube @Inject constructor(
    @Named(NetworkModule.YOUTUBE_CLIENT) private val client: OkHttpClient,
    private val cookies: YoutubeCookiesStore,
    private val json: Json,
) {
    private val visitorMutex = Mutex()

    @Volatile
    private var visitor: String? = cookies.visitorData()

    private data class CacheEntry(val value: Any, val atMs: Long)

    // Short-lived in-memory response cache so reopening Home/Explore/Library or revisiting a
    // playlist is instant instead of repeating a multi-hundred-KB InnerTube request.
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > 64
    }

    fun clearCache() = synchronized(cacheLock) { cache.clear() }

    @Suppress("UNCHECKED_CAST")
    private fun <T> cached(key: String, ttlMs: Long, force: Boolean = false): T? =
        synchronized(cacheLock) {
            if (force) return@synchronized null
            val entry = cache[key] ?: return@synchronized null
            if (System.currentTimeMillis() - entry.atMs < ttlMs) {
                entry.value as T
            } else {
                cache.remove(key)
                null
            }
        }

    private fun putCache(key: String, value: Any) {
        synchronized(cacheLock) {
            cache[key] = CacheEntry(value, System.currentTimeMillis())
        }
    }

    /** Cached visitor only: web requests must never wait on the extra homepage fetch. */
    private fun cachedVisitor(): String =
        visitor?.takeIf { it.isNotBlank() } ?: cookies.visitorData().orEmpty()

    fun isConnected(): Boolean = cookies.hasSession()

    /**
     * Validates a pasted cookie set and returns the account name Google reports. The
     * caller uses this to pick the right profile when a paste contains more than one.
     */
    suspend fun validate(rawCookies: String): YoutubeAccount? {
        val header = cookies.cookieCandidates(rawCookies).firstOrNull() ?: return null
        val auth = cookies.authorizationFor(header) ?: return null
        val response = post(
            endpoint = "account/account_menu",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
            },
            cookieHeader = header,
            authorization = auth,
            requireAuth = false,
        ) ?: return null
        return accountProfileOf(response)
    }

    suspend fun accountProfile(force: Boolean = false): YoutubeAccount? {
        cached<YoutubeAccount>("account", 5 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader() ?: return null
        val auth = cookies.authorization() ?: return null
        val response = post(
            endpoint = "account/account_menu",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
            },
            cookieHeader = header,
            authorization = auth,
            requireAuth = false,
        ) ?: return null
        val profile = accountProfileOf(response) ?: return null
        putCache("account", profile)
        return profile
    }

    /**
     * Songs only. The params value is YT Music's "Songs" filter. Search is allowed without
     * a session: signed-in cookies personalise it, but signed-out users still get results.
     */
    suspend fun searchSongs(query: String, limit: Int = 40, force: Boolean = false): List<YoutubeTrack> {
        val key = "search:${query.trim().lowercase()}:$limit"
        cached<List<YoutubeTrack>>(key, 2 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader()
        val response = post(
            endpoint = "search",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("query", query)
                put("params", SEARCH_SONGS_PARAMS)
            },
            cookieHeader = header,
            authorization = header?.let(cookies::authorizationFor),
            requireAuth = false,
        ) ?: return emptyList()
        val tracks = response.collectTracks().distinctBy { it.videoId }.take(limit)
        if (tracks.isNotEmpty()) putCache(key, tracks)
        return tracks
    }

    /** YouTube Music's public home shelves (works signed out; cookies personalise them). */
    suspend fun home(force: Boolean = false): List<YoutubeShelf> {
        cached<List<YoutubeShelf>>("home", 4 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader()
        val response = post(
            endpoint = "browse",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("browseId", HOME_LANDING)
            },
            cookieHeader = header,
            authorization = header?.let(cookies::authorizationFor),
            requireAuth = false,
        ) ?: return cached<List<YoutubeShelf>>("home", Long.MAX_VALUE) ?: emptyList()
        val shelves = response.collectShelves()
        if (shelves.isNotEmpty()) putCache("home", shelves)
        return shelves
    }

    /** Explore: new releases, trending tracks, charts and the Moods & genres tiles. */
    suspend fun explore(force: Boolean = false): YoutubeExplore {
        cached<YoutubeExplore>("explore", 5 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader()
        val response = post(
            endpoint = "browse",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("browseId", EXPLORE_LANDING)
            },
            cookieHeader = header,
            authorization = header?.let(cookies::authorizationFor),
            requireAuth = false,
        ) ?: return cached<YoutubeExplore>("explore", Long.MAX_VALUE) ?: YoutubeExplore()
        val explore = YoutubeExplore(
            shelves = response.collectShelves(),
            moods = response.collectMoods(),
        )
        if (explore.shelves.isNotEmpty() || explore.moods.isNotEmpty()) {
            putCache("explore", explore)
        }
        return explore
    }

    /** Playlists inside one mood/genre category. */
    suspend fun moodPlaylists(mood: YoutubeMood, force: Boolean = false): List<YoutubePlaylist> {
        val key = "mood:${mood.browseId}:${mood.params}"
        cached<List<YoutubePlaylist>>(key, 10 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader()
        val response = post(
            endpoint = "browse",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("browseId", mood.browseId)
                put("params", mood.params)
            },
            cookieHeader = header,
            authorization = header?.let(cookies::authorizationFor),
            requireAuth = false,
        ) ?: return cached<List<YoutubePlaylist>>(key, Long.MAX_VALUE) ?: emptyList()
        val playlists = response.collectTwoRowPlaylists().distinctBy { it.browseId }
        if (playlists.isNotEmpty()) putCache(key, playlists)
        return playlists
    }

    /** The signed-in user's playlists, albums and auto playlists. */
    suspend fun library(force: Boolean = false): List<YoutubePlaylist> {
        cached<List<YoutubePlaylist>>("library", 2 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader() ?: return emptyList()
        val response = post(
            endpoint = "browse",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("browseId", LIBRARY_LANDING)
            },
            cookieHeader = header,
            authorization = cookies.authorizationFor(header),
        ) ?: return cached<List<YoutubePlaylist>>("library", Long.MAX_VALUE) ?: emptyList()
        val found = LinkedHashMap<String, YoutubePlaylist>()
        response.collectTwoRowPlaylists().forEach { playlist ->
            found.putIfAbsent(playlist.browseId, playlist)
        }
        // "Liked Music" first, then the user's own playlists, then albums/episodes.
        val sorted = found.values.sortedWith(
            compareByDescending<YoutubePlaylist> { it.browseId == LIKED_MUSIC }
                .thenByDescending { it.browseId.startsWith("VLPL") }
                .thenBy { it.title.lowercase() },
        )
        if (sorted.isNotEmpty()) putCache("library", sorted)
        return sorted
    }

    suspend fun playlistTracks(
        browseId: String,
        limit: Int = 300,
        force: Boolean = false,
    ): List<YoutubeTrack> {
        val id = when {
            browseId.startsWith("VL") || browseId.startsWith("MPRE") -> browseId
            else -> "VL$browseId"
        }
        val key = "playlist:$id:$limit"
        cached<List<YoutubeTrack>>(key, 6 * 60_000L, force)?.let { return it }
        val header = cookies.cookieHeader() ?: return emptyList()
        val response = post(
            endpoint = "browse",
            body = buildJsonObject {
                put("context", webContext(cachedVisitor()))
                put("browseId", id)
            },
            cookieHeader = header,
            authorization = cookies.authorizationFor(header),
        ) ?: return cached<List<YoutubeTrack>>(key, Long.MAX_VALUE) ?: emptyList()
        val tracks = response.collectTracks().distinctBy { it.videoId }.take(limit)
        if (tracks.isNotEmpty()) putCache(key, tracks)
        return tracks
    }

    /**
     * Resolves a fresh audio URL for [videoId]. The response URL expires, so playback
     * resolves it lazily at open time and caches it only briefly.
     */
    suspend fun resolveAudio(videoId: String): YoutubeAudioStream {
        var lastReason: String? = null
        for (attempt in 0..1) {
            val visitorData = visitor()
            for (client in PLAYER_CLIENTS) {
                val attempt = runCatching {
                    post(
                        endpoint = "player",
                        body = buildJsonObject {
                            put("context", playerContext(client, visitorData))
                            put("videoId", videoId)
                            put("contentCheckOk", true)
                            put("racyCheckOk", true)
                        },
                        cookieHeader = null,
                        authorization = null,
                        requireAuth = false,
                        useStoredCookies = false,
                        clientName = client.headerName,
                        clientVersion = client.version,
                        userAgent = client.userAgent,
                        throwOnFailure = true,
                    )
                }
                val response = attempt.getOrNull()
                if (response == null) {
                    attempt.exceptionOrNull()?.let { error ->
                        lastReason = error.message?.takeIf { it.isNotBlank() }
                            ?: "YouTube Music is unreachable on this network"
                    }
                    continue
                }

                val status = response.obj("playabilityStatus")?.str("status")
                if (status != null && status != "OK") {
                    lastReason = response.obj("playabilityStatus")?.str("reason") ?: status
                    continue
                }
                val stream = response.audioStream(client)
                if (stream != null) return stream
            }
            // A 400 with no playability reason usually means the cached visitor id was
            // rejected. Refresh it once before giving up.
            if (lastReason != null || attempt == 1) break
            invalidateVisitor()
        }
        throw YoutubeUnavailableException(lastReason ?: "YouTube Music has no audio for this video")
    }

    // ---------------------------------------------------------------- HTTP

    private suspend fun post(
        endpoint: String,
        body: JsonObject,
        cookieHeader: String?,
        authorization: String?,
        requireAuth: Boolean = true,
        useStoredCookies: Boolean = true,
        clientName: String = WEB_CLIENT_NAME,
        clientVersion: String = WEB_CLIENT_VERSION,
        userAgent: String = WEB_USER_AGENT,
        throwOnFailure: Boolean = false,
    ): JsonObject? = withContext(Dispatchers.IO) {
        val activeCookies = cookieHeader ?: if (useStoredCookies) cookies.cookieHeader() else null
        if (requireAuth && activeCookies == null) return@withContext null
        val request = Request.Builder()
            .url("$ORIGIN/youtubei/v1/$endpoint?key=$API_KEY&prettyPrint=false")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("Content-Type", "application/json")
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .apply {
                if (activeCookies != null) header("X-Goog-AuthUser", "0")
            }
            .header("X-YouTube-Client-Name", clientName)
            .header("X-YouTube-Client-Version", clientVersion)
            .header("User-Agent", userAgent)
            .apply {
                activeCookies?.let { header("Cookie", it) }
                (authorization ?: activeCookies?.let(cookies::authorizationFor))?.let {
                    header("Authorization", it)
                }
                cachedVisitor().takeIf { it.isNotBlank() }?.let {
                    header("X-Goog-Visitor-Id", it)
                }
            }
            .build()

        var lastError: Throwable? = null
        for (attempt in 0..1) {
            val result = runCatching { client.newCall(request).execute() }
            val response = result.getOrNull()
            if (response == null) {
                lastError = result.exceptionOrNull()
                if (attempt == 0) {
                    delay(180)
                    continue
                }
                Log.w(TAG, "InnerTube $endpoint failed: ${lastError?.javaClass?.simpleName}")
                if (throwOnFailure) {
                    throw lastError ?: java.io.IOException("YouTube Music request failed")
                }
                return@withContext null
            }
            val code = response.code
            if ((code == 429 || code >= 500) && attempt == 0) {
                response.close()
                delay(250)
                continue
            }
            return@withContext response.use { http ->
                val text = http.body.string()
                if (!http.isSuccessful) {
                    Log.w(
                        TAG,
                        "InnerTube $endpoint HTTP ${http.code}: ${text.take(180)}",
                    )
                    return@use null
                }
                runCatching { json.parseToJsonElement(text) as? JsonObject }
                    .onFailure { Log.w(TAG, "InnerTube $endpoint JSON invalid") }
                    .getOrNull()
            }
        }
        null
    }

    private fun invalidateVisitor() {
        visitor = null
        cookies.clearVisitorData()
    }

    private suspend fun visitor(): String {
        visitor?.let { return it }
        return visitorMutex.withLock {
            visitor?.let { return@withLock it }
            val fetched = fetchVisitor()
            Log.d(TAG, "visitor fetch ${if (fetched.isNullOrBlank()) "empty" else "ok(${fetched.length})"}")
            fetched?.let {
                visitor = it
                cookies.saveVisitorData(it)
            }
            fetched ?: ""
        }
    }

    private suspend fun fetchVisitor(): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$ORIGIN/")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        runCatching { client.newCall(request).execute() }.getOrNull()?.use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "visitor HTTP ${response.code}")
                return@use null
            }
            val html = response.body.string()
            VISITOR_PATTERN.find(html)?.groupValues?.getOrNull(1)
        }
    }

    private fun webContext(visitorData: String?): JsonObject = buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", WEB_CLIENT_NAME)
            put("clientVersion", WEB_CLIENT_VERSION)
            put("hl", "en")
            put("gl", "US")
            visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
        })
    }

    private fun playerContext(
        client: PlayerClient,
        visitorData: String?,
    ): JsonObject = buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", client.name)
            put("clientVersion", client.version)
            client.deviceMake?.let { put("deviceMake", it) }
            client.deviceModel?.let { put("deviceModel", it) }
            put("userAgent", client.userAgent)
            client.osName?.let { put("osName", it) }
            client.osVersion?.let { put("osVersion", it) }
            put("hl", "en")
            put("gl", "US")
            visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
        })
    }

    // ---------------------------------------------------------------- parsing

    private fun accountProfileOf(response: JsonObject): YoutubeAccount? {
        val header = response.findAll("activeAccountHeaderRenderer").firstOrNull() ?: return null
        val name = header.obj("accountName")?.rendererText()?.takeIf { it.isNotBlank() }
            ?: return null
        val avatar = header.obj("accountPhoto")
            ?.arr("thumbnails")
            ?.mapNotNull { it.str("url") }
            ?.lastOrNull()
            ?.takeIf { it.isNotBlank() }
        return YoutubeAccount(name = name, avatarUrl = avatar)
    }

    private fun JsonObject.collectTracks(): List<YoutubeTrack> =
        findAll("musicResponsiveListItemRenderer").mapNotNull(::parseTrack)

    private fun JsonObject.collectTwoRowPlaylists(): List<YoutubePlaylist> =
        findAll("musicTwoRowItemRenderer").mapNotNull(::parsePlaylist)

    private fun JsonObject.collectShelves(): List<YoutubeShelf> {
        val shelves = mutableListOf<YoutubeShelf>()
        val seenTitles = mutableSetOf<String>()

        fun parseItems(items: JsonArray?): Pair<List<YoutubeTrack>, List<YoutubePlaylist>> {
            val tracks = mutableListOf<YoutubeTrack>()
            val playlists = mutableListOf<YoutubePlaylist>()
            items?.forEach { element ->
                val objectItem = element as? JsonObject ?: return@forEach
                objectItem.obj("musicTwoRowItemRenderer")?.let(::parsePlaylist)?.let(playlists::add)
                objectItem.obj("musicResponsiveListItemRenderer")?.let(::parseTrack)?.let(tracks::add)
            }
            return tracks.distinctBy { it.videoId } to playlists.distinctBy { it.browseId }
        }

        findAll("musicCarouselShelfRenderer").forEach { shelf ->
            val title = shelf.obj("header")
                ?.obj("musicCarouselShelfBasicHeaderRenderer")
                ?.obj("title")
                ?.rendererText()
                .orEmpty()
            if (title.isBlank() || title in seenTitles) return@forEach
            val (tracks, playlists) = parseItems(shelf.arr("contents"))
            if (tracks.isEmpty() && playlists.isEmpty()) return@forEach
            seenTitles += title
            shelves += YoutubeShelf(title = title, tracks = tracks, playlists = playlists)
        }

        findAll("musicShelfRenderer").forEach { shelf ->
            val title = shelf.obj("title")?.rendererText().orEmpty()
            if (title.isBlank() || title in seenTitles) return@forEach
            val (tracks, playlists) = parseItems(shelf.arr("contents"))
            if (tracks.isEmpty() && playlists.isEmpty()) return@forEach
            seenTitles += title
            shelves += YoutubeShelf(title = title, tracks = tracks, playlists = playlists)
        }

        return shelves
    }

    private fun JsonObject.collectMoods(): List<YoutubeMood> {
        val found = LinkedHashMap<String, YoutubeMood>()
        findAll("musicNavigationButtonRenderer").forEach { button ->
            val title = button.obj("buttonText")?.rendererText().orEmpty()
            val endpoint = button.obj("clickCommand")?.obj("browseEndpoint") ?: return@forEach
            val browseId = endpoint.str("browseId")?.takeIf { it.isNotBlank() } ?: return@forEach
            val params = endpoint.str("params")?.takeIf { it.isNotBlank() } ?: return@forEach
            if (title.isBlank()) return@forEach
            found.putIfAbsent(title.lowercase(), YoutubeMood(title, browseId, params))
        }
        return found.values.toList()
    }

    private fun JsonElement.rendererText(): String {
        val obj = this as? JsonObject ?: return ""
        obj.arr("runs")?.let { runs ->
            val joined = runs.joinToString("") { it.str("text").orEmpty() }.trim()
            if (joined.isNotBlank()) return joined
        }
        obj.str("simpleText")?.let { if (it.isNotBlank()) return it.trim() }
        obj.str("text")?.let { if (it.isNotBlank()) return it.trim() }
        return ""
    }

    private fun parseTrack(renderer: JsonObject): YoutubeTrack? {
        val videoId = renderer.findAll("watchEndpoint").firstOrNull()
            ?.str("videoId")
            ?: return null
        val columns = renderer.arr("flexColumns") ?: return null
        val runsList = columns.mapNotNull { column ->
            column.obj("musicResponsiveListItemFlexColumnRenderer")
                ?.obj("text")
                ?.arr("runs")
        }
        if (runsList.isEmpty()) return null
        val title = runsList.firstOrNull()?.text().orEmpty()
            .takeIf { it.isNotBlank() }
            ?: return null
        val subtitleRuns = runsList.getOrNull(1) ?: JsonArray(emptyList())
        val fixedRuns = renderer.arr("fixedColumns")?.mapNotNull { column ->
            column.obj("musicResponsiveListItemFixedColumnRenderer")
                ?.obj("text")
                ?.arr("runs")
        }?.firstOrNull() ?: JsonArray(emptyList())
        val artist = subtitleRuns.runsForPage("MUSIC_PAGE_TYPE_ARTIST").ifBlank {
            subtitleRuns.text().substringBefore('•').trim()
        }
        // Playlist rows sometimes omit the album page type; the subtitle is still
        // "Artist • Album • duration", so keep the middle segment as a fallback.
        val album = subtitleRuns.runsForPage("MUSIC_PAGE_TYPE_ALBUM").ifBlank {
            subtitleRuns.text()
                .split('•')
                .map { it.trim() }
                .drop(1)
                .firstOrNull { it.isNotBlank() && !it.contains(':') && it != artist }
                .orEmpty()
        }
        // Search rows put the duration in the subtitle; playlist rows use a fixed column.
        val durationMs = (subtitleRuns.toList() + fixedRuns.toList())
            .lastOrNull { it.text().contains(':') }
            ?.text()
            ?.let(::parseDurationMs)
            ?: 0L
        val artistBrowseId = subtitleRuns.firstNavigation("MUSIC_PAGE_TYPE_ARTIST")
        val albumBrowseId = subtitleRuns.firstNavigation("MUSIC_PAGE_TYPE_ALBUM")
        val art = renderer.obj("thumbnail")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.mapNotNull { it.str("url") }
            ?.lastOrNull()
            ?.let(::upscaleThumbnail)
        return YoutubeTrack(
            videoId = videoId,
            title = title,
            artist = artist.ifBlank { "YouTube Music" },
            album = album,
            durationMs = durationMs,
            thumbnailUrl = art,
            albumBrowseId = albumBrowseId,
            artistBrowseId = artistBrowseId,
        )
    }

    private fun parsePlaylist(renderer: JsonObject): YoutubePlaylist? {
        val browseId = renderer.obj("navigationEndpoint")
            ?.obj("browseEndpoint")
            ?.str("browseId")
            ?: return null
        if (!browseId.startsWith("VL") && !browseId.startsWith("MPRE")) return null
        val title = renderer.obj("title")
            ?.arr("runs")
            ?.joinToString("") { it.str("text").orEmpty() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val subtitle = renderer.obj("subtitle")
            ?.arr("runs")
            ?.joinToString("") { it.str("text").orEmpty() }
            ?.trim()
            .orEmpty()
        val art = renderer.obj("thumbnailRenderer")
            ?.obj("musicThumbnailRenderer")
            ?.obj("thumbnail")
            ?.arr("thumbnails")
            ?.mapNotNull { it.str("url") }
            ?.lastOrNull()
            ?.let(::upscaleThumbnail)
        val count = Regex("(\\d+)\\s+(?:tracks?|songs?)", RegexOption.IGNORE_CASE)
            .find(subtitle)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: if (Regex("\\bno\\s+(?:tracks?|songs?)\\b", RegexOption.IGNORE_CASE)
                    .containsMatchIn(subtitle)
            ) 0 else null
        return YoutubePlaylist(
            browseId = browseId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = art,
            itemCount = count,
        )
    }

    private fun JsonObject.audioStream(client: PlayerClient): YoutubeAudioStream? {
        val streaming = obj("streamingData") ?: return null
        val formats = streaming.arr("adaptiveFormats")
            ?: streaming.arr("formats")
            ?: return null
        return formats.mapNotNull { element ->
            val mime = element.str("mimeType").orEmpty()
            if (!mime.startsWith("audio/")) return@mapNotNull null
            val url = element.str("url") ?: return@mapNotNull null
            val bitrate = element.str("bitrate")?.toIntOrNull() ?: 0
            val itag = element.str("itag")?.toIntOrNull() ?: 0
            val sampleRate = element.str("sampleRate")?.toIntOrNull()
            val channels = element.str("audioChannels")?.toIntOrNull()
            YoutubeAudioStream(
                url = url,
                mimeType = mime,
                bitrate = bitrate,
                itag = itag,
                client = client.name,
                userAgent = client.userAgent,
                sampleRateHz = sampleRate,
                channels = channels,
            )
        }.maxByOrNull { it.bitrate }
    }

    private fun JsonArray.text(): String = joinToString("") { it.text() }.trim()

    private fun JsonElement.text(): String = str("text").orEmpty().trim()

    private fun JsonArray.runsForPage(pageType: String): String = mapNotNull { run ->
        if (run.musicPageType() == pageType) run.str("text") else null
    }.joinToString(", ").trim()

    private fun JsonArray.firstNavigation(pageType: String): String? = firstNotNullOfOrNull { run ->
        if (run.musicPageType() == pageType) {
            run.obj("navigationEndpoint")?.obj("browseEndpoint")?.str("browseId")
        } else {
            null
        }
    }

    private fun JsonElement.musicPageType(): String? = obj("navigationEndpoint")
        ?.obj("browseEndpoint")
        ?.obj("browseEndpointContextSupportedConfigs")
        ?.obj("browseEndpointContextMusicConfig")
        ?.str("pageType")

    private fun parseDurationMs(text: String): Long {
        val parts = text.split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
            else -> 0L
        }
    }

    private fun upscaleThumbnail(url: String): String = YoutubeArtwork.highRes(url)

    private data class PlayerClient(
        val name: String,
        val headerName: String,
        val version: String,
        val deviceMake: String?,
        val deviceModel: String?,
        val osName: String?,
        val osVersion: String?,
        val userAgent: String,
    )

    private companion object {
        const val TAG = "YoutubeInnerTube"
        const val ORIGIN = YoutubeCookiesStore.ORIGIN
        val API_KEY = BuildConfig.YOUTUBE_API_KEY
        const val WEB_CLIENT_NAME = "WEB_REMIX"
        const val WEB_CLIENT_VERSION = "1.20250101.00.00"
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val SEARCH_SONGS_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val LIBRARY_LANDING = "FEmusic_library_landing"
        const val HOME_LANDING = "FEmusic_home"
        const val EXPLORE_LANDING = "FEmusic_explore"
        const val LIKED_MUSIC = "VLLM"
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val VISITOR_PATTERN = Regex("\"visitorData\":\"([^\"]+)\"")

        // IOS_PRODUCER first: its audio URLs still serve with a plain Range request.
        // VISIONOS can answer "OK" but hand out URLs that googlevideo rejects with 500,
        // so it stays only as a fallback for videos the iOS client cannot see.
        val PLAYER_CLIENTS = listOf(
            PlayerClient(
                name = "IOS_PRODUCER",
                headerName = "92",
                version = "0.147.945",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
                userAgent = "com.google.ios.youtubeproducer/0.147.945 " +
                    "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            ),
            PlayerClient(
                name = "VISIONOS",
                headerName = "101",
                version = "1.02",
                deviceMake = "Apple",
                deviceModel = "RealityDevice17,1",
                osName = "visionOS",
                osVersion = "26.5.23O471",
                userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 " +
                    "Safari/605.1.15",
            ),
        )
    }
}

// ---------------------------------------------------------------- JSON helpers

private fun JsonElement.obj(key: String): JsonObject? =
    (this as? JsonObject)?.get(key) as? JsonObject

private fun JsonElement.arr(key: String): JsonArray? =
    (this as? JsonObject)?.get(key) as? JsonArray

private fun JsonElement.str(key: String): String? =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

private fun JsonElement.findAll(key: String): List<JsonObject> {
    val found = mutableListOf<JsonObject>()
    fun visit(element: JsonElement) {
        when (element) {
            is JsonObject -> element.forEach { (name, value) ->
                if (name == key) (value as? JsonObject)?.let(found::add)
                visit(value)
            }
            is JsonArray -> element.forEach(::visit)
            else -> Unit
        }
    }
    visit(this)
    return found
}
