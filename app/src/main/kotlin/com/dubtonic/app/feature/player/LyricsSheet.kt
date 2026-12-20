package com.dubtonic.app.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.ui.chrome.LocalChrome

/**
 * Lyrics for whatever is playing, from LRCLIB. Server, local and YouTube rows all carry
 * enough metadata by now, so the same lookup works for every source.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(
    title: String,
    artist: String,
    ui: PlayerViewModel.LyricsUi,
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
            Spacer(Modifier.height(6.dp))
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
                ui.lyrics != null -> {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = ui.lyrics.text,
                            color = chrome.ink,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 22.sp,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (ui.lyrics.synced) {
                            "Synced lyrics · LRCLIB"
                        } else {
                            "Lyrics · LRCLIB"
                        },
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
