package com.dubtonic.app.data.repository

import com.dubtonic.app.core.model.ArtistProfile
import com.dubtonic.app.data.local.dao.ArtistDao
import com.dubtonic.app.data.local.dao.ArtistProfileDao
import com.dubtonic.app.data.local.entity.ArtistProfileEntity
import com.dubtonic.app.data.local.toModel
import android.net.Uri
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.data.remote.ArtistNameMatcher
import com.dubtonic.app.data.remote.LastFmApi
import com.dubtonic.app.data.remote.AudioDbApi
import com.dubtonic.app.data.remote.MusicBrainzApi
import com.dubtonic.app.data.remote.WikipediaApi
import com.dubtonic.app.data.remote.dto.AudioDbArtistDto
import com.dubtonic.app.data.remote.dto.LastFmArtistDto
import com.dubtonic.app.data.remote.dto.MusicBrainzArtistDto
import com.dubtonic.app.data.remote.dto.WikipediaSummaryDto
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.domain.settings.MetadataProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException

/**
 * TheAudioDB artist profiles, cached in Room.
 *
 * Three constraints shape this class:
 *  - the free key allows 30 requests a minute, so every call goes through a serial gate with
 *    a minimum gap and a one-minute cooldown after a 429;
 *  - name search answers a single artist, so a hit is accepted only on an exact folded name
 *    match, while a MusicBrainz id is trusted as-is;
 *  - the app is offline-first, so a stored row is always served first and a miss is remembered
 *    for a week instead of re-querying an artist the source does not have.
 */
@Singleton
class AudioDbArtistProfileRepository @Inject constructor(
    private val api: AudioDbApi,
    private val musicBrainzApi: MusicBrainzApi,
    private val wikipediaApi: WikipediaApi,
    private val lastFmApi: LastFmApi,
    private val dao: ArtistProfileDao,
    private val artistDao: ArtistDao,
    private val settings: SettingsRepository,
) : ArtistProfileRepository {

    private val gate = Mutex()
    private var lastRequestAtMs = 0L
    private var blockedUntilMs = 0L

    private val mbGate = Mutex()
    private var mbLastRequestAtMs = 0L
    private var mbBlockedUntilMs = 0L

    private val lfGate = Mutex()
    private var lfLastRequestAtMs = 0L
    private var lfBlockedUntilMs = 0L

    override fun observe(artistId: String): Flow<ArtistProfile?> =
        dao.observe(artistId).map { row ->
            row?.takeIf { it.status == ArtistProfileEntity.STATUS_FOUND }?.toModel()
        }

    override fun observeProfiles(): Flow<Map<String, ArtistProfile>> =
        dao.observeAllFound().map { rows ->
            rows.associate { it.artistId to it.toModel() }
        }

    override suspend fun cached(artistId: String): ArtistProfile? =
        dao.byId(artistId)
            ?.takeIf { it.status == ArtistProfileEntity.STATUS_FOUND }
            ?.toModel()

    override suspend fun resolve(
        artistId: String,
        name: String,
        musicBrainzId: String?,
    ): ArtistProfile? {
        val stored = dao.byId(artistId)
        if (!onlineEnabled()) return stored?.takeIf { it.isFound() }?.toModel()
        if (stored != null && isFresh(stored)) {
            return stored.takeIf { it.isFound() }?.toModel()
        }
        if (provider() == MetadataProvider.MUSICBRAINZ) {
            return resolveMusicBrainz(artistId, name, musicBrainzId, stored)
        }
        if (provider() == MetadataProvider.LASTFM) {
            return resolveLastFm(artistId, name, stored)
        }
        if (artistId.isBlank() || name.isBlank()) return stored?.takeIf { it.isFound() }?.toModel()
        if (ArtistNameMatcher.isGeneric(name)) return missOrStored(artistId, name, stored)

        val lookup = lookup(name, musicBrainzId)

        return when (lookup) {
            is Lookup.Hit -> {
                val accepted = musicBrainzId != null ||
                    ArtistNameMatcher.matches(
                        name,
                        listOf(lookup.artist.strArtist, lookup.artist.strArtistAlternate),
                    )
                if (accepted) {
                    remember(artistId, name, lookup.artist)
                        ?.takeIf { it.isFound() }
                        ?.toModel()
                        ?: stored?.takeIf { it.isFound() }?.toModel()
                } else {
                    missOrStored(artistId, name, stored)
                }
            }

            Lookup.Miss -> missOrStored(artistId, name, stored)

            // Network failure or cooldown: leave the cache untouched and keep what we had.
            Lookup.Unavailable -> stored?.takeIf { it.isFound() }?.toModel()
        }
    }

    override suspend fun backfill(limit: Int): Int {
        if (limit <= 0 || !onlineEnabled()) return 0
        var done = 0
        for (artist in artistDao.all()) {
            if (done >= limit) break
            val row = dao.byId(artist.id)
            if (row != null && isFresh(row)) continue
            if (ArtistNameMatcher.isGeneric(artist.name)) continue
            resolve(artist.id, artist.name, artist.musicBrainzId)
            done++
        }
        return done
    }

    override suspend fun clearCache() {
        dao.clear()
        blockedUntilMs = 0L
        mbBlockedUntilMs = 0L
        lfBlockedUntilMs = 0L
    }

    /**
     * One request at a time, [MIN_GAP_MS] apart. Returns [Lookup.Unavailable] without calling
     * the API while a rate-limit cooldown is running, so a screen open during the pause does
     * not queue up behind it.
     */
    private suspend fun lookup(name: String, musicBrainzId: String?): Lookup =
        gate.withLock {
            val now = System.currentTimeMillis()
            if (now < blockedUntilMs) return@withLock Lookup.Unavailable
            val wait = MIN_GAP_MS - (now - lastRequestAtMs)
            if (wait > 0) delay(wait)
            try {
                val key = audioDbKey()
                if (!musicBrainzId.isNullOrBlank()) {
                    val body = api.artistByMusicBrainzId(key, musicBrainzId)
                    body.artists?.firstOrNull()?.let { Lookup.Hit(it) } ?: Lookup.Miss
                } else {
                    val body = api.searchArtist(key, name)
                    body.artists?.firstOrNull()?.let { Lookup.Hit(it) } ?: Lookup.Miss
                }
            } catch (error: HttpException) {
                if (error.code() == 429) {
                    blockedUntilMs = System.currentTimeMillis() + RATE_LIMIT_PAUSE_MS
                }
                Lookup.Unavailable
            } catch (error: Exception) {
                Lookup.Unavailable
            } finally {
                lastRequestAtMs = System.currentTimeMillis()
            }
        }

    /** Same contract as [resolve], backed by MusicBrainz identity plus its Wikipedia summary. */
    private suspend fun resolveMusicBrainz(
        artistId: String,
        name: String,
        musicBrainzId: String?,
        stored: ArtistProfileEntity?,
    ): ArtistProfile? {
        val kept = stored?.takeIf { it.isFound() }?.toModel()
        if (!onlineEnabled()) return kept
        if (artistId.isBlank() || name.isBlank()) return kept
        if (ArtistNameMatcher.isGeneric(name)) return missOrStored(artistId, name, stored)

        return when (val lookup = lookupMusicBrainz(name, musicBrainzId)) {
            is MusicBrainzLookup.Hit -> {
                val accepted = musicBrainzId != null ||
                    ArtistNameMatcher.matches(
                        name,
                        listOfNotNull(lookup.artist.name, lookup.artist.sortName),
                    )
                if (accepted) {
                    // Many MusicBrainz artists have no Wikipedia link (or the page has no lead
                    // photo), which would leave the artist page and list rows without a face.
                    // Borrow TheAudioDB's portrait/fanart in that case; facts stay MusicBrainz.
                    val wiki = lookup.wiki
                    val hasWikiArt = !wiki?.thumbnail?.source.isNullOrBlank() ||
                        !wiki?.originalImage?.source.isNullOrBlank()
                    val fallback = if (hasWikiArt) {
                        null
                    } else {
                        (lookup(name, musicBrainzId) as? Lookup.Hit)?.artist
                    }
                    rememberMusicBrainz(artistId, name, lookup.artist, wiki, fallback)
                        ?.takeIf { it.isFound() }
                        ?.toModel()
                        ?: kept
                } else {
                    missOrStored(artistId, name, stored)
                }
            }

            MusicBrainzLookup.Miss -> missOrStored(artistId, name, stored)
            MusicBrainzLookup.Unavailable -> kept
        }
    }

    /** MusicBrainz allows one request a second; each call, including the follow-up lookup, waits its turn. */
    private suspend fun lookupMusicBrainz(
        name: String,
        musicBrainzId: String?,
    ): MusicBrainzLookup = mbGate.withLock {
        if (System.currentTimeMillis() < mbBlockedUntilMs) return@withLock MusicBrainzLookup.Unavailable
        try {
            val artist = if (!musicBrainzId.isNullOrBlank()) {
                musicBrainzGet { musicBrainzApi.artist(musicBrainzId) }
            } else {
                val query = "artist:\"" + name.replace("\"", "") + "\""
                val found = musicBrainzGet { musicBrainzApi.search(query) }.artists
                val best = found.firstOrNull {
                    ArtistNameMatcher.matches(name, listOfNotNull(it.name, it.sortName))
                } ?: found.firstOrNull()
                best?.id?.takeIf { it.isNotBlank() }?.let { id ->
                    musicBrainzGet { musicBrainzApi.artist(id) }
                }
            }
            if (artist == null) {
                MusicBrainzLookup.Miss
            } else {
                MusicBrainzLookup.Hit(artist, wikipediaSummary(artist))
            }
        } catch (error: HttpException) {
            // 429 is a per-client quota, so pause the provider for a minute. 503 is the shared
            // global limiter that RetryAfterInterceptor already retried; a final 503 skips only
            // this lookup instead of hiding MusicBrainz for the next minute.
            if (error.code() == 429) {
                mbBlockedUntilMs = System.currentTimeMillis() + RATE_LIMIT_PAUSE_MS
            }
            MusicBrainzLookup.Unavailable
        } catch (error: Exception) {
            MusicBrainzLookup.Unavailable
        }
    }

    /** Spaces every MusicBrainz request at least [MB_MIN_GAP_MS] apart, as their API policy asks. */
    private suspend fun <T> musicBrainzGet(call: suspend () -> T): T {
        val wait = MB_MIN_GAP_MS - (System.currentTimeMillis() - mbLastRequestAtMs)
        if (wait > 0) delay(wait)
        return try {
            call()
        } finally {
            mbLastRequestAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun wikipediaSummary(artist: MusicBrainzArtistDto): WikipediaSummaryDto? {
        val url = artist.relations
            .firstOrNull { it.type.equals("wikipedia", ignoreCase = true) }
            ?.url
            ?.resource
            ?: return null
        val title = url.substringAfter("/wiki/", "").substringBefore('#')
        if (title.isBlank()) return null
        return runCatching {
            wikipediaApi.summary("api/rest_v1/page/summary/" + Uri.encode(title))
        }.getOrNull()
    }

    private suspend fun rememberMusicBrainz(
        artistId: String,
        name: String,
        artist: MusicBrainzArtistDto,
        wiki: WikipediaSummaryDto?,
        fallback: AudioDbArtistDto?,
    ): ArtistProfileEntity? {
        val thumb = image(wiki?.thumbnail?.source)
            ?: image(wiki?.originalImage?.source)
            ?: image(fallback?.strArtistThumb)
            ?: image(fallback?.strArtistWideThumb)
        val cutout = image(fallback?.strArtistCutout)
        val fanart = image(wiki?.originalImage?.source)
            ?: image(fallback?.strArtistFanart)
            ?: image(fallback?.strArtistFanart2)
            ?: image(fallback?.strArtistFanart3)
            ?: image(fallback?.strArtistFanart4)
            ?: image(fallback?.strArtistWideThumb)
            ?: thumb
        val bio = wiki?.extract?.trim()?.takeIf { it.isNotEmpty() }
            ?: cleanBio(fallback?.strBiography)
        val genre = artist.tags
            .maxByOrNull { it.count ?: 0 }
            ?.name
            ?.takeIf { it.isNotBlank() }
            ?: fallback?.strGenre?.takeIf { it.isNotBlank() }
        val country = artist.country?.takeIf { it.isNotBlank() }
            ?: fallback?.strCountry?.takeIf { it.isNotBlank() }
        val sourceId = artist.id?.takeIf { it.isNotBlank() }
        if (sourceId == null && thumb == null && bio == null) {
            return rememberMiss(artistId, name)
        }
        val entity = ArtistProfileEntity(
            artistId = artistId,
            nameKey = ArtistNameMatcher.normalize(name),
            status = ArtistProfileEntity.STATUS_FOUND,
            sourceId = sourceId,
            sourceName = artist.name?.takeIf { it.isNotBlank() },
            thumbUrl = thumb,
            cutoutUrl = cutout,
            fanartUrl = fanart,
            bio = bio,
            country = country,
            members = null,
            genre = genre,
            fetchedAtMs = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        return entity
    }

    /** Last.fm branch: biography, portraits and tags from the listener database. */
    private suspend fun resolveLastFm(
        artistId: String,
        name: String,
        stored: ArtistProfileEntity?,
    ): ArtistProfile? {
        val kept = stored?.takeIf { it.isFound() }?.toModel()
        if (!onlineEnabled()) return kept
        if (artistId.isBlank() || name.isBlank()) return kept
        if (ArtistNameMatcher.isGeneric(name)) return missOrStored(artistId, name, stored)
        if (lastFmKey().isBlank()) return kept

        return when (val lookup = lookupLastFm(name)) {
            is LastFmLookup.Hit -> {
                rememberLastFm(artistId, name, lookup.artist)
                    ?.takeIf { it.isFound() }
                    ?.toModel()
                    ?: missOrStored(artistId, name, stored)
            }

            LastFmLookup.Miss -> missOrStored(artistId, name, stored)
            LastFmLookup.Unavailable -> kept
        }
    }

    private suspend fun lookupLastFm(name: String): LastFmLookup = lfGate.withLock {
        val now = System.currentTimeMillis()
        if (now < lfBlockedUntilMs) return@withLock LastFmLookup.Unavailable
        val wait = LF_MIN_GAP_MS - (now - lfLastRequestAtMs)
        if (wait > 0) delay(wait)
        try {
            val key = lastFmKey()
            val search = lastFmApi.artistSearch(artist = name, apiKey = key)
            val candidate = search.results?.artistmatches?.artist.orEmpty()
                .firstOrNull { ArtistNameMatcher.matches(name, listOfNotNull(it.name)) }
                ?: return@withLock LastFmLookup.Miss
            val info = lastFmApi.artistInfo(
                artist = candidate.name ?: name,
                apiKey = key,
            ).artist
            val artist = info ?: candidate
            if (artist.name.isNullOrBlank()) {
                LastFmLookup.Miss
            } else {
                LastFmLookup.Hit(artist)
            }
        } catch (error: HttpException) {
            if (error.code() == 429 || error.code() == 403) {
                lfBlockedUntilMs = System.currentTimeMillis() + RATE_LIMIT_PAUSE_MS
            }
            LastFmLookup.Unavailable
        } catch (error: Exception) {
            LastFmLookup.Unavailable
        } finally {
            lfLastRequestAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun rememberLastFm(
        artistId: String,
        name: String,
        artist: LastFmArtistDto,
    ): ArtistProfileEntity? {
        val portrait = lastFmImage(artist)
        val bio = artist.bio?.summary?.let { raw ->
            val cut = raw.indexOf("Read more", ignoreCase = true)
            cleanBio(if (cut > 0) raw.substring(0, cut) else raw)
        }
        val genre = artist.tags?.tag?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
        if (portrait == null && bio == null && genre == null) {
            return rememberMiss(artistId, name)
        }
        val entity = ArtistProfileEntity(
            artistId = artistId,
            nameKey = ArtistNameMatcher.normalize(name),
            status = ArtistProfileEntity.STATUS_FOUND,
            sourceId = artist.mbid?.takeIf { it.isNotBlank() },
            sourceName = artist.name?.takeIf { it.isNotBlank() },
            thumbUrl = portrait,
            cutoutUrl = null,
            fanartUrl = portrait,
            bio = bio,
            country = null,
            members = null,
            genre = genre,
            fetchedAtMs = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        return entity
    }

    /** Prefers the largest image and drops Last.fm's grey star placeholder. */
    private fun lastFmImage(artist: LastFmArtistDto): String? {
        val ranked = artist.image.sortedByDescending {
            when (it.size) {
                "mega" -> 5
                "extralarge" -> 4
                "large" -> 3
                "medium" -> 2
                "small" -> 1
                else -> 0
            }
        }
        return ranked.asSequence()
            .mapNotNull { it.text?.trim()?.takeIf { url -> url.startsWith("http") } }
            .firstOrNull { url ->
                !url.contains("2a96cbd8b46e442fc41c2b86b821562f")
            }
            ?.let(::image)
    }

    private fun lastFmKey(): String =
        settings.settings.value.ui.lastFmApiKey.ifBlank { BuildConfig.LASTFM_API_KEY }

    /**
     * TheAudioDB key from Settings, or their public test key. Trimmed and shortened because
     * it becomes a URL path segment; anything else would break the request, not add security.
     */
    private fun audioDbKey(): String =
        settings.settings.value.ui.audioDbKey.trim().take(64).ifBlank { DEFAULT_AUDIODB_KEY }

    private fun provider(): MetadataProvider =
        settings.settings.value.artwork.metadataProvider

    private suspend fun remember(
        artistId: String,
        name: String,
        artist: AudioDbArtistDto,
    ): ArtistProfileEntity? {
        val thumb = image(artist.strArtistThumb)
        val cutout = image(artist.strArtistCutout)
        val fanart = image(artist.strArtistFanart)
            ?: image(artist.strArtistFanart2)
            ?: image(artist.strArtistFanart3)
            ?: image(artist.strArtistFanart4)
            ?: image(artist.strArtistWideThumb)
        val bio = cleanBio(artist.strBiography)

        if (thumb == null && cutout == null && fanart == null && bio == null) {
            return rememberMiss(artistId, name)
        }
        val entity = ArtistProfileEntity(
            artistId = artistId,
            nameKey = ArtistNameMatcher.normalize(name),
            status = ArtistProfileEntity.STATUS_FOUND,
            sourceId = artist.idArtist?.takeIf { it.isNotBlank() },
            sourceName = artist.strArtist?.takeIf { it.isNotBlank() },
            thumbUrl = thumb,
            cutoutUrl = cutout,
            fanartUrl = fanart,
            bio = bio,
            country = artist.strCountry?.takeIf { it.isNotBlank() },
            members = artist.intMembers?.trim()?.toIntOrNull(),
            genre = artist.strGenre?.takeIf { it.isNotBlank() },
            fetchedAtMs = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        return entity
    }

    private suspend fun missOrStored(
        artistId: String,
        name: String,
        stored: ArtistProfileEntity?,
    ): ArtistProfile? {
        rememberMiss(artistId, name)
        return stored?.takeIf { it.isFound() }?.toModel()
    }

    private suspend fun rememberMiss(artistId: String, name: String): ArtistProfileEntity {
        val entity = ArtistProfileEntity(
            artistId = artistId,
            nameKey = ArtistNameMatcher.normalize(name),
            status = ArtistProfileEntity.STATUS_MISS,
            fetchedAtMs = System.currentTimeMillis(),
        )
        dao.upsert(entity)
        return entity
    }

    private fun onlineEnabled(): Boolean {
        val current = settings.settings.value
        return current.artwork.onlineArtistArtwork && !current.ui.privacyKillSwitch
    }

    private fun isFresh(row: ArtistProfileEntity): Boolean {
        val ttl = if (row.isFound()) TTL_FOUND_MS else TTL_MISS_MS
        return System.currentTimeMillis() - row.fetchedAtMs < ttl
    }

    private fun ArtistProfileEntity.isFound(): Boolean =
        status == ArtistProfileEntity.STATUS_FOUND

    /** The source still hands out the odd `http://` URL; cleartext is blocked on device. */
    private fun image(raw: String?): String? {
        val url = raw?.trim()?.takeIf { it.startsWith("http") } ?: return null
        return if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
    }

    /**
     * Bios are plain text in practice, but a few community-entered records carry stray HTML,
     * so tags are dropped and the common entities decoded before they reach Compose.
     */
    private fun cleanBio(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return text
            .replace("\r\n", "\n")
            .replace(HtmlTag, " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace(Spaces, " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    private sealed interface LastFmLookup {
        data class Hit(val artist: LastFmArtistDto) : LastFmLookup
        data object Miss : LastFmLookup
        data object Unavailable : LastFmLookup
    }

    private sealed interface MusicBrainzLookup {
        data class Hit(
            val artist: MusicBrainzArtistDto,
            val wiki: WikipediaSummaryDto?,
        ) : MusicBrainzLookup

        data object Miss : MusicBrainzLookup
        data object Unavailable : MusicBrainzLookup
    }

    private sealed interface Lookup {
        data class Hit(val artist: AudioDbArtistDto) : Lookup
        data object Miss : Lookup
        data object Unavailable : Lookup
    }

    private companion object {
        /** TheAudioDB's shared public key, used until the user saves one in Settings. */
        const val DEFAULT_AUDIODB_KEY = "123"
        const val MIN_GAP_MS = 2_100L
        const val MB_MIN_GAP_MS = 1_100L
        const val LF_MIN_GAP_MS = 350L
        const val RATE_LIMIT_PAUSE_MS = 65_000L
        const val TTL_FOUND_MS = 30L * 24L * 60L * 60L * 1_000L
        const val TTL_MISS_MS = 7L * 24L * 60L * 60L * 1_000L
        val HtmlTag = Regex("<[^>]+>")
        val Spaces = Regex("[ \\t]{2,}")
    }
}
