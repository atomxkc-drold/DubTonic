package com.dubtonic.app.feature.player

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dubtonic.app.playback.AudioOutputDevice
import com.dubtonic.app.playback.OutputDeviceProfile
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.theme.FavoriteGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The device list behind the Now Playing output chip and the Settings row.
 *
 * The connected output sits on top, saved-but-disconnected devices follow (favourites first)
 * and "Add new device" hands off to the system's pairing screen, because Android owns that
 * flow. Tapping a row opens the profile editor; the star and bin act in place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutputDeviceListSheet(
    active: AudioOutputDevice,
    profiles: List<OutputDeviceProfile>,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf<OutputDeviceProfile?>(null) }

    val activeProfile = profiles.firstOrNull { it.key == active.key }
    val others = profiles.filter { it.key != active.key }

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
                    .background(chrome.ink.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = "AUDIO OUTPUT",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "Devices",
                color = chrome.ink,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            SectionLabel("CONNECTED", chrome.muted)
            DeviceRow(
                device = active,
                subtitle = buildString {
                    append(active.displayLabel)
                    append(" · ")
                    append(if (active.isBluetooth) "Bluetooth" else "Wired")
                    append(" · connected")
                },
                favorite = activeProfile?.favorite == true,
                onFavorite = { onToggleFavorite(active.key, activeProfile?.favorite != true) },
                onDelete = activeProfile?.let { { confirmDelete = it } },
                onClick = { onEdit(active.key) },
            )

            SectionLabel("PREVIOUS DEVICES", chrome.muted)
            if (others.isEmpty()) {
                Text(
                    text = "No other devices saved yet. Connect a headset, speaker or car once " +
                        "and it will be remembered here.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                others.forEach { profile ->
                    Spacer(Modifier.height(8.dp))
                    DeviceRow(
                        device = profile.toDevice(),
                        subtitle = "${profile.displayLabel} · ${lastSeenLabel(profile.lastSeenMs)}",
                        favorite = profile.favorite,
                        onFavorite = { onToggleFavorite(profile.key, !profile.favorite) },
                        onDelete = { confirmDelete = profile },
                        onClick = { onEdit(profile.key) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                shape = RoundedCornerShape(percent = 50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Add new device", color = chrome.ink)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Pair in system settings, then come back. A device is saved here the " +
                    "next time it becomes the audio output.",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
            )

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(percent = 50),
                ) {
                    Text("Close", color = chrome.ink)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    confirmDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${profile.displayName}?") },
            text = {
                Text(
                    "Its saved name, photo, battery setting and favourite are removed. " +
                        "The device stays paired with the phone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = null
                        onDelete(profile.key)
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            },
            containerColor = chrome.base,
            titleContentColor = chrome.ink,
            textContentColor = chrome.muted,
        )
    }
}

@Composable
private fun SectionLabel(text: String, color: Color) {
    Spacer(Modifier.height(18.dp))
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun DeviceRow(
    device: AudioOutputDevice,
    subtitle: String,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onDelete: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(chrome.ink.copy(alpha = 0.05f))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeviceAvatar(device = device, size = 44.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = device.displayName,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = if (favorite) "Remove favourite" else "Favourite device",
                tint = if (favorite) FavoriteGold else chrome.muted.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp),
            )
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete profile",
                    tint = chrome.muted.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

private fun lastSeenLabel(ms: Long): String {
    if (ms <= 0L) return "saved"
    val days = ((System.currentTimeMillis() - ms) / 86_400_000L).toInt()
    return when {
        days <= 0 -> "today"
        days == 1 -> "yesterday"
        days < 30 -> "$days days ago"
        else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
    }
}
