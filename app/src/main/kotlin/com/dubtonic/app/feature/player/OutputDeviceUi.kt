package com.dubtonic.app.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dubtonic.app.playback.AudioLinkFormat
import com.dubtonic.app.R
import com.dubtonic.app.playback.AudioOutputDevice
import com.dubtonic.app.playback.BatteryStyle
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.icons.OutputKindGlyph
import com.dubtonic.app.ui.theme.FavoriteGold
import java.io.File

/**
 * The output chip in the Now Playing action row: the user's photo for the device when set,
 * otherwise the brand mark or the generic earbud/headphone/speaker/car glyph. The battery
 * can sit in a badge on the bottom edge or as a ring around the icon.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DeviceQuickAction(
    device: AudioOutputDevice,
    onClick: () -> Unit,
    onLongClick: () -> Unit = onClick,
) {
    val percent = device.batteryPercent
    val style = device.batteryStyle
    val brand = device.brand

    Box(
        Modifier
            .size(50.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                device.imagePath != null -> AsyncImage(
                    model = File(device.imagePath!!),
                    contentDescription = device.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )

                brand != null -> Text(
                    text = brand.mark,
                    color = brand.color,
                    fontSize = markSize(brand.mark),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 3.dp),
                )

                else -> OutputKindGlyph(
                    kind = device.kind,
                    tint = Color.White.copy(alpha = 0.85f),
                    size = 24.dp,
                )
            }
        }

        // Battery ring hugs the inside edge of the chip so the mark stays readable.
        if (style == BatteryStyle.RING && percent != null) {
            Canvas(Modifier.matchParentSize()) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2f + 1.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                drawArc(
                    color = Color.White.copy(alpha = 0.12f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = batteryColor(percent),
                    startAngle = -90f,
                    sweepAngle = 360f * percent / 100f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Text(
                text = "$percent%",
                color = Color.White,
                fontSize = 7.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
            )
        }

        if (style == BatteryStyle.BADGE && percent != null) {
            BatteryBadge(
                percent = percent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 6.dp),
            )
        }

        if (device.isBluetooth && style != BatteryStyle.BADGE) {
            BluetoothDot(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 8.dp),
            )
        }
    }
}

/** Tiny pill half-hanging off the bottom edge of the chip. */
@Composable
private fun BatteryBadge(percent: Int, modifier: Modifier = Modifier) {
    val color = batteryColor(percent)
    Row(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color(0xFF17181B))
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(percent = 50))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$percent%",
            color = color,
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Green above 40%, amber down to 16%, red after that. */
internal fun batteryColor(percent: Int): Color = when {
    percent <= 15 -> Color(0xFFFF5A5F)
    percent <= 40 -> Color(0xFFFFC21A)
    else -> Color(0xFF3DDC84)
}

/** Tiny round mark in the bottom-right corner when the output is wireless. */
@Composable
internal fun BluetoothDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(Color(0xFF5AA9FF)),
    )
}

private fun markSize(mark: String) = when (mark.length) {
    1 -> 13.sp
    2 -> 11.sp
    3 -> 9.sp
    4 -> 8.sp
    else -> 6.5.sp
}

/**
 * The output settings page, opened by tapping or holding the chip: rename the device for
 * this phone, give it a photo, choose how the battery is drawn (or enter it by hand when
 * Android cannot read it), and see the codec/sample-rate/bit-depth of the link.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutputDeviceSheet(
    device: AudioOutputDevice,
    link: AudioLinkFormat?,
    streamSampleRateHz: Int? = null,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onBatteryStyle: (BatteryStyle) -> Unit,
    onBattery: (Int?) -> Unit,
    onRefreshLink: () -> Unit,
    onAssociate: (() -> Unit)? = null,
    connected: Boolean = true,
    favorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onDelete: () -> Unit = {},
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val brand = device.brand
    var nameDraft by remember(device.key, device.alias) {
        mutableStateOf(device.alias ?: device.name)
    }
    var batteryDraft by remember(device.key, device.batteryPercent) {
        mutableStateOf(device.batteryPercent?.toString().orEmpty())
    }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(device.key, connected) {
        if (!connected) return@LaunchedEffect
        while (isActive) {
            onRefreshLink()
            delay(2_500L)
        }
    }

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(
                text = "AUDIO OUTPUT",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                DeviceAvatar(device = device, size = 62.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = device.displayName,
                        color = chrome.ink,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(device.displayLabel)
                            if (brand != null && brand.label != device.kind.label) {
                                append(" · ")
                                append(device.kind.label)
                            }
                            append(if (device.isBluetooth) " · Bluetooth" else " · Wired")
                        },
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                    device.batteryPercent?.let { percent ->
                        Text(
                            text = "Battery $percent%",
                            color = batteryColor(percent),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = if (favorite) "Remove favourite" else "Favourite device",
                        tint = if (favorite) FavoriteGold else chrome.muted.copy(alpha = 0.55f),
                    )
                }
            }

            SheetLabel("NAME ON THIS PHONE", chrome.muted)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = RoundedCornerShape(percent = 50),
                    textStyle = MaterialTheme.typography.bodySmall,
                    colors = fieldColors(),
                )
                Button(
                    onClick = { onRename(nameDraft) },
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                        contentColor = chrome.accentInk,
                    ),
                ) {
                    Text("Save")
                }
            }
            if (device.alias != null) {
                Text(
                    text = "Advertised as “${device.name}”",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            SheetLabel("DEVICE IMAGE", chrome.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onPickImage,
                    shape = RoundedCornerShape(percent = 50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                        contentColor = chrome.accentInk,
                    ),
                ) {
                    Text("Choose image")
                }
                if (device.imagePath != null) {
                    OutlinedButton(
                        onClick = onClearImage,
                        shape = RoundedCornerShape(percent = 50),
                    ) {
                        Text("Reset", color = chrome.ink)
                    }
                }
            }
            Text(
                text = "A photo makes the chip recognisable at a glance. It is copied into the app.",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
            )

            if (device.isBluetooth) {
                SheetLabel("BATTERY ON THE ICON", chrome.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChromeChip(
                        label = "Off",
                        selected = device.batteryStyle == BatteryStyle.OFF,
                        onClick = { onBatteryStyle(BatteryStyle.OFF) },
                    )
                    ChromeChip(
                        label = "On icon",
                        selected = device.batteryStyle == BatteryStyle.BADGE,
                        onClick = { onBatteryStyle(BatteryStyle.BADGE) },
                    )
                    ChromeChip(
                        label = "Ring",
                        selected = device.batteryStyle == BatteryStyle.RING,
                        onClick = { onBatteryStyle(BatteryStyle.RING) },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = batteryDraft,
                        onValueChange = { batteryDraft = it.filter(Char::isDigit).take(3) },
                        modifier = Modifier.width(104.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(percent = 50),
                        textStyle = MaterialTheme.typography.bodySmall,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        placeholder = {
                            Text("%", color = chrome.muted, style = MaterialTheme.typography.bodySmall)
                        },
                        colors = fieldColors(),
                    )
                    Button(
                        onClick = {
                            val percent = batteryDraft.toIntOrNull()?.coerceIn(0, 100)
                            if (percent != null) onBattery(percent)
                        },
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                            contentColor = chrome.accentInk,
                        ),
                    ) {
                        Text("Set")
                    }
                    OutlinedButton(
                        onClick = { onBattery(null) },
                        shape = RoundedCornerShape(percent = 50),
                    ) {
                        Text("Auto", color = chrome.ink)
                    }
                }
                Text(
                    text = if (device.batteryAuto != null) {
                        "Android reports ${device.batteryAuto}% for this device."
                    } else {
                        "Android does not report this device's charge, so the percentage above " +
                            "is a manual value."
                    },
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            SheetLabel("AUDIO LINK", chrome.muted)
            if (connected) {
                LinkRow("Codec", link?.codec ?: "—", chrome)
                if (link?.sourceCodec != null) {
                    LinkRow(
                        "Source",
                        buildList {
                            add(link.sourceCodec)
                            link.sourceBitsPerSample?.let { add("$it-bit") }
                        }.joinToString(" · "),
                        chrome,
                    )
                }
                if (streamSampleRateHz != null) {
                    LinkRow(
                        "Stream rate",
                        "%.1f kHz".format(streamSampleRateHz / 1000.0),
                        chrome,
                    )
                }
                LinkRow(
                    if (link?.capability == true) "Sample rate (max)" else "Sample rate",
                    link?.sampleRateHz?.let { hz -> "%.1f kHz".format(hz / 1000.0) } ?: "—",
                    chrome,
                )
                LinkRow(
                    if (link?.capability == true) "Bits per sample (max)" else "Bits per sample",
                    link?.bitsPerSample?.let { "$it-bit" } ?: "—",
                    chrome,
                )
                LinkRow(
                    "Bitrate",
                    link?.bitrateKbps?.let { kbps ->
                        "${if (link.estimated) "~" else ""}$kbps kbps"
                    } ?: "—",
                    chrome,
                )
                if (link?.channelMode != null) {
                    LinkRow("Channels", link.channelMode, chrome)
                }
                if (link?.mixerRatesHz?.isNotEmpty() == true) {
                    LinkRow(
                        "Mixer rates",
                        link.mixerRatesHz.joinToString(" / ") {
                            "%.1f".format(it / 1000.0).removeSuffix(".0")
                        } + " kHz",
                        chrome,
                    )
                }
                if (link?.bitPerfect == true) {
                    LinkRow("Bit-perfect", "available", chrome)
                }
                Text(
                    text = when {
                        link?.fromBluetooth == true && link.estimated ->
                            "Read live from the Bluetooth codec status. Change codec, sample " +
                                "rate or bit depth in Android Developer options. Android does " +
                                "not expose a packet counter, so the bitrate is the codec's " +
                                "nominal rate for the active mode."

                        link?.fromBluetooth == true ->
                            "Read live from the Bluetooth codec status. Change codec, sample " +
                                "rate or bit depth in Android Developer options."

                        link?.fromUsb == true ->
                            "Read from this DAC's USB Audio Class descriptors: the highest " +
                                "rate, bit depth and channel count it accepts, and the " +
                                "uncompressed PCM bitrate they add up to. Android resamples " +
                                "the source to the rate it negotiates with the DAC and does " +
                                "not publish that rate, so treat the figures above as the " +
                                "ceiling. The source format is what the track itself is."

                        link != null ->
                            "The Bluetooth codec is not exposed on this phone; this is the " +
                                "stream's own format."

                        else -> "No track is playing yet."
                    },
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
                if (connected && device.isBluetooth && link?.fromBluetooth != true &&
                    onAssociate != null
                ) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        border = null,
                        onClick = onAssociate,
                        shape = RoundedCornerShape(percent = 50),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = chrome.ink),
                    ) {
                        Text(stringResource(R.string.bluetooth_codec_allow))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.bluetooth_codec_note),
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            } else {
                Text(
                    text = "Connect this device to read its live codec and sample rate.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    shape = RoundedCornerShape(percent = 50),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Delete profile", color = Color(0xFFFF6B6B))
                }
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

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this profile?") },
            text = {
                Text(
                    "The saved name, photo, battery setting and favourite are removed. " +
                        "The device itself stays paired with the phone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
            containerColor = chrome.base,
            titleContentColor = chrome.ink,
            textContentColor = chrome.muted,
        )
    }
}

@Composable
private fun SheetLabel(text: String, color: Color) {
    Spacer(Modifier.height(18.dp))
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
    )
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun LinkRow(label: String, value: String, chrome: com.dubtonic.app.ui.chrome.ChromePalette) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = chrome.muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Text(
            text = value,
            color = chrome.ink,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
internal fun DeviceAvatar(device: AudioOutputDevice, size: androidx.compose.ui.unit.Dp) {
    val brand = device.brand
    val ink = LocalChrome.current.ink
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.07f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            device.imagePath != null -> AsyncImage(
                model = File(device.imagePath!!),
                contentDescription = device.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )

            brand != null -> Text(
                text = brand.mark,
                color = brand.color,
                fontSize = markSize(brand.mark) * 1.4f,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                softWrap = false,
            )

            else -> OutputKindGlyph(
                kind = device.kind,
                tint = ink.copy(alpha = 0.85f),
                size = 28.dp,
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = LocalChrome.current.accent,
    unfocusedBorderColor = LocalChrome.current.ink.copy(alpha = 0.22f),
    focusedTextColor = LocalChrome.current.ink,
    unfocusedTextColor = LocalChrome.current.ink,
    cursorColor = LocalChrome.current.accent,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
)
