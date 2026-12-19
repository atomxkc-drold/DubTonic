package com.dubtonic.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.domain.settings.SavedBackdrop
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.image.BackdropStore
import com.dubtonic.app.ui.theme.PillShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Settings → Album Backdrops: save the playing album's blurred art into an app-private
 * history and pin any entry behind every screen. Live art and the flat canvas stay one tap
 * away, so this reads as the third background source rather than a separate screen.
 */
@Composable
internal fun AlbumBackdropsCard(
    backdrops: List<SavedBackdrop>,
    appliedId: String?,
    liveArtwork: Boolean,
    saving: Boolean,
    message: BackdropMessage,
    onSave: () -> Unit,
    onApply: (String) -> Unit,
    onUseLive: () -> Unit,
    onUseFlat: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    ChromePanel(contentAlpha = 0.10f) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.album_backdrops_title).uppercase(),
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = stringResource(R.string.album_backdrops_caption),
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedButton(
                onClick = onSave,
                enabled = !saving,
                shape = PillShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = chrome.muted,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = stringResource(
                        if (saving) {
                            R.string.album_backdrops_saving
                        } else {
                            R.string.album_backdrops_save
                        },
                    ),
                    color = chrome.ink,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChromeChip(
                label = stringResource(R.string.album_backdrops_source_live),
                selected = appliedId == null && liveArtwork,
                onClick = onUseLive,
            )
            ChromeChip(
                label = stringResource(R.string.album_backdrops_source_flat),
                selected = appliedId == null && !liveArtwork,
                onClick = onUseFlat,
            )
        }

        val hint = when (message) {
            BackdropMessage.NOTHING_PLAYING ->
                stringResource(R.string.album_backdrops_nothing_playing)

            BackdropMessage.SAVED -> stringResource(R.string.album_backdrops_saved)
            BackdropMessage.FAILED -> stringResource(R.string.album_backdrops_failed)
            BackdropMessage.NONE -> null
        }
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = hint,
                color = if (message == BackdropMessage.SAVED) chrome.accent else chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }

        if (backdrops.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.album_backdrops_empty),
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Spacer(Modifier.height(10.dp))
            backdrops.asReversed().forEach { entry ->
                BackdropRow(
                    entry = entry,
                    applied = entry.id == appliedId,
                    onApply = { onApply(entry.id) },
                    onDelete = { onDelete(entry.id) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun BackdropRow(
    entry: SavedBackdrop,
    applied: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val backdrop = remember(entry.backdropFile, context) {
        BackdropStore.file(context, entry.backdropFile)
    }
    val cover = remember(entry.artFile, context) {
        entry.artFile?.let { BackdropStore.file(context, it) }
    }
    val savedAt = remember(entry.savedAtMs) { formatSavedAt(entry.savedAtMs) }
    val shape = RoundedCornerShape(18.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (applied) {
                    chrome.accent.copy(alpha = 0.10f)
                } else {
                    chrome.ink.copy(alpha = 0.05f)
                },
            )
            .then(
                if (applied) {
                    Modifier.border(1.dp, chrome.accent.copy(alpha = 0.55f), shape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onApply)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The blurred backdrop is the preview; the sharp cover rides it as the badge.
        Box(
            modifier = Modifier
                .size(width = 84.dp, height = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(chrome.ink.copy(alpha = 0.10f)),
        ) {
            AsyncImage(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(chrome.base.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                if (cover != null) {
                    AsyncImage(
                        model = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = "\u266A",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.artist.ifBlank {
                    stringResource(R.string.album_backdrops_unknown_artist)
                },
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(entry.album, entry.title)
                    .filter { it.isNotBlank() }
                    .joinToString(" \u00B7 ")
                    .ifBlank { stringResource(R.string.album_backdrops_unknown_album) },
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.album_backdrops_saved_at, savedAt),
                color = chrome.muted.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                maxLines = 1,
            )
        }

        if (applied) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = chrome.accent,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.album_backdrops_delete),
                tint = chrome.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun formatSavedAt(millis: Long): String {
    if (millis <= 0L) return "\u2014"
    return SimpleDateFormat("MMM d, yyyy \u00B7 h:mm a", Locale.getDefault()).format(Date(millis))
}
