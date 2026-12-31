package com.dubtonic.app.feature.search

import androidx.activity.compose.BackHandler

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.remote.youtube.YoutubeTrack
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.feature.library.CompactListRow
import com.dubtonic.app.feature.library.DetailedListRow
import com.dubtonic.app.feature.library.ListCard
import com.dubtonic.app.feature.library.ListDetailedCard
import com.dubtonic.app.feature.library.ListGridTile
import com.dubtonic.app.feature.library.ListPlayBadge
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalLibraryIdentity
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.YtMusicMark

/**
 * One box over both catalogues. Server rows play straight away; YouTube rows hand the video
 * to the embedded player, so search never changes how either side actually plays.
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback by playerViewModel.playback.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current
    val identity = LocalLibraryIdentity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(
            artwork = playback.artworkUri,
            parallaxPx = 0f,
            blurRadiusDp = 46,
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            ChromeTopBar(
                title = stringResource(R.string.search_title),
                kicker = stringResource(R.string.search_kicker),
                onBack = onBack,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(Modifier.height(12.dp))

            SearchInput(
                query = state.query,
                onQueryChange = viewModel::onQueryChange,
                onSubmit = {
                    keyboard?.hide()
                    viewModel.submit()
                },
                onClear = viewModel::clearQuery,
                focusRequester = focusRequester,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .hintAnchor("search.input"),
            )

            if (state.query.isBlank()) {
                HistoryStrip(
                    history = state.history,
                    onPick = {
                        keyboard?.hide()
                        viewModel.useHistory(it)
                    },
                    onClear = viewModel::clearHistory,
                )
            }

            var source by remember { mutableStateOf(0) } // 0 = both, 1 = library, 2 = YouTube Music
            val showServer = source != 2
            val showYoutube = source != 1
            if (state.searched && (state.server.isNotEmpty() || state.youtube.isNotEmpty())) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChromeChip(
                        label = stringResource(R.string.search_filter_all),
                        selected = source == 0,
                        onClick = { source = 0 },
                    )
                    ChromeChip(
                        label = stringResource(R.string.search_filter_server),
                        selected = source == 1,
                        onClick = { source = 1 },
                    )
                    ChromeChip(
                        label = stringResource(R.string.search_filter_youtube),
                        selected = source == 2,
                        onClick = { source = 2 },
                    )
                }
            }

            val songsLayout = listLayoutFor(AppListCategory.SONGS)
            val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(
                    if (songsLayout == AppListLayout.COMPACT_LIST) 4.dp else 8.dp,
                ),
            ) {
                if (showServer && state.server.isNotEmpty()) {
                    item("server-header") {
                        SectionHeader(
                            title = stringResource(R.string.search_server_section),
                            count = state.server.size,
                            loading = state.serverLoading,
                            accent = chrome.accent,
                            muted = chrome.muted,
                        )
                    }
                    listLayoutItems(
                        items = state.server,
                        layout = songsLayout,
                        gridColumns = songsGridColumns,
                        itemKey = { track -> "server-${track.id}" },
                    ) { track, rowLayout ->
                        ServerRow(
                            track = track,
                            artUri = viewModel.artUri(track.coverArtId),
                            badge = { LibraryBadge(identity.imageModel) },
                            onClick = { viewModel.playServer(track) },
                            layout = rowLayout,
                            gridColumns = songsGridColumns,
                        )
                    }
                } else if (showServer && state.serverLoading) {
                    item("server-loading") {
                        SectionHeader(
                            title = stringResource(R.string.search_server_section),
                            count = null,
                            loading = true,
                            accent = chrome.accent,
                            muted = chrome.muted,
                        )
                    }
                }

                if (showYoutube && state.youtube.isNotEmpty()) {
                    item("youtube-header") {
                        Spacer(Modifier.height(6.dp))
                        SectionHeader(
                            title = stringResource(R.string.search_youtube_section),
                            count = state.youtube.size,
                            loading = state.youtubeLoading,
                            accent = Color(0xFFE50914),
                            muted = chrome.muted,
                        )
                    }
                    listLayoutItems(
                        items = state.youtube,
                        layout = songsLayout,
                        gridColumns = songsGridColumns,
                        itemKey = { result -> "yt-${result.videoId}" },
                    ) { result, rowLayout ->
                        YoutubeRow(
                            result = result,
                            onClick = { viewModel.playYoutube(result) },
                            layout = rowLayout,
                            gridColumns = songsGridColumns,
                        )
                    }
                }

                val visibleLoading = (showServer && state.serverLoading) || (showYoutube && state.youtubeLoading)
                if (state.searched && !visibleLoading) {
                    val serverEmpty = showServer && state.server.isEmpty()
                    val youtubeEmpty = showYoutube && state.youtube.isEmpty()
                    val empty = serverEmpty && youtubeEmpty
                    val error = state.youtubeError
                    when {
                        source == 1 && serverEmpty -> item("server-empty") {
                            SearchNotice(
                                title = stringResource(R.string.search_server_empty_title),
                                body = if (state.youtube.isNotEmpty())
                                    stringResource(R.string.search_server_empty_body)
                                else stringResource(R.string.search_empty_body),
                            )
                        }
                        source == 2 && youtubeEmpty && error != null -> item("youtube-error") {
                            SearchNotice(
                                title = stringResource(R.string.search_youtube_error_title),
                                body = error,
                            )
                        }
                        source == 2 && youtubeEmpty -> item("youtube-empty") {
                            SearchNotice(
                                title = stringResource(R.string.search_youtube_empty_title),
                                body = if (state.server.isNotEmpty())
                                    stringResource(R.string.search_youtube_empty_body)
                                else stringResource(R.string.search_empty_body),
                            )
                        }
                        source == 0 && empty && error != null -> item("youtube-error") {
                            SearchNotice(
                                title = stringResource(R.string.search_youtube_error_title),
                                body = error,
                            )
                        }
                        source == 0 && empty -> item("empty") {
                            SearchNotice(
                                title = stringResource(R.string.search_empty_title),
                                body = stringResource(R.string.search_empty_body),
                            )
                        }
                        source == 0 && error != null -> item("youtube-error") {
                            SearchNotice(
                                title = stringResource(R.string.search_youtube_error_title),
                                body = error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .pillBlur()
            .background(
                chrome.ink.copy(alpha = 0.07f).pillOpacity(LocalPillTransparency.current),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { focusRequester.requestFocus() }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = chrome.muted,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = chrome.ink),
                cursorBrush = SolidColor(chrome.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (query.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.search_clear),
                tint = chrome.muted,
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClear),
            )
        }
    }
}

@Composable
private fun HistoryStrip(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) return
    val chrome = LocalChrome.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.search_history_title),
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.search_history_clear),
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            history.forEach { term ->
                ChromeChip(
                    label = term,
                    selected = false,
                    onClick = { onPick(term) },
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int?,
    loading: Boolean,
    accent: Color,
    muted: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = title,
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
        )
        if (count != null) {
            Text(
                text = "$count",
                color = muted.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.weight(1f))
        if (loading) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 1.5.dp,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun ServerRow(
    track: Track,
    artUri: Uri?,
    badge: @Composable () -> Unit,
    onClick: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    val chrome = LocalChrome.current
    if (layout != AppListLayout.PILLS) {
        val subtitle = listOfNotNull(
            track.artist.takeIf { it.isNotBlank() },
            track.album.takeIf { it.isNotBlank() },
        ).joinToString(" · ").ifBlank { null }
        val detail = listOfNotNull(
            track.format?.uppercase()?.takeIf { it.isNotBlank() },
            track.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" },
        ).joinToString(" · ").ifBlank { null }
        val cover: @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit =
            { modifier, shape ->
                Box(
                    modifier = modifier
                        .clip(shape)
                        .background(chrome.ink.copy(alpha = 0.07f)),
                ) {
                    if (artUri != null) {
                        AsyncImage(
                            model = artUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        when (layout) {
            AppListLayout.PILLS -> Unit
            AppListLayout.COMPACT_LIST -> CompactListRow(
                title = track.title,
                subtitle = subtitle,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(9.dp)) },
                trailing = { badge() },
            )
            AppListLayout.DETAILED_LIST -> DetailedListRow(
                title = track.title,
                subtitle = subtitle,
                detail = detail,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(14.dp)) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onClick, size = 30.dp)
                        badge()
                    }
                },
            )
            AppListLayout.CARDS -> ListCard(
                title = track.title,
                subtitle = subtitle,
                onClick = onClick,
                onPlay = onClick,
                art = { modifier -> cover(modifier, RoundedCornerShape(16.dp)) },
            )
            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                title = track.title,
                subtitle = subtitle,
                detail = detail,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(18.dp)) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onClick, size = 34.dp)
                        badge()
                    }
                },
            )
            AppListLayout.GRID -> ListGridTile(
                title = track.title,
                subtitle = subtitle,
                onClick = onClick,
                onPlay = onClick,
                showSubtitle = gridColumns <= 3,
                art = { modifier -> cover(modifier, RoundedCornerShape(14.dp)) },
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                chrome.ink.copy(alpha = 0.05f).pillOpacity(LocalPillTransparency.current),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(chrome.ink.copy(alpha = 0.07f)),
        ) {
            if (artUri != null) {
                AsyncImage(
                    model = artUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = chrome.ink,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                track.artist.takeIf { it.isNotBlank() },
                track.album.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        badge()
    }
}

@Composable
private fun YoutubeRow(
    result: YoutubeTrack,
    onClick: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    val chrome = LocalChrome.current
    if (layout != AppListLayout.PILLS) {
        val subtitle = listOfNotNull(
            result.artist.takeIf { it.isNotBlank() },
            result.durationMs?.let(::formatDuration),
        ).joinToString(" · ").ifBlank { null }
        val thumb = result.thumbnailUrl
        val cover: @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit =
            { modifier, shape ->
                Box(
                    modifier = modifier
                        .clip(shape)
                        .background(chrome.ink.copy(alpha = 0.07f)),
                ) {
                    if (!thumb.isNullOrBlank()) {
                        AsyncImage(
                            model = thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        when (layout) {
            AppListLayout.PILLS -> Unit
            AppListLayout.COMPACT_LIST -> CompactListRow(
                title = result.title,
                subtitle = subtitle,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(9.dp)) },
                trailing = { YtMusicMark(size = 18.dp) },
            )
            AppListLayout.DETAILED_LIST -> DetailedListRow(
                title = result.title,
                subtitle = subtitle,
                detail = null,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(14.dp)) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onClick, size = 30.dp)
                        YtMusicMark(size = 18.dp)
                    }
                },
            )
            AppListLayout.CARDS -> ListCard(
                title = result.title,
                subtitle = result.artist.takeIf { it.isNotBlank() },
                onClick = onClick,
                onPlay = onClick,
                art = { modifier -> cover(modifier, RoundedCornerShape(16.dp)) },
            )
            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                title = result.title,
                subtitle = subtitle,
                detail = null,
                onClick = onClick,
                leading = { cover(Modifier.fillMaxSize(), RoundedCornerShape(18.dp)) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onClick, size = 34.dp)
                        YtMusicMark(size = 18.dp)
                    }
                },
            )
            AppListLayout.GRID -> ListGridTile(
                title = result.title,
                subtitle = result.artist.takeIf { it.isNotBlank() },
                onClick = onClick,
                onPlay = onClick,
                showSubtitle = gridColumns <= 3,
                art = { modifier -> cover(modifier, RoundedCornerShape(14.dp)) },
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                chrome.ink.copy(alpha = 0.05f).pillOpacity(LocalPillTransparency.current),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(chrome.ink.copy(alpha = 0.07f)),
        ) {
            val thumb = result.thumbnailUrl
            if (!thumb.isNullOrBlank()) {
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = result.title,
                color = chrome.ink,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                result.artist.takeIf { it.isNotBlank() },
                result.durationMs?.let(::formatDuration),
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        YtMusicMark(size = 20.dp)
    }
}

/** The library's own mark, falling back to the theme accent tile with a sparkle. */
@Composable
private fun LibraryBadge(imageModel: Any?) {
    if (imageModel != null) {
        AsyncImage(
            model = imageModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape),
        )
    } else {
        val chrome = LocalChrome.current
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(chrome.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PlayerIcons.Sparkle,
                contentDescription = null,
                tint = chrome.accentInk,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun SearchNotice(title: String, body: String) {
    val chrome = LocalChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            color = chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            color = chrome.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
