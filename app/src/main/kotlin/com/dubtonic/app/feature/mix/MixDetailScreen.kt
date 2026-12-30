package com.dubtonic.app.feature.mix

import androidx.activity.compose.BackHandler

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.rememberLazyListState
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.feature.library.ScrollToPlayingButton
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.library.listRowIndexFor
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.dubtonic.app.R
import com.dubtonic.app.feature.detail.CoverPlayButton
import com.dubtonic.app.feature.detail.DetailArtwork
import com.dubtonic.app.feature.detail.DetailSectionLabel
import com.dubtonic.app.core.util.M3u8Writer
import com.dubtonic.app.feature.detail.DetailTrackRow
import com.dubtonic.app.feature.detail.glassPillFill
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome

/**
 * A "Radio from your shelf" mix: its songs in play order, with a play button that starts
 * the mix from the first song. Cards on Home open this page on tap; their cover button
 * plays the mix straight away.
 */
@Composable
fun MixDetailScreen(
    mixId: String,
    seed: Long,
    index: Int,
    onBack: () -> Unit,
    onOpenSong: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    viewModel: MixViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current

    LaunchedEffect(mixId, seed) { viewModel.bind(mixId, seed) }

    val stack = state.stack
    val tracks = state.tracks
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hidden = remember { mutableStateListOf<String>() }
    var pendingM3u by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
    ) { target ->
        val text = pendingM3u
        if (target != null && text != null) {
            runCatching {
                context.contentResolver.openOutputStream(target)?.use { out ->
                    out.write(text.toByteArray())
                }
            }
        }
        pendingM3u = null
    }
    val visibleTracks = tracks.filterNot { track -> track.id in hidden }
    val heroArt = viewModel.artUri(tracks.firstOrNull()?.coverArtId)
        ?: viewModel.artUri(stack?.coverArtIds?.firstOrNull())

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(artwork = heroArt, blurRadiusDp = 34)

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            ChromeTopBar(
                title = stack?.title ?: stringResource(R.string.mix_fallback_title),
                kicker = stringResource(R.string.mix_kicker),
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            val songsLayout = listLayoutFor(AppListCategory.SONGS)
            val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
            val listState = rememberLazyListState()
            val playingIndex = visibleTracks.indexOfFirst { track -> track.isPlayedAs(playback.trackId) }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(glassPillFill())
                                
                                .padding(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(end = 52.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DetailArtwork(
                                    uri = heroArt,
                                    fallback = stack?.title.orEmpty(),
                                    size = 120.dp,
                                    shape = RoundedCornerShape(22.dp),
                                )
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .padding(start = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.mix_label, index + 1),
                                        color = chrome.accent,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = stack?.title
                                            ?: stringResource(R.string.mix_fallback_title),
                                        color = chrome.ink,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val subtitle = stack?.subtitle.orEmpty()
                                    if (subtitle.isNotBlank()) {
                                        Text(
                                            text = subtitle,
                                            color = chrome.muted,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                            CoverPlayButton(
                                artwork = heroArt,
                                description = stringResource(R.string.mix_play),
                                size = 44.dp,
                                onClick = { viewModel.play(0) },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(top = 12.dp),
                            )
                        }
                    }
                }

                item("mix-actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChromeChip(
                            label = "Make playlist",
                            selected = false,
                            onClick = {
                                scope.launch {
                                    val id = viewModel.saveAsPlaylist()
                                    Toast.makeText(
                                        context,
                                        if (id != null) "Playlist created" else "Nothing to save",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                        )
                        ChromeChip(
                            label = "Save .m3u",
                            selected = false,
                            onClick = {
                                scope.launch {
                                    when (val result = viewModel.exportText()) {
                                        is com.dubtonic.app.core.result.AppResult.Success -> {
                                            pendingM3u = result.value
                                            exportLauncher.launch(
                                                M3u8Writer.fileName(
                                                    state.stack?.title ?: "Mix",
                                                ),
                                            )
                                        }
                                        is com.dubtonic.app.core.result.AppResult.Failure -> {
                                            Toast.makeText(
                                                context,
                                                result.error.message,
                                                Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                }
                            },
                        )
                        ChromeChip(
                            label = "Re-mix",
                            selected = false,
                            onClick = viewModel::remix,
                        )
                        ScrollToPlayingButton(
                            enabled = playingIndex >= 0,
                            onClick = {
                                if (playingIndex >= 0) {
                                    scope.launch {
                                        listState.animateScrollToItem(
                                            3 + listRowIndexFor(
                                                playingIndex,
                                                songsLayout,
                                                songsGridColumns,
                                            ),
                                        )
                                    }
                                }
                            },
                        )
                    }
                }

                item { DetailSectionLabel(stringResource(R.string.mix_tracks)) }

                listLayoutItems(
                    items = visibleTracks,
                    layout = songsLayout,
                    gridColumns = songsGridColumns,
                    itemKey = { track -> track.id },
                ) { track, rowLayout ->
                    val position = visibleTracks.indexOf(track)
                    DetailTrackRow(
                        track = track,
                        artwork = viewModel.artUri(track.coverArtId),
                        isPlaying = track.isPlayedAs(playback.trackId) && playback.isPlaying,
                        onPlay = { viewModel.play(tracks.indexOf(track)) },
                        onAddToQueue = { viewModel.addToQueue(track) },
                        onPlayNext = { viewModel.playNext(track) },
                        swipeRightAction = ui.swipeRightAction,
                        swipeLeftLabel = "Remove from mix",
                        onSwipeLeft = { hidden.add(track.id) },
                        onOpenAlbum = track.albumId
                            ?.takeIf { it.isNotBlank() }
                            ?.let { albumId -> { onOpenAlbum(albumId) } },
                        onOpenDetail = { onOpenSong(track.id) },
                        position = position + 1,
                        layout = rowLayout,
                        gridColumns = songsGridColumns,
                    )
                }

                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
