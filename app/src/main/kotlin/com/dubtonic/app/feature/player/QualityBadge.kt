package com.dubtonic.app.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.theme.PillShape

enum class AudioQuality { LOSSLESS, LOSSY, HI_RES, UNKNOWN }

private val losslessFormats = setOf(
    "flac", "alac", "wav", "aiff", "aif", "ape", "wv", "dsf", "dff", "dsd",
)

fun Track.audioQuality(): AudioQuality {
    val fmt = format?.lowercase() ?: return AudioQuality.UNKNOWN
    if (fmt !in losslessFormats) return AudioQuality.LOSSY
    val sampleRate = sampleRateHz ?: 0
    val bitrate = bitrateKbps ?: 0
    val bitDepth = bitsPerSample ?: 0
    // Hi-Res rule for FLAC: 24-bit depth or a bitrate above 2.5 Mbps. Anything less is plain
    // lossless CD audio, and a missing bit depth is never assumed to be 24.
    if (fmt == "flac") {
        return if (bitdepthIsHighRes(bitDepth = bitDepth, bitrateKbps = bitrate)) {
            AudioQuality.HI_RES
        } else {
            AudioQuality.LOSSLESS
        }
    }
    return if (bitDepth >= 24 || sampleRate > 48_000) AudioQuality.HI_RES else AudioQuality.LOSSLESS
}

/** Shared with the badges so the tile and the now-playing line can never disagree. */
internal fun bitdepthIsHighRes(bitDepth: Int, bitrateKbps: Int): Boolean =
    bitrateKbps > 2500 || bitDepth >= 24

/**
 * Official FLAC capsule mark: brushed chrome rim, black panel, white `flac` wordmark,
 * tagline and the red/yellow/green equalizer, from the Xiph.Org vector artwork.
 */
@Composable
fun FlacBadge(
    modifier: Modifier = Modifier,
    height: Dp = 34.dp,
) {
    val rim = height * 0.06f
    Box(
        modifier = modifier
            .height(height)
            .width(height * CodecBadgeAspect)
            .clip(PillShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFE9E9E9),
                        Color(0xFF9D9D9D),
                        Color(0xFFF2F2F2),
                        Color(0xFFBDBDBD),
                        Color(0xFF7E7E7E),
                    ),
                ),
            )
            ,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(rim)
                .clip(PillShape)
                .background(Color.Black)
                ,
        )
        Image(
            painter = painterResource(R.drawable.flac_mark),
            contentDescription = "FLAC",
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = rim, vertical = rim + height * 0.03f),
            contentScale = ContentScale.Fit,
        )
    }
}

private val CodecBadgeAspect: Float = 2.4f

private val AacRed = Color(0xFFEF4444)
private val AacSymbolAspect: Float = 900f / 775f

private fun glassFill(dark: Boolean): Brush = if (dark) {
    Brush.linearGradient(
        listOf(
            Color(0xCC14151A),
            Color(0x991D1E25),
        ),
    )
} else {
    Brush.linearGradient(
        listOf(
            Color(0xF2FFFFFF),
            Color(0xD9E9EEEB),
        ),
    )
}

private fun glassHairline(dark: Boolean): Color =
    if (dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.95f)

/** Frosted stadium shared by the codec mark and the stream-facts pill. */
@Composable
private fun FrostedPill(
    height: Dp,
    dark: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(PillShape)
            .background(glassFill(dark))
            
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * Frosted stadium pill for AAC: the red AAC symbol and wordmark over translucent glass.
 * [dark] pins the dark fill on always-dark surfaces such as Now Playing and the mini player.
 */
@Composable
fun AacBadge(
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
    dark: Boolean? = null,
) {
    val darkFill = dark ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    FrostedPill(
        height = height,
        dark = darkFill,
        horizontalPadding = height * 0.20f,
        modifier = modifier.width(height * CodecBadgeAspect),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_aac_symbol),
            contentDescription = null,
            tint = AacRed,
            modifier = Modifier
                .height(height * 0.56f)
                .width(height * 0.56f * AacSymbolAspect),
        )
        Spacer(Modifier.width(height * 0.10f))
        Text(
            text = "AAC",
            color = AacRed,
            fontSize = (height.value * 0.50f).sp,
            lineHeight = (height.value * 0.62f).sp,
            fontWeight = if (height < 16.dp) FontWeight.Medium else FontWeight.Light,
            letterSpacing = (height.value * 0.08f).sp,
            maxLines = 1,
        )
    }
}

/** `340 kbps` in a neutral frosted pill, matching the codec marks. */
@Composable
private fun StreamFactsPill(text: String) {
    FrostedPill(height = 20.dp, dark = true, horizontalPadding = 9.dp) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

private val HiResInk = Color(0xFF101A27)
private val HiResGold = Color(0xFFD7A348)

/**
 * Hi-Res AUDIO mark: brushed silver bevel, a light upper field with the dark `Hi-Res`
 * wordmark, and a navy lower field with gold `AUDIO` under the curved gold divider.
 */
@Composable
fun HiResBadge(
    modifier: Modifier = Modifier,
    height: Dp = 20.dp,
) {
    Box(
        modifier = modifier
            .height(height)
            .width(height * CodecBadgeAspect)
            .clip(PillShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFFF6F9FA),
                        Color(0xFFC2CDD3),
                        Color(0xFF78868F),
                        Color(0xFFE4EAEC),
                        Color(0xFF8B99A1),
                    ),
                ),
            )
            ,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val rim = size.height * 0.07f
            val field = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = rim,
                        top = rim,
                        right = size.width - rim,
                        bottom = size.height - rim,
                        radiusX = (size.height - rim * 2f) / 2f,
                        radiusY = (size.height - rim * 2f) / 2f,
                    ),
                )
            }
            clipPath(field) {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFF2F5F6), Color(0xFFDEE3E5), Color(0xFFC4CBCE)),
                    ),
                    topLeft = Offset(rim, rim),
                    size = Size(size.width - rim * 2f, size.height - rim * 2f),
                )
                val divider = Path().apply {
                    moveTo(rim, size.height * 0.54f)
                    quadraticTo(
                        size.width * 0.54f,
                        size.height * 0.66f,
                        size.width - rim,
                        size.height * 0.56f,
                    )
                }
                val lower = Path().apply {
                    addPath(divider)
                    lineTo(size.width - rim, size.height - rim)
                    lineTo(rim, size.height - rim)
                    close()
                }
                drawPath(
                    path = lower,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF263440), Color(0xFF0B111A)),
                        startY = size.height * 0.62f,
                        endY = size.height,
                    ),
                )
                drawPath(
                    path = divider,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFB9893D), Color(0xFFE9C681), Color(0xFFC89A4C)),
                    ),
                    style = Stroke(width = size.height * 0.035f),
                )
            }
        }
        Text(
            text = "Hi-Res",
            color = HiResInk,
            fontSize = (height.value * 0.36f).sp,
            lineHeight = (height.value * 0.40f).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = height * 0.18f),
        )
        Text(
            text = "AUDIO",
            color = HiResGold,
            fontSize = (height.value * 0.23f).sp,
            lineHeight = (height.value * 0.27f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (height.value * 0.035f).sp,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = height * 0.10f),
        )
    }
}

private data class QualityStyle(
    val label: String,
    val icon: ImageVector,
    val textColor: Color,
    val pillColor: Color,
)

@Composable
fun QualityBadge(
    quality: AudioQuality,
    modifier: Modifier = Modifier,
) {
    if (quality == AudioQuality.UNKNOWN) return

    val style = when (quality) {
        AudioQuality.LOSSLESS ->
            QualityStyle("LOSSLESS", PlayerIcons.Waveform, Color(0xFF3DDC84), Color(0xFF000000))
        AudioQuality.LOSSY ->
            QualityStyle("LOSSY", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
        AudioQuality.HI_RES ->
            QualityStyle("HI-RES", PlayerIcons.Spectrum, Color(0xFF000000), Color(0xFFFFC107))
        AudioQuality.UNKNOWN -> return
    }

    val label = style.label
    val pillColor = style.pillColor
    val textColor = style.textColor

    Row(
                        modifier = modifier
                            .clip(PillShape)
                            .background(pillColor)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = null,
            tint = textColor,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
fun CodecQualityBadge(
    track: Track,
    modifier: Modifier = Modifier,
) {
    val quality = track.audioQuality()
    val format = track.format?.uppercase() ?: "UNKNOWN"
    val bitrate = track.bitrateKbps ?: 0
    val sampleRate = track.sampleRateHz ?: 0
    val bitDepth = track.bitDepth
    val isDownloaded = track.isDownloaded
    val isLocal = track.isLocal
    val isStreaming = !isDownloaded && !isLocal

    // Codec first, tier second: a lossless FLAC that is not Hi-Res still says FLAC, and
    // lossy files say exactly which lossy codec they are.
    val badgeType = when {
        quality == AudioQuality.HI_RES -> BadgeType.HI_RES
        format == "FLAC" -> BadgeType.FLAC
        format == "ALAC" || format == "WAV" || format == "AIFF" || format == "APE" ->
            BadgeType.LOSSLESS
        format == "MP3" -> BadgeType.MP3
        format == "AAC" || format == "M4A" -> BadgeType.AAC
        format == "OPUS" -> BadgeType.OPUS
        quality == AudioQuality.LOSSLESS -> BadgeType.LOSSLESS
        quality == AudioQuality.LOSSY -> BadgeType.LOSSY
        else -> BadgeType.UNKNOWN
    }

    // Hi-Res, FLAC and AAC get their own marks instead of the plain tier pill.
    if (badgeType == BadgeType.HI_RES) {
        return HiResBadge(modifier = modifier, height = 20.dp)
    }
    if (badgeType == BadgeType.FLAC) {
        return FlacBadge(modifier = modifier, height = 20.dp)
    }
    if (badgeType == BadgeType.AAC) {
        return AacBadge(modifier = modifier, height = 20.dp)
    }

    val style = when (badgeType) {
        BadgeType.HI_RES -> QualityStyle("HI-RES", PlayerIcons.Spectrum, Color(0xFF000000), Color(0xFFFFC107))
        BadgeType.LOSSLESS -> QualityStyle("LOSSLESS", PlayerIcons.Waveform, Color(0xFF3DDC84), Color(0xFF000000))
        BadgeType.FLAC -> QualityStyle("FLAC", PlayerIcons.Waveform, Color(0xFF3DDC84), Color(0xFF000000))
        BadgeType.MP3 -> QualityStyle("MP3", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
        BadgeType.AAC -> QualityStyle("AAC", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
        BadgeType.OPUS -> QualityStyle("OPUS", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
        BadgeType.LOSSY -> QualityStyle("LOSSY", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
        BadgeType.UNKNOWN -> QualityStyle("AUDIO", PlayerIcons.Equalizer, Color(0xFFEF4444), Color(0xFFFFFFFF))
    }
    val label = style.label
    val icon = style.icon
    val textColor = style.textColor
    val pillColor = style.pillColor

    val finalPillColor = pillColor
    val finalTextColor = textColor

    Row(
                        modifier = modifier
                            .clip(PillShape)
                            .background(finalPillColor)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = finalTextColor,
            modifier = Modifier.size(12.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = finalTextColor,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}

@Composable
fun FullQualityLine(
    track: Track,
    modifier: Modifier = Modifier,
) {
    val quality = track.audioQuality()
    val format = track.format?.uppercase() ?: "UNKNOWN"
    val isFlac = format == "FLAC"
    val isAac = format == "AAC" || format == "M4A"
    val codecMark = quality != AudioQuality.HI_RES && (isFlac || isAac)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Source, then the codec mark, then the bitrate pill. YouTube Music's badge is the
        // service wordmark itself, so it does not need an "unknown codec" chip beside it.
        com.dubtonic.app.ui.components.SourcePill(track = track)
        if (!track.isYoutubeMusic) {
            when {
                isFlac && codecMark -> FlacBadge(modifier = Modifier, height = 20.dp)
                isAac && codecMark -> AacBadge(modifier = Modifier, height = 20.dp, dark = true)
                // One codec mark only: the old line repeated the format in text and again as
                // a bare bitrate pill, which read as three different claims about one stream.
                else -> CodecQualityBadge(track)
            }
        }
    }
}

private enum class BadgeType {
    HI_RES, LOSSLESS, FLAC, MP3, AAC, OPUS, LOSSY, UNKNOWN
}

internal fun sampleRateLabel(hz: Int): String = when {
    hz % 1000 == 0 -> "${hz / 1000} kHz"
    else -> "${(hz / 100.0).toInt() / 10.0} kHz"
}
