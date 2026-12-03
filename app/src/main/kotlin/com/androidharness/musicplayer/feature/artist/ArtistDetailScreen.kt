package com.androidharness.musicplayer.feature.artist

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidharness.musicplayer.core.model.Album
import com.androidharness.musicplayer.data.remote.SubsonicApi
import com.androidharness.musicplayer.data.local.LocalLibraryRepository
import com.androidharness.musicplayer.data.local.toTrack
import com.androidharness.musicplayer.core.model.Artist
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.data.settings.UiSettings
import com.androidharness.musicplayer.domain.repository.MusicRepository
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import com.androidharness.musicplayer.feature.detail.DetailArtwork
import com.androidharness.musicplayer.feature.detail.DetailPlayButton
import com.androidharness.musicplayer.feature.detail.DetailSectionLabel
import com.androidharness.musicplayer.feature.detail.DetailTrackRow
import com.androidharness.musicplayer.feature.detail.GlassPill
import com.androidharness.musicplayer.feature.detail.GlassPillText
import com.androidharness.musicplayer.feature.detail.MetaCard
import com.androidharness.musicplayer.feature.detail.artworkUri
import com.androidharness.musicplayer.feature.detail.toMediaItem
import com.androidharness.musicplayer.feature.library.albumOrder
import com.androidharness.musicplayer.feature.player.PlaybackConnection
import com.androidharness.musicplayer.feature.player.PlayerViewModel
import com.androidharness.musicplayer.ui.chrome.ChromeBackdrop
import com.androidharness.musicplayer.ui.chrome.ChromeTopBar
import com.androidharness.musicplayer.ui.chrome.LocalChrome
import com.androidharness.musicplayer.ui.theme.PillShape
import com.androidharness.musicplayer.ui.theme.SpringSpecs
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Artist detail, driven entirely by the local library so it opens offline.
 *
 * The id arrives from the navigation route; [bindArtist] is the single place that decides
 * which artist the screen shows, which keeps the screen free of navigation plumbing.
 */
@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val localLibrary: LocalLibraryRepository,
    private val api: SubsonicApi,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val artistId = MutableStateFlow("")

    val artist: StateFlow<Artist?> = combine(
        artistId,
        repository.observeArtists(),
    ) { id, artists ->
        if (id.isBlank()) null else artists.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val allTracks: StateFlow<List<Track>> = repository.observeTracks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val localTracks: StateFlow<List<Track>> = localLibrary.state
        .map { state -> state.tracks.map { it.toTrack() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tracks: StateFlow<List<Track>> = combine(
        combine(artistId, allTracks) { id, library ->
            id to library.filter { track -> track.artistId == id }
        },
        localTracks,
        artist,
    ) { (id, server), local, current ->
        val name = current?.name?.trim()?.lowercase()
        val fromPhone = local.filter { file ->
            name != null && file.artist.trim().lowercase() == name && file.artistId != id
        }
        (server + fromPhone).distinctBy { it.id }
            .sortedWith(
                compareBy<Track> { it.album }
                    .thenBy { it.discNumber ?: 1 }
                    .thenBy { it.trackNumber ?: 0 },
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Albums by id, plus albums that only carry the artist's name (older servers). */
    val albums: StateFlow<List<Album>> = combine(
        artistId,
        repository.observeAlbums(),
        artist,
    ) { id, library, current ->
        val name = current?.name?.trim()?.lowercase()
        val localMine = localTracks.value
            .filter { it.artistId != id && name != null && it.artist.trim().lowercase() == name }
        val localAlbums = localMine.map { file ->
            Album(
                id = file.albumId.orEmpty(),
                name = file.album.ifBlank { file.title },
                artist = file.artist,
                artistId = file.artistId,
                coverArtId = null,
                songCount = 1,
                durationMs = file.durationMs,
                year = file.year,
            )
        }
        val server = library.filter { album ->
            album.artistId == id ||
                (album.artistId.isNullOrBlank() && name != null &&
                    album.artist.trim().lowercase() == name)
        }
        (server + localAlbums).distinctBy { it.id }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { album: Album -> album.name })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val ui: StateFlow<UiSettings> = settingsRepository.settings
        .map { it.ui }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiSettings())

    /**
     * Artist portrait from `getArtistInfo2`, the OpenSubsonic call most servers back with
     * Last.fm artwork. It is fetched once per artist and kept in memory; the album cover of
     * the artist's first record stands in when the server has no picture.
     */
    private val remoteImage = MutableStateFlow<String?>(null)
    private val imageCache = mutableMapOf<String, String?>()

    val heroUrl: StateFlow<String?> = remoteImage.asStateFlow()

    fun bindArtist(id: String) {
        if (artistId.value != id) artistId.value = id
        if (!imageCache.containsKey(id)) {
            viewModelScope.launch {
                val url = runCatching {
                    api.getArtistInfo(urls.rest("getArtistInfo2"), id).validated().artistInfo2
                        ?.let { it.largeImageUrl ?: it.mediumImageUrl ?: it.smallImageUrl }
                        ?.takeIf { it.isNotBlank() }
                }.getOrNull()
                imageCache[id] = url
                if (artistId.value == id) remoteImage.value = url
            }
        } else {
            remoteImage.value = imageCache[id]
        }
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    fun playAll(shuffle: Boolean) {
        val items = (if (shuffle) tracks.value.shuffled() else tracks.value)
            .map { it.toMediaItem(urls) }
        if (items.isEmpty()) return
        if (shuffle) connection.playShuffled(items) else connection.play(items, 0)
    }

    fun playAlbum(albumId: String) {
        val items = albumOrder(allTracks.value.filter { it.albumId == albumId })
            .map { it.toMediaItem(urls) }
        if (items.isNotEmpty()) connection.play(items, 0)
    }

    /** Plays the artist queue starting at the tapped song. */
    fun playTrack(trackId: String) {
        val queue = tracks.value
        val index = queue.indexOfFirst { it.id == trackId }
        if (index < 0) return
        connection.play(queue.map { it.toMediaItem(urls) }, index)
    }
}

@Composable
fun ArtistDetailScreen(
    artistId: String,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    viewModel: ArtistDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val artist by viewModel.artist.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val heroUrl by viewModel.heroUrl.collectAsStateWithLifecycle()
    val artistAlbums by viewModel.albums.collectAsStateWithLifecycle()
    // A server portrait first, then the first album cover, then nothing.
    val heroUri = remember(heroUrl, artistAlbums, artist) {
        heroUrl?.toUri()
            ?: artistAlbums.firstOrNull()?.coverArtId?.let(viewModel::artUri)
    }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val motion = remember(ui) { SpringSpecs(ui) }

    LaunchedEffect(artistId) { viewModel.bindArtist(artistId) }

    val chrome = LocalChrome.current

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            blurRadiusDp = ui.blurRadiusDp,
            reducedMotion = ui.reducedMotion,
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            ChromeTopBar(
                title = artist?.name ?: "Artist",
                kicker = "Artist",
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    ArtistHero(
                        artist = artist,
                        artworkUri = viewModel.artUri(artist?.coverArtId),
                        albumCount = albums.size,
                        trackCount = tracks.size,
                        onPlayAll = { viewModel.playAll(shuffle = false) },
                        onShuffle = { viewModel.playAll(shuffle = true) },
                    )
                }

                if (albums.isNotEmpty()) {
                    item { DetailSectionLabel("ALBUMS · ${albums.size}") }
                    items(albums, key = { it.id }) { album ->
                        ArtistAlbumRow(
                            album = album,
                            artwork = viewModel.artUri(album.coverArtId),
                            motion = motion,
                            onOpen = { onOpenAlbum(album.id) },
                            onPlay = { viewModel.playAlbum(album.id) },
                        )
                    }
                }

                if (tracks.isNotEmpty()) {
                    item { DetailSectionLabel("SONGS · ${tracks.size}") }
                    items(tracks, key = { it.id }) { track ->
                        DetailTrackRow(
                            track = track,
                            artwork = viewModel.artUri(track.coverArtId),
                            isPlaying = playback.trackId == track.id && playback.isPlaying,
                            onPlay = { viewModel.playTrack(track.id) },
                            onOpenAlbum = track.albumId
                                ?.takeIf { it.isNotBlank() }
                                ?.let { id -> { onOpenAlbum(id) } },
                            onOpenDetail = { onOpenSong(track.id) },
                        )
                    }
                }

                if (artist == null) {
                    item {
                        Text(
                            text = "This artist is not in the local library yet. Sync to fill it in.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun ArtistHero(
    artist: Artist?,
    artworkUri: Uri?,
    albumCount: Int,
    trackCount: Int,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DetailArtwork(
            uri = artworkUri,
            fallback = artist?.name.orEmpty(),
            size = 164.dp,
            shape = CircleShape,
        )
        Text(
            text = artist?.name ?: "Unknown artist",
            color = chrome.ink,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetaCard { GlassPillText("$albumCount ALBUMS") }
            MetaCard { GlassPillText("$trackCount SONGS") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DetailPlayButton(label = "Play all", onClick = onPlayAll)
            GlassPill(onClick = onShuffle) {
                GlassPillText("SHUFFLE")
            }
        }
    }
}

@Composable
private fun ArtistAlbumRow(
    album: Album,
    artwork: Uri?,
    motion: SpringSpecs,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(chrome.ink.copy(alpha = if (chrome.dark) 0.12f else 0.08f))
            .border(1.dp, chrome.ink.copy(alpha = 0.12f), PillShape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DetailArtwork(
            uri = artwork,
            fallback = album.name,
            size = 54.dp,
            shape = RoundedCornerShape(16.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = album.name,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    album.year?.toString(),
                    "${album.songCount} songs",
                ).joinToString(" · "),
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GlassPill(onClick = onPlay) {
            Text(
                text = "PLAY",
                color = chrome.accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
