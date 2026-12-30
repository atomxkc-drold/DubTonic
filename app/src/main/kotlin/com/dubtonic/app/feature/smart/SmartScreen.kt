package com.dubtonic.app.feature.smart

import androidx.activity.compose.BackHandler

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.feature.library.CompactListRow
import com.dubtonic.app.feature.library.DetailedListRow
import com.dubtonic.app.feature.library.ListCard
import com.dubtonic.app.feature.library.ListDetailedCard
import com.dubtonic.app.feature.library.ListGridTile
import com.dubtonic.app.feature.library.ListPlayBadge
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.search.SearchHistoryStrip
import com.dubtonic.app.feature.search.SearchHistoryViewModel
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.components.SourceIconBadge
import com.dubtonic.app.ui.icons.PlayerIcons

/**
 * Smart Library: semantic search, moods and "more like this" over the on-device collection.
 * Everything runs against a local sentence encoder; the screen owns the one-time model
 * download and never sends a query anywhere.
 */
@Composable
fun SmartScreen(
    onBack: () -> Unit,
    viewModel: SmartViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val status by viewModel.status.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val historyVm: SearchHistoryViewModel = hiltViewModel()
    val searchHistory by historyVm.history.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var listening by remember { mutableStateOf(false) }
    var playlistDialog by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        listening = false
        val said = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!said.isNullOrBlank()) {
            viewModel.setQuery(said)
            viewModel.submit()
        }
    }

    fun listen() {
        voiceError = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say what you want to hear")
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            voiceError = "No speech recogniser is installed on this device"
            return
        }
        listening = true
        runCatching { voiceLauncher.launch(intent) }
            .onFailure {
                listening = false
                voiceError = it.message ?: "Could not start voice search"
            }
    }

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(parallaxPx = 0f, blurRadiusDp = 44)
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            ChromeTopBar(
                title = "Smart library",
                kicker = "ON-DEVICE AI",
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))

            if (!status.modelReady) {
                SetupCard(
                    status = status,
                    onEnable = viewModel::enable,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            } else {
                SearchField(
                    value = state.query,
                    onChange = viewModel::setQuery,
                    onSubmit = {
                        viewModel.submit()
                        historyVm.remember(state.query)
                    },
                    onVoice = ::listen,
                    listening = listening,
                    focusRequester = focusRequester,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                LaunchedEffect(state.query) {
                    val q = state.query.trim()
                    if (q.length >= 2) {
                        delay(1400)
                        historyVm.remember(q)
                    }
                }
                if (state.query.isBlank()) {
                    SearchHistoryStrip(
                        history = searchHistory,
                        onPick = { term ->
                            viewModel.setQuery(term)
                            viewModel.submit()
                            historyVm.remember(term)
                        },
                        onClear = historyVm::clear,
                        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 4.dp),
                    )
                }
                if (status.indexing) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        LinearProgressIndicator(
                            progress = {
                                if (status.total == 0) 0f
                                else status.indexed.toFloat() / status.total
                            },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = chrome.accent,
                            trackColor = chrome.ink.copy(alpha = 0.10f),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Indexing ${status.indexed} / ${status.total} songs",
                            color = chrome.muted,
                            fontSize = 11.sp,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    viewModel.moods.forEach { mood ->
                        ChromeChip(
                            label = mood.label,
                            selected = state.mode == SmartMode.MOOD && state.heading == mood.label,
                            onClick = { viewModel.mood(mood) },
                        )
                    }
                }

                val message = voiceError ?: state.error
                if (message != null) {
                    Text(
                        message,
                        color = chrome.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }

                if (state.heading.isNotBlank() && state.mode != SmartMode.SEARCH) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        state.heading,
                        color = chrome.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }

                if (state.results.isNotEmpty() || state.notice != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.notice ?: "${state.results.size} tracks",
                            color = if (state.notice != null) chrome.accent else chrome.muted,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.results.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(chrome.ink.copy(alpha = 0.08f))
                                    .clickable { playlistDialog = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "+ New playlist",
                                    color = chrome.ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                if (state.loading) {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = chrome.accent, strokeWidth = 2.dp)
                    }
                } else if (state.results.isEmpty()) {
                    EmptyHint(
                        status = status,
                        query = state.query,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    )
                } else {
                    val songsLayout = listLayoutFor(AppListCategory.SONGS)
                    val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 10.dp,
                            bottom = 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(
                            if (songsLayout == AppListLayout.COMPACT_LIST) 4.dp else 8.dp,
                        ),
                    ) {
                        listLayoutItems(
                            items = state.results,
                            layout = songsLayout,
                            gridColumns = songsGridColumns,
                            itemKey = { result -> result.track.id },
                        ) { result, rowLayout ->
                            SmartRow(
                                track = result.track,
                                art = viewModel.artUri(result.track.coverArtId),
                                onPlay = { viewModel.play(result.track) },
                                onMoreLike = { viewModel.moreLike(result.track) },
                                layout = rowLayout,
                                gridColumns = songsGridColumns,
                            )
                        }
                    }
                }
            }
        }
    }

    if (playlistDialog) {
        var name by remember {
            mutableStateOf(
                state.heading.ifBlank { state.query }.trim().ifBlank { "Smart mix" },
            )
        }
        AlertDialog(
            onDismissRequest = { playlistDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveResultsAsPlaylist(name)
                        playlistDialog = false
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { playlistDialog = false }) { Text("Cancel") }
            },
        )
    }

    // Keep the keyboard out of the first paint; focus only when the index is ready.
    androidx.compose.runtime.LaunchedEffect(status.modelReady) {
        if (status.modelReady) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
}

@Composable
private fun SetupCard(
    status: SmartStatus,
    onEnable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(chrome.ink.copy(alpha = 0.06f))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                PlayerIcons.Sparkle,
                contentDescription = null,
                tint = chrome.accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Search your songs by meaning",
                color = chrome.ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "DubTonic downloads a 6 MB sentence-encoder model once, then indexes your " +
                "library on the phone. Ask for \"rainy night jazz\", \"something for the gym\" " +
                "or a mood, and it ranks your own songs. No query or song title leaves the device.",
            color = chrome.muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(14.dp))
        if (status.downloading) {
            LinearProgressIndicator(
                progress = { status.downloadProgress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = chrome.accent,
                trackColor = chrome.ink.copy(alpha = 0.10f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Downloading model · ${(status.downloadProgress * 100).toInt()}%",
                color = chrome.muted,
                fontSize = 11.sp,
            )
        } else {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(chrome.accent)
                    .clickable(onClick = onEnable)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    "Download 6 MB model",
                    color = chrome.accentInk,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (status.error != null) {
            Spacer(Modifier.height(8.dp))
            Text(status.error, color = Color(0xFFE05A4E), fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Model: MediaPipe Universal Sentence Encoder (Apache-2.0).",
            color = chrome.muted.copy(alpha = 0.8f),
            fontSize = 10.sp,
        )
    }
}

@Composable
private fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVoice: () -> Unit,
    listening: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.07f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = chrome.muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    "Describe what you want to hear",
                    color = chrome.muted.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = TextStyle(color = chrome.ink, fontSize = 14.sp),
                cursorBrush = SolidColor(chrome.ink),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Clear",
                tint = chrome.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onChange("") },
            )
            Spacer(Modifier.width(10.dp))
        }
        Icon(
            PlayerIcons.Waveform,
            contentDescription = if (listening) "Listening" else "Voice search",
            tint = if (listening) chrome.accent else chrome.muted,
            modifier = Modifier
                .size(20.dp)
                .clickable(onClick = onVoice),
        )
    }
}

@Composable
private fun SmartCover(
    art: android.net.Uri?,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .clip(shape)
            .background(chrome.ink.copy(alpha = 0.08f)),
    ) {
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SmartRow(
    track: Track,
    art: android.net.Uri?,
    onPlay: () -> Unit,
    onMoreLike: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    val chrome = LocalChrome.current
    if (layout != AppListLayout.PILLS) {
        val title = track.title.ifBlank { "Untitled" }
        val subtitle = listOfNotNull(
            track.artist.ifBlank { null },
            track.album.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { null }
        val detail = listOfNotNull(
            track.format?.uppercase()?.takeIf { it.isNotBlank() },
            track.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" },
        ).joinToString(" · ").ifBlank { null }
        val moreButton: @Composable () -> Unit = {
            Icon(
                PlayerIcons.Sparkle,
                contentDescription = "More like this",
                tint = chrome.accent,
                modifier = Modifier
                    .size(34.dp)
                    .clickable(onClick = onMoreLike)
                    .padding(7.dp),
            )
        }
        when (layout) {
            AppListLayout.PILLS -> Unit
            AppListLayout.COMPACT_LIST -> CompactListRow(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                leading = {
                    SmartCover(
                        art = art,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(9.dp),
                    )
                },
                trailing = { moreButton() },
            )
            AppListLayout.DETAILED_LIST -> DetailedListRow(
                title = title,
                subtitle = subtitle,
                detail = detail,
                onClick = onPlay,
                leading = {
                    SmartCover(
                        art = art,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(14.dp),
                    )
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onPlay, size = 30.dp)
                        moreButton()
                    }
                },
            )
            AppListLayout.CARDS -> ListCard(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                onPlay = onPlay,
                art = { modifier ->
                    SmartCover(
                        art = art,
                        modifier = modifier,
                        shape = RoundedCornerShape(16.dp),
                    )
                },
            )
            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                title = title,
                subtitle = subtitle,
                detail = detail,
                onClick = onPlay,
                leading = {
                    SmartCover(
                        art = art,
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(18.dp),
                    )
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onPlay, size = 34.dp)
                        moreButton()
                    }
                },
            )
            AppListLayout.GRID -> ListGridTile(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                onPlay = onPlay,
                showSubtitle = gridColumns <= 3,
                art = { modifier ->
                    SmartCover(
                        art = art,
                        modifier = modifier,
                        shape = RoundedCornerShape(14.dp),
                    )
                },
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(chrome.ink.copy(alpha = 0.05f).pillOpacity(LocalPillTransparency.current))
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(chrome.ink.copy(alpha = 0.08f)),
        ) {
            if (art != null) {
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title.ifBlank { "Untitled" },
                color = chrome.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    track.artist.ifBlank { null },
                    track.album.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                color = chrome.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SourceIconBadge(track = track, size = 20.dp)
        Spacer(Modifier.width(8.dp))
        Icon(
            PlayerIcons.Sparkle,
            contentDescription = "More like this",
            tint = chrome.accent,
            modifier = Modifier
                .size(20.dp)
                .clickable(onClick = onMoreLike),
        )
    }
}

@Composable
private fun EmptyHint(
    status: SmartStatus,
    query: String,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Text(
        when {
            status.indexing -> "Building the index — results appear when it is ready."
            query.isBlank() -> "Try a mood above, speak a request, or describe the sound."
            else -> "Nothing matched that. Try fewer words or a mood."
        },
        color = chrome.muted,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        modifier = modifier,
    )
}
