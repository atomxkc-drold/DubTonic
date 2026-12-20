package com.dubtonic.app.feature.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import com.dubtonic.app.ui.chrome.CharcoalGlass
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.graphicsLayer
import com.dubtonic.app.domain.settings.TimeMachineMotion
import com.dubtonic.app.domain.settings.TimeMachineLens
import com.dubtonic.app.ui.chrome.matteShadow
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * The lens-aware readout under the dial: one real song from the selected slice plus the
 * number the lens is about (sample rate for Quality, exact plays for User plays, and so on).
 */
internal data class DialFocus(
    val title: String,
    val subtitle: String,
    val tech: String,
    val meta: String,
    val art: android.net.Uri?,
)

/**
 * The Era Dial: the whole library bent into a ring of decades. Tap anywhere on the
 * ring to pick that decade, then start it. The ring keeps a slow decorative spin so the
 * section never looks static, without stealing drag gestures from the page scroll.
 */
@Composable
internal fun EraDial(
    buckets: List<EraBucket>,
    selected: EraBucket?,
    accent: Color,
    ink: Color,
    muted: Color,
    animate: Boolean,
    motion: TimeMachineMotion,
    eraArt: Map<String, List<EraArtSource>>,
    focus: DialFocus?,
    lens: TimeMachineLens,
    onSelect: (EraBucket) -> Unit,
    onPlay: (EraBucket) -> Unit,
    spinSensitivity: Float = 1f,
    modifier: Modifier = Modifier,
) {
    if (buckets.isEmpty()) return

    // One clock for the ring halo and the orbiting covers, so they cannot drift apart.
    // Spin sensitivity scales the turn speed; reduced motion stops the ring entirely.
    val spinDuration = (90_000f / spinSensitivity.coerceIn(0.1f, 3f)).toLong().coerceAtLeast(6_000L)
    val spin: State<Float> = if (animate && motion != TimeMachineMotion.OFF) {
        rememberInfiniteTransition(label = "dial").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = spinDuration.toInt(), easing = LinearEasing),
            ),
            label = "dialSpin",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val seed = remember { Random.nextLong() }
    // Tapping a cover pins its album and year on screen, then the random cycle resumes.
    var manual by remember { mutableStateOf<EraArtTile?>(null) }
    LaunchedEffect(manual) {
        if (manual != null) {
            delay(5_000)
            manual = null
        }
    }
    val tiles = remember(buckets, eraArt, seed) {
        eraArtTiles(buckets, eraArt, Random(seed))
    }
    // A fresh set of covers each time the section opens, so the dial never looks identical.
    val featured = if (motion == TimeMachineMotion.ORBIT) {
        val auto = rememberEraArtFeature(
            tiles = tiles,
            animate = animate,
            paused = manual != null,
        )
        manual ?: auto
    } else {
        null
    }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(288.dp)
                .pointerInput(buckets, tiles) {
                    detectTapGestures { position ->
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val distance = hypot(position.x - center.x, position.y - center.y)
                        val outer = minOf(size.width, size.height) / 2f
                        val ringEdge = outer * 0.83f
                        val degrees = Math.toDegrees(
                            atan2(position.y - center.y, position.x - center.x).toDouble()
                        ).toFloat()
                        if (distance <= ringEdge) {
                            // Ring band: pick the decade under the finger.
                            if (distance < outer * 0.34f) return@detectTapGestures
                            eraAtAngle(buckets, degrees + 90f - spin.value)?.let(onSelect)
                        } else if (distance <= outer) {
                            // Cover band: spotlight that album, then resume the random cycle.
                            val ringFrame = degrees + 90f - spin.value
                            nearestEraArtTile(tiles, ringFrame)?.let { manual = it }
                        }
                    }
                }
                .semantics {
                    contentDescription = "Era dial. Selected ${selected?.label ?: "nothing"}."
                },
            contentAlignment = Alignment.Center,
        ) {
            EraRing(
                buckets = buckets,
                selected = selected,
                accent = accent,
                ink = ink,
                animate = animate,
                spin = spin,
                onSelect = onSelect,
                modifier = Modifier.size(238.dp),
            )
            EraArtLayer(
                mode = motion,
                tiles = tiles,
                spin = spin,
                featured = featured,
                selectedStartYear = selected?.id,
                accent = accent,
                ink = ink,
                onTileTap = { manual = it },
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val shownCount by animateIntAsState(
                    targetValue = selected?.count ?: 0,
                    animationSpec = tween(durationMillis = if (animate) 420 else 0),
                    label = "dialCount",
                )
                Text(
                    text = shownCount.toString(),
                    color = ink,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                AnimatedContent(
                    targetState = selected?.label ?: "—",
                    transitionSpec = {
                        (fadeIn(tween(if (animate) 220 else 0)) +
                            slideInVertically { it / 3 }) togetherWith fadeOut(
                            tween(if (animate) 120 else 0),
                        )
                    },
                    contentAlignment = Alignment.Center,
                    label = "dialLabel",
                ) { label ->
                    Text(
                        text = label.uppercase(),
                        color = accent,
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        selected?.isUndated == true -> "NO DATE"
                        lens == TimeMachineLens.USER_PLAYS -> "EXACT PLAYS"
                        else -> "TRACKS"
                    },
                    color = muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        EraArtSpotlight(tile = featured, accent = accent, ink = ink)

        Spacer(Modifier.height(16.dp))

        if (buckets.firstOrNull()?.isQualitySlice == true) {
            // Equal thirds: the three badges always fit, no sideways scrolling.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                buckets.forEach { bucket ->
                    QualityBadge(
                        label = bucket.label,
                        count = bucket.count,
                        selected = bucket.id == selected?.id,
                        onClick = { onSelect(bucket) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(buckets, key = { it.id }) { bucket ->
                    EraChip(
                        bucket = bucket,
                        selected = bucket.id == selected?.id,
                        accent = accent,
                        ink = ink,
                        muted = muted,
                        onClick = { onSelect(bucket) },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val current = selected ?: return@Column
        DialFocusCard(
            focus = focus,
            fallbackTitle = if (current.isUndated) {
                "Play the undated pile"
            } else {
                "Play the ${current.label}"
            },
            accent = accent,
            ink = ink,
            muted = muted,
            onClick = { onPlay(current) },
        )
    }
}

/**
 * One real song from the selected slice. It changes with the lens: Quality leads with the
 * container, bit depth and sample rate; User plays leads with the exact count. Tapping the
 * card plays the whole slice, exactly like the old PLAY row.
 */
@Composable
private fun DialFocusCard(
    focus: DialFocus?,
    fallbackTitle: String,
    accent: Color,
    ink: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val artShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .matteShadow(shape, 14.dp)
            .clip(shape)
            .background(
                if (ink.luminance() > 0.5f) {
                    CharcoalGlass.copy(alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.90f))
                } else {
                    com.dubtonic.app.ui.chrome.PixelGlass.copy(
                        alpha = com.dubtonic.app.ui.chrome.backgroundAlpha(0.96f),
                    )
                },
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .matteShadow(artShape, 6.dp)
                .clip(artShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            if (focus?.art != null) {
                AsyncImage(
                    model = focus.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            AnimatedContent(
                targetState = focus,
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically { it / 4 }) togetherWith
                        fadeOut(tween(140))
                },
                label = "dialFocus",
            ) { item ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    if (item == null) {
                        Text(
                            text = fallbackTitle,
                            color = ink,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Shuffled inside the slice",
                            color = muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text(
                            text = item.title,
                            color = ink,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.subtitle,
                            color = muted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (item.tech.isNotBlank()) {
                            Text(
                                text = item.tech,
                                color = accent,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = item.meta,
                            color = muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .matteShadow(CircleShape, 6.dp)
                .background(accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color(0xFF0B0F0E),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun EraRing(
    buckets: List<EraBucket>,
    selected: EraBucket?,
    accent: Color,
    ink: Color,
    animate: Boolean,
    spin: State<Float>,
    onSelect: (EraBucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize(),
    ) {
        val outer = size.minDimension / 2f
        val ringRadius = outer - 14.dp.toPx()
        val topLeft = Offset(center.x - ringRadius, center.y - ringRadius)
        val ringSize = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f)

        drawCircle(
            color = ink.copy(alpha = 0.06f),
            radius = ringRadius,
            center = center,
            style = Stroke(width = 26.dp.toPx()),
        )

        buckets.forEach { bucket ->
            val isSelected = bucket.id == selected?.id
            val gap = if (bucket.sweepDegrees > 6f) 2.4f else 0.8f
            val sweep = (bucket.sweepDegrees - gap).coerceAtLeast(0.6f)
            val width = if (isSelected) 24.dp.toPx() else 13.dp.toPx()
            val baseAlpha = 0.20f + bucket.share * 0.55f

            if (isSelected) {
                drawArc(
                    color = accent.copy(alpha = 0.30f),
                    startAngle = -90f + bucket.startDegrees + spin.value,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ringSize,
                    style = Stroke(width = width + 16.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            drawArc(
                // Every segment carries the playing album's colour; the selected decade is
                // simply the brightest, thickest one instead of the only coloured slice.
                color = accent.copy(alpha = if (isSelected) 1f else baseAlpha),
                startAngle = -90f + bucket.startDegrees + spin.value,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = ringSize,
                style = Stroke(
                    width = width,
                    cap = if (sweep > 8f) StrokeCap.Round else StrokeCap.Butt,
                ),
            )
        }

        // Rotating dashed halo, decorative only. It shares the ring's spin.
        val dashes = 44
        for (index in 0 until dashes) {
            val angle = Math.toRadians((index * 360f / dashes + spin.value).toDouble())
            val inner = ringRadius + 9.dp.toPx()
            val outerRadius = ringRadius + 13.dp.toPx()
            drawLine(
                color = ink.copy(alpha = if (index % 3 == 0) 0.30f else 0.12f),
                start = Offset(
                    center.x + (inner * kotlin.math.cos(angle)).toFloat(),
                    center.y + (inner * kotlin.math.sin(angle)).toFloat(),
                ),
                end = Offset(
                    center.x + (outerRadius * kotlin.math.cos(angle)).toFloat(),
                    center.y + (outerRadius * kotlin.math.sin(angle)).toFloat(),
                ),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun EraChip(
    bucket: EraBucket,
    selected: Boolean,
    accent: Color,
    ink: Color,
    muted: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .height(44.dp)
            .clip(shape)
            .background(
                (if (selected) accent else ink.copy(alpha = 0.08f))
                    .pillOpacity(LocalPillTransparency.current),
            )
            
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = when {
                    bucket.isUndated -> "??"
                    bucket.startYear > 0 -> bucket.label.removeSuffix("s")
                    else -> bucket.label
                },
                color = if (selected) Color(0xFF0B0F0E) else ink,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = bucket.count.toString(),
                color = if (selected) Color(0xFF0B0F0E).copy(alpha = 0.6f) else muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

