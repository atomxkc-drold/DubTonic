package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.feature.library.CompactListRow
import com.dubtonic.app.feature.library.DetailedListRow
import com.dubtonic.app.feature.library.ListCard
import com.dubtonic.app.feature.library.ListDetailedCard
import com.dubtonic.app.feature.library.ListGridTile
import com.dubtonic.app.feature.library.listGridColumnsFor
import com.dubtonic.app.feature.library.listLayoutFor
import com.dubtonic.app.feature.library.listLayoutItems
import com.dubtonic.app.feature.search.SearchHistoryStrip
import com.dubtonic.app.feature.search.SearchHistoryViewModel
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.chromeFieldColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSongsSheet(
    tracks: List<Track>,
    existingIds: Set<String>,
    remainingSlots: Int,
    artUri: (String?) -> Uri?,
    onDismiss: () -> Unit,
    onAdd: (List<String>) -> Unit,
) {
    val chrome = LocalChrome.current
    val historyVm: SearchHistoryViewModel = hiltViewModel()
    val searchHistory by historyVm.history.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(setOf<String>()) }
    // Negative means unlimited; zero means the playlist is already full.
    val slotLimit = if (remainingSlots < 0) Int.MAX_VALUE else remainingSlots
    val available = remember(tracks, existingIds, query) {
        tracks.asSequence()
            .filterNot { it.id in existingIds }
            .filter { track ->
                query.isBlank() ||
                    track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
            .toList()
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val handle = chrome.ink.copy(alpha = 0.22f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = chrome.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(handle),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.playlist_add_songs),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = chrome.ink,
                    )
                    Text(
                        text = if (remainingSlots >= 0) {
                            "${selected.size}/$remainingSlots selected"
                        } else {
                            "${selected.size} selected"
                        },
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.playlist_cancel),
                        tint = chrome.ink.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search the library") },
                singleLine = true,
                colors = chromeFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.trim().isNotEmpty()) historyVm.remember(query)
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            LaunchedEffect(query) {
                val q = query.trim()
                if (q.length >= 2) {
                    delay(1400)
                    historyVm.remember(q)
                }
            }
            if (query.isBlank()) {
                SearchHistoryStrip(
                    history = searchHistory,
                    onPick = { term ->
                        query = term
                        historyVm.remember(term)
                    },
                    onClear = historyVm::clear,
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalPadding = 16.dp,
                )
            }

            val songsLayout = listLayoutFor(AppListCategory.SONGS)
            val songsGridColumns = listGridColumnsFor(AppListCategory.SONGS)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(
                    if (songsLayout == AppListLayout.PILLS) 4.dp else 8.dp,
                ),
            ) {
                if (songsLayout != AppListLayout.PILLS) {
                    listLayoutItems(
                        items = available,
                        layout = songsLayout,
                        gridColumns = songsGridColumns,
                        itemKey = { track -> track.id },
                    ) { track, rowLayout ->
                        val checked = track.id in selected
                        val canSelect = checked || selected.size < slotLimit
                        val toggle: () -> Unit = {
                            if (canSelect) {
                                selected = if (checked) {
                                    selected - track.id
                                } else {
                                    selected + track.id
                                }
                            }
                        }
                        val checkbox: @Composable () -> Unit = {
                            Box(Modifier.padding(end = 6.dp)) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selected = when {
                                            on && selected.size < slotLimit -> selected + track.id
                                            !on -> selected - track.id
                                            else -> selected
                                        }
                                    },
                                    enabled = canSelect,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = chrome.accent,
                                        checkmarkColor = chrome.accentInk,
                                        uncheckedColor = chrome.ink.copy(alpha = 0.4f),
                                    ),
                                )
                            }
                        }
                        val cover: @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit =
                            { modifier, shape ->
                                Box(
                                    modifier = modifier
                                        .clip(shape)
                                        .background(chrome.ink.copy(alpha = 0.08f)),
                                ) {
                                    artUri(track.coverArtId)?.let { uri ->
                                        AsyncImage(
                                            model = uri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        val subtitle = "${track.artist} · ${track.album}"
                        when (rowLayout) {
                            AppListLayout.PILLS -> Unit
                            AppListLayout.COMPACT_LIST -> CompactListRow(
                                title = track.title,
                                subtitle = subtitle,
                                onClick = toggle,
                                leading = {
                                    cover(Modifier.fillMaxSize(), RoundedCornerShape(9.dp))
                                },
                                trailing = { checkbox() },
                            )
                            AppListLayout.DETAILED_LIST -> DetailedListRow(
                                title = track.title,
                                subtitle = subtitle,
                                detail = null,
                                onClick = toggle,
                                leading = {
                                    cover(Modifier.fillMaxSize(), RoundedCornerShape(14.dp))
                                },
                                trailing = { checkbox() },
                            )
                            AppListLayout.CARDS -> Box {
                                ListCard(
                                    title = track.title,
                                    subtitle = track.artist.ifBlank { null },
                                    onClick = toggle,
                                    art = { modifier ->
                                        cover(modifier, RoundedCornerShape(16.dp))
                                    },
                                )
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selected = when {
                                            on && selected.size < slotLimit -> selected + track.id
                                            !on -> selected - track.id
                                            else -> selected
                                        }
                                    },
                                    enabled = canSelect,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = chrome.accent,
                                        checkmarkColor = chrome.accentInk,
                                        uncheckedColor = chrome.ink.copy(alpha = 0.4f),
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                )
                            }
                            AppListLayout.DETAILED_CARDS -> ListDetailedCard(
                                title = track.title,
                                subtitle = subtitle,
                                detail = if (checked) "Selected" else null,
                                onClick = toggle,
                                leading = {
                                    cover(Modifier.fillMaxSize(), RoundedCornerShape(18.dp))
                                },
                                trailing = { checkbox() },
                            )
                            AppListLayout.GRID -> Box {
                                ListGridTile(
                                    title = track.title,
                                    subtitle = track.artist.ifBlank { null },
                                    onClick = toggle,
                                    showSubtitle = songsGridColumns <= 3,
                                    art = { modifier ->
                                        cover(modifier, RoundedCornerShape(14.dp))
                                    },
                                )
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selected = when {
                                            on && selected.size < slotLimit -> selected + track.id
                                            !on -> selected - track.id
                                            else -> selected
                                        }
                                    },
                                    enabled = canSelect,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = chrome.accent,
                                        checkmarkColor = chrome.accentInk,
                                        uncheckedColor = chrome.ink.copy(alpha = 0.4f),
                                    ),
                                    modifier = Modifier.padding(4.dp),
                                )
                            }
                        }
                    }
                } else items(available, key = { it.id }) { track ->
                    val checked = track.id in selected
                    val canSelect = checked || selected.size < slotLimit
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (checked) chrome.accent.copy(alpha = 0.12f)
                                else Color.Transparent
                            )
                            .clickable(enabled = canSelect) {
                                selected = if (checked) selected - track.id else selected + track.id
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(chrome.ink.copy(alpha = 0.08f)),
                        ) {
                            artUri(track.coverArtId)?.let { uri ->
                                AsyncImage(
                                    model = uri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(42.dp),
                                )
                            }
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                        ) {
                            Text(
                                text = track.title,
                                color = chrome.ink,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${track.artist} · ${track.album}",
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { on ->
                                selected = when {
                                    on && selected.size < slotLimit -> selected + track.id
                                    !on -> selected - track.id
                                    else -> selected
                                }
                            },
                            enabled = canSelect,
                            colors = CheckboxDefaults.colors(
                                checkedColor = chrome.accent,
                                checkmarkColor = chrome.accentInk,
                                uncheckedColor = chrome.ink.copy(alpha = 0.4f),
                            ),
                        )
                    }
                }
                if (available.isEmpty()) {
                    item {
                        Text(
                            text = if (tracks.isEmpty()) {
                                "Sync your library first."
                            } else {
                                "No more songs match."
                            },
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                SpringPill(
                    label = if (selected.isEmpty()) {
                        stringResource(R.string.playlist_add_songs)
                    } else {
                        "ADD ${selected.size}"
                    },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    onAdd(selected.toList())
                    onDismiss()
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
