package com.dubtonic.app.playback

import android.net.Uri
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.dubtonic.app.core.model.Album
import com.dubtonic.app.core.model.Artist
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

/**
 * In-memory browse tree for MediaLibrarySession. Callbacks run on the session thread,
 * so every lookup here is a snapshot read, never a database or network call.
 */
@Singleton
class LibraryTree @Inject constructor(
    repository: MusicRepository,
    private val urls: SubsonicUrls,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val tracks = repository.observeTracks()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    private val albums = repository.observeAlbums()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    private val artists = repository.observeArtists()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun root(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("Library")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    fun children(parentId: String, page: Int, pageSize: Int): List<MediaItem> {
        val safePage = page.coerceAtLeast(0)
        val safeSize = pageSize.coerceAtLeast(1)
        val start = safePage * safeSize

        // Page before mapping. Browsing used to convert every track, album and artist into a
        // MediaItem and then drop all but one page; on a large library that allocated tens of
        // thousands of objects per browse request.
        fun <T> pageOf(items: List<T>, item: (T) -> MediaItem): List<MediaItem> {
            if (start >= items.size) return emptyList()
            val end = (start + safeSize).coerceAtMost(items.size)
            return items.subList(start, end).map(item)
        }

        return when {
            parentId == ROOT_ID -> listOf(
                category(TRACKS_ID, "Tracks"),
                category(ALBUMS_ID, "Albums"),
                category(ARTISTS_ID, "Artists"),
            )
            parentId == TRACKS_ID -> pageOf(tracks.value, ::trackItem)
            parentId == ALBUMS_ID -> pageOf(albums.value, ::albumItem)
            parentId == ARTISTS_ID -> pageOf(artists.value, ::artistItem)
            parentId.startsWith(ALBUM_PREFIX) -> {
                val albumId = parentId.removePrefix(ALBUM_PREFIX)
                val items = tracks.value
                    .filter { it.albumId == albumId }
                    .sortedWith(compareBy({ it.discNumber ?: 0 }, { it.trackNumber ?: 0 }))
                pageOf(items, ::trackItem)
            }
            parentId.startsWith(ARTIST_PREFIX) -> {
                val artistId = parentId.removePrefix(ARTIST_PREFIX)
                pageOf(tracks.value.filter { it.artistId == artistId }, ::trackItem)
            }
            else -> emptyList()
        }
    }

    private fun category(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    private fun trackItem(track: Track): MediaItem =
        track.toMediaItem(artworkUri = artwork(track.coverArtId))

    private fun albumItem(album: Album): MediaItem = MediaItem.Builder()
        .setMediaId("$ALBUM_PREFIX${album.id}")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(album.name)
                .setArtist(album.artist)
                .setArtworkUri(artwork(album.coverArtId))
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS)
                .build()
        )
        .build()

    private fun artistItem(artist: Artist): MediaItem = MediaItem.Builder()
        .setMediaId("$ARTIST_PREFIX${artist.id}")
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(artist.name)
                .setArtworkUri(artwork(artist.coverArtId))
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

    private fun artwork(coverArtId: String?): Uri? = coverArtId?.let {
        runCatching { urls.coverArtUrl(it, size = 512).toUri() }.getOrNull()
    }

    companion object {
        const val ROOT_ID = "root"
        const val TRACKS_ID = "category:tracks"
        const val ALBUMS_ID = "category:albums"
        const val ARTISTS_ID = "category:artists"
        const val ALBUM_PREFIX = "album:"
        const val ARTIST_PREFIX = "artist:"
    }
}
