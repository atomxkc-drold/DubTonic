package com.androidharness.musicplayer.feature.song

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.remote.SubsonicUrls
import com.androidharness.musicplayer.domain.repository.MusicRepository
import com.androidharness.musicplayer.feature.detail.DetailArtwork
import com.androidharness.musicplayer.feature.detail.DetailPlayButton
import com.androidharness.musicplayer.feature.detail.DetailSectionLabel
import com.androidharness.musicplayer.feature.detail.GlassPill
import com.androidharness.musicplayer.feature.detail.GlassPillText
import com.androidharness.musicplayer.feature.detail.artworkUri
import com.androidharness.musicplayer.feature.detail.glassPillFill
import com.androidharness.musicplayer.feature.detail.glassPillInk
import com.androidharness.musicplayer.feature.detail.toMediaItem
import com.androidharness.musicplayer.feature.player.CodecQualityBadge
import com.androidharness.musicplayer.feature.player.PlaybackConnection
import com.androidharness.musicplayer.feature.player.PlayerViewModel
import com.androidharness.musicplayer.feature.player.SourceBadge
import com.androidharness.musicplayer.ui.chrome.ChromeBackdrop
import com.androidharness.musicplayer.ui.chrome.ChromeTopBar
import com.androidharness.musicplayer.ui.chrome.LocalChrome
import com.androidharness.musicplayer.ui.icons.PlayerIcons
import com.androidharness.musicplayer.ui.theme.PillShape
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Song detail: metadata, quality facts and the two cross-links that matter. */
@HiltViewModel
class SongDetailViewModel @Inject constructor(
    private val repository: MusicRepository,
    private val urls: SubsonicUrls,
    private val connection: PlaybackConnection,
) : ViewModel() {

    private val trackId = MutableStateFlow("")

    val track: StateFlow<Track?> = combine(
        trackId,
        repository.observeTracks(),
    ) { id, tracks ->
        if (id.isBlank()) null else tracks.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun bindTrack(id: String) {
        if (trackId.value != id) trackId.value = id
    }

    fun artUri(coverArtId: String?): Uri? = artworkUri(urls, coverArtId)

    /** Queues just this song unless it already owns the queue. */
    fun play() {
        val current = track.value ?: return
        connection.play(listOf(current.toMediaItem(urls)), 0)
    }

    fun toggleFavorite() {
        val current = track.value ?: return
        viewModelScope.launch { repository.toggleFavorite(current.id, !current.isFavorite) }
    }

    fun download() {
        val current = track.value ?: return
        viewModelScope.launch {
            if (current.isDownloaded) {
                repository.removeDownload(current.id)
            } else {
                repository.downloadTrack(current.id)
            }
        }
    }
}

@Composable
fun SongDetailScreen(
    trackId: String,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    viewModel: SongDetailViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val track by viewModel.track.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()

    LaunchedEffect(trackId) { viewModel.bindTrack(trackId) }

    val chrome = LocalChrome.current
    val isCurrent = playback.trackId == trackId && trackId.isNotBlank()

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
                title = track?.title ?: "Song",
                kicker = "Song",
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailArtwork(
                    uri = viewModel.artUri(track?.coverArtId),
                    fallback = track?.album.orEmpty(),
                    size = 220.dp,
                    shape = RoundedCornerShape(28.dp),
                )

                Text(
                    text = track?.title ?: "Unknown title",
                    color = chrome.ink,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    track?.artistId?.takeIf { it.isNotBlank() }?.let { id ->
                        GlassPill(onClick = { onOpenArtist(id) }) {
                            Icon(
                                PlayerIcons.Artist,
                                contentDescription = null,
                                tint = chrome.ink.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp),
                            )
                            GlassPillText(track?.artist.orEmpty().uppercase())
                        }
                    }
                    track?.albumId?.takeIf { it.isNotBlank() }?.let { id ->
                        GlassPill(onClick = { onOpenAlbum(id) }) {
                            Icon(
                                PlayerIcons.Album,
                                contentDescription = null,
                                tint = chrome.ink.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp),
                            )
                            GlassPillText(track?.album.orEmpty().uppercase())
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val playingThis = isCurrent && playback.isPlaying
                    DetailPlayButton(
                        label = when {
                            playingThis -> "Pause"
                            isCurrent -> "Resume"
                            else -> "Play"
                        },
                        onClick = {
                            if (isCurrent) playerViewModel.playPause() else viewModel.play()
                        },
                    )
                    GlassPill(onClick = viewModel::toggleFavorite) {
                        Icon(
                            imageVector = if (track?.isFavorite == true) {
                                Icons.Filled.Favorite
                            } else {
                                Icons.Filled.FavoriteBorder
                            },
                            contentDescription = "Favorite",
                            tint = if (track?.isFavorite == true) chrome.accent else chrome.ink,
                            modifier = Modifier.size(15.dp),
                        )
                        GlassPillText(if (track?.isFavorite == true) "FAVORITED" else "FAVORITE")
                    }
                    GlassPill(onClick = viewModel::download) {
                        Icon(
                            imageVector = if (track?.isDownloaded == true) {
                                PlayerIcons.Check
                            } else {
                                PlayerIcons.Download
                            },
                            contentDescription = "Download",
                            tint = if (track?.isDownloaded == true) chrome.accent else chrome.ink,
                            modifier = Modifier.size(15.dp),
                        )
                        GlassPillText(if (track?.isDownloaded == true) "OFFLINE" else "DOWNLOAD")
                    }
                }

                track?.let { song ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CodecQualityBadge(track = song)
                        SourceBadge(track = song)
                    }
                }

                DetailSectionLabel("TECHNICAL")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(glassPillFill())
                        .border(1.dp, chrome.ink.copy(alpha = 0.12f), PillShape)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val ink = glassPillInk(glassPillFill())
                    FactRow("Format", track?.format?.uppercase() ?: "—", ink)
                    track?.bitrateKbps?.takeIf { it > 0 }?.let { FactRow("Bitrate", "$it kbps", ink) }
                    track?.sampleRateHz?.takeIf { it > 0 }?.let {
                        FactRow("Sample rate", sampleRateLabel(it), ink)
                    }
                    track?.bitsPerSample?.let { FactRow("Bit depth", "$it bit", ink) }
                    track?.channels?.takeIf { it > 0 }?.let { FactRow("Channels", "$it", ink) }
                    track?.sizeBytes?.takeIf { it > 0 }?.let {
                        FactRow("Size", "%.1f MB".format(it / 1_048_576.0), ink)
                    }
                    track?.durationMs?.takeIf { it > 0 }?.let {
                        FactRow("Duration", clockTime(it), ink)
                    }
                    track?.year?.let { FactRow("Year", "$it", ink) }
                    track?.genre?.takeIf { it.isNotBlank() }?.let { FactRow("Genre", it, ink) }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FactRow(label: String, value: String, ink: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label.uppercase(),
            color = ink.copy(alpha = 0.6f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            color = ink,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun sampleRateLabel(hz: Int): String = when {
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> "%.1f kHz".format(hz / 1000.0)
}

private fun clockTime(durationMs: Long): String {
    val totalSeconds = durationMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
