package com.dubtonic.app.domain.repository

import com.dubtonic.app.core.model.ArtistProfile
import kotlinx.coroutines.flow.Flow

/**
 * External artist portraits and biographies.
 *
 * Reads are cache-first: [cached] answers instantly from Room (and works offline), while
 * [resolve] refreshes from the network only when the stored row is stale. A miss is stored
 * too, so an artist the source does not know is not re-queried on every screen open.
 */
interface ArtistProfileRepository {

    fun observe(artistId: String): Flow<ArtistProfile?>

    /** Every cached profile, keyed by artist id, for list avatars. */
    fun observeProfiles(): Flow<Map<String, ArtistProfile>>

    /** Stored profile, even if stale, or null when nothing was ever fetched. */
    suspend fun cached(artistId: String): ArtistProfile?

    /**
     * Refreshes the profile for [artistId]. Returns the newest usable profile, or null when
     * the source has nothing and no older row exists.
     */
    suspend fun resolve(
        artistId: String,
        name: String,
        musicBrainzId: String? = null,
    ): ArtistProfile?

    /** Fills profiles for artists that have none, at most [limit] of them. Returns the count. */
    suspend fun backfill(limit: Int): Int

    /** Forgets every cached profile so a new metadata source is not shadowed by old rows. */
    suspend fun clearCache()
}
