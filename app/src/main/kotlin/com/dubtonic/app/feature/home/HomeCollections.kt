package com.dubtonic.app.feature.home

import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.feature.player.BluetoothMark
import com.dubtonic.app.feature.player.CodecMark
import com.dubtonic.app.feature.player.LdacMark
import com.dubtonic.app.ui.chrome.CharcoalGlass
import com.dubtonic.app.ui.chrome.LocalLibraryIdentity
import com.dubtonic.app.ui.chrome.LocalSubtitleTransparency
import com.dubtonic.app.ui.chrome.LocalTitleTransparency
import com.dubtonic.app.ui.chrome.PixelGlass
import com.dubtonic.app.ui.chrome.UsernamePill
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.CharcoalGlassDeep
import com.dubtonic.app.ui.chrome.frostedPill
import com.dubtonic.app.ui.chrome.frostedSurface
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.playback.AudioLinkFormat
import com.dubtonic.app.playback.AudioOutputDevice
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.StorageGraphStyle
import com.dubtonic.app.domain.settings.TimeMachineLens
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandGold
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.LocalShadowScale
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.PillInk
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.ui.motion.LocalScrollActivity
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.UsbMark
import com.dubtonic.app.ui.icons.YtMusicMark
import com.dubtonic.app.ui.theme.inkOn
import com.dubtonic.app.ui.theme.FavoriteGold
import com.dubtonic.app.ui.theme.ratingColor
import com.dubtonic.app.ui.theme.saturate
import java.io.File
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Ring lens selector: quality, song year, genre or plays, plus the album-ring toggle. */
@Composable
internal fun TimeMachineLensPicker(
    selected: TimeMachineLens,
    onSelect: (TimeMachineLens) -> Unit,
    accent: Color,
    ink: Color,
    muted: Color,
    albumsVisible: Boolean = true,
    onToggleAlbums: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KickerText("LENS", muted)
            Spacer(Modifier.weight(1f))
            DialAlbumsPill(
                visible = albumsVisible,
                accent = accent,
                ink = ink,
                onClick = onToggleAlbums,
            )
        }
        Spacer(Modifier.height(7.dp))
        LazyRowForLenses(
            selected = selected,
            onSelect = onSelect,
            accent = accent,
            ink = ink,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Swipe the dial sideways to change lens.",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Right-side capsule that shows or hides the ring of album covers around the dial. */
@Composable
private fun DialAlbumsPill(
    visible: Boolean,
    accent: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    val fill = (if (visible) accent else ink.copy(alpha = 0.08f))
        .pillOpacity(LocalPillTransparency.current)
    val textColor = if (visible) LocalChrome.current.accentInk else ink.copy(alpha = 0.72f)
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (visible) {
                    "Hide albums around the Music Dial"
                } else {
                    "Show albums around the Music Dial"
                }
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    if (visible) textColor else textColor.copy(alpha = 0.45f),
                ),
        )
        Text(
            text = "ALBUMS",
            color = textColor,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun LazyRowForLenses(
    selected: TimeMachineLens,
    onSelect: (TimeMachineLens) -> Unit,
    accent: Color,
    ink: Color,
) {
    val shadowScale = LocalShadowScale.current.coerceIn(0f, 2f)
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // Room for the first chip's halo; otherwise the lens row slices it off at the edge.
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 6.dp * shadowScale + 2.dp,
        ),
    ) {
        items(TimeMachineLens.entries.toList(), key = { it.name }) { lens ->
            val active = lens == selected
            val art = com.dubtonic.app.ui.chrome.LocalPlayingArtwork.current
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .matteShadow(ChipShape, 6.dp)
                    .clip(ChipShape)
                    .then(
                        if (art == null) {
                            Modifier.pillBlur()
                                .background(
                                    (if (active) accent else ink.copy(alpha = 0.08f))
                                        .copy(alpha = backgroundAlpha(if (active) 1f else 0.08f))
                                        .pillOpacity(LocalPillTransparency.current),
                                )
                        } else {
                            Modifier
                        },
                    )
                    .clickable { onSelect(lens) },
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    PillArtBackdrop(
                        uri = art,
                        tint = if (active) accent else ink,
                        tintAlpha = if (active) 0.26f else 0.12f,
                        blurDp = 12,
                        scrimAlpha = 0.34f,
                    )
                }
                Text(
                    text = lens.label,
                    color = if (art != null) Color.White else if (active) LocalChrome.current.accentInk else ink,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 13.dp),
                )
            }
        }
    }
}

@Composable
internal fun KickerText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun EmptyHint(ink: Color, muted: Color, onOpenSettings: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ink.copy(alpha = 0.07f))
            
            .clickable(onClick = onOpenSettings)
            .padding(18.dp),
    ) {
        Text(
            text = "NO LIBRARY YET",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Add a music server in settings to fill the dial, the mixes and the flow.",
            color = ink,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "OPEN SETTINGS",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
internal fun CollectionCard(
    trackCount: Int,
    playlistCount: Int,
    mixCount: Int,
    localCount: Int,
    downloadCount: Int,
    serverBytes: Long,
    localBytes: Long,
    cacheBytes: Long,
    imageBytes: Long,
    /** Codec counts for the collection, so the freed left slot can show the quality mix. */
    formatCounts: Map<String, Int>,
    graphStyle: StorageGraphStyle,
    onGraphStyle: (StorageGraphStyle) -> Unit,
    accent: Color,
    ink: Color,
    muted: Color,
    showYoutube: Boolean,
    /** Bluetooth or USB link, or null when the phone's own speaker is the output. */
    outputDevice: AudioOutputDevice?,
    outputLink: AudioLinkFormat?,
    batteryOutline: Boolean,
    onReadOutputLink: (() -> Unit)?,
    onOpenLibrary: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenYoutube: () -> Unit,
    onClearCache: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val shape = RoundedCornerShape(22.dp)
    val totalBytes = (serverBytes + localBytes + cacheBytes + imageBytes).coerceAtLeast(0L)
    val shares = percentShares(listOf(serverBytes, localBytes, cacheBytes, imageBytes))
    // Server is blue, local is neutral black/white (white on dark), cache orange and
    // images green. Keeping the two library sources distinct at a glance without the
    // old yellow lettering that vanished on the light card.
    // Ink is white on the dark card, black on the light one.
    val darkCard = ink.luminance() > 0.5f
    val serverInk = if (darkCard) BrandGold else Color(0xFF71831E)
    val localInk = if (darkCard) Color(0xFF5B6BFF) else BrandBlue
    val storageColors = listOf(serverInk, localInk, CacheOrange, ImageGreen)
    val serverSegmentTint = BrandGold
    val localSegmentTint = BrandBlue
    val localSegmentInk = Color.White
    // Downloads are part of the on-device collection; the server pill still lists the
    // whole server library because those songs remain streamable from Subsonic.
    val onDeviceCount = localCount + downloadCount
    val identity = LocalLibraryIdentity.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // The card is wider than every other frosted panel, so it needs its own lift to
            // separate it from the ambient wash behind it.
            .matteShadow(shape, 20.dp)
            .clip(shape)
            .frostedSurface(
                shape = shape,
                tint = (if (ink.luminance() > 0.5f) {
                    CharcoalGlass.copy(alpha = 0.84f)
                } else {
                    PixelGlass.copy(alpha = 0.92f)
                }).pillOpacity(
                    if (com.dubtonic.app.ui.chrome.LocalCustomBackgroundActive.current) {
                        LocalPillTransparency.current
                    } else {
                        0f
                    },
                ),
                dark = ink.luminance() > 0.5f,
                borderAlpha = 0f,
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // The library's own picture and name moved down here from the header,
                    // so the top-left of the card is what identifies the collection.
                    identity.imageModel?.let { model ->
                        AsyncImage(
                            model = model,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape),
                        )
                    }
                    UsernamePill(
                        name = identity.title.ifBlank { "LOCAL" },
                        maxWidth = 150.dp,
                        large = true,
                        tint = identity.tint,
                    )
                }
                Spacer(Modifier.height(10.dp))
                CollectionStats(
                    songs = trackCount + localCount,
                    mixes = mixCount,
                    playlists = playlistCount,
                    ink = ink,
                    muted = muted,
                )
                Spacer(Modifier.height(10.dp))
                // The dial moved back to the right column, so this slot now says what the
                // collection is made of: the codec mix, which no other home section shows.
                FormatPanel(
                    counts = formatCounts,
                    ink = ink,
                    muted = muted,
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1.08f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StorageTotalPill(
                        totalBytes = totalBytes,
                        ink = ink,
                        muted = muted,
                    )
                    Spacer(Modifier.weight(1f))
                    StorageStyleMenu(
                        graphStyle = graphStyle,
                        onGraphStyle = onGraphStyle,
                        muted = muted,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    when (graphStyle) {
                        StorageGraphStyle.BUBBLES -> StorageBubbles(
                            shares = shares,
                            colors = storageColors,
                            totalBytes = totalBytes,
                            ink = ink,
                            modifier = Modifier.size(112.dp),
                        )
                        StorageGraphStyle.WAFFLE -> StorageWaffle(
                            shares = shares,
                            colors = storageColors,
                            ink = ink,
                            modifier = Modifier.size(112.dp),
                        )
                        else -> StorageDonut(
                            shares = shares,
                            colors = storageColors,
                            totalBytes = totalBytes,
                            ink = ink,
                            muted = muted,
                            modifier = Modifier.size(112.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StorageLegendCell(
                        label = "SERVER",
                        percent = shares[0],
                        bytes = serverBytes,
                        dot = serverInk,
                        ink = ink,
                        muted = muted,
                        onClick = onOpenLibrary,
                        modifier = Modifier.weight(1f),
                    )
                    StorageLegendCell(
                        label = "LOCAL",
                        percent = shares[1],
                        bytes = localBytes,
                        dot = localInk,
                        ink = ink,
                        muted = muted,
                        onClick = onOpenLocalLibrary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StorageLegendCell(
                        label = "CACHE",
                        percent = shares[2],
                        bytes = cacheBytes,
                        dot = CacheOrange,
                        ink = ink,
                        muted = muted,
                        modifier = Modifier.weight(1f),
                    )
                    StorageLegendCell(
                        label = "IMAGES",
                        percent = shares[3],
                        bytes = imageBytes,
                        dot = ImageGreen,
                        ink = ink,
                        muted = muted,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                StorageShareBar(
                    shares = shares,
                    colors = storageColors,
                    ink = ink,
                )
                val dominant = shares.maxOrNull() ?: 0f
                if (dominant >= 95f) {
                    val largest = listOf(serverBytes, localBytes, cacheBytes, imageBytes).maxOrNull() ?: 0L
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "All but ${formatSize((totalBytes - largest).coerceAtLeast(0L))} lives on the server.",
                        color = muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 12.sp,
                    )
                }
            }
        }

        if (outputDevice != null) {
            Spacer(Modifier.height(14.dp))
            OutputBadge(
                device = outputDevice,
                link = outputLink,
                ink = ink,
                muted = muted,
                batteryOutline = batteryOutline,
                onReadCodec = onReadOutputLink,
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SourceTile(
                label = "LOCAL",
                countLabel = if (onDeviceCount == 1) "1 song" else "$onDeviceCount songs",
                iconRes = R.drawable.home_source_local_3d,
                glow = Color(0xFF3B5BFF),
                modifier = Modifier.weight(1f).hintAnchor("home.local"),
                onClick = onOpenLocalLibrary,
            )
            if (showYoutube) {
                SourceTile(
                    label = "YT MUSIC",
                    countLabel = "online",
                    iconRes = R.drawable.home_source_ytmusic_3d,
                    glow = Color(0xFFE50914),
                    wideIcon = true,
                    modifier = Modifier.weight(1f).hintAnchor("home.youtube"),
                    onClick = onOpenYoutube,
                )
            }
            SourceTile(
                label = "SERVER",
                countLabel = if (trackCount == 1) "1 song" else "$trackCount songs",
                iconRes = R.drawable.home_source_server_3d,
                glow = Color(0xFFC9E86B),
                modifier = Modifier.weight(1f).hintAnchor("home.server"),
                onClick = onOpenLibrary,
            )
        }
    }
}

/**
 * The pill for whatever external link the phone is playing through.
 *
 * Bluetooth keeps the rune in its blue tile and the live A2DP codec. A USB DAC takes the same
 * shape with a violet USB tile and its own numbers: PCM at the highest rate and bit depth the
 * DAC advertises. Same place, same size — the badge just changes identity with the link.
 */
@Composable
private fun OutputBadge(
    device: AudioOutputDevice,
    link: AudioLinkFormat?,
    ink: Color,
    muted: Color,
    batteryOutline: Boolean,
    onReadCodec: (() -> Unit)?,
) {
    val transparency = LocalPillTransparency.current
    val dac = device.isUsb
    // A DAC needs a reading refresh, not a codec association: tapping re-reads its descriptors.
    val canRefresh = onReadCodec != null
    val blueTop = if (dac) DacTileTop else Color(0xFF1E6FD9)
    val blueBottom = if (dac) DacTileBottom else Color(0xFF0D4C9B)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .pillBlur()
            .background(
                (if (ink.luminance() > 0.5f) ink.copy(alpha = 0.05f) else PixelGlass)
                    .copy(alpha = backgroundAlpha(if (ink.luminance() > 0.5f) 0.05f else 1f))
                    .pillOpacity(transparency),
            )
            .then(
                if (!batteryOutline) {
                    Modifier.border(
                        1.dp,
                        if (ink.luminance() > 0.5f) {
                            Color.White.copy(alpha = 0.10f)
                        } else {
                            Color.Black.copy(alpha = 0.10f)
                        },
                        CircleShape,
                    )
                } else {
                    Modifier
                },
            )
            .then(
                if (canRefresh && onReadCodec != null) {
                    Modifier.clickable(onClick = onReadCodec)
                } else {
                    Modifier
                },
            ),
    ) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(blueTop, blueBottom))),
            contentAlignment = Alignment.Center,
        ) {
            val imagePath = device.imagePath
            if (imagePath != null) {
                AsyncImage(
                    model = File(imagePath),
                    contentDescription = device.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else if (dac) {
                UsbMark(tint = Color.White, size = 22.dp)
            } else {
                Icon(
                    imageVector = PlayerIcons.Bluetooth,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = device.displayName,
                color = ink,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // A DAC has no codec status: USB is PCM, so the useful line is its rate/depth.
            if (dac) {
                val usb = link?.takeIf { it.fromUsb }
                val codecStyle = MaterialTheme.typography.labelSmall
                val source = usb?.sourceCodec?.takeIf { it.isNotBlank() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    UsbMark(tint = muted, size = 13.dp)
                    Text(
                        text = source ?: if (usb == null) "USB AUDIO" else "PCM",
                        color = if (usb == null) muted else DacInk,
                        style = codecStyle,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    // The source depth is part of the real reading, like the source rate.
                    usb?.sourceBitsPerSample?.let { bits ->
                        Text(
                            text = "· $bits-bit",
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    // The source rate is the real reading: Android resamples it, and the
                    // negotiated rate is not published, so the DAC side says "up to".
                    usb?.sourceSampleRateHz?.let { hz ->
                        Text(
                            text = "· %.1f kHz".format(hz / 1000.0),
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    usb?.sampleRateHz?.let { hz ->
                        Text(
                            text = if (source != null) {
                                "· DAC ≤%.1f kHz".format(hz / 1000.0)
                            } else {
                                "· up to %.1f kHz".format(hz / 1000.0)
                            },
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    if (source == null) {
                        usb?.bitsPerSample?.let { bits ->
                            Text(
                                text = "· $bits-bit",
                                color = muted,
                                style = codecStyle,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                            )
                        }
                    }
                    // The uncompressed bitrate lives in the device sheet: four numbers would
                    // push this line past the pill on a narrow phone.
                }
            } else {
                // Only the live A2DP status belongs here; the stream codec would be a lie.
                val bt = link?.takeIf { it.fromBluetooth }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BluetoothMark(size = 13.dp)
                    val codecStyle = MaterialTheme.typography.labelSmall
                    if (bt == null) {
                        Text(
                            text = "TAP TO READ CODEC",
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    } else {
                        CodecMark(codec = bt.codec, tint = muted, height = 13.dp)
                    }
                    bt?.sampleRateHz?.let {
                        Text(
                            text = "· %.1f kHz".format(it / 1000.0),
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    bt?.bitrateKbps?.let {
                        Text(
                            text = "· " + (if (bt.estimated) "~" else "") + "$it kbps",
                            color = muted,
                            style = codecStyle,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (!dac) device.batteryPercent?.let { percent ->
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$percent%",
                color = ink.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
    if (batteryOutline) {
        val percent = device.batteryPercent
        val ring = when {
            percent == null -> Color(0xFFD6B25A)
            percent < 10 -> Color(0xFFE53935)
            percent < 25 -> Color(0xFFFFA726)
            else -> Color(0xFF3DDC84)
        }
        BatteryOutline(
            progress = (percent ?: 100).coerceIn(0, 100) / 100f,
            color = ring,
            subtle = percent == null,
            modifier = Modifier.matchParentSize(),
        )
    }
    }
}

/** Glowing capsule outline whose lit share is the device's battery percentage. */
@Composable
private fun BatteryOutline(
    progress: Float,
    color: Color,
    subtle: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = 1.4.dp.toPx()
        val inset = stroke
        val rect = androidx.compose.ui.geometry.Rect(
            inset,
            inset,
            size.width - inset,
            size.height - inset,
        )
        val corner = androidx.compose.ui.geometry.CornerRadius(rect.height / 2f)
        val path = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(rect, corner),
            )
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val lit = Path()
        measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), lit, true)

        val glowA = if (subtle) 0.10f else 0.16f
        val glowB = if (subtle) 0.18f else 0.30f
        val core = if (subtle) 0.55f else 0.95f
        drawPath(
            path = lit,
            color = color.copy(alpha = glowA),
            style = Stroke(width = stroke * 5f, cap = StrokeCap.Round),
        )
        drawPath(
            path = lit,
            color = color.copy(alpha = glowB),
            style = Stroke(width = stroke * 2.6f, cap = StrokeCap.Round),
        )
        drawPath(
            path = lit,
            color = color.copy(alpha = core),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** The frame that holds the source segments. */
private val CollectionFrameShape = RoundedCornerShape(40.dp)

/** Cache slice colour, the same green the "downloaded" badge uses. */
private val CacheOrange = Color(0xFFE8711A)

/** Album art, artist portraits, local covers, playlist covers and saved backdrops. */
private val ImageGreen = Color(0xFF2BA45C)

/**
 * USB DAC tile: violet, so the DAC pill reads as its own link instead of a blue Bluetooth one
 * at a glance, and bright enough for the "PCM" mark on the dark card.
 */
private val DacTileTop = Color(0xFF7A5CF0)
private val DacTileBottom = Color(0xFF4324B8)
private val DacInk = Color(0xFFB9A6FF)

/** Lifted blue for the server storage graph: BrandBlue is too dark for text on the card. */
private val ServerBlue = Color(0xFF3D6BFF)

/**
 * Compact percentage dial for the collection: three arcs (server, local files, cache) with
 * the percentages stacked in the hole. The slices are exclusive — cached downloads are
 * carved out of the server count — so they always add up to 100% and to the song total.
 */
/** Ticks around the dial: 36 divides cleanly into the 10° steps a tuner would use. */
private const val DIAL_TICKS = 36

/** Unlit tick colour: dark charcoal on the dark card, per the hardware-meter look. */
private val UnlitTick = Color(0xFF262629)

/** Bytes with MB below a gigabyte, so small slices never read "<0.1 GB". */
private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 1024.0) {
        if (mb < 1.0) "<1 MB" else "${mb.roundToInt()} MB"
    } else {
        "${formatGb(bytes)} GB"
    }
}

/** Bytes as a short GB string: 47, 42.8, 0.3, or "<0.1" for a barely-there cache. */
private fun formatGb(bytes: Long): String {
    if (bytes <= 0L) return "0"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    val nearestWhole = gb.roundToInt()
    return when {
        gb < 0.05 -> "<0.1"
        gb >= 100.0 || kotlin.math.abs(gb - nearestWhole) < 0.05 ->
            "%.0f".format(gb)
        else -> "%.1f".format(gb)
    }
}

/** Segments in the block meter when the bar graph style is selected. */
private const val BAR_SEGMENTS = 10

/** Songs / mix / playlist counts inside the bordered panel. */
@Composable
private fun CollectionStats(
    songs: Int,
    mixes: Int,
    playlists: Int,
    ink: Color,
    muted: Color,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ink.copy(alpha = 0.18f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        StatLine(PlayerIcons.Queue, "$songs Songs", ink, muted)
        StatLine(PlayerIcons.Shuffle, "$mixes Mixes", ink, muted)
        StatLine(PlayerIcons.PlaylistAdd, "$playlists Playlists", ink, muted)
    }
}

@Composable
private fun StatLine(icon: ImageVector, label: String, ink: Color, muted: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = muted, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = ink,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Codec mix for the collection: one stacked capsule of the three biggest formats (the rest
 * folded into OTHER) with counts and shares underneath. Monochrome ink tints keep the source
 * colours free for the storage bars above.
 */
@Composable
private fun FormatPanel(
    counts: Map<String, Int>,
    ink: Color,
    muted: Color,
) {
    val slices = remember(counts) { formatSlices(counts) }
    if (slices.isEmpty()) return
    val shares = remember(slices) { percentShares(slices.map { it.second.toLong() }) }
    val tints = listOf(
        ink,
        ink.copy(alpha = 0.78f),
        ink.copy(alpha = 0.62f),
        ink.copy(alpha = 0.48f),
        ink.copy(alpha = 0.34f),
        ink.copy(alpha = 0.22f),
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ink.copy(alpha = 0.18f), shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.07f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = "FORMATS",
                color = muted,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(5.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            slices.forEachIndexed { index, slice ->
                Box(
                    Modifier
                        .weight(slice.second.toFloat())
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(tints[index % tints.size]),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            slices.forEachIndexed { index, slice ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(tints[index % tints.size]),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = slice.first,
                        color = ink,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${slice.second} · ${percentLabel(shares[index])}",
                        color = muted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Up to six real formats stay named; anything beyond that is folded into OTHER. */
private fun formatSlices(counts: Map<String, Int>): List<Pair<String, Int>> {
    val known = counts.entries
        .filter { it.key != "UNKNOWN" && it.value > 0 }
        .sortedByDescending { it.value }
    val slices = known.take(6).map { it.key to it.value }.toMutableList()
    val rest = known.drop(6).sumOf { it.value }
    if (rest > 0) slices += "OTHER" to rest
    // Non-YouTube rows synced before the suffix was stored have no codec.
    val unknown = counts["UNKNOWN"] ?: 0
    if (unknown > 0) slices += "UNKNOWN" to unknown
    return slices
}

/**
 * Concentric multi-ring donut: one ring per storage source (SERVER, LOCAL, CACHE, IMAGES),
 * each with a faint full-circle track and a rounded coloured arc starting at 12 o'clock.
 * The centre carries the total used; the existing 2x2 legend below names the rings.
 */
@Composable
private fun StorageDonut(
    shares: List<Float>,
    colors: List<Color>,
    totalBytes: Long,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val rings = 4
            val d = size.minDimension
            val stroke = d * 0.046f
            val gap = d * 0.023f
            val outerPad = stroke / 2f + d * 0.018f
            var radius = d / 2f - outerPad
            for (i in 0 until rings) {
                val color = colors.getOrElse(i) { ink }
                val share = shares.getOrElse(i) { 0f }.coerceIn(0f, 100f)
                val sweep = if (share > 0.05f) maxOf(share * 3.6f, 7f).coerceAtMost(359.5f) else 0f
                // Faint complete track for this source.
                drawCircle(
                    color = color.copy(alpha = 0.16f),
                    radius = radius,
                    style = Stroke(width = stroke),
                )
                if (sweep > 0f) {
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                radius -= stroke + gap
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatGb(totalBytes),
                color = ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = "GB USED",
                color = muted,
                fontSize = 7.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
            )
        }
    }
}

/** One cell of the 2x2 legend: dot + name, then amount and percentage underneath. */
@Composable
private fun StorageLegendCell(
    label: String,
    percent: Float,
    bytes: Long,
    dot: Color,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .padding(vertical = 3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = ink,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Text(
            text = "${formatSize(bytes)} · ${percentLabel(percent)}",
            color = muted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** Legend row: colour dot, name, percentage, bytes, and a chevron when it opens something. */
/** Packed bubbles: diameter follows sqrt(share); each non-zero source gets a bubble. */
@Composable
private fun StorageBubbles(
    shares: List<Float>,
    colors: List<Color>,
    totalBytes: Long,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    val order = remember(shares) {
        shares.indices.filter { shares[it] > 0.0001f }.sortedByDescending { shares[it] }
    }
    val dominantText = remember(colors, order) {
        if (order.isEmpty()) {
            ink
        } else {
            val color = colors.getOrElse(order.first()) { ink }
            if (color.luminance() > 0.45f) Color.Black else Color.White
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            if (order.isEmpty()) return@Canvas
            val minR = 6.dp.toPx()
            val maxR = size.minDimension * 0.30f
            val radii = FloatArray(shares.size)
            order.forEach { index ->
                radii[index] = (sqrt((shares[index] / 100f).coerceAtLeast(0f)) * maxR)
                    .coerceAtLeast(minR)
            }
            val center = Offset(size.width / 2f, size.height / 2f)
            val points = arrayOfNulls<Offset>(shares.size)
            order.forEachIndexed { rank, index ->
                if (rank == 0) {
                    points[index] = center
                } else {
                    val angle = Math.toRadians((360.0 / (order.size - 1) * (rank - 1)).toDouble())
                    val distance = radii[order.first()] + radii[index] * 0.92f
                    points[index] = Offset(
                        center.x + (cos(angle) * distance).toFloat(),
                        center.y + (sin(angle) * distance).toFloat(),
                    )
                }
            }
            order.forEach { index ->
                val point = points[index] ?: return@forEach
                drawCircle(
                    color = colors.getOrElse(index) { ink },
                    radius = radii[index],
                    center = point,
                )
            }
        }
        if (order.isNotEmpty()) {
            Text(
                text = formatGb(totalBytes),
                color = dominantText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

/** 10x10 waffle: every cell is one percent, tiny sources get at least one cell. */
@Composable
private fun StorageWaffle(
    shares: List<Float>,
    colors: List<Color>,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    val cells = remember(shares) { waffleCells(shares) }
    Canvas(modifier) {
        val gap = 1.dp.toPx()
        val cell = (size.minDimension - gap * 9f) / 10f
        var index = 0
        repeat(100) { slot ->
            val row = slot / 10
            val column = slot % 10
            while (index < cells.size && slot >= cells[index].first + cells[index].second) index++
            val color = if (index < cells.size && slot >= cells[index].first) {
                colors.getOrElse(cells[index].third) { ink }
            } else {
                ink.copy(alpha = 0.08f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(column * (cell + gap), row * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = CornerRadius(cell * 0.28f, cell * 0.28f),
            )
        }
    }
}

/** Cell ranges for the waffle: one cell minimum per non-zero slice, then largest wins. */
private fun waffleCells(shares: List<Float>): List<Triple<Int, Int, Int>> {
    val counts = IntArray(shares.size)
    shares.forEachIndexed { index, share ->
        counts[index] = if (share > 0.0001f) {
            (share.roundToInt()).coerceAtLeast(1)
        } else {
            0
        }
    }
    var total = counts.sum()
    while (total > 100) {
        val largest = counts.indices.maxByOrNull { counts[it] } ?: break
        if (counts[largest] <= 1) break
        counts[largest]--
        total--
    }
    while (total < 100) {
        val largest = counts.indices.maxByOrNull { shares[it] } ?: break
        counts[largest]++
        total++
    }
    var start = 0
    return counts.mapIndexed { index, count ->
        Triple(start, count, index).also { start += count }
    }.filter { it.second > 0 }
}

@Composable
private fun StorageLegendRow(
    label: String,
    percent: Float,
    bytes: Long,
    dot: Color,
    ink: Color,
    muted: Color,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
            )
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dot),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = ink,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (onClick != null) {
                Icon(
                    Icons.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = muted.copy(alpha = 0.7f),
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Text(
            text = formatSize(bytes),
            color = muted,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.padding(start = 13.dp),
        )
    }
}

/** One 100% bar with a minimum pixel width per non-zero slice. */
@Composable
private fun StorageShareBar(
    shares: List<Float>,
    colors: List<Color>,
    ink: Color,
) {
    val height = 10.dp
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val gap = 2.dp.toPx()
        val minWidth = 3.dp.toPx()
        val active = shares.count { it > 0.0001f }
        if (active == 0) {
            drawRoundRect(
                color = ink.copy(alpha = 0.10f),
                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
            )
            return@Canvas
        }
        val usable = (size.width - gap * (active - 1)).coerceAtLeast(1f)
        val reserved = minWidth * active
        val flexible = (usable - reserved).coerceAtLeast(0f)
        val sumShares = shares.filter { it > 0.0001f }.sum().coerceAtLeast(0.0001f)
        var x = 0f
        shares.forEachIndexed { index, share ->
            if (share <= 0.0001f) return@forEachIndexed
            val width = minWidth + flexible * (share / sumShares)
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(
                color = colors.getOrElse(index) { ink },
                topLeft = Offset(x, 0f),
                size = Size(width, size.height),
                cornerRadius = radius,
            )
            x += width + gap
        }
    }
}

/** Minimum 3° per non-zero slice, remaining angle split by share. */
@Composable
private fun StorageMeterRow(
    label: String,
    percent: Float,
    bytes: Long,
    color: Color,
    style: StorageGraphStyle,
    ink: Color,
) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$label (${percentLabel(percent)})",
                color = color,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${formatGb(bytes)} GB",
                color = color,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(3.dp))
        StorageBar(fraction = percent / 100f, color = color, style = style, ink = ink)
    }
}

/**
 * The storage split as a matte 3D pie. Same four slices as the bars and the dial — server,
 * local, cache and images bytes from this app's own storage — with the largest slice
 * exploded and every slice extruded downward for depth. No external data.
 */
@Composable
private fun StoragePie3D(
    shares: List<Float>,
    colors: List<Color>,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(shares) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        val total = shares.sum().takeIf { it > 0f } ?: return@Canvas
        val depth = 14.dp.toPx()
        val rx = size.width * 0.41f
        val ry = size.height * 0.26f
        val cx = size.width / 2f
        val topCy = size.height / 2f - depth / 2f
        val maxShare = shares.maxOrNull() ?: 0f
        data class Slice(
            val index: Int,
            val start: Float,
            val sweep: Float,
            val mid: Float,
            val dx: Float,
            val dy: Float,
        )
        var startAngle = -90f
        val slices = shares.mapIndexed { index, share ->
            val sweep = share / total * 360f * reveal.value
            val mid = startAngle + sweep / 2f
            val explode = if (share > 0f && share >= maxShare) 5.dp.toPx() * reveal.value else 0f
            val dx = cos(Math.toRadians(mid.toDouble())).toFloat() * explode
            val dy = sin(Math.toRadians(mid.toDouble())).toFloat() * explode
            val slice = Slice(index, startAngle, sweep, mid, dx, dy)
            startAngle += sweep
            slice
        }.filter { it.sweep > 0.05f }
            // Back of the disc first, front last, so the side walls overlap correctly.
            .sortedBy { sin(Math.toRadians(it.mid.toDouble())) }
        slices.forEach { slice ->
            val gap = 1.2f
            val sweep = (slice.sweep - gap).coerceAtLeast(0.3f)
            val top = Offset(cx + slice.dx, topCy + slice.dy)
            val side = lerp(colors[slice.index], Color.Black, 0.36f)
            // Extrusion: ten thin wedges down to the base make a solid matte edge.
            for (step in 10 downTo 1) {
                val y = top.y + depth * step / 10f
                drawPath(
                    path = wedgePath(top.x, y, rx, ry, slice.start + gap / 2f, sweep),
                    color = side,
                )
            }
            drawPath(
                path = wedgePath(top.x, top.y, rx, ry, slice.start + gap / 2f, sweep),
                color = colors[slice.index],
            )
        }
    }
}

private fun wedgePath(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    startAngle: Float,
    sweep: Float,
): Path {
    val path = Path()
    path.moveTo(cx, cy)
    path.arcTo(
        rect = Rect(cx - rx, cy - ry, cx + rx, cy + ry),
        startAngleDegrees = startAngle,
        sweepAngleDegrees = sweep,
        forceMoveTo = false,
    )
    path.close()
    return path
}

/** One decimal only when the rounded value would hide a real slice. */
private fun percentLabel(value: Float): String {
    val whole = value.roundToInt()
    return if (kotlin.math.abs(value - whole) < 0.05f) {
        "$whole%"
    } else {
        "%.1f%%".format(value)
    }
}

/** One source meter: a capsule track or a ten-block bar, per the chosen style. */
@Composable
private fun StorageBar(
    fraction: Float,
    color: Color,
    style: StorageGraphStyle,
    ink: Color,
) {
    val safe = fraction.coerceIn(0f, 1f)
    when (style) {
        StorageGraphStyle.ROUNDED -> Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.10f)),
        ) {
            if (safe > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(safe)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }

        else -> {
            val lit = if (safe <= 0f) {
                0
            } else {
                (safe * BAR_SEGMENTS).roundToInt().coerceIn(1, BAR_SEGMENTS)
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                repeat(BAR_SEGMENTS) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (index < lit) color else ink.copy(alpha = 0.10f)),
                    )
                }
            }
        }
    }
}

/** One source legend dot + percentage under the meters. */
@Composable
private fun StorageLegend(label: String, percent: Float, dot: Color, ink: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Text(
            text = "$label ${percentLabel(percent)}",
            color = ink.copy(alpha = 0.75f),
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** "STORAGE" and the total in one capsule, so the label and number read as one unit. */
@Composable
private fun StorageTotalPill(
    totalBytes: Long,
    ink: Color,
    muted: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.07f))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = "STORAGE",
            color = muted,
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
        )
        Text(
            text = "${formatGb(totalBytes)} GB",
            color = ink,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

/** Whole percentages that add up to 100 (largest remainder). */
private fun percentShares(values: List<Long>): List<Float> {
    val total = values.sum()
    if (total <= 0L) return values.map { 0f }
    // Work in tenths of a percent so a small cache slice is not rounded into oblivion.
    val exactTenths = values.map { it.toDouble() * 1000.0 / total }
    val result = exactTenths.map { it.toInt() }.toMutableList()
    var missing = 1000 - result.sum()
    val order = exactTenths.indices.sortedByDescending { exactTenths[it] - result[it] }
    var index = 0
    while (missing > 0 && order.isNotEmpty()) {
        result[order[index % order.size]]++
        missing--
        index++
    }
    return result.map { it / 10f }
}

/** Small gear in the card corner; the menu only changes how the graph is drawn. */
@Composable
private fun StorageStyleMenu(
    graphStyle: StorageGraphStyle,
    onGraphStyle: (StorageGraphStyle) -> Unit,
    muted: Color,
) {
    val chrome = LocalChrome.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { open = true },
            modifier = Modifier.size(26.dp).hintAnchor("home.storage"),
        ) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "Storage graph style",
                tint = muted,
                modifier = Modifier.size(15.dp),
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(18.dp),
            containerColor = chrome.base,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
        ) {
            StorageStyleItem(
                label = "Donut",
                selected = graphStyle == StorageGraphStyle.ROUNDED,
                chrome = chrome,
            ) {
                onGraphStyle(StorageGraphStyle.ROUNDED)
                open = false
            }
            StorageStyleItem(
                label = "Bubbles",
                selected = graphStyle == StorageGraphStyle.BUBBLES,
                chrome = chrome,
            ) {
                onGraphStyle(StorageGraphStyle.BUBBLES)
                open = false
            }
            StorageStyleItem(
                label = "Waffle",
                selected = graphStyle == StorageGraphStyle.WAFFLE,
                chrome = chrome,
            ) {
                onGraphStyle(StorageGraphStyle.WAFFLE)
                open = false
            }
        }
    }
}

@Composable
private fun StorageStyleItem(
    label: String,
    selected: Boolean,
    chrome: com.dubtonic.app.ui.chrome.ChromePalette,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = chrome.ink,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = chrome.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        onClick = onClick,
    )
}

/** Full capsule, as in the chip reference. */
private val ChipShape = RoundedCornerShape(percent = 50)

private const val PILL_SATURATION = 1.9f

/** Saturated chip fill and the ink that reads on it, for light and dark surfaces. */
private data class ChipColors(val fill: Color, val ink: Color)

/** [transparency] null keeps the source segments solid; a value makes the fill see-through. */
private fun chipColors(tint: Color, dark: Boolean, transparency: Float?): ChipColors {
    val alpha = transparency?.let { (1f - it).coerceIn(0.05f, 1f) } ?: if (dark) 0.85f else 0.95f
    val fill = saturate(tint, PILL_SATURATION).copy(alpha = alpha)
    return ChipColors(fill = fill, ink = inkOn(fill))
}

/** Flat, saturated fill taken from the album colour. */
private fun pillFill(tint: Color): Color = saturate(tint, PILL_SATURATION)

/** A thin lighter edge, so the pill reads as a raised shape. */
private fun pillEdge(tint: Color): Color = lerp(pillFill(tint), Color.White, 0.22f)

/**
 * One source door on the collection card. A matte dark glass tile with a soft source-coloured
 * glow at the top, the large 3D icon as the hero, then the label and count. No solid neon
 * slabs and no tiny icon discs — the icons sit directly on the frosted tile.
 */
@Composable
private fun SourceTile(
    label: String,
    countLabel: String,
    iconRes: Int,
    glow: Color,
    modifier: Modifier = Modifier,
    wideIcon: Boolean = false,
    onClick: () -> Unit,
) {
    val dark = LocalDarkTheme.current
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(20.dp)
    val base = if (dark) Color(0xFF1B1D22) else Color(0xFFFFFFFF)
    val labelColor = chrome.ink
    val countColor = labelColor.copy(alpha = 0.58f)
    Column(
        modifier = modifier
            .height(98.dp)
            .matteShadow(shape, 8.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        glow.copy(alpha = if (dark) 0.36f else 0.26f),
                        glow.copy(alpha = if (dark) 0.12f else 0.08f),
                        base.copy(alpha = if (dark) 0.95f else 0.97f),
                    )
                )
            )
            .border(1.dp, glow.copy(alpha = if (dark) 0.46f else 0.38f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = if (wideIcon) 4.dp else 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = labelColor,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
        )
        Text(
            text = countLabel,
            color = countColor,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            maxLines = 1,
        )
    }
}

/**
 * Header for the top-rated shelf: the tilted lime sticker instead of the glass pill. The
 * title chip leads and carries its own collapse chevron at the far end; the badge keeps a
 * smaller trailing slot so the label always fits.
 */
@Composable
private fun TopTenHeader(
    @Suppress("UNUSED_PARAMETER") hint: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    dark: Boolean,
) {
    // The chevron sits inside the chip, so it uses the chip's ink.
    val ink = LocalChrome.current.ink.copy(alpha = if (dark) 0.78f else 0.72f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Title first, sized to its label: the chevron closes the chip and the badge keeps
        // the far right of the row.
        Box(
            modifier = Modifier
                .height(40.dp)
                .clip(ChipShape)
                .frostedPill(
                    tint = if (dark) CharcoalGlass else Color.White,
                    dark = dark,
                    alpha = (1f - LocalPillTransparency.current).coerceIn(0.05f, 1f) *
                        if (dark) 0.88f else 0.20f,
                    shape = ChipShape,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .padding(start = 14.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.top_overall_songs).uppercase(),
                    color = ink,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse TOP 10" else "Expand TOP 10",
                    tint = ink.copy(alpha = 0.85f),
                    modifier = Modifier.rotate(if (expanded) 180f else 0f).size(20.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Image(
            painter = painterResource(R.drawable.top_tracks_logo),
            contentDescription = "TOP TRACKS",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
    }
}

/**
 * Section title in the chip design: a capsule tinted from the album art, with the title, an
 * optional hint and the collapse arrow in the right-hand slot. Light and dark surfaces get
 * their own tint strength so the label stays readable on both.
 */
@Composable
internal fun HomeSectionPill(
    title: String,
    hint: String,
    tint: Color,
    dark: Boolean,
    expanded: Boolean?,
    onToggle: (() -> Unit)?,
    compact: Boolean = false,
    /** False keeps the album-colour tint (FEATURED ARTISTS and its kind). */
    charcoal: Boolean = true,
    /** Colour of the cover this pill belongs to; overrides the charcoal fill when set. */
    albumTint: Color? = null,
    /** Only the YOUR MUSIC box keeps hairline outlines now. */
    outline: Boolean = false,
    /** False keeps the shelf header pill flat so its halo is never cut by the page edge. */
    shadow: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val artwork = com.dubtonic.app.ui.chrome.LocalPlayingArtwork.current
    val titleFade = 1f - LocalTitleTransparency.current.coerceIn(0f, 0.9f)
    val subtitleFade = 1f - LocalSubtitleTransparency.current.coerceIn(0f, 0.9f)
    val themeInk = LocalChrome.current.ink
    val ink = themeInk.copy(
        alpha = themeInk.alpha * (if (dark) 0.94f else 1f) * titleFade,
    )
    val charcoalGlass = charcoal && dark && albumTint == null
    val matchAlbum = albumTint != null && dark
    val glass = (1f - LocalPillTransparency.current).coerceIn(0.05f, 1f) *
        when {
            matchAlbum -> 0.82f
            charcoalGlass -> 0.88f
            else -> if (dark) 0.44f else 0.96f
        }
    Box(
        modifier = modifier
            .height(if (compact) 48.dp else 44.dp)
            .then(if (shadow) Modifier.matteShadow(ChipShape, 8.dp) else Modifier)
            .clip(ChipShape)
            .then(
                when {
                    !dark -> Modifier.frostedPill(
                        tint = PixelGlass,
                        dark = false,
                        alpha = glass,
                        shape = ChipShape,
                        outline = outline,
                    )
                    matchAlbum -> Modifier.frostedPill(
                        tint = lerp(albumTint!!, CharcoalGlass, 0.24f),
                        dark = dark,
                        alpha = glass,
                        shape = ChipShape,
                        outline = outline,
                    )
                    charcoalGlass -> Modifier.frostedPill(
                        tint = CharcoalGlass,
                        dark = true,
                        alpha = glass,
                        shape = ChipShape,
                        outline = outline,
                    )
                    artwork == null -> Modifier.frostedPill(
                        tint = tint,
                        dark = dark,
                        alpha = glass,
                        shape = ChipShape,
                        outline = outline,
                    )
                    else -> Modifier
                },
            )
            .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier),
    ) {
        if (artwork != null && !charcoalGlass && dark) {
            PillArtBackdrop(
                uri = artwork,
                tint = tint,
                tintAlpha = glass.coerceAtMost(0.24f),
                blurDp = 16,
            )
            if (outline) {
                Box(
                    Modifier
                        .matchParentSize()
                        .border(1.dp, Color.White.copy(alpha = 0.22f), ChipShape),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    start = 18.dp,
                    end = when {
                        expanded != null -> if (compact) 14.dp else 12.dp
                        compact -> 18.dp
                        else -> 18.dp
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        Text(
            text = title,
            color = (if (matchAlbum) Color.White else ink)
                .let { color ->
                    if (matchAlbum) color.copy(alpha = color.alpha * titleFade) else color
                },
            style = if (compact) {
                MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp)
            } else {
                MaterialTheme.typography.titleSmall
            },
            fontWeight = FontWeight.Bold,
            letterSpacing = if (compact) 0.3.sp else 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hint.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = hint,
                color = (if (matchAlbum) Color.White else ink)
                    .copy(alpha = 0.8f * subtitleFade),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (expanded != null) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = if (matchAlbum) Color.White else ink,
                modifier = Modifier.rotate(if (expanded) 180f else 0f)
                    .size(if (compact) 16.dp else 20.dp),
            )
        }
        }
    }
}

/** One row height of the top-ten list. Five rows show at once; the rest scroll. */
private val TopRatedRowHeight = 78.dp
private const val TOP_RATED_VISIBLE_ROWS = 5

/**
 * The ten highest-rated songs, numbered. Each row carries the rating stars plus a meta line
 * with the track length, play count, total time listened and how many songs the artist has
 * in the collection.
 */
@Composable
internal fun TopRatedList(
    tracks: List<Track>,
    accent: Color,
    ink: Color,
    muted: Color,
    base: Color,
    playCounts: Map<String, Int>,
    artistSongCounts: Map<String, Int>,
    colorFor: suspend (Uri?) -> Color,
    artworkFor: (Track) -> Uri?,
    onPlayFrom: (Int) -> Unit,
) {
    if (tracks.isEmpty()) {
        Text(
            text = stringResource(R.string.top_rated_empty),
            color = muted,
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    val visible = tracks.size.coerceAtMost(TOP_RATED_VISIBLE_ROWS)
    // Ten fixed rows: a plain Column avoids a nested lazy scroll inside the home scroll and
    // removes a measure/scroll pass from the busiest section.
    Column(Modifier.fillMaxWidth()) {
        tracks.take(visible).forEachIndexed { index, track ->
            // The title keeps the cover's colour; the artist line is a plain subtitle pill
            // now, so the row stays readable instead of stacking two tinted capsules.
            var tint by remember(track.id) { mutableStateOf(accent) }
            val scrollActivity = LocalScrollActivity.current
            LaunchedEffect(track.coverArtId) {
                scrollActivity.awaitIdle()
                tint = runCatching { colorFor(artworkFor(track)) }.getOrDefault(accent)
            }
            val titleFill = tint.copy(alpha = 0.26f)
            val titleInk = readableInk(titleFill.compositeOver(base))
            val artwork = artworkFor(track)
            val playingOnArt = artwork != null
            val plays = playCounts[track.id] ?: 0
            val listenedMs = track.durationMs * plays
            val artistSongs = artistSongCounts[track.artist.trim().lowercase()] ?: 0
            val meta = buildList {
                add(trackClock(track.durationMs))
                add(if (plays > 0) "$plays plays" else "not played")
                if (plays > 0) add(formatListenTime(listenedMs))
                if (artistSongs > 0) add("$artistSongs artist songs")
            }.joinToString(" · ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TopRatedRowHeight)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPlayFrom(index) }
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${index + 1}",
                    color = accent,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(24.dp),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.22f).compositeOver(base)),
                ) {
                    AsyncImage(
                        model = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    LabelPill(
                        text = track.title,
                        fill = titleFill,
                        contentColor = if (playingOnArt) Color.White else titleInk,
                        style = MaterialTheme.typography.bodyLarge,
                        weight = FontWeight.SemiBold,
                        art = artwork,
                    )
                    RegularSubtitlePill(
                        text = track.artist,
                        ink = ink,
                    )
                    Text(
                        text = meta,
                        color = muted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(6.dp))
                RatingStars(rating = track.rating, ink = ink)
            }
        }
    }
}

/** Dark ink on a pale pill, near-white on a dark one, the same rule the artist pills use. */
private fun readableInk(fill: Color): Color =
    if (fill.luminance() > 0.5f) Color(0xFF0B0F0E) else Color(0xFFF6F7F2)

/** Read-only five stars, half-aware: 5 gold, 4–4.5 silver, quieter ratings in plain ink. */
@Composable
private fun RatingStars(
    rating: Float,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    // Top 10 reads as a gold five-star strip; the empty stars keep a faint gold outline
    // instead of falling back to grey.
    val tint = FavoriteGold
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        (1..5).forEach { star ->
            RatingStar(
                fraction = (rating - (star - 1)).coerceIn(0f, 1f),
                tint = tint,
                emptyTint = FavoriteGold.copy(alpha = 0.30f),
            )
        }
    }
}

@Composable
private fun RatingStar(fraction: Float, tint: Color, emptyTint: Color) {
    Box(Modifier.size(12.dp), contentAlignment = Alignment.CenterStart) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = emptyTint,
            modifier = Modifier.matchParentSize(),
        )
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clipToBounds(),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/**
 * One line of the top-rated list as a capsule that hugs its text, the same shape the source
 * segments and the Home artist names use. The fill is a translucent wash, so it reads on the
 * light and the dark surface alike without adding a palette entry.
 */
@Composable
private fun LabelPill(
    text: String,
    fill: Color,
    contentColor: Color,
    style: TextStyle,
    weight: FontWeight,
    art: Uri? = null,
) {
    Box(
        modifier = Modifier
            .clip(ChipShape)
            .then(
                if (art == null) {
                    Modifier.pillBlur()
                        .background(
                            fill.copy(alpha = backgroundAlpha(fill.alpha))
                                .pillOpacity(LocalPillTransparency.current),
                        )
                } else {
                    Modifier
                },
            )
    ) {
        if (art != null) {
            // Full-bleed backdrop: the blur has to reach the capsule's rounded edges.
            // Padding the Box instead shrank matchParentSize to a rectangle inside it.
            PillArtBackdrop(
                uri = art,
                tint = fill,
                // Keep the title stronger than the artist line, but let the cover's own
                // blurred colour carry both instead of painting them the same flat tint.
                tintAlpha = fill.alpha.coerceIn(0.12f, 0.24f),
                blurDp = 12,
                scrimAlpha = 0.34f,
            )
        }
        Text(
            text = text,
            color = contentColor,
            style = style,
            fontWeight = weight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/**
 * Neutral supporting pill. Subtitles no longer borrow the album colour, so they stay
 * readable beside a tinted title and behave the same on every row.
 */
@Composable
private fun RegularSubtitlePill(
    text: String,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(ChipShape)
            .pillBlur()
            .background(ink.copy(alpha = 0.06f).pillOpacity(LocalPillTransparency.current))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            color = ink.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** m:ss for the track length in the Top 10 meta line. */
private fun trackClock(durationMs: Long): String {
    if (durationMs <= 0L) return "--:--"
    val totalSeconds = durationMs / 1000L
    return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

/**
 * Section that folds its content away. The chip carries the chevron, which turns as it
 * opens, and the hint stays visible while collapsed.
 */
@Composable
internal fun CollapsibleSection(
    title: String,
    hint: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    tint: Color,
    dark: Boolean,
    banner: Boolean = false,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        if (banner) {
            val cardShape = RoundedCornerShape(22.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .matteShadow(cardShape, 16.dp)
                    .clip(cardShape)
                    .frostedSurface(
                        shape = cardShape,
                        tint = if (dark) {
                            CharcoalGlass.copy(alpha = 0.86f)
                        } else {
                            PixelGlass.copy(alpha = 0.94f)
                        },
                        dark = dark,
                        borderAlpha = 0f,
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                TopTenHeader(
                    hint = hint,
                    expanded = expanded,
                    onToggle = onToggle,
                    dark = dark,
                )
                if (expanded) {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(8.dp))
                        content()
                    }
                }
            }
            return@Column
        } else {
            HomeSectionPill(
                title = title,
                hint = hint,
                tint = tint,
                dark = dark,
                expanded = expanded,
                onToggle = onToggle,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}
