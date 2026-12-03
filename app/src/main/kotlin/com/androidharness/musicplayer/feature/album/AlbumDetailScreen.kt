package com.androidharness.musicplayer.feature.album

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidharness.musicplayer.core.model.Album
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.local.LocalLibraryRepository
import com.androidharness.musicplayer.data.local.toTrack
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.domain.repository.MusicRepository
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
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Album detail. Reads straight from Room, so a downloaded album opens with no network at
 * all, and the artist is always one tap away.
 */
@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
    private val localLibrary: LocalLibraryRepository,
) : ViewModel() {

    private val albumId = MutableStateFlow("")

    val album: StateFlow<Album?> = combine(
        albumId,
        repository.observeAlbums(),
    ) { id, albums ->
        if (id.isBlank()) null else albums.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Server tracks plus any on-device files tagged with this album, so a phone copy of the
     * record sits in the same running order instead of hiding in the Local tab.
     */
    val tracks: StateFlow<List<Track>> = combine(
        albumId,
        repository.observeTracks(),
        localLibrary.state,
    ) { id, tracks, local ->
        if (id.isBlank()) {
            emptyList()
        } else {
            val server = tracks.filter { it.albumId == id }
            val album = album.value
            val name = album?.name?.trim()?.lowercase()
            val artist = album?.artist?.trim()?.lowercase()
            val localMatches = local.tracks.map { it.toTrack() }.filter { file ->
                name != null && file.album.trim().lowercase() == name &&
                    (artist.isNullOrBlank() || file.artist.trim().lowercase() == artist)
            }
            albumOrder((server + localMatches).distinctBy { it.id })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun bindAlbum(id: String) {
        if (albumId.value != id) albumId.value = id
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    fun playAll(shuffle: Boolean) {
        val items = (if (shuffle) tracks.value.shuffled() else tracks.value)
            .map { it.toMediaItem(urls) }
        if (items.isEmpty()) return
        if (shuffle) connection.playShuffled(items) else connection.play(items, 0)
    }

    fun playTrack(index: Int) {
        val items = tracks.value.map { it.toMediaItem(urls) }
        if (index !in items.indices) return
        connection.play(items, index)
    }
}

@Composable
fun AlbumDetailScreen(
    albumId: String,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenSong: (String) -> Unit,
    viewModel: AlbumDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val album by viewModel.album.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()

    LaunchedEffect(albumId) { viewModel.bindAlbum(albumId) }

    val chrome = LocalChrome.current
    val totalDurationMs = tracks.sumOf { it.durationMs }

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            blurRadiusDp = 34,
            reducedMotion = false,
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            ChromeTopBar(
                title = album?.name ?: "Album",
                kicker = album?.artist ?: "Album",
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DetailArtwork(
                                uri = viewModel.artUri(album?.coverArtId),
                                fallback = album?.name.orEmpty(),
                                size = 150.dp,
                                shape = RoundedCornerShape(24.dp),
                            )
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(start = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = album?.name ?: "Unknown album",
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                album?.artist?.takeIf { it.isNotBlank() }?.let { artist ->
                                    GlassPill(onClick = { onOpenArtist(album?.artistId.orEmpty()) }) {
                                        GlassPillText(artist.uppercase())
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    album?.year?.let { year -> MetaCard { GlassPillText("$year") } }
                                    MetaCard { GlassPillText("${tracks.size} TRACKS") }
                                    if (totalDurationMs > 0) {
                                        MetaCard { GlassPillText(listenTime(totalDurationMs)) }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DetailPlayButton(
                                label = "Play album",
                                onClick = { viewModel.playAll(shuffle = false) },
                            )
                            GlassPill(onClick = { viewModel.playAll(shuffle = true) }) {
                                GlassPillText("SHUFFLE")
                            }
                        }
                    }
                }

                item { DetailSectionLabel("TRACKS") }

                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    DetailTrackRow(
                        track = track,
                        artwork = viewModel.artUri(track.coverArtId),
                        isPlaying = playback.trackId == track.id && playback.isPlaying,
                        onPlay = { viewModel.playTrack(index) },
                        onOpenArtist = album?.artistId
                            ?.takeIf { it.isNotBlank() }
                            ?.let { id -> { onOpenArtist(id) } },
                        onOpenDetail = { onOpenSong(track.id) },
                        position = index + 1,
                    )
                }

                if (tracks.isEmpty()) {
                    item {
                        Text(
                            text = "No tracks stored for this album yet. Sync to pull them in.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 20.dp),
                        )
                    }
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

private fun listenTime(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes < 1L) return "<1 MIN"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}H ${minutes}M" else "$minutes MIN"
}
