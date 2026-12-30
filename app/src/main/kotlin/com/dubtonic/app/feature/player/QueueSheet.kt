package com.dubtonic.app.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.SourceIconBadge
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.PillShape

/**
 * Up Next: the live playback queue. Dark chrome on always-dark surfaces (Now Playing),
 * light glass everywhere else, so it blends into whichever page opened it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    state: PlaybackUiState,
    onDismiss: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    dark: Boolean? = null,
    backdrop: (@Composable BoxScope.() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    val useBackdrop = backdrop != null
    val isDark = useBackdrop || (dark ?: chrome.dark)
    val background = if (isDark) Color(0xFF16171B) else chrome.base.copy(alpha = 0.96f)
    val ink = if (isDark) Color.White else chrome.ink
    val muted = if (isDark) Color.White.copy(alpha = 0.5f) else chrome.muted
    val subtle = if (isDark) Color.White.copy(alpha = 0.4f) else chrome.muted
    val handle = ink.copy(alpha = 0.22f)
    val artworkBase = ink.copy(alpha = 0.06f)
    val accent = chrome.accent

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var query by remember { mutableStateOf("") }
    val visible = remember(state.queue, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            state.queue.withIndex().toList()
        } else {
            state.queue.withIndex().filter { (_, item) ->
                item.title.contains(needle, ignoreCase = true) ||
                    item.artist.contains(needle, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(state.currentIndex, state.queue.size, query.isBlank()) {
        if (query.isBlank() && state.queue.isNotEmpty() && state.currentIndex >= 0) {
            listState.scrollToItem(state.currentIndex.coerceAtMost(state.queue.lastIndex))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(handle),
            )
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        ) {
            if (backdrop != null) {
                backdrop()
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = if (chrome.dark) 0.20f else 0.44f),
                                    Color.Black.copy(alpha = if (chrome.dark) 0.42f else 0.64f),
                                ),
                            ),
                        ),
                )
            } else {
                Box(Modifier.matchParentSize().background(background))
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Up Next",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                    )
                    Text(
                        text = when {
                            state.queue.isEmpty() -> "Nothing queued"
                            query.isNotBlank() ->
                                stringResource(R.string.queue_search_count, visible.size, state.queue.size)
                            state.currentIndex >= 0 ->
                                "Track ${state.currentIndex + 1} of ${state.queue.size}"
                            else -> "${state.queue.size} in queue"
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = muted,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close queue",
                        tint = ink.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (state.queue.isEmpty()) {
                EmptyQueue(muteColor = subtle)
            } else {
                QueueSearchPill(
                    query = query,
                    onQueryChange = { query = it },
                    ink = ink,
                    muted = subtle,
                    accent = accent,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                )
                // Stable identity per queue entry: the index is not part of the key, so
                // removing one row does not invalidate every key after it. Duplicates of the
                // same mediaId still get distinct keys.
                val queueKeys = remember(state.queue) {
                    val seen = HashMap<String, Int>()
                    state.queue.map { item ->
                        val occurrence = (seen[item.mediaId] ?: 0) + 1
                        seen[item.mediaId] = occurrence
                        "${item.mediaId}#$occurrence"
                    }
                }
                val queueLayout = listLayoutFor(AppListCategory.SONGS)
                val queueGridColumns = listGridColumnsFor(AppListCategory.SONGS)
                if (visible.isEmpty()) {
                    QueueNoMatches(ink = ink, muted = subtle)
                } else if (queueLayout == AppListLayout.PILLS) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 370.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        itemsIndexed(
                            items = visible,
                            key = { _, entry ->
                                queueKeys.getOrElse(entry.index) { "queue-${entry.index}" } + "#" + entry.index
                            },
                        ) { _, entry ->
                            QueueRow(
                                item = entry.value,
                                isCurrent = entry.index == state.currentIndex,
                                accent = accent,
                                ink = ink,
                                muted = subtle,
                                artworkBase = artworkBase,
                                onPlay = { onPlayIndex(entry.index) },
                                onRemove = { onRemove(entry.index) },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 370.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            if (queueLayout == AppListLayout.COMPACT_LIST) 4.dp else 8.dp,
                        ),
                    ) {
                        listLayoutItems(
                            items = visible,
                            layout = queueLayout,
                            gridColumns = queueGridColumns,
                            itemKey = { entry -> queueKeys[entry.index] + "#" + entry.index },
                        ) { entry, rowLayout ->
                            QueueRow(
                                item = entry.value,
                                isCurrent = entry.index == state.currentIndex,
                                accent = accent,
                                ink = ink,
                                muted = subtle,
                                artworkBase = artworkBase,
                                onPlay = { onPlayIndex(entry.index) },
                                onRemove = { onRemove(entry.index) },
                                layout = rowLayout,
                                gridColumns = queueGridColumns,
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun QueueSearchPill(
    query: String,
    onQueryChange: (String) -> Unit,
    ink: Color,
    muted: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(PillShape)
            .background(ink.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = muted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.queue_search_hint),
                    color = muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = ink, fontSize = 12.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.queue_search_clear),
                tint = muted,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable { onQueryChange("") }
                    .padding(8.dp),
            )
        }
    }
}

@Composable
private fun QueueNoMatches(ink: Color, muted: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.queue_search_empty_title),
            color = ink.copy(alpha = 0.85f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.queue_search_empty_body),
            color = muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyQueue(muteColor: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = PlayerIcons.Queue,
            contentDescription = null,
            tint = muteColor,
            modifier = Modifier.size(30.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Nothing up next",
            color = muteColor.copy(alpha = 0.85f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Swipe a song right in the library, or use its menu to play next.",
            color = muteColor.copy(alpha = 0.7f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QueueRow(
    item: PlaybackQueueItem,
    isCurrent: Boolean,
    accent: Color,
    ink: Color,
    muted: Color,
    artworkBase: Color,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    layout: AppListLayout = AppListLayout.PILLS,
    gridColumns: Int = 2,
) {
    if (layout != AppListLayout.PILLS) {
        val title = item.title.ifBlank { "Unknown track" }
        val subtitle = item.artist.ifBlank { "Unknown artist" }
        val detail = listOfNotNull(
            item.source.name.lowercase().replaceFirstChar { it.uppercase() },
            if (item.durationMs > 0) clock(item.durationMs) else null,
        ).joinToString(" · ").ifBlank { null }
        val cover: @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit =
            { modifier, shape ->
                Box(
                    modifier = modifier
                        .clip(shape)
                        .background(artworkBase),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.artworkUri != null) {
                        AsyncImage(
                            model = item.artworkUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = PlayerIcons.Queue,
                            contentDescription = null,
                            tint = muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        val removeButton: @Composable () -> Unit = {
            if (!isCurrent) {
                IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove ${item.title} from queue",
                        tint = muted.copy(alpha = 0.55f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        when (layout) {
            AppListLayout.PILLS -> Unit
            AppListLayout.COMPACT_LIST -> CompactListRow(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                playing = isCurrent,
                leading = {
                    cover(Modifier.fillMaxSize(), RoundedCornerShape(9.dp))
                },
                trailing = { removeButton() },
            )
            AppListLayout.DETAILED_LIST -> DetailedListRow(
                title = title,
                subtitle = subtitle,
                detail = detail,
                onClick = onPlay,
                playing = isCurrent,
                leading = {
                    cover(Modifier.fillMaxSize(), RoundedCornerShape(14.dp))
                },
                trailing = { removeButton() },
            )
            AppListLayout.CARDS -> ListCard(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                playing = isCurrent,
                onPlay = onPlay,
                art = { modifier ->
                    cover(modifier, RoundedCornerShape(16.dp))
                },
            )
            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                title = title,
                subtitle = subtitle,
                detail = detail,
                onClick = onPlay,
                playing = isCurrent,
                leading = {
                    cover(Modifier.fillMaxSize(), RoundedCornerShape(18.dp))
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ListPlayBadge(onPlay = onPlay, size = 34.dp)
                        removeButton()
                    }
                },
            )
            AppListLayout.GRID -> ListGridTile(
                title = title,
                subtitle = subtitle,
                onClick = onPlay,
                playing = isCurrent,
                onPlay = onPlay,
                showSubtitle = gridColumns <= 3,
                art = { modifier ->
                    cover(modifier, RoundedCornerShape(14.dp))
                },
            )
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCurrent) accent.copy(alpha = 0.10f) else Color.Transparent,
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(artworkBase),
            contentAlignment = Alignment.Center,
        ) {
            if (item.artworkUri != null) {
                AsyncImage(
                    model = item.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                )
            } else {
                Icon(
                    imageVector = PlayerIcons.Queue,
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title.ifBlank { "Unknown track" },
                color = if (isCurrent) accent else ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.artist.ifBlank { "Unknown artist" },
                color = muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        SourceIconBadge(source = item.source, size = 18.dp)
        Spacer(Modifier.width(6.dp))
        if (isCurrent) {
            Text(
                text = "NOW",
                color = accent,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .clip(PillShape)
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        } else if (item.durationMs > 0) {
            Text(
                text = clock(item.durationMs),
                color = muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.width(6.dp))
        if (isCurrent) {
            Spacer(Modifier.width(30.dp))
        } else {
            IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove ${item.title} from queue",
                    tint = muted.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
