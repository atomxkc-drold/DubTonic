package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dubtonic.app.domain.settings.TimeMachineMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Album art that dresses the Era Dial. A few covers per decade sit just outside the ring, so
 * the dial reads as a legend instead of a decorative circle. Geometry lives here as plain
 * data ([eraArtTiles]) so the placement can be checked without drawing.
 */
internal data class EraArtSource(
    val album: String,
    val year: Int?,
    val art: Uri?,
    /** Everything the spotlight reports for the lens pills, from the same track. */
    val format: String? = null,
    val bitsPerSample: Int? = null,
    val sampleRateHz: Int? = null,
    val genre: String? = null,
    val plays: Int = 0,
)

internal data class EraArtTile(
    val id: String,
    val startYear: Int,
    val art: Uri?,
    val album: String,
    /** Exact year, or null for the undated pile. */
    val year: Int?,
    /** Clockwise degrees from twelve o'clock, the same origin the ring arcs use. */
    val angleDegrees: Float,
    val format: String? = null,
    val bitsPerSample: Int? = null,
    val sampleRateHz: Int? = null,
    val genre: String? = null,
    val plays: Int = 0,
)

/** Covers per decade. Small piles are shown whole; larger ones draw a random sample. */
private const val MAX_PER_ERA = 3

/** Below this the decade has too little to gain from shuffling, so it keeps its first covers. */
private const val SMALL_ERA = 5

/**
 * Picks up to [perEra] covers for every decade, including the undated pile. The spread follows
 * the arc, so a wide era fans its covers out while a narrow one keeps them as a tight stack.
 */
internal fun eraArtTiles(
    buckets: List<EraBucket>,
    pool: Map<String, List<EraArtSource>>,
    random: Random,
    perEra: Int = MAX_PER_ERA,
): List<EraArtTile> = buildList {
    buckets.forEach { bucket ->
        val candidates = pool[bucket.id].orEmpty()
        if (candidates.isEmpty()) return@forEach
        val picked = if (candidates.size < SMALL_ERA) {
            candidates.take(perEra)
        } else {
            candidates.shuffled(random).take(perEra)
        }
        val spread = (bucket.sweepDegrees * 0.55f).coerceAtMost(picked.size * 11f)
        picked.forEachIndexed { index, source ->
            val offset = if (picked.size == 1) {
                0f
            } else {
                (index / (picked.size - 1f) - 0.5f) * spread
            }
            add(
                EraArtTile(
                    id = bucket.id,
                    startYear = bucket.startYear,
                    art = source.art,
                    album = source.album,
                    year = source.year,
                    angleDegrees = bucket.startDegrees + bucket.sweepDegrees / 2f + offset,
                    format = source.format,
                    bitsPerSample = source.bitsPerSample,
                    sampleRateHz = source.sampleRateHz,
                    genre = source.genre,
                    plays = source.plays,
                )
            )
        }
    }
}

/**
 * Cycles a spotlight through the covers while the dial turns: one tile lights up, its album and
 * exact year show under the ring, then it hands over to the next. Nothing moves under reduced
 * motion, so the spotlight stays off there.
 */
@Composable
internal fun rememberEraArtFeature(
    tiles: List<EraArtTile>,
    animate: Boolean,
    paused: Boolean = false,
    holdMillis: Long = 3_000,
    gapMillis: Long = 1_200,
): EraArtTile? {
    var featured by remember(tiles) { mutableStateOf<EraArtTile?>(null) }
    LaunchedEffect(tiles, animate, paused) {
        if (!animate || paused || tiles.isEmpty()) {
            featured = null
            return@LaunchedEffect
        }
        while (true) {
            delay(gapMillis)
            featured = tiles.random()
            delay(holdMillis)
            featured = null
        }
    }
    return featured
}

/** The tile closest to a touch angle, within [toleranceDegrees] of its own angle. */
internal fun nearestEraArtTile(
    tiles: List<EraArtTile>,
    degrees: Float,
    toleranceDegrees: Float = 16f,
): EraArtTile? = tiles
    .map { tile -> tile to angleDelta(tile.angleDegrees, degrees) }
    .filter { (_, delta) -> delta <= toleranceDegrees }
    .minByOrNull { (_, delta) -> delta }
    ?.first

private fun angleDelta(a: Float, b: Float): Float {
    val raw = ((a - b) % 360f + 360f) % 360f
    return if (raw > 180f) 360f - raw else raw
}

/**
 * The layer above the ring. Only ORBIT is built; the other modes are reserved until their
 * layers exist, and reduced motion keeps the covers in place without spinning them.
 */
@Composable
internal fun EraArtLayer(
    mode: TimeMachineMotion,
    visible: Boolean = true,
    animate: Boolean = true,
    tiles: List<EraArtTile>,
    spin: State<Float>,
    featured: EraArtTile?,
    selectedStartYear: String?,
    accent: Color,
    ink: Color,
    onTileTap: (EraArtTile) -> Unit,
    modifier: Modifier = Modifier,
    radius: Dp = 127.dp,
) {
    if (!visible || tiles.isEmpty()) return
    EraArtOrbit(
        tiles = tiles,
        spin = spin,
        featured = featured,
        selectedStartYear = selectedStartYear,
        accent = accent,
        ink = ink,
        onTileTap = onTileTap,
        animate = animate && mode == TimeMachineMotion.ORBIT,
        radius = radius,
        modifier = modifier,
    )
}

/**
 * Rides the dial: the parent layer carries the spin, every tile counter-rotates so covers stay
 * upright. Both angles are read inside graphicsLayer, which runs in the draw phase, so a frame
 * never recomposes this tree.
 */
@Composable
private fun EraArtOrbit(
    tiles: List<EraArtTile>,
    spin: State<Float>,
    featured: EraArtTile?,
    selectedStartYear: String?,
    accent: Color,
    ink: Color,
    onTileTap: (EraArtTile) -> Unit,
    animate: Boolean,
    radius: Dp,
    modifier: Modifier = Modifier,
) {
    val radiusPx = with(LocalDensity.current) { radius.toPx() }

    // Covers start stacked at the dial's centre and zip out to their places on the ring.
    // This layer only exists while the ALBUMS toggle is on, so turning it off removes the
    // covers at once instead of playing an exit animation. Reduced motion places them
    // straight on the ring.
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val zip by animateFloatAsState(
        targetValue = if (animate && !entered) 0f else 1f,
        animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing),
        label = "eraArtZip",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { rotationZ = spin.value },
        contentAlignment = Alignment.Center,
    ) {
        tiles.forEach { tile ->
            val selected = tile.id == selectedStartYear
            val spotlighted = tile === featured
            val radians = (tile.angleDegrees - 90f) * PI / 180.0
            val x = (cos(radians) * radiusPx).toFloat()
            val y = (sin(radians) * radiusPx).toFloat()

            val scale by animateFloatAsState(
                targetValue = when {
                    spotlighted -> 1.3f
                    selected -> 1.06f
                    else -> 1f
                },
                animationSpec = tween(durationMillis = 260),
                label = "eraArtScale",
            )
            val baseAlpha by animateFloatAsState(
                targetValue = if (spotlighted || selected) 1f else 0.74f,
                animationSpec = tween(durationMillis = 260),
                label = "eraArtAlpha",
            )

            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clickable { onTileTap(tile) }
                    .graphicsLayer {
                        translationX = x * zip
                        translationY = y * zip
                        rotationZ = -spin.value
                        scaleX = scale * (0.3f + 0.7f * zip)
                        scaleY = scale * (0.3f + 0.7f * zip)
                        this.alpha = baseAlpha * (0.2f + 0.8f * zip)
                    }
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.22f))
                    ,
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = tile.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * The caption under the ring: the spotlighted cover plus one info pill for every lens —
 * quality (codec, bit depth, sample rate), year, genre and the exact play count. The strip
 * keeps a minimum height so the dial does not jump while the spotlight cycles.
 */
@Composable
internal fun EraArtSpotlight(
    tile: EraArtTile?,
    accent: Color,
    ink: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = tile,
            transitionSpec = { fadeIn(tween(durationMillis = 220)) togetherWith fadeOut(tween(durationMillis = 160)) },
            label = "eraSpotlight",
        ) { current ->
            if (current == null) {
                Box(Modifier.height(0.dp))
            } else {
                val shape = RoundedCornerShape(14.dp)
                Row(
                    modifier = Modifier
                        .clip(shape)
                        .background(ink.copy(alpha = 0.10f))
                        .padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    AsyncImage(
                        model = current.art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ink.copy(alpha = 0.12f)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = current.album.uppercase(),
                            color = ink,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 210.dp),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            spotlightQuality(current)?.let { SpotlightPill(it, accent, ink) }
                            current.year?.let { SpotlightPill(it.toString(), accent, ink) }
                            current.genre?.takeIf { it.isNotBlank() }?.let {
                                SpotlightPill(it.uppercase(), accent, ink)
                            }
                            SpotlightPill(spotlightPlays(current.plays), accent, ink)
                        }
                    }
                }
            }
        }
    }
}

/** "FLAC 24/96", "MP3 44.1", or null when the server reported nothing. */
private fun spotlightQuality(tile: EraArtTile): String? {
    val codec = tile.format?.uppercase()?.takeIf { it.isNotBlank() }
    val rate = tile.sampleRateHz?.takeIf { it > 0 }?.let { hz ->
        when {
            hz % 1000 == 0 -> (hz / 1000).toString()
            else -> ((hz / 100.0).toInt() / 10.0).toString()
        }
    }
    val depthRate = when {
        tile.bitsPerSample != null && rate != null -> "${tile.bitsPerSample}/$rate"
        rate != null -> rate
        tile.bitsPerSample != null -> "${tile.bitsPerSample}-BIT"
        else -> null
    }
    return listOfNotNull(codec, depthRate).joinToString(" ").ifBlank { null }
}

/** "NEVER", "1 PLAY", "12 PLAYS" — the exact count the User plays lens groups by. */
private fun spotlightPlays(plays: Int): String = when {
    plays <= 0 -> "NEVER"
    plays == 1 -> "1 PLAY"
    else -> "$plays PLAYS"
}

/** One small info pill: quality, year, genre or plays. */
@Composable
private fun SpotlightPill(text: String, accent: Color, ink: Color) {
    Text(
        text = text,
        color = ink.copy(alpha = 0.92f),
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
