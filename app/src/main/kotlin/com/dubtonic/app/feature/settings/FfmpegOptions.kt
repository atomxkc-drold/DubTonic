package com.dubtonic.app.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.DownloadAudioSettings
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.ui.chrome.LocalChrome

/**
 * The FFmpeg offline-encode controls, shared by Settings → Offline Audio and the Now
 * Playing sheet so both always offer the same format, bitrate, sample-rate and channel
 * choices.
 */
@Composable
internal fun FfmpegOptionControls(
    settings: DownloadAudioSettings,
    available: Boolean,
    onConvert: (Boolean) -> Unit,
    onCodec: (AudioCodec) -> Unit,
    onBitrate: (Float) -> Unit,
    onSampleRate: (Int) -> Unit,
    onChannels: (Int) -> Unit,
    onBitDepth: (Int) -> Unit,
) {
    val chrome = LocalChrome.current
    var showCustomRate by remember { mutableStateOf(false) }

    SwitchRow(
        title = "Convert downloads on this phone",
        checked = settings.convert,
        onCheckedChange = onConvert,
        enabled = available || settings.convert,
        caption = if (available) {
            "FFmpeg re-encodes each new download to the format, bitrate and sample rate " +
                "below. Off saves the server's original file."
        } else {
            "This build has no FFmpeg payload for this device, so downloads keep the " +
                "server's original file."
        },
    )

    if (settings.convert && available) {
        val codec = settings.codec
        Text(
            text = "FORMAT",
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                AudioCodec.OPUS to "Opus",
                AudioCodec.MP3 to "MP3",
                AudioCodec.AAC to "AAC",
                AudioCodec.FLAC to "FLAC",
                AudioCodec.WAV to "WAV",
            ).forEach { (choice, label) ->
                ChromeChip(
                    label = label,
                    selected = codec == choice,
                    onClick = { onCodec(choice) },
                )
            }
        }
        SliderRow(
            title = "Bitrate",
            value = if (codec.isLossless) 0f else settings.bitrateKbps.toFloat(),
            valueText = if (codec.isLossless) {
                "Lossless, no cap"
            } else {
                "${settings.bitrateKbps} kbps"
            },
            range = if (codec.isLossless) {
                0f..1f
            } else {
                codec.minBitrateKbps.toFloat()..codec.maxBitrateKbps.toFloat()
            },
            onChange = onBitrate,
            enabled = !codec.isLossless,
            valueFormatter = if (codec.isLossless) {
                null
            } else {
                { value: Float -> "${value.toInt()} kbps" }
            },
        )
        val depths = DownloadAudioSettings.supportedBitDepths(codec)
        if (depths.isNotEmpty()) {
            Text(
                text = "BIT DEPTH · ${DownloadAudioSettings.bitDepthLabel(settings.bitDepth)}",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChromeChip(
                    label = "Source",
                    selected = settings.bitDepth == 0,
                    onClick = { onBitDepth(0) },
                )
                depths.forEach { depth ->
                    ChromeChip(
                        label = "$depth-bit",
                        selected = settings.bitDepth == depth,
                        onClick = { onBitDepth(depth) },
                    )
                }
            }
            if (codec == AudioCodec.FLAC) {
                Text(
                    text = "FLAC stores up to 24-bit. Choose WAV for a true 32-bit " +
                        "(PCM) download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            Text(
                text = "BIT DEPTH · fixed by the lossy codec",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        val sampleRate = settings.sampleRateHz
        Text(
            text = "SAMPLE RATE · ${DownloadAudioSettings.sampleRateLabel(sampleRate)}",
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        val rateChips = DownloadAudioSettings.sampleRateChips(codec)
        val customRate = sampleRate > 0 && sampleRate !in rateChips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChromeChip(
                label = "Source",
                selected = sampleRate == 0,
                onClick = { onSampleRate(0) },
            )
            rateChips.forEach { hz ->
                ChromeChip(
                    label = DownloadAudioSettings.sampleRateLabel(hz),
                    selected = sampleRate == hz,
                    onClick = { onSampleRate(hz) },
                )
            }
            ChromeChip(
                label = if (customRate) {
                    DownloadAudioSettings.sampleRateLabel(sampleRate)
                } else {
                    "Custom…"
                },
                selected = customRate,
                onClick = { showCustomRate = true },
            )
        }
        Text(
            text = "CHANNELS",
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0 to "Source",
                1 to "Mono",
                2 to "Stereo",
            ).forEach { (choice, label) ->
                ChromeChip(
                    label = label,
                    selected = settings.channels == choice,
                    onClick = { onChannels(choice) },
                )
            }
        }
        Text(
            text = "Conversion runs on this phone after the transfer finishes. Only new " +
                "downloads are affected; the server's copy is never changed.",
            style = MaterialTheme.typography.bodySmall,
            color = chrome.muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }

    if (showCustomRate) {
        SampleRateDialog(
            codec = settings.codec,
            initialHz = settings.sampleRateHz.takeIf { it > 0 } ?: 48_000,
            onDismiss = { showCustomRate = false },
            onSave = { hz ->
                showCustomRate = false
                onSampleRate(hz)
            },
        )
    }
}

@Composable
internal fun SampleRateDialog(
    codec: AudioCodec,
    initialHz: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit,
) {
    val chrome = LocalChrome.current
    var text by remember { mutableStateOf(initialHz.toString()) }
    val hz = text.toIntOrNull()
    val valid = hz != null && hz in DownloadAudioSettings.supportedSampleRates(codec)
    val supported = DownloadAudioSettings.supportedSampleRates(codec)
        .joinToString(" · ") { DownloadAudioSettings.sampleRateLabel(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom sample rate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${codec.name} accepts $supported. Enter the exact rate in Hz.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                ChromeTextField(
                    value = text,
                    onValueChange = { text = it.filter(Char::isDigit).take(6) },
                    label = "Hertz",
                    placeholder = "44100",
                )
                if (hz != null) {
                    Text(
                        text = DownloadAudioSettings.sampleRateLabel(hz),
                        color = if (valid) chrome.accent else chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { hz?.let(onSave) },
            ) { Text("Use") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
    )
}
