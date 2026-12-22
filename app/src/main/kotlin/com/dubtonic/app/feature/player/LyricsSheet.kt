package com.dubtonic.app.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.data.repository.LyricLine
import com.dubtonic.app.ui.chrome.LocalChrome
import kotlinx.coroutines.flow.StateFlow

/**
 * Lyrics for whatever is playing, from LRCLIB. Server, local and YouTube rows all carry
 * enough metadata by now, so the same lookup works for every source.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    title: String,
    artist: String,
    artworkUri: android.net.Uri?,
    ui: PlayerViewModel.LyricsUi,
    positionMs: StateFlow<Long>,
    onDismiss: () -> Unit,
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = chrome.base,
        contentColor = chrome.ink,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
            com.dubtonic.app.ui.chrome.BlurredArtworkBackground(
                artwork = artworkUri,
                tint = chrome.base,
                blurRadiusDp = 46,
                scrimAlpha = if (chrome.dark) 0.74f else 0.86f,
                modifier = Modifier.matchParentSize(),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
            ) {
            Text(
                text = "LYRICS",
                color = chrome.muted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .size(46.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .background(chrome.ink.copy(alpha = 0.10f)),
                ) {
                    if (artworkUri != null) {
                        androidx.compose.foundation.Image(
                            painter = coil3.compose.rememberAsyncImagePainter(artworkUri),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Unknown track" },
                        color = chrome.ink,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            when {
                ui.loading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.height(28.dp),
                        color = chrome.accent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Looking up lyrics…",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                ui.loaded && ui.lyrics == null -> {
                    Text(
                        text = "No lyrics found for this track on LRCLIB.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                ui.lyrics != null && ui.lyrics.lines.isNotEmpty() -> {
                    SyncedLyrics(
                        lines = ui.lyrics.lines,
                        positionMs = positionMs,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (ui.lyrics.wordSynced) {
                            "Word-synced · LRCLIB"
                        } else {
                            "Line-synced · LRCLIB"
                        },
                        color = chrome.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.6.sp,
                    )
                }
                ui.lyrics != null -> {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        item {
                            Text(
                                text = ui.lyrics.text,
                                color = chrome.ink,
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 22.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Lyrics · LRCLIB",
                        color = chrome.muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.6.sp,
                    )
                }
            }
        }
    }
}
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: StateFlow<Long>) {
    val chrome = LocalChrome.current
    val position by positionMs.collectAsStateWithLifecycle()
    val current = lines.indexOfLast { it.timeMs <= position }
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) {
            listState.animateScrollToItem(current.coerceAtMost(lines.lastIndex))
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.heightIn(max = 430.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == current
            val past = current >= 0 && index < current
            val lineColor = when {
                active -> chrome.ink
                past -> chrome.muted.copy(alpha = 0.55f)
                else -> chrome.muted.copy(alpha = 0.82f)
            }
            val text = if (active && line.words.isNotEmpty()) {
                buildAnnotatedString {
                    line.words.forEach { word ->
                        val sung = position >= word.timeMs
                        withStyle(
                            SpanStyle(
                                color = if (sung) chrome.accent else lineColor,
                                fontWeight = if (sung) FontWeight.Bold else FontWeight.Normal,
                            ),
                        ) {
                            append(word.text)
                        }
                    }
                }
            } else {
                buildAnnotatedString { append(line.text) }
            }
            Text(
                text = text,
                color = lineColor,
                fontSize = if (active) 17.sp else 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 23.sp,
                modifier = Modifier.padding(vertical = 1.dp),
            )
            }
        }
    }
