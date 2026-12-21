package com.dubtonic.app.feature.player

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.data.audio.FfmpegUpdate
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.DownloadAudioSettings
import com.dubtonic.app.feature.settings.FfmpegOptionControls
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.FfmpegTile
import com.dubtonic.app.ui.theme.statusBad
import com.dubtonic.app.ui.theme.statusFair
import com.dubtonic.app.ui.theme.statusGood

/**
 * FFmpeg settings, reachable straight from Now Playing. The download options are the same
 * controls Settings → Offline Audio shows, plus the bundled version and a release check.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FfmpegSheet(
    settings: DownloadAudioSettings,
    song: FfmpegSongFacts,
    available: Boolean,
    version: String?,
    update: FfmpegUpdate,
    onDismiss: () -> Unit,
    onConvert: (Boolean) -> Unit,
    onCodec: (AudioCodec) -> Unit,
    onBitrate: (Float) -> Unit,
    onSampleRate: (Int) -> Unit,
    onChannels: (Int) -> Unit,
    onBitDepth: (Int) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Brand pill on the left, the current song's facts on the right.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (chrome.dark) {
                                Color.White.copy(alpha = 0.07f)
                            } else {
                                chrome.ink.copy(alpha = 0.05f)
                            },
                        )
                        .padding(start = 6.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FfmpegTile(size = 40.dp, dark = chrome.dark)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "FFmpeg",
                            color = chrome.ink,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                        )
                        Text(
                            text = "ON-DEVICE ENCODER",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.1.sp,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = "CURRENT SONG",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        letterSpacing = 1.sp,
                    )
                    Text(
                        text = song.title.ifBlank { "Nothing playing" },
                        color = chrome.ink,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(chrome.ink.copy(alpha = 0.05f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                SummaryLine(label = "IN", value = sourceSummary(song))
                SummaryLine(label = "OUT", value = targetSummary(settings, song))
            }

            Text(
                text = "OFFLINE DOWNLOADS",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 2.dp, start = 4.dp),
            )
            Text(
                text = "Re-encode a download after it arrives. The server's copy is never " +
                    "changed, and the option applies to new downloads only.",
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 2.dp),
            )

            FfmpegOptionControls(
                settings = settings,
                available = available,
                onConvert = onConvert,
                onCodec = onCodec,
                onBitrate = onBitrate,
                onSampleRate = onSampleRate,
                onChannels = onChannels,
                onBitDepth = onBitDepth,
            )

            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(chrome.ink.copy(alpha = 0.10f)),
            )

            Row(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "FFmpeg ${version ?: "…"}",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = updateMessage(update),
                        color = updateColor(update, chrome.dark, chrome.muted),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                ChromeChip(
                    label = if (update == FfmpegUpdate.Checking) {
                        "Checking…"
                    } else {
                        "Check for update"
                    },
                    selected = false,
                    onClick = onCheckUpdate,
                )
            }
        }
    }
}

private fun updateMessage(update: FfmpegUpdate): String = when (update) {
    FfmpegUpdate.Idle -> "Bundled · LGPL · audio-only build"
    FfmpegUpdate.Checking -> "Contacting ffmpeg.org…"
    is FfmpegUpdate.Current -> "Up to date"
    is FfmpegUpdate.Available ->
        "${update.latest} is available · rebuild the app to bundle it"
    is FfmpegUpdate.Failed -> update.reason
}

private fun updateColor(update: FfmpegUpdate, dark: Boolean, muted: Color): Color = when (update) {
    is FfmpegUpdate.Current -> statusGood(dark)
    is FfmpegUpdate.Available -> statusFair(dark)
    is FfmpegUpdate.Failed -> statusBad(dark)
    else -> muted
}

@Composable
private fun SummaryLine(label: String, value: String) {
    val chrome = LocalChrome.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(28.dp),
        )
        Text(
            text = value,
            color = chrome.ink,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The facts the source file actually carries, shown at the top of the FFmpeg sheet. */
internal data class FfmpegSongFacts(
    val title: String,
    val codec: String?,
    val bitDepth: Int?,
    val sampleRateHz: Int?,
    val bitrateKbps: Int?,
    val channels: Int?,
)

private fun sourceSummary(song: FfmpegSongFacts): String = listOfNotNull(
    song.codec?.uppercase()?.takeIf { it.isNotBlank() },
    song.bitDepth?.let { "$it-bit" },
    song.sampleRateHz?.let { DownloadAudioSettings.sampleRateLabel(it) },
    song.bitrateKbps?.let { "${it} kbps" },
    song.channels?.let { if (it == 1) "mono" else "$it ch" },
).joinToString(" · ").ifBlank { "Unknown source" }

private fun targetSummary(settings: DownloadAudioSettings, song: FfmpegSongFacts): String {
    if (!settings.convert || settings.codec == AudioCodec.ORIGINAL) {
        return "Original file · no conversion"
    }
    val codec = settings.codec.name
    val depth = settings.targetBitDepth(song.bitDepth)?.let { "$it-bit" }
    val rate = if (settings.sampleRateHz > 0) {
        DownloadAudioSettings.sampleRateLabel(settings.sampleRateHz)
    } else {
        val sourceRate = song.sampleRateHz
        if (sourceRate == null) {
            "source rate"
        } else {
            DownloadAudioSettings.sampleRateLabel(
                DownloadAudioSettings.coerceSampleRate(settings.codec, sourceRate),
            )
        }
    }
    val channels = (settings.channels.takeIf { it > 0 } ?: song.channels)?.let {
        if (it == 1) "mono" else "$it ch"
    }
    val bitrate = if (settings.codec.isLossless) null else "${settings.bitrateKbps} kbps"
    return listOfNotNull(codec, depth, rate, bitrate, channels)
        .joinToString(" · ")
}
