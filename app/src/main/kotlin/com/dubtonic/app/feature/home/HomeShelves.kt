package com.dubtonic.app.feature.home

import com.dubtonic.app.ui.chrome.frostedSurface
import com.dubtonic.app.ui.chrome.CharcoalGlass
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalTitleTransparency
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.PixelGlass
import com.dubtonic.app.ui.chrome.CharcoalGlassDeep
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.chrome.matteShadow
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import com.dubtonic.app.R
import com.dubtonic.app.ui.components.SourceWaveRing
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.clampTint
import com.dubtonic.app.ui.theme.pillInkOn
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.feature.detail.CoverPlayButton
import com.dubtonic.app.feature.player.PlaybackUiState
import com.dubtonic.app.feature.player.effectiveSource
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.components.SourcePill
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ServerBadge
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.icons.YtMusicMark
import com.dubtonic.app.ui.theme.SpringSpecs
import com.dubtonic.app.ui.motion.rememberPausableTurn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Loose fan of covers with a springy float. Each card drifts on its own phase so the
 * hero keeps breathing without any pointer input.
 */
/** One cover on the Home fan: a library album or a single on-device file. */
data class FanCard(
    val art: Uri?,
    val source: com.dubtonic.app.core.model.PlaybackSource,
    val onClick: () -> Unit,
)

@Composable
fun AlbumFan(
    cards: List<FanCard>,
    ink: Color,
    accent: Color,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    if (cards.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        listOf(ink.copy(alpha = 0.10f), accent.copy(alpha = 0.10f)),
                    )
                )
                ,
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "♪",
                    color = ink.copy(alpha = 0.35f),
                    style = MaterialTheme.typography.displayMedium,
                )
                Text(
                    "Library is empty",
                    color = ink.copy(alpha = 0.5f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }
        return
    }

    val count = cards.size
    var index by remember { mutableIntStateOf(0) }
    val current = index % count
    val scope = rememberCoroutineScope()
    val glow = remember { Animatable(0f) }
    var dragPx by remember { mutableFloatStateOf(0f) }
    var deckWidth by remember { mutableFloatStateOf(1f) }

    fun flip(dir: Int) {
        if (count <= 1) return
        scope.launch {
            glow.snapTo(0f)
            glow.animateTo(1f, tween(150, easing = FastOutSlowInEasing))
            glow.animateTo(0f, tween(430, easing = FastOutSlowInEasing))
        }
        index = ((current + dir) % count + count) % count
        dragPx = 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
            .onSizeChanged { deckWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(count) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragPx < -70f -> flip(1)
                            dragPx > 70f -> flip(-1)
                            else -> dragPx = 0f
                        }
                    },
                    onDragCancel = { dragPx = 0f },
                    onHorizontalDrag = { _, amount -> dragPx += amount },
                )
            },
    ) {
        // Flare behind the deck, brightest halfway through a swipe.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = glow.value }
                .background(
                    Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = 0.60f),
                            accent.copy(alpha = 0.18f),
                            Color.Transparent,
                        )
                    )
                ),
        )

        val cardWidth = (maxWidth * 0.42f).coerceAtMost(146.dp)
        val radiusX = deckWidth * 0.30f
        val dragTurn = (dragPx / deckWidth) * 2.6f
        val visible = minOf(VISIBLE_CARDS, count)
        val angleStep = (2.0 * Math.PI / visible).toFloat()

        // Continuous orbit. Every card rides the same circle, so the deck keeps moving
        // even when nobody is touching it, and a drag turns the ring with your finger.
        // Pauses while the page scrolls so the orbit never competes with scroll frames.
        val turn = rememberPausableTurn(periodMillis = FAN_ORBIT_MS, enabled = animate)
        val phase = remember(turn) {
            derivedStateOf { (turn.value * 2.0 * Math.PI).toFloat() }
        }
        // Only the draw order needs the phase during composition. Quantising it keeps the
        // deck from recomposing 60×/s; the actual orbit runs inside graphicsLayer.
        val phaseStep by remember(phase) { derivedStateOf { (phase.value * 8f).toInt() } }
        val coarsePhase = phaseStep / 8f

        repeat(visible) { slot ->
            val card = cards[(current + slot) % count]
            val coarseAngle = coarsePhase + slot * angleStep + dragTurn
            val coarseDepth = (cos(coarseAngle) + 1f) / 2f
            val shape = RoundedCornerShape(16.dp)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(cardWidth)
                    .zIndex(coarseDepth)
                    .graphicsLayer {
                        val angle = phase.value + slot * angleStep + dragTurn
                        val depth = (cos(angle) + 1f) / 2f
                        val cardScale = 0.70f + 0.30f * depth
                        translationX = sin(angle) * radiusX
                        translationY = cos(angle) * 22.dp.toPx()
                        rotationZ = sin(angle) * 10f
                        rotationY = sin(angle) * 26f
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = 0.40f + 0.60f * depth
                        cameraDistance = 14f * density
                    }
                    .matteShadow(shape, 18.dp)
                    .clip(shape)
                    .background(ink.copy(alpha = 0.16f))
                    
                    .clickable(onClick = card.onClick),
            ) {
                AsyncImage(
                    model = card.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().aspectRatio(1f),
                )
                when (card.source) {
                    com.dubtonic.app.core.model.PlaybackSource.LOCAL -> LocalFanBadge(
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    )
                    com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC -> YtFanBadge(
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    )
                    else -> ServerBadge(
                        size = 24.dp,
                        scrim = Color.Black.copy(alpha = 0.42f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    )
                }
            }
        }
    }
}

/**
 * Two actions that live directly under the cover fan: a shuffle pill soaked in the current
 * album colour, and the SoundPulse door. Both keep the same 44dp pill and mono label as the
 * rest of the app.
 */
@Composable
fun HomeQuickActions(
    albumTint: Color,
    base: Color,
    ink: Color,
    accent: Color,
    enabled: Boolean,
    onShuffleAll: () -> Unit,
    onOpenSoundPulse: () -> Unit,
    onOpenPlaylistMaker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = base.luminance() < 0.5f
    val shuffleFill = if (dark) {
        CharcoalGlass.copy(alpha = if (enabled) 0.92f else 0.70f)
    } else {
        PixelGlass.copy(alpha = if (enabled) 0.96f else 0.72f)
    }
    val chromeInk = LocalChrome.current.ink
    val shuffleInk = chromeInk.copy(alpha = chromeInk.alpha * 0.95f)
    val pulseFill = if (dark) CharcoalGlass.copy(alpha = 0.86f) else PixelGlass.copy(alpha = 0.96f)
    val pulseInk = chromeInk.copy(alpha = chromeInk.alpha * 0.92f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        QuickActionPill(
            label = stringResource(R.string.soundpulse_shuffle_all),
            iconRes = R.drawable.home_shuffle_3d,
            fill = shuffleFill,
            textColor = shuffleInk,
            enabled = enabled,
            onClick = onShuffleAll,
        )
        QuickActionPill(
            label = stringResource(R.string.soundpulse_open),
            iconRes = R.drawable.home_soundpulse_3d,
            fill = pulseFill,
            textColor = pulseInk,
            enabled = true,
            onClick = onOpenSoundPulse,
        )
        QuickActionPill(
            label = stringResource(R.string.playlist_maker_open),
            iconRes = R.drawable.home_playlistmaker_3d,
            fill = pulseFill,
            textColor = pulseInk,
            enabled = true,
            onClick = onOpenPlaylistMaker,
        )
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    iconRes: Int? = null,
    fill: Color,
    iconTint: Color = Color.Unspecified,
    textColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .clip(PillShape)
            .pillBlur()
            .background(
                fill.copy(alpha = backgroundAlpha(fill.alpha))
                    .pillOpacity(LocalPillTransparency.current),
            )
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer { alpha = if (enabled) 1f else 0.5f },
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint.copy(alpha = if (enabled) 1f else 0.5f),
                    modifier = Modifier.size(17.dp),
                )
            }
            Text(
                text = label,
                color = textColor.copy(
                    alpha = textColor.alpha *
                        (if (enabled) 1f else 0.5f) *
                        (1f - LocalTitleTransparency.current.coerceIn(0f, 0.9f)),
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

/** Phone glyph only: the word LOCAL was unreadable on bright covers. */
@Composable
internal fun LocalFanBadge(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.46f)) {
            val w = this.size.width
            val h = this.size.height
            drawRoundRect(
                color = Color(0xFF7C8CFF),
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
            )
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(w * 0.16f, h * 0.14f),
                size = Size(w * 0.68f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            )
            drawRoundRect(
                color = Color(0xFF7C8CFF),
                topLeft = Offset(w * 0.42f, h * 0.82f),
                size = Size(w * 0.16f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
        }
    }
}

/** YouTube Music mark on the same round scrim, for YT albums in the fan. */
@Composable
internal fun YtFanBadge(modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.56f)),
        contentAlignment = Alignment.Center,
    ) {
        YtMusicMark(size = size * 0.58f)
    }
}

private const val VISIBLE_CARDS = 7
private const val FAN_ORBIT_MS = 18_000L
private const val FLOW_LOOP_MS = 9_500L

/**
 * "Sonic Flow": one tap starts a queue ordered by feel. The wave draws the actual route
 * so the feature is visible before you press it.
 */
@Composable
fun SonicFlowCard(
    route: List<Track>,
    trackCount: Int,
    totalDurationMs: Long,
    accent: Color,
    glow: Color,
    ink: Color,
    muted: Color,
    animate: Boolean,
    artworkFor: (Track) -> Uri? = { null },
    playingTint: Color = glow,
    isPlaying: Boolean = false,
    onTogglePlay: () -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "flowPress",
    )

    // The card breathes into the colour of whatever is playing, so the flow reads as part of
    // the now-playing surface instead of a static banner.
    val liveTint by animateColorAsState(
        targetValue = playingTint,
        animationSpec = tween(durationMillis = 900),
        label = "flowTint",
    )

    val flowProgress: State<Float> = if (animate) {
        rememberPausableTurn(periodMillis = FLOW_LOOP_MS)
    } else {
        remember { mutableFloatStateOf(0.72f) }
    }

    val points = remember(route) { flowPoints(route) }
    var waveSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .matteShadow(shape, 24.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        ink.copy(alpha = 0.13f),
                        liveTint.copy(alpha = 0.28f),
                        ink.copy(alpha = 0.08f),
                    )
                )
            )
            
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(20.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SONIC FLOW",
                    color = ink,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(accent.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "AUTO-ORDERED",
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "One continuous ride",
                color = ink,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Each track lands next to something that sounds close. " +
                    "Starts where you are, then drifts through the library.",
                color = muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .onSizeChanged { waveSize = it },
            ) {
                FlowWave(
                    route = route,
                    accent = accent,
                    glow = liveTint,
                    modifier = Modifier.fillMaxSize(),
                )

                // A conveyor of framed covers: each one leaves the right edge as the next
                // enters from the left, so the ride never visibly restarts.
                if (waveSize != androidx.compose.ui.unit.IntSize.Zero) {
                    FlowCovers(
                        route = route,
                        points = points,
                        progress = flowProgress,
                        size = waveSize,
                        ink = ink,
                        glow = liveTint,
                        artworkFor = artworkFor,
                        onTap = onTogglePlay,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = LocalChrome.current.accentInk,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Start the ride",
                        color = ink,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$trackCount tracks · ${formatListenTime(totalDurationMs)}",
                        color = muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun FlowWave(
    route: List<Track>,
    accent: Color,
    glow: Color,
    modifier: Modifier = Modifier,
) {
    val points = remember(route) { flowPoints(route) }

    Canvas(modifier = modifier) {
        if (points.size < 2) {
            drawLine(
                color = accent.copy(alpha = 0.4f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            return@Canvas
        }

        val absolute = points.map { Offset(it.x * size.width, it.y * size.height) }
        val line = Path().apply {
            moveTo(absolute.first().x, absolute.first().y)
            for (index in 1 until absolute.size) {
                val previous = absolute[index - 1]
                val current = absolute[index]
                val midX = (previous.x + current.x) / 2f
                cubicTo(midX, previous.y, midX, current.y, current.x, current.y)
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(absolute.last().x, size.height)
            lineTo(absolute.first().x, size.height)
            close()
        }

        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                listOf(accent.copy(alpha = 0.20f), Color.Transparent),
                startY = 0f,
                endY = size.height,
            ),
        )
        drawPath(
            path = line,
            brush = Brush.linearGradient(
                colors = listOf(accent, glow),
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
            ),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Album covers riding the flow line as a seamless rightward conveyor.
 *
 * Each cover's x is wrapped modulo one period (card width plus one gap), so a cover that
 * has just left the right edge reappears at the left in the same frame. The period equals
 * the time it takes to travel the card plus its gap, which is why the restart of the
 * infinite animation never shows.
 */
@Composable
private fun FlowCovers(
    route: List<Track>,
    points: List<Offset>,
    progress: androidx.compose.runtime.State<Float>,
    size: androidx.compose.ui.unit.IntSize,
    ink: Color,
    glow: Color,
    artworkFor: (Track) -> Uri?,
    onTap: () -> Unit,
) {
    if (route.isEmpty() || points.isEmpty() || size.width <= 0) return

    val density = androidx.compose.ui.platform.LocalDensity.current
    val cover = 46.dp
    val coverPx = with(density) { cover.toPx() }
    val width = size.width.toFloat()
    val height = size.height.toFloat()
    val shuffled = remember(route) { route.shuffled() }

    // Roughly 3.6 covers across the card, with one extra slot to cover the wrap.
    val spacing = width / 3.6f
    val period = width + spacing
    val count = ceil(period / spacing).toInt().coerceIn(2, 8)
    val yOffset = (height - coverPx).coerceAtLeast(0f)

    repeat(count) { slot ->
        val track = shuffled[slot % shuffled.size]
        Box(
            modifier = Modifier
                // The conveyor runs in the draw phase: the card never recomposes while the
                // loop plays, only its layer transform changes.
                .graphicsLayer {
                    val phase = progress.value * period
                    val raw = (slot * spacing + phase) % period
                    val left = raw - coverPx / 2f
                    val yNorm = markerOnPath(points, (raw / width).coerceIn(0f, 1f)).y
                    translationX = left
                    translationY = (yNorm * height - coverPx / 2f).coerceIn(0f, yOffset)
                    alpha = if (left > width) 0f else 1f
                }
                .size(cover)
                .matteShadow(CircleShape, 6.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.35f))

                .clickable(onClick = onTap),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = artworkFor(track),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
    }
}

/**
 * Normalised route points (0..1 on both axes). Shared by the canvas and the marker pill so
 * the pill always sits exactly on the drawn line.
 */
private fun flowPoints(route: List<Track>): List<Offset> {
    if (route.isEmpty()) return emptyList()
    val sonic = route.map { sonicPoint(it) }
    val decades = sonic.map { it.decade }
    val minutes = sonic.map { it.minutes }
    val minDecade = decades.minOrNull() ?: 0f
    val maxDecade = decades.maxOrNull() ?: 0f
    val minMinutes = minutes.minOrNull() ?: 0f
    val maxMinutes = minutes.maxOrNull() ?: 0f
    return sonic.mapIndexed { index, point ->
        val x = if (sonic.size == 1) 0.5f else index.toFloat() / (sonic.size - 1)
        val decadeSpan = (maxDecade - minDecade).coerceAtLeast(0.001f)
        val minuteSpan = (maxMinutes - minMinutes).coerceAtLeast(0.001f)
        val y = 1f - ((point.minutes - minMinutes) / minuteSpan) * 0.7f -
            ((point.decade - minDecade) / decadeSpan) * 0.3f
        Offset(x, y)
    }
}

/** Index of the segment the animating dot is crossing. */
private fun markerIndex(points: List<Offset>, progress: Float): Int {
    if (points.size < 2) return 0
    val step = 1f / (points.size - 1)
    return (progress.coerceIn(0f, 1f) / step).toInt().coerceIn(0, points.size - 2)
}

/** Interpolated dot position, in the same normalised space as [flowPoints]. */
private fun markerOnPath(points: List<Offset>, progress: Float): Offset {
    if (points.isEmpty()) return Offset.Zero
    if (points.size == 1) return points.first()
    val index = markerIndex(points, progress)
    val step = 1f / (points.size - 1)
    val local = ((progress.coerceIn(0f, 1f) - index * step) / step).coerceIn(0f, 1f)
    val from = points[index]
    val to = points[index + 1]
    return Offset(
        x = from.x + (to.x - from.x) * local,
        y = from.y + (to.y - from.y) * local,
    )
}

/**
 * Floating glass pill that rides the flow line with the animating dot. It shows the track at
 * that point of the arc and toggles playback on tap.
 */

/** Horizontally scrolling generated mixes. Tapping a card opens it; the cover button plays it. */
@Composable
fun VibeStackRail(
    stacks: List<VibeStack>,
    artworkFor: (String?) -> Uri?,
    accentFor: (Int) -> Color,
    ink: Color,
    muted: Color,
    motion: SpringSpecs,
    onOpen: (VibeStack, Int) -> Unit,
    onPlay: (VibeStack) -> Unit,
    modifier: Modifier = Modifier,
) {
    val railState = rememberLazyListState()
    // LazyRow restores its last scroll position across visits; the radio shelf used to open
    // at its right edge. Glide back to the first mix when the section appears instead.
    LaunchedEffect(stacks.size, stacks.firstOrNull()?.id) {
        if (railState.firstVisibleItemIndex != 0 ||
            railState.firstVisibleItemScrollOffset != 0
        ) {
            railState.animateScrollToItem(0)
        }
    }
    LazyRow(
        state = railState,
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(stacks, key = { _, stack -> stack.id }) { index, stack ->
            VibeStackCard(
                stack = stack,
                index = index,
                artworkFor = artworkFor,
                accent = accentFor(stack.accentIndex),
                ink = ink,
                muted = muted,
                motion = motion,
                modifier = Modifier.animateItem(),
                onOpen = { onOpen(stack, index) },
                onPlay = { onPlay(stack) },
            )
        }
    }
}

@Composable
private fun VibeStackCard(
    stack: VibeStack,
    index: Int,
    artworkFor: (String?) -> Uri?,
    accent: Color,
    ink: Color,
    muted: Color,
    motion: SpringSpecs,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = motion.snappy(),
        label = "stackPress",
    )
    val shape = RoundedCornerShape(26.dp)
    val covers = stack.coverArtIds

    Box(
        modifier = modifier
            .width(178.dp)
            .height(218.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    if (ink.luminance() > 0.5f) {
                        listOf(
                            lerp(CharcoalGlass, accent, 0.12f).copy(alpha = backgroundAlpha(0.96f)),
                            CharcoalGlassDeep.copy(alpha = backgroundAlpha(0.96f)),
                        )
                    } else {
                        listOf(
                            PixelGlass.copy(alpha = backgroundAlpha(0.96f)),
                            Color(0xFFF2F3F5).copy(alpha = backgroundAlpha(0.96f)),
                        )
                    },
                )
            )
            
            .clickable(interactionSource = interaction, indication = null, onClick = onOpen),
    ) {
        if (covers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.45f), Color.Transparent),
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "MIX",
                    color = ink.copy(alpha = 0.55f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        } else {
            covers.take(3).forEachIndexed { coverIndex, coverId ->
                val count = covers.take(3).size
                val spread = 18f * (coverIndex - (count - 1) / 2f)
                AsyncImage(
                    model = artworkFor(coverId),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = spread.dp, y = (20 + coverIndex * 6).dp)
                        .size(126.dp)
                        .rotate(-9f + coverIndex * 9f)
                        .clip(RoundedCornerShape(16.dp))
                        ,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.30f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.82f),
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, top = 16.dp, end = 64.dp, bottom = 16.dp),
        ) {
            Text(
                text = "MIX ${index + 1}",
                color = accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stack.title,
                color = Color(0xFFF5F3EC),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stack.subtitle,
                color = Color(0xFFC9CFC8),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        CoverPlayButton(
            artwork = artworkFor(covers.firstOrNull()),
            description = "Play ${stack.title}",
            size = 42.dp,
            onClick = onPlay,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
        )
    }
}

/** Slim "continue listening" band with live level bars. */
@Composable
fun NowPlayingStrip(
    playback: PlaybackUiState,
    positionMs: StateFlow<Long>,
    accent: Color,
    ink: Color,
    muted: Color,
    animate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!playback.hasQueue) return
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .frostedSurface(
                shape = shape,
                tint = if (ink.luminance() > 0.5f) {
                    CharcoalGlass.copy(alpha = 0.86f)
                } else {
                    PixelGlass.copy(alpha = 0.94f)
                },
                dark = ink.luminance() > 0.5f,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(ink.copy(alpha = 0.10f)),
            ) {
                AsyncImage(
                    model = playback.artworkUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!playback.isLocalSource) {
                    ServerBadge(
                        size = 18.dp,
                        scrim = Color.Black.copy(alpha = 0.42f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(2.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "CONTINUE",
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                    if (playback.isLocalSource) {
                        SourcePill(
                            source = com.dubtonic.app.core.model.PlaybackSource.LOCAL,
                            compact = true,
                        )
                    }
                }
                Text(
                    text = playback.title.ifBlank { "Nothing playing" },
                    color = ink,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = playback.artist,
                    color = muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SourceWaveRing(
                playing = playback.isPlaying,
                source = playback.effectiveSource,
                animate = animate,
                modifier = Modifier.size(54.dp),
                fallbackColor = accent,
            )
        }
        StripProgress(
            positionMs = positionMs,
            durationMs = playback.durationMs,
            accent = accent,
            track = ink.copy(alpha = 0.12f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(top = 2.dp),
        )
    }
}

/**
 * The strip's progress line. It subscribes to the position flow on its own, so the 500 ms
 * playback tick moves this two-pixel bar without recomposing the strip or the home screen.
 */
@Composable
private fun StripProgress(
    positionMs: StateFlow<Long>,
    durationMs: Long,
    accent: Color,
    track: Color,
    modifier: Modifier = Modifier,
) {
    val position by positionMs.collectAsStateWithLifecycle()
    val fraction = if (durationMs > 0) {
        (position.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        label = "stripProgress",
    )
    Box(
        modifier = modifier
            .height(2.dp)
            .background(track, RoundedCornerShape(2.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(2.dp)
                .background(accent, RoundedCornerShape(2.dp)),
        )
    }
}
