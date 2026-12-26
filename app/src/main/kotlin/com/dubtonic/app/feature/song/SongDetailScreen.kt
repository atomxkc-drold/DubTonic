package com.dubtonic.app.feature.song

import androidx.activity.compose.BackHandler

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.SubsonicUrls
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.detail.DetailPlayButton
import com.dubtonic.app.feature.detail.DetailSectionLabel
import com.dubtonic.app.feature.detail.GlassPill
import com.dubtonic.app.feature.detail.GlassPillText
import com.dubtonic.app.feature.detail.artworkUri
import com.dubtonic.app.feature.detail.toMediaItem
import com.dubtonic.app.feature.player.CodecQualityBadge
import com.dubtonic.app.feature.player.PlaybackConnection
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.components.SourcePill
import com.dubtonic.app.feature.metadata.MetadataEditorSheet
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.image.AlbumPaletteRepository
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.inkOn
import com.dubtonic.app.ui.theme.ratingColor
import com.dubtonic.app.ui.theme.ratingLabel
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
    private val paletteRepository: AlbumPaletteRepository,
    private val settingsRepository: SettingsRepository,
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

    /** The cover's dominant colour, used as the technical card's fill. */
    suspend fun albumColor(coverArtId: String?): Color = paletteRepository
        .colorsFor(artUri(coverArtId), settingsRepository.settings.value.ui.albumColorMode)
        .primary

    /** Queues just this song unless it already owns the queue. */
    fun play() {
        val current = track.value ?: return
        connection.play(listOf(current.toMediaItem(urls)), 0)
    }

    fun playNext() {
        val current = track.value ?: return
        connection.playNext(listOf(current.toMediaItem(urls)))
    }

    fun addToQueue() {
        val current = track.value ?: return
        connection.addToQueue(listOf(current.toMediaItem(urls)))
    }

    fun toggleFavorite() {
        val current = track.value ?: return
        viewModelScope.launch { repository.toggleFavorite(current.id, !current.isFavorite) }
    }

    /** Tapping the rating that is already showing clears it. */
    fun setRating(rating: Float) {
        val current = track.value ?: return
        val next = if (current.rating == rating) 0f else rating
        viewModelScope.launch { repository.setRating(current.id, next) }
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
    BackHandler { onBack() }
    val track by viewModel.track.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }
    var addToPlaylistIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var showMetadataEditor by remember { mutableStateOf(false) }

    LaunchedEffect(trackId) { viewModel.bindTrack(trackId) }

    val chrome = LocalChrome.current
    val isCurrent = track?.isPlayedAs(playback.trackId) == true ||
        playback.trackId == trackId && trackId.isNotBlank()

    // Technical card: the album cover decides the fill, the fill decides the ink.
    val techShape = RoundedCornerShape(20.dp)
    var techColor by remember {
        mutableStateOf(chrome.ink.copy(alpha = 0.12f).compositeOver(chrome.base))
    }
    LaunchedEffect(track?.coverArtId) {
        track?.coverArtId?.let { id ->
            techColor = runCatching { viewModel.albumColor(id) }.getOrDefault(techColor)
        }
    }
    val cardColor by animateColorAsState(
        targetValue = techColor,
        animationSpec = tween(600),
        label = "technicalCard",
    )
    val cardInk = inkOn(cardColor)

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            blurRadiusDp = 34,
            reducedMotion = ui.reducedMotion,
        )

        val body: @Composable (Modifier, Dp) -> Unit = { scrollModifier, topSpace ->
            Column(
                modifier = scrollModifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (topSpace > 0.dp) {
                    Spacer(Modifier.height(topSpace))
                }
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
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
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
                    if (track?.localUri != null) {
                        GlassPill(onClick = { showMetadataEditor = true }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit metadata",
                                tint = chrome.ink.copy(alpha = 0.75f),
                                modifier = Modifier.size(15.dp),
                            )
                            GlassPillText("EDIT TAGS")
                        }
                    }
                }

                StarRating(
                    rating = track?.rating ?: 0f,
                    enabled = track != null,
                    onRate = viewModel::setRating,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassPill(onClick = viewModel::playNext) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Play next",
                            tint = chrome.ink.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                        GlassPillText("PLAY NEXT")
                    }
                    GlassPill(onClick = viewModel::addToQueue) {
                        Icon(
                            imageVector = PlayerIcons.Queue,
                            contentDescription = "Add to queue",
                            tint = chrome.ink.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                        GlassPillText("QUEUE")
                    }
                    GlassPill(
                        onClick = {
                            track?.let { addToPlaylistIds = listOf(it.id) }
                        },
                    ) {
                        Icon(
                            imageVector = PlayerIcons.PlaylistAdd,
                            contentDescription = "Add to playlist",
                            tint = chrome.ink.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                        GlassPillText("PLAYLIST")
                    }
                }

                track?.let { song ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CodecQualityBadge(track = song)
                        SourcePill(track = song)
                    }
                }

                DetailSectionLabel("TECHNICAL")

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(techShape)
                        .background(cardColor)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FactRow("Format", track?.format?.uppercase() ?: "—", cardInk)
                    track?.bitrateKbps?.takeIf { it > 0 }?.let { FactRow("Bitrate", "$it kbps", cardInk) }
                    track?.sampleRateHz?.takeIf { it > 0 }?.let {
                        FactRow("Sample rate", sampleRateLabel(it), cardInk)
                    }
                    track?.bitsPerSample?.let { FactRow("Bit depth", "$it bit", cardInk) }
                    track?.channels?.takeIf { it > 0 }?.let { FactRow("Channels", "$it", cardInk) }
                    track?.sizeBytes?.takeIf { it > 0 }?.let {
                        FactRow("Size", "%.1f MB".format(it / 1_048_576.0), cardInk)
                    }
                    track?.durationMs?.takeIf { it > 0 }?.let {
                        FactRow("Duration", clockTime(it), cardInk)
                    }
                    track?.year?.let { FactRow("Year", "$it", cardInk) }
                    track?.primaryGenre?.let { FactRow("Genre", it, cardInk) }
                }

                Spacer(Modifier.height(24.dp))
            }
        }

        if (stickyBar) {
            body(Modifier.fillMaxSize().navigationBarsPadding(), barHeight)
        } else {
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
                body(Modifier.fillMaxSize(), 0.dp)
            }
        }
        }

        if (stickyBar) {
            StickyTopBar(
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onGloballyPositioned { coordinates ->
                        val measured = with(density) { coordinates.size.height.toDp() }
                        if (measured != barHeight) barHeight = measured
                    },
            ) {
                ChromeTopBar(
                    title = track?.title ?: "Song",
                    kicker = "Song",
                    onBack = onBack,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }

    if (addToPlaylistIds.isNotEmpty()) {
        AddToPlaylistSheet(
            trackIds = addToPlaylistIds,
            onDismiss = { addToPlaylistIds = emptyList() },
        )
    }

    val localUri = track?.localUri
    if (showMetadataEditor && localUri != null) {
        MetadataEditorSheet(
            uri = localUri,
            codec = track?.format.orEmpty(),
            artworkUri = track?.coverArtId,
            onDismiss = { showMetadataEditor = false },
        )
    }
}

@Composable
private fun FactRow(label: String, value: String, ink: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label.uppercase(),
            color = ink.copy(alpha = 0.7f),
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

/**
 * Five tappable stars in half-star steps: the left half of a star sets x.5, the right half
 * sets the whole star, and tapping the value that is already showing clears the rating.
 * Gold at 5, silver at 4, neutral ink below that.
 */
@Composable
private fun StarRating(
    rating: Float,
    enabled: Boolean,
    onRate: (Float) -> Unit,
) {
    val chrome = LocalChrome.current
    val tint = ratingColor(rating, chrome.ink)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        (1..5).forEach { star ->
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .semantics {
                        contentDescription = "Rate $star out of 5, or the left half for " +
                            "${star - 0.5} out of 5"
                    }
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(star) {
                                val middle = size.width / 2
                                detectTapGestures { offset ->
                                    onRate(if (offset.x < middle) star - 0.5f else star.toFloat())
                                }
                            }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                HalfStar(
                    fraction = (rating - (star - 1)).coerceIn(0f, 1f),
                    tint = tint,
                    emptyTint = if (enabled) chrome.ink.copy(alpha = 0.22f) else chrome.ink.copy(alpha = 0.12f),
                )
            }
        }
        if (rating > 0f) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = ratingLabel(rating),
                color = tint,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * One star lit to [fraction] (0f, 0.5f or 1f). The dim layer is the same glyph, so a half
 * rating reads as a half-filled star rather than a different icon, and the bright layer is
 * clipped to its share of the width instead of being squashed into it.
 */
@Composable
private fun HalfStar(
    fraction: Float,
    tint: Color,
    emptyTint: Color,
    modifier: Modifier = Modifier,
) {
    val filled = fraction.coerceIn(0f, 1f)
    Box(modifier.size(22.dp), contentAlignment = Alignment.CenterStart) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = emptyTint,
            modifier = Modifier.matchParentSize(),
        )
        if (filled > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(filled)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
