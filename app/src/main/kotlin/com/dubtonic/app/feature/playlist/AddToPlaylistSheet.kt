package com.dubtonic.app.feature.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.PlayerIcons

/**
 * Track-to-playlist picker. Only user-created playlists can be targets; imported server
 * playlists stay read-only mirrors. The create form opens in place rather than stacking
 * a second sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    trackIds: List<String>,
    onDismiss: () -> Unit,
    viewModel: AddToPlaylistViewModel = hiltViewModel(),
) {
    val chrome = LocalChrome.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var createMode by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.clearMessage() }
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
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding(),
        ) {
            if (createMode) {
                CreatePlaylistForm(
                    genres = genres,
                    serverAvailable = viewModel.serverAvailable,
                    onCancel = { createMode = false },
                    onConfirm = { draft ->
                        createMode = false
                        viewModel.createAndAdd(draft, trackIds) { }
                    },
                )
            } else {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.playlist_add_to),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = chrome.ink,
                            )
                            Text(
                                text = if (trackIds.size == 1) "1 track" else "${trackIds.size} tracks",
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

                    message?.let { text ->
                        Text(
                            text = text,
                            color = chrome.accent,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }

                    if (playlists.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.playlist_no_user_playlists),
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            SpringPill(
                                label = stringResource(R.string.playlist_create_first),
                                enabled = true,
                                modifier = Modifier.fillMaxWidth(),
                            ) { createMode = true }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(playlists, key = { it.id }) { playlist ->
                                PlaylistTargetRow(
                                    playlist = playlist,
                                    coverUris = playlist.coverArtIds.map(viewModel::artUri),
                                    onClick = {
                                        viewModel.clearMessage()
                                        viewModel.add(trackIds, playlist)
                                    },
                                )
                            }
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                        ) {
                            SpringPill(
                                label = stringResource(R.string.playlist_new),
                                enabled = true,
                                modifier = Modifier.fillMaxWidth(),
                            ) { createMode = true }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun PlaylistTargetRow(
    playlist: Playlist,
    coverUris: List<android.net.Uri?>,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(chrome.ink.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistArt(
            coverUris = coverUris.filterNotNull(),
            customCoverPath = playlist.coverImagePath,
            modifier = Modifier.size(46.dp),
            shape = RoundedCornerShape(13.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = playlist.name,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (playlist.maxSongs > 0) {
                    "${playlist.songCount}/${playlist.maxSongs}"
                } else {
                    "${playlist.songCount} tracks"
                },
                color = if (playlist.isFull) chrome.accent else chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        Icon(
            imageVector = PlayerIcons.PlaylistAdd,
            contentDescription = null,
            tint = if (playlist.isFull) chrome.muted else chrome.accent,
            modifier = Modifier.size(22.dp),
        )
    }
}
