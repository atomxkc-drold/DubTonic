package com.androidharness.musicplayer.feature.home

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.sp
import com.androidharness.musicplayer.ui.theme.PillShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.feature.player.PlaybackUiState
import com.androidharness.musicplayer.ui.chrome.SubsonicBadge
import com.androidharness.musicplayer.ui.icons.PlayerIcons
import com.androidharness.musicplayer.ui.theme.SpringSpecs
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Loose fan of covers with a springy float. Each card drifts on its own phase so the
 * hero keeps breathing without any pointer input.
 */
/** One cover on the Home fan: a library album or a single on-device file. */
data class FanCard(
    val art: Uri?,
    val local: Boolean,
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
                .border(1.dp, ink.copy(alpha = 0.10f), RoundedCornerShape(26.dp)),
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
        val phase = if (animate) {
            rememberInfiniteTransition(label = "fanOrbit").animateFloat(
                initialValue = 0f,
                targetValue = (2.0 * Math.PI).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 18_000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "fanPhase",
            ).value
        } else {
            0f
        }

        repeat(visible) { slot ->
            val card = cards[(current + slot) % count]
            val angle = phase + slot * angleStep + dragTurn
            val depth = (cos(angle) + 1f) / 2f
            val scale = 0.70f + 0.30f * depth
            val shape = RoundedCornerShape(16.dp)

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(cardWidth)
                    .zIndex(depth)
                    .graphicsLayer {
                        translationX = sin(angle) * radiusX
                        translationY = cos(angle) * 22.dp.toPx()
                        rotationZ = sin(angle) * 10f
                        rotationY = sin(angle) * 26f
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.40f + 0.60f * depth
                        cameraDistance = 14f * density
                    }
                    .shadow(18.dp, shape)
                    .clip(shape)
                    .background(ink.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                    .clickable(onClick = card.onClick),
            ) {
                AsyncImage(
                    model = card.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().aspectRatio(1f),
                )
                if (card.local) {
                    LocalFanBadge(
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    )
                } else {
                    SubsonicBadge(
                        size = 24.dp,
                        scrim = Color.Black.copy(alpha = 0.42f),
                        modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
                    )
                }
            }
        }
    }
}

/** Phone glyph plus LOCAL, drawn to match the supplied badge artwork. */
@Composable
private fun LocalFanBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(PillShape)
            .background(Color.Black.copy(alpha = 0.58f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), PillShape)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(Modifier.size(9.dp)) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = Color.White,
                cornerRadius = CornerRadius(w * 0.20f, w * 0.20f),
            )
            drawRoundRect(
                color = Color.Black,
                topLeft = Offset(w * 0.16f, h * 0.14f),
                size = Size(w * 0.68f, h * 0.62f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.42f, h * 0.82f),
                size = Size(w * 0.16f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
        }
        Text(
            text = "LOCAL",
            color = Color.White,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
    }
}

private const val VISIBLE_CARDS = 7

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

    val flowProgress: Float = if (animate) {
        rememberInfiniteTransition(label = "flow").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9_500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flowProgress",
        ).value
    } else {
        0.72f
    }

    val points = remember(route) { flowPoints(route) }
    val marker = markerOnPath(points, flowProgress)
    var waveSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val markerTrack = route.getOrNull(markerIndex(points, flowProgress))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = press
                scaleY = press
            }
            .shadow(24.dp, shape)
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
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.05f)),
                ),
                shape,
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
                    progress = flowProgress,
                    modifier = Modifier.fillMaxSize(),
                )

                // Mini player riding the animating dot: name, cover and a play/pause tap.
                if (markerTrack != null && waveSize != androidx.compose.ui.unit.IntSize.Zero) {
                    val pillWidthPx = with(density) { 152.dp.toPx() }
                    val pillHeightPx = with(density) { 40.dp.toPx() }
                    val centerX = marker.x * waveSize.width
                    val centerY = marker.y * waveSize.height
                    val x = (centerX - pillWidthPx / 2f)
                        .coerceIn(0f, (waveSize.width - pillWidthPx).coerceAtLeast(0f))
                        .toInt()
                    val y = (centerY - pillHeightPx / 2f)
                        .coerceIn(0f, (waveSize.height - pillHeightPx).coerceAtLeast(0f))
                        .toInt()
                    FlowMiniPill(
                        track = markerTrack,
                        artwork = artworkFor(markerTrack),
                        tint = liveTint,
                        ink = ink,
                        isPlaying = isPlaying,
                        onTogglePlay = onTogglePlay,
                        modifier = Modifier
                            .offset { androidx.compose.ui.unit.IntOffset(x, y) }
                            .width(152.dp)
                            .height(40.dp),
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
                        tint = Color(0xFF0B0F0E),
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
    progress: Float,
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

        val step = 1f / (absolute.size - 1)
        val markerIndex = (progress / step).toInt().coerceIn(0, absolute.size - 2)
        val local = ((progress - markerIndex * step) / step).coerceIn(0f, 1f)
        val from = absolute[markerIndex]
        val to = absolute[markerIndex + 1]
        val marker = Offset(
            x = from.x + (to.x - from.x) * local,
            y = from.y + (to.y - from.y) * local,
        )
        drawCircle(glow.copy(alpha = 0.22f), radius = 9.dp.toPx(), center = marker)
        drawCircle(Color.White.copy(alpha = 0.9f), radius = 3.2.dp.toPx(), center = marker)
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
@Composable
private fun FlowMiniPill(
    track: Track,
    artwork: Uri?,
    tint: Color,
    ink: Color,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(ink.copy(alpha = 0.22f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), shape)
            .clickable(onClick = onTogglePlay)
            .padding(start = 5.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (artwork != null) {
            AsyncImage(
                model = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(50)),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tint.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = track.title.take(1).uppercase(),
                    color = ink,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        Text(
            text = track.title,
            color = ink,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = if (isPlaying) PlayerIcons.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = ink,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Horizontally scrolling generated mixes. */
@Composable
fun VibeStackRail(
    stacks: List<VibeStack>,
    artworkFor: (String?) -> Uri?,
    accentFor: (Int) -> Color,
    ink: Color,
    muted: Color,
    motion: SpringSpecs,
    onPlay: (VibeStack) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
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
        modifier = Modifier
            .width(178.dp)
            .height(218.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.55f), ink.copy(alpha = 0.18f)),
                )
            )
            .border(1.dp, ink.copy(alpha = 0.18f), shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onPlay),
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
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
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
                .padding(16.dp),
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

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(30.dp)
                .background(Color.Black.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color(0xFFF5F3EC),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/** Slim "continue listening" band with live level bars. */
@Composable
fun NowPlayingStrip(
    playback: PlaybackUiState,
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
            .background(ink.copy(alpha = 0.10f))
            .border(1.dp, ink.copy(alpha = 0.12f), shape)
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
                if (playback.trackId.startsWith("content://")) {
                    LocalFanBadge(
                        modifier = Modifier.align(Alignment.BottomStart).padding(2.dp),
                    )
                } else {
                    SubsonicBadge(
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
                Text(
                    text = "CONTINUE",
                    color = accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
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
            LevelBars(
                playing = playback.isPlaying,
                accent = accent,
                animate = animate,
                modifier = Modifier.size(width = 26.dp, height = 28.dp),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(top = 2.dp)
                .height(2.dp)
                .background(ink.copy(alpha = 0.12f), RoundedCornerShape(2.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(playback.progress.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(accent, RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun LevelBars(
    playing: Boolean,
    accent: Color,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val transition = if (animate) rememberInfiniteTransition(label = "levels") else null
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(4) { index ->
            val heightDp: Dp = if (transition != null && playing) {
                val value by transition.animateFloat(
                    initialValue = 0.25f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(
                            durationMillis = 620 + index * 190,
                            easing = FastOutSlowInEasing,
                        ),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "bar$index",
                )
                (8f + value * 16f).dp
            } else {
                (if (playing) 12f + index * 2f else 6f).dp
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(heightDp)
                    .background(accent.copy(alpha = if (playing) 0.9f else 0.35f), CircleShape),
            )
        }
    }
}
