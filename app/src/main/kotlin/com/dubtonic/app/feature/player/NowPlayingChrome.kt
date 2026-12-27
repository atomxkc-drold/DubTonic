package com.dubtonic.app.feature.player
import android.net.Uri
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.media3.common.Player
import com.dubtonic.app.R
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.playback.audio.AudioLevelTap
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.components.SourcePill
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.icons.FfmpegGreen
import com.dubtonic.app.ui.icons.FfmpegMarkIcon
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.image.BackdropLook
import com.dubtonic.app.ui.theme.PillShape
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.exp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp


/**
 * Album art card: the cover fills the area it is given (cropped, never letterboxed) with
 * rounded corners. It stays fully opaque so the corners keep their curve, while a blurred,
 * darkened band hides the bottom of the artwork.
 * A favourited track draws a gold glow behind the cover. Only the glow animates.
 */
@Composable
internal fun AlbumArtCard(
    artworkUri: Uri?,
    fadeFraction: Float,
    favorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val dissolveStart = (1f - fadeFraction).coerceIn(0.1f, 0.9f)
    val context = androidx.compose.ui.platform.LocalContext.current
    // The blurred band cannot resolve more than ~256 px, so never decode the cover twice at
    // full screen size.
    val blurredRequest = remember(artworkUri) {
        artworkUri?.let {
            coil3.request.ImageRequest.Builder(context)
                .data(it)
                .size(256)
                .build()
        }
    }
    val dissolveBrush = remember(dissolveStart) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            dissolveStart to Color.Transparent,
            1f to Color.Black,
        )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (favorite) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(GoldGlow, shape)
                    .blur(18.dp)
                    .graphicsLayer { alpha = 0.55f },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .clickable(onClick = onClick),
        ) {
            if (artworkUri != null) {
                AsyncImage(
                    model = artworkUri,
                    contentDescription = "Album art. Tap to play or pause.",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Bottom band: the same cover, blurred, then darkened into the backdrop.
                AsyncImage(
                    model = blurredRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(22.dp)
                        .graphicsLayer()
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = dissolveBrush,
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "\u266a", color = Color.White.copy(alpha = 0.4f), fontSize = 44.sp)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            dissolveStart to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.85f),
                        )
                    ),
            )
        }
    }
}

internal val GoldGlow = Color(0xFFFFD75E)

/** Rounded pill behind a line of text, so the title stays readable over any artwork. */
@Composable
internal fun TextPill(
    text: String,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = Color.White,
    maxLines: Int = 1,
    modifier: Modifier = Modifier,
    background: Color = Color.White.copy(alpha = 0.10f),
) {
    val shape = PillShape
    // Light mode flips only the glass pills: white fill, black ink. Colour pills (LOCAL,
    // codec badges, accents) keep their own colours.
    val lightGlass = !LocalChrome.current.dark && background.alpha < 0.40f &&
        (color == Color.White || color.alpha >= 1f)
    val fill = if (lightGlass) Color.White.copy(alpha = 0.72f) else background
    val ink = if (lightGlass) Color.Black else color
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill.pillOpacity(LocalPillTransparency.current))
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            color = ink,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = (fontSize.value * 1.22f).sp,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Share of the artwork's bottom edge swallowed by the fade. Raising the backdrop blur also
 * raises this, which is what hides the seam where the art meets the blurred background.
 */
internal fun artBottomFade(blurRadiusDp: Int): Float =
    (0.30f + (blurRadiusDp.coerceIn(0, 60) / 60f) * 0.25f).coerceIn(0.30f, 0.55f)

/**
 * Mirrored, blurred cover behind the controls. There is no sharp full-width cover any more:
 * the artwork lives in its own card, so the backdrop only needs a soft top scrim to keep the
 * back arrow readable.
 */
@Composable
internal fun BoxScope.ArtworkBackdrop(uri: Uri?, blurRadiusDp: Int = 38) {
    if (uri == null) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val backdropRequest = remember(uri) {
        coil3.request.ImageRequest.Builder(context)
            .data(uri)
            .size(256)
            .build()
    }

    AsyncImage(
        model = backdropRequest,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleY = -1f
                scaleX = BackdropLook.SCALE_X
                alpha = BackdropLook.ART_ALPHA
            }
            .blur(blurRadiusDp.dp),
    )

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                *BackdropLook.SCRIM_STOPS
                    .map { (position, alpha) -> position to Color.Black.copy(alpha = alpha) }
                    .toTypedArray()
            )
        )
    )

    Box(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight(BackdropLook.TOP_SCRIM_FRACTION)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = BackdropLook.TOP_SCRIM_ALPHA),
                    1f to Color.Transparent,
                )
            ),
    )
}

/**
 * Blurred, mirrored cover used as the overflow menu's own background. A popup cannot see the
 * screen behind it, so the backdrop is drawn again inside it, compressed to menu height with a
 * flatter scrim so every label stays readable.
 */
@Composable
private fun MenuBackdrop(uri: Uri?, blurRadiusDp: Int, modifier: Modifier = Modifier) {
    Box(modifier) {
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleY = -1f
                        scaleX = BackdropLook.SCALE_X
                        alpha = BackdropLook.ART_ALPHA
                    }
                    .blur(blurRadiusDp.dp),
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    *BackdropLook.MENU_SCRIM_STOPS
                        .map { (position, alpha) -> position to Color.Black.copy(alpha = alpha) }
                        .toTypedArray()
                )
            )
        )
    }
}

@Composable
internal fun QualityLine(track: Track?, accent: Color) {
    if (track == null) return
    FullQualityLine(track = track)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FfmpegQuickAction(
    description: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val dark = LocalChrome.current.dark
    val fill = if (dark) FfmpegGreen else Color.White
    val mark = if (dark) Color.White else FfmpegGreen
    Box(
        Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(fill.pillOpacity(LocalPillTransparency.current))
            .combinedClickable(
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        FfmpegMarkIcon(
            tint = mark,
            contentDescription = description,
            modifier = Modifier.size(25.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QuickAction(
    icon: ImageVector,
    description: String,
    highlighted: Boolean = false,
    accent: Color = Color.White,
    enabled: Boolean = true,
    progress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.32f
    val lightCircle = !LocalChrome.current.dark
    val circleFill = when {
        !enabled -> if (lightCircle) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.04f)
        highlighted -> accent.copy(alpha = 0.24f)
        lightCircle -> Color.White.copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.07f)
    }
    val iconInk = when {
        !enabled -> if (lightCircle) Color.Black.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.32f)
        highlighted -> accent
        lightCircle -> Color.Black.copy(alpha = 0.82f)
        else -> Color.White.copy(alpha = 0.82f)
    }
    Box(
        Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(circleFill.pillOpacity(LocalPillTransparency.current))
            .combinedClickable(
                enabled = enabled,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = iconInk.copy(alpha = alpha),
            modifier = Modifier.size(24.dp),
        )
        if (progress != null) {
            Canvas(Modifier.matchParentSize()) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2f
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                )
            }
        }
    }
}

/**
 * The 3D thumbs-up mark used by the favourite control when that icon style is selected.
 * Flipping the favourite state plays a short spring pop and wobble; the un-favourited state
 * is dimmed and desaturated so the active one stands out.
 */
@Composable
internal fun ThumbUpMark(
    favorite: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    contentDescription: String? = null,
) {
    val scale = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(favorite, enabled) {
        if (!settled) {
            settled = true
            return@LaunchedEffect
        }
        if (!enabled) return@LaunchedEffect
        scale.snapTo(if (favorite) 0.78f else 0.9f)
        tilt.snapTo(if (favorite) -12f else 8f)
        launch {
            scale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            )
        }
        launch {
            tilt.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            )
        }
    }
    val alpha = when {
        !enabled -> 0.3f
        favorite -> 1f
        else -> 0.62f
    }
    Image(
        painter = painterResource(R.drawable.thumb_up_3d),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = if (favorite || !enabled) {
            null
        } else {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        },
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = tilt.value
                this.alpha = alpha
            },
    )
}

/** Quick-action circle variant of [ThumbUpMark], matching [QuickAction]. */
@Composable
internal fun ThumbUpQuickAction(
    favorite: Boolean,
    enabled: Boolean,
    accent: Color,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val lightCircle = !LocalChrome.current.dark
    val circleFill = when {
        !enabled -> if (lightCircle) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.04f)
        favorite -> accent.copy(alpha = 0.24f)
        lightCircle -> Color.White.copy(alpha = 0.78f)
        else -> Color.White.copy(alpha = 0.07f)
    }
    Box(
        Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(circleFill.pillOpacity(LocalPillTransparency.current))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        ThumbUpMark(
            favorite = favorite,
            enabled = enabled,
            size = 30.dp,
            contentDescription = contentDescription,
        )
    }
}

/**
 * Beat-reactive spectrum fed by [com.dubtonic.app.playback.audio.VisualizerProcessor].
 *
 * The bars are mirrored around the centre, bass in the middle and highs at the edges, over a
 * palette halo. Each bar rises fast and falls slowly, keeps a glowing peak cap, and leaves a
 * short reflection under the floor so the strip reads as a real analyser instead of a flat row
 * of pixels. When the user has the analyser switched off the strip says so and can be tapped
 * to turn it back on.
 */
@Composable
internal fun BeatVisualizer(
    levelFlow: StateFlow<FloatArray>,
    palette: AlbumColors,
    active: Boolean,
    enabled: Boolean,
    onEnable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bandCount = AudioLevelTap.BAR_COUNT
    val bars = remember { FloatArray(bandCount) }
    val peaks = remember { FloatArray(bandCount) }
    // Collected here, not in the screen: a level update only invalidates this glyph instead
    // of recomposing the whole Now Playing chrome eighteen times a second.
    val latestLevels = remember { AtomicReference(FloatArray(bandCount)) }
    LaunchedEffect(levelFlow) {
        levelFlow.collect { latestLevels.set(it) }
    }
    val currentActive by rememberUpdatedState(active)
    val currentEnabled by rememberUpdatedState(enabled)
    val tints = remember(palette) {
        List(bandCount) { band -> spectrumTint(palette, band, bandCount) }
    }
    val brushes = remember(palette) {
        tints.map { tint ->
            Brush.verticalGradient(
                colors = listOf(
                    lerp(tint, Color.White, 0.65f).copy(alpha = 0.55f),
                    tint,
                ),
            )
        }
    }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(currentEnabled, currentActive) {
        // Paused or analyser off: draw one calm pose and stop scheduling frames entirely.
        if (!currentEnabled || !currentActive) {
            for (band in 0 until bandCount) bars[band] = 0f
            tick++
            return@LaunchedEffect
        }
        var lastFrame = 0L
        var quietSeconds = 0f
        var sinceTick = 1f
        while (true) {
            val frame = withFrameNanos { it }
            val delta = if (lastFrame == 0L) {
                0f
            } else {
                ((frame - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.05f)
            }
            lastFrame = frame
            val seconds = frame / 1_000_000_000f
            val values = latestLevels.get()
            var loudest = 0f
            for (value in values) if (value > loudest) loudest = value

            if (currentActive && currentEnabled && loudest < 0.004f) {
                quietSeconds = (quietSeconds + delta).coerceAtMost(30f)
            } else {
                quietSeconds = 0f
            }
            // If a device negotiates a PCM format we cannot read, the bars still breathe
            // gently instead of freezing at zero. Real levels always win when they arrive.
            val ambient = quietSeconds > 1.6f
            val attack = 1f - exp(-delta * 26f)
            val release = 1f - exp(-delta * 5.5f)

            for (band in 0 until bandCount) {
                val goal = when {
                    !currentEnabled || !currentActive -> idleWave(seconds, band)
                    ambient -> ambientWave(seconds, band, bandCount)
                    else -> values.getOrElse(band) { 0f }
                }.coerceIn(0f, 1f)
                val rate = if (goal > bars[band]) attack else release
                bars[band] += (goal - bars[band]) * rate
                peaks[band] = max(peaks[band] - delta * 0.42f, bars[band])
            }
            // 30 Hz is smooth for a 39-bar glyph and halves the shader churn.
            sinceTick += delta
            if (sinceTick >= 1f / 30f) {
                sinceTick = 0f
                tick++
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .then(
                if (!enabled) {
                    Modifier.clickable(onClick = onEnable)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frame = tick
            val count = bandCount
            val drawnBars = count * 2 - 1
            val gap = size.width / (drawnBars * 4.2f)
            val barWidth = ((size.width - gap * (drawnBars - 1)) / drawnBars)
                .coerceAtLeast(1f)
            val baseline = size.height * 0.86f
            val maxBarHeight = (baseline - 4.dp.toPx()).coerceAtLeast(1f)
            val centre = (drawnBars - 1) / 2f

            var bass = 0f
            for (band in 0 until 6) bass += bars[band]
            bass /= 6f
            val haloRadius = size.width * (0.30f + 0.22f * bass)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.06f + 0.20f * bass),
                        Color.Transparent,
                    ),
                    center = Offset(size.width / 2f, baseline),
                    radius = haloRadius,
                ),
                radius = haloRadius,
                center = Offset(size.width / 2f, baseline),
            )

            for (index in 0 until drawnBars) {
                val band = abs(index - centre).toInt().coerceIn(0, count - 1)
                val value = bars[band]
                val barHeight = (maxBarHeight * (0.055f + 0.945f * value))
                    .coerceAtLeast(1.5.dp.toPx())
                val x = index * (barWidth + gap)
                val tint = tints[band]

                drawRoundRect(
                    brush = brushes[band],
                    topLeft = Offset(x, baseline - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )

                val reflection = (barHeight * 0.20f).coerceAtLeast(1f)
                drawRoundRect(
                    color = tint.copy(alpha = 0.14f),
                    topLeft = Offset(x, baseline),
                    size = Size(barWidth, reflection),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )

                if (peaks[band] > 0.07f) {
                    val peakY = baseline -
                        maxBarHeight * (0.055f + 0.945f * peaks[band]) -
                        2.dp.toPx()
                    drawRoundRect(
                        color = lerp(tint, Color.White, 0.72f),
                        topLeft = Offset(x, peakY),
                        size = Size(barWidth, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
            }

            drawLine(
                color = Color.White.copy(alpha = 0.10f),
                start = Offset(0f, baseline),
                end = Offset(size.width, baseline),
                strokeWidth = 1.dp.toPx(),
            )
        }

        if (!enabled) {
            Text(
                text = "SPECTRUM OFF \u00B7 TAP TO ENABLE",
                color = Color.White.copy(alpha = 0.52f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.4.sp,
            )
        }
    }
}

/** Calm breathing shape for paused or disabled playback. */
private fun idleWave(seconds: Float, band: Int): Float =
    0.045f + 0.028f * (0.5f + 0.5f * sin(seconds * 1.1f + band * 0.62f))

/** Low-key pseudo-spectrum used only if the PCM tap reports nothing while playing. */
private fun ambientWave(seconds: Float, band: Int, count: Int): Float {
    val weight = 1f - band / count.toFloat() * 0.55f
    val slow = 0.5f + 0.5f * sin(seconds * 1.9f + band * 0.78f)
    val fast = 0.5f + 0.5f * sin(seconds * 3.7f + band * 1.31f + 1.3f)
    return (0.05f + 0.30f * weight * (0.65f * slow + 0.35f * fast)).coerceIn(0f, 1f)
}

/**
 * One continuous palette sweep from bass to highs, with a little white at the top end so the
 * quietest hi-hat still catches the eye.
 */
internal fun spectrumTint(palette: AlbumColors, band: Int, count: Int): Color {
    val t = if (count <= 1) 0f else band / (count - 1f)
    var mixed = lerp(palette.primary, palette.secondary, t)
    if (t > 0.7f) mixed = lerp(mixed, Color.White, (t - 0.7f) * 0.9f)
    return if (mixed.luminance() < 0.24f) lerp(mixed, Color.White, 0.5f) else mixed
}

/** Small ringed glyph that sits beside the title and opens the technical read-out. */
@Composable
internal fun TechInfoButton(enabled: Boolean, onClick: () -> Unit) {
    val painter = painterResource(
        if (LocalChrome.current.dark) R.drawable.info_badge_dark else R.drawable.info_badge_light,
    )
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painter,
            contentDescription = "Technical details",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.3f },
        )
    }
}

/** Share glyph on Now Playing, only while a YouTube Music track is the source. */
@Composable
internal fun YoutubeShareButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.3f },
        contentAlignment = Alignment.Center,
    ) {
        ShareBadgeBlue(
            modifier = Modifier.size(22.dp),
            contentDescription = "Share on YouTube Music",
        )
    }
}

/**
 * The glossy blue share ball. Drawn rather than shipped as a bitmap so it stays crisp at any
 * density: lit-blue sphere, thin dark rim, a highlight across the top-left, and the three
 * white nodes with their connecting bars.
 */
@Composable
private fun ShareBadgeBlue(modifier: Modifier = Modifier, contentDescription: String) {
    Canvas(modifier.semantics { this.contentDescription = contentDescription }) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF7CC0FF), Color(0xFF2472F2), Color(0xFF0B36B8)),
                center = Offset(c.x - r * 0.30f, c.y - r * 0.38f),
                radius = r * 1.55f,
            ),
            radius = r * 0.97f,
            center = c,
        )
        drawCircle(
            color = Color(0xFF0A1F52),
            radius = r * 0.97f,
            center = c,
            style = Stroke(width = (r * 0.055f).coerceAtLeast(0.7f)),
        )
        drawArc(
            color = Color.White.copy(alpha = 0.50f),
            startAngle = 150f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = Offset(c.x - r * 0.80f, c.y - r * 0.80f),
            size = androidx.compose.ui.geometry.Size(r * 1.60f, r * 1.60f),
            style = Stroke(width = r * 0.12f, cap = StrokeCap.Round),
        )

        val left = Offset(c.x - r * 0.36f, c.y + r * 0.02f)
        val topRight = Offset(c.x + r * 0.30f, c.y - r * 0.40f)
        val bottomRight = Offset(c.x + r * 0.30f, c.y + r * 0.44f)
        val bar = r * 0.19f
        drawLine(Color.White, left, topRight, strokeWidth = bar, cap = StrokeCap.Round)
        drawLine(Color.White, left, bottomRight, strokeWidth = bar, cap = StrokeCap.Round)

        val node = r * 0.245f
        listOf(left, topRight, bottomRight).forEach { n ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE4EEFF)),
                    center = Offset(n.x - node * 0.30f, n.y - node * 0.35f),
                    radius = node * 1.5f,
                ),
                radius = node,
                center = n,
            )
        }
    }
}

/** Overflow menu on Now Playing. Every row acts immediately; nothing opens Settings. */
@Composable
internal fun NowPlayingMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    artworkUri: Uri?,
    backdropBlurRadiusDp: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    compatibility: Boolean,
    cellularCodec: AudioCodec,
    artSize: Int,
    visualizerEnabled: Boolean,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onCompatibility: () -> Unit,
    onCellularCodec: (AudioCodec) -> Unit,
    onArtSize: (Int) -> Unit,
    onVisualizer: () -> Unit,
    onSaveBackdrop: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onLyrics: () -> Unit,
    onEditLayout: () -> Unit,
    canEditMetadata: Boolean,
    onEditMetadata: () -> Unit,
    transportStyle: String = "ARC",
    onTransportStyle: () -> Unit = {},
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 18.dp,
    ) {
        Box(Modifier.clip(RoundedCornerShape(28.dp))) {
            MenuBackdrop(
                uri = artworkUri,
                blurRadiusDp = backdropBlurRadiusDp,
                modifier = Modifier.matchParentSize(),
            )
            Column {
                MenuRow(
                    label = "Up Next",
                    onClick = {
                        onDismiss()
                        onOpenQueue()
                    },
                )
                MenuRow(
                    label = "Lyrics",
                    onClick = {
                        onDismiss()
                        onLyrics()
                    },
                )
                MenuRow(
                    label = "Transport · " + if (transportStyle == "ARC") "Arc ring" else "Classic row",
                    onClick = onTransportStyle,
                )
                MenuRow(
                    label = "Edit layout",
                    onClick = {
                        onDismiss()
                        onEditLayout()
                    },
                )
                if (canEditMetadata) {
                    MenuRow(
                        label = "Edit metadata…",
                        onClick = {
                            onDismiss()
                            onEditMetadata()
                        },
                    )
                }
                MenuRow(
                    label = if (shuffleEnabled) "Shuffle · On" else "Shuffle · Off",
                    onClick = onShuffle,
                )
                MenuRow(
                    label = "Repeat · " + when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> "One"
                        Player.REPEAT_MODE_ALL -> "All"
                        else -> "Off"
                    },
                    onClick = onRepeat,
                )
                MenuRow(
                    label = if (visualizerEnabled) "Visualizer · On" else "Visualizer · Off",
                    onClick = onVisualizer,
                )
                MenuRow(
                    label = "Audio compatibility · ${if (compatibility) "On" else "Off"}",
                    onClick = onCompatibility,
                )
                MenuRow(
                    label = "Cellular codec · " + cellularCodecLabel(cellularCodec),
                    onClick = {
                        val all = AudioCodec.entries
                        onCellularCodec(all[(cellularCodec.ordinal + 1) % all.size])
                    },
                )
                MenuRow(
                    label = "Album artwork size · " + when (artSize) {
                        0 -> "Small"
                        2 -> "Large"
                        else -> "Medium"
                    },
                    onClick = { onArtSize((artSize + 1) % 3) },
                )
                MenuRow(
                    label = stringResource(R.string.save_backdrop_to_gallery),
                    onClick = onSaveBackdrop,
                )
                MenuRow(
                    label = "Player settings",
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                )
            }
        }
    }
}

@Composable
internal fun MenuRow(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 14.sp,
            )
        },
        onClick = onClick,
    )
}

internal fun cellularCodecLabel(codec: AudioCodec): String = when (codec) {
    AudioCodec.ORIGINAL -> "Original"
    AudioCodec.MP3 -> "MP3"
    AudioCodec.AAC -> "AAC"
    AudioCodec.OPUS -> "Opus"
    AudioCodec.FLAC -> "FLAC"
    AudioCodec.WAV -> "WAV"
}


/** `LOCAL` badge followed by the file's own stream facts, e.g. FLAC · 48 kHz · 16 bit. */
@Composable
internal fun LocalQualityLine(local: LocalTrack) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SourcePill(source = com.dubtonic.app.core.model.PlaybackSource.LOCAL)
        Text(
            text = localQualityText(local),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

internal fun localQualityText(local: LocalTrack): String = buildList {
    add(local.codec)
    local.sampleRateHz?.let { add(sampleRateLabel(it)) }
    local.bitsPerSample?.let { add("$it bit") }
}.joinToString(" · ")

@Composable
internal fun LocalTechDialog(local: LocalTrack, onDismiss: () -> Unit) {
    val rows = buildList {
        add("Format" to local.codec)
        local.bitrateKbps?.let { add("Bitrate" to "$it kbps") }
        local.sampleRateHz?.let { add("Sample rate" to sampleRateLabel(it)) }
        local.bitsPerSample?.let { add("Bit depth" to "$it bit") }
        add("Source" to "On this device")
        add("Size" to "${local.sizeBytes / (1024 * 1024)} MB")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MenuBackground,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.8f),
        title = {
            Column {
                Text(local.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = listOf(local.artist, local.album).filter { it.isNotBlank() }
                        .joinToString(" · ").ifBlank { "On this device" },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        },
        text = {
            Column {
                rows.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                        Text(
                            value,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White.copy(alpha = 0.85f))
            }
        },
    )
}

/** Technical read-out for the current track. */
@Composable
internal fun TrackTechDialog(track: Track?, onDismiss: () -> Unit) {
    if (track == null) return
    val format = track.format?.uppercase()
    val rows = buildList {
        add("Format" to (format ?: "Unknown"))
        track.bitrateKbps?.takeIf { it > 0 }?.let { add("Bitrate" to "$it kbps") }
        track.sampleRateHz?.takeIf { it > 0 }?.let { add("Sample rate" to sampleRateLabel(it)) }
        if (track.bitsPerSample != null) add("Bit depth" to "${track.bitsPerSample} bit")
        track.channels?.takeIf { it > 0 }?.let { add("Channels" to "$it") }
        add("Quality" to when (track.audioQuality()) {
            AudioQuality.HI_RES -> "Hi-Res"
            AudioQuality.LOSSLESS -> "Lossless"
            AudioQuality.LOSSY -> "Lossy"
            AudioQuality.UNKNOWN -> "Unknown"
        })
        add("Source" to if (track.isDownloaded) "Offline copy" else "Server stream")
        track.sizeBytes?.takeIf { it > 0 }?.let {
            add("Size" to "${it / (1024 * 1024)} MB")
        }
        track.replayGainTrackDb?.let { add("ReplayGain" to "${"%.1f".format(it)} dB") }
        add("Duration" to clock(track.durationMs))
        track.trackNumber?.let { add("Track" to it.toString()) }
        track.discNumber?.let { add("Disc" to it.toString()) }
        track.year?.let { add("Year" to it.toString()) }
        (track.genres ?: track.genre)?.takeIf { it.isNotBlank() }?.let { add("Genres" to it) }
        track.releaseDate?.let { add("Released" to it) }
        track.bpm?.takeIf { it > 0f }?.let { add("BPM" to "%.0f".format(it)) }
        track.moods?.takeIf { it.isNotBlank() }?.let { add("Moods" to it) }
        track.explicitStatus?.takeIf { it.isNotBlank() }?.let { add("Explicit" to it) }
        track.isrc?.takeIf { it.isNotBlank() }?.let { add("ISRC" to it) }
        track.musicBrainzId?.takeIf { it.isNotBlank() }?.let { add("MusicBrainz" to it) }
        track.displayArtist?.takeIf { it.isNotBlank() && it != track.artist }
            ?.let { add("Display artist" to it) }
        track.discSubtitle?.takeIf { it.isNotBlank() }?.let { add("Disc title" to it) }
        if (track.rating > 0f) add("Your rating" to "${track.rating} / 5")
        if (track.serverPlayCount > 0) add("Server plays" to track.serverPlayCount.toString())
        if (track.addedAtMs > 0) {
            add(
                "Added" to java.time.Instant.ofEpochMilli(track.addedAtMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString(),
            )
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MenuBackground,
        titleContentColor = Color.White,
        textContentColor = Color.White.copy(alpha = 0.8f),
        title = {
            Column {
                Text(track.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = listOf(track.artist, track.album).filter { it.isNotBlank() }
                        .joinToString(" · "),
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        },
        text = {
            Column {
                rows.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.55f),
                        )
                        Text(
                            value,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White.copy(alpha = 0.85f))
            }
        },
    )
}

internal val MenuBackground = Color(0xFF16171B)

internal fun subtitle(artist: String, album: String): String = when {
    artist.isBlank() && album.isBlank() -> " "
    album.isBlank() -> artist
    artist.isBlank() -> album
    else -> "$artist · $album"
}

internal fun clock(ms: Long): String {
    val totalSeconds = (ms / 1000L).toInt().coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = (totalSeconds % 60).toString().padStart(2, '0')
    return "$minutes:$seconds"
}
