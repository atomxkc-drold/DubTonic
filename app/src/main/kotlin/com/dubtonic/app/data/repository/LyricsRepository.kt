package com.dubtonic.app.data.repository

import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.LrclibApi
import com.dubtonic.app.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

/** Lyrics text plus whether the timing tags are present. */
data class TrackLyrics(val text: String, val synced: Boolean)

/**
 * Fetches lyrics for any source from LRCLIB. Keyless, no account, and gated by the privacy
 * kill-switch. The cache is in-memory: a lyric that failed once is not retried on every
 * recomposition, but the next app launch gets a fresh chance.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val api: LrclibApi,
    private val settings: SettingsRepository,
) {
    private val cache = HashMap<String, TrackLyrics?>()

    suspend fun forTrack(track: Track): TrackLyrics? {
        if (settings.settings.value.ui.privacyKillSwitch) return null
        if (track.title.isBlank() || track.artist.isBlank()) return null
        val key = "${track.artist.trim().lowercase()}|" +
            "${track.title.trim().lowercase()}|${track.durationMs / 1_000L}"
        if (cache.containsKey(key)) return cache[key]
        val response = runCatching {
            api.get(
                artist = track.artist,
                title = track.title,
                album = track.album.takeIf { it.isNotBlank() && it != "YouTube Music" },
                durationSeconds = (track.durationMs / 1_000L).toInt().takeIf { it > 0 },
            )
        }.getOrNull()
        val plain = response?.plainLyrics?.takeIf { it.isNotBlank() }
        val synced = response?.syncedLyrics?.takeIf { it.isNotBlank() }
        val lyrics = when {
            plain != null -> TrackLyrics(plain, synced = false)
            synced != null -> TrackLyrics(synced, synced = true)
            else -> null
        }
        cache[key] = lyrics
        return lyrics
    }
}
