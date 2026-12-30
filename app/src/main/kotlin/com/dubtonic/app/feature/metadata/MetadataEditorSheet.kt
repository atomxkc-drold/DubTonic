package com.dubtonic.app.feature.metadata

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.MatteActionPill
import com.dubtonic.app.ui.components.MatteHeaderPill
import com.dubtonic.app.ui.components.MatteIconPill

/**
 * Simple tag editor for on-device files. Matte sheet matching the rest of the app: manual
 * fields, online match search (iTunes/MusicBrainz) and one save action that writes the tags
 * back into the original file without re-encoding its audio.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditorSheet(
    uri: String,
    codec: String,
    artworkUri: String? = null,
    onDismiss: () -> Unit,
    onSaved: () -> Unit = {},
    viewModel: MetadataEditorViewModel = hiltViewModel(),
) {
    val chrome = LocalChrome.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pickCover = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { picked ->
        if (picked != null) viewModel.chooseCover(picked)
    }
    val previewArt = when {
        state.coverEdited -> state.coverPreviewUri.takeUnless { state.removeCover }
        else -> artworkUri
    }

    LaunchedEffect(uri, codec) {
        viewModel.load(uri, codec)
    }
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = chrome.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(chrome.ink.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 780.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(chrome.ink.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!previewArt.isNullOrBlank()) {
                        AsyncImage(
                            model = previewArt,
                            contentDescription = "Album art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp),
                        )
                    } else {
                        Text(
                            text = "ART",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteHeaderPill(text = "METADATA", dark = chrome.dark)
                        MatteHeaderPill(text = "LOCAL FILE", dark = chrome.dark)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Edit tags",
                        color = chrome.ink,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                MatteIconPill(
                    icon = Icons.Filled.Close,
                    contentDescription = "Close metadata editor",
                    onClick = onDismiss,
                    size = 42.dp,
                    contentColor = chrome.ink,
                    dark = chrome.dark,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MatteActionPill(
                    title = "CHANGE ART",
                    enabled = !state.loading && !state.saving,
                    onClick = {
                        pickCover.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    dark = chrome.dark,
                    contentColor = chrome.ink,
                )
                if (!previewArt.isNullOrBlank() || state.removeCover) {
                    MatteActionPill(
                        title = "REMOVE ART",
                        enabled = !state.loading && !state.saving && !state.removeCover,
                        onClick = viewModel::removeCover,
                        dark = chrome.dark,
                        contentColor = chrome.ink,
                    )
                }
                if (state.coverEdited) {
                    Text(
                        text = if (state.removeCover) "Will remove" else "New art",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            if (state.loading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = chrome.accent,
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                state.error?.let { message ->
                    StatusCard(
                        text = message,
                        color = chrome.accent,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                state.message?.let { message ->
                    StatusCard(
                        text = message,
                        color = chrome.muted,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MatteActionPill(
                        title = if (state.searching) "SEARCHING…" else "MATCH ONLINE",
                        icon = Icons.Filled.Search,
                        enabled = !state.searching && !state.saving,
                        onClick = viewModel::searchOnline,
                        dark = chrome.dark,
                        contentColor = chrome.ink,
                    )
                    if (state.searching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = chrome.accent,
                            strokeWidth = 2.dp,
                        )
                    }
                }

                if (state.candidates.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.candidates.forEach { candidate ->
                            val shape = RoundedCornerShape(18.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(chrome.ink.copy(alpha = 0.06f))
                                    .border(1.dp, chrome.ink.copy(alpha = 0.10f), shape)
                                    .clickable { viewModel.applyCandidate(candidate) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = candidate.title,
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val detail = listOf(
                                    candidate.artist,
                                    candidate.album,
                                    candidate.year,
                                ).filter { it.isNotBlank() }.joinToString(" • ")
                                if (detail.isNotBlank()) {
                                    Text(
                                        text = detail,
                                        color = chrome.muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                val metadata = state.metadata
                ChromeTextField(
                    value = metadata.title,
                    onValueChange = { value ->
                        viewModel.updateMetadata { it.copy(title = value) }
                    },
                    label = "Title",
                    placeholder = "Song title",
                    modifier = Modifier.fillMaxWidth(),
                )
                ChromeTextField(
                    value = metadata.artist,
                    onValueChange = { value ->
                        viewModel.updateMetadata { it.copy(artist = value) }
                    },
                    label = "Artist",
                    placeholder = "Artist",
                    modifier = Modifier.fillMaxWidth(),
                )
                ChromeTextField(
                    value = metadata.album,
                    onValueChange = { value ->
                        viewModel.updateMetadata { it.copy(album = value) }
                    },
                    label = "Album",
                    placeholder = "Album",
                    modifier = Modifier.fillMaxWidth(),
                )
                ChromeTextField(
                    value = metadata.albumArtist,
                    onValueChange = { value ->
                        viewModel.updateMetadata { it.copy(albumArtist = value) }
                    },
                    label = "Album artist",
                    placeholder = "Album artist",
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChromeTextField(
                        value = metadata.year,
                        onValueChange = { value ->
                            viewModel.updateMetadata { it.copy(year = value) }
                        },
                        label = "Year",
                        placeholder = "2024",
                        modifier = Modifier.weight(1f),
                    )
                    ChromeTextField(
                        value = metadata.genre,
                        onValueChange = { value ->
                            viewModel.updateMetadata { it.copy(genre = value) }
                        },
                        label = "Genre",
                        placeholder = "Genre",
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ChromeTextField(
                        value = metadata.track,
                        onValueChange = { value ->
                            viewModel.updateMetadata { it.copy(track = value) }
                        },
                        label = "Track",
                        placeholder = "3/12",
                        modifier = Modifier.weight(1f),
                    )
                    ChromeTextField(
                        value = metadata.disc,
                        onValueChange = { value ->
                            viewModel.updateMetadata { it.copy(disc = value) }
                        },
                        label = "Disc",
                        placeholder = "1/2",
                        modifier = Modifier.weight(1f),
                    )
                }
                ChromeTextField(
                    value = metadata.comment,
                    onValueChange = { value ->
                        viewModel.updateMetadata { it.copy(comment = value) }
                    },
                    label = "Comment",
                    placeholder = "Comment",
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MatteActionPill(
                        title = when {
                            state.saving -> "SAVING…"
                            state.saved -> "SAVED"
                            else -> "SAVE TAGS"
                        },
                        enabled = state.dirty && !state.saving,
                        onClick = viewModel::save,
                        dark = chrome.dark,
                        gradientColors = listOf(chrome.accent, chrome.accent),
                        contentColor = chrome.accentInk,
                    )
                    if (state.saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = chrome.accent,
                            strokeWidth = 2.dp,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    MatteActionPill(
                        title = "DONE",
                        onClick = onDismiss,
                        dark = chrome.dark,
                        contentColor = chrome.ink,
                    )
                }
                Text(
                    text = "Tags are written into the original file. Audio data is copied " +
                        "bit-for-bit, never re-encoded.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusCard(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(18.dp)
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodySmall,
        modifier = modifier
            .clip(shape)
            .background(chrome.ink.copy(alpha = 0.06f))
            .border(1.dp, chrome.ink.copy(alpha = 0.10f), shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
