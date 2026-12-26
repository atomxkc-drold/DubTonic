package com.dubtonic.app.feature.hints

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.domain.settings.HintSettings
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.matteGrain
import kotlin.math.ceil
import kotlin.random.Random
import kotlinx.coroutines.delay

/** One glass hint tied to a real control tagged with [hintAnchor]. */
data class AnchoredHint(
    val id: String,
    val screen: String,
    val anchorId: String,
    val text: String,
)

/**
 * The first-run tour. Each screen group appears once, picked randomly from the controls
 * currently on screen, and is remembered in settings so it never nags again.
 */
val HintCatalog: List<AnchoredHint> = listOf(
    // Home
    AnchoredHint(
        "home.smart", "home", "home.smart",
        "Smart Library searches by mood and builds sets from your own music.",
    ),
    AnchoredHint(
        "home.search", "home", "home.search",
        "Search songs, albums and artists across server, local files and YouTube Music.",
    ),
    AnchoredHint(
        "home.settings", "home", "home.settings",
        "Settings: add your server, music folders, YouTube Music and audio options.",
    ),
    AnchoredHint(
        "home.local", "home", "home.local",
        "LOCAL plays files on this device and server songs saved for offline.",
    ),
    AnchoredHint(
        "home.youtube", "home", "home.youtube",
        "YT MUSIC opens your playlists and search in the same queue as everything else.",
    ),
    AnchoredHint(
        "home.server", "home", "home.server",
        "SERVER opens your Subsonic library so you can stream without downloading.",
    ),
    AnchoredHint(
        "home.storage", "home", "home.storage",
        "Change how the storage breakdown draws: donut or bubbles.",
    ),
    // Mini player
    AnchoredHint(
        "mini.ring", "mini", "mini.ring",
        "Tap the spinning ring to open the equalizer.",
    ),
    // Library
    AnchoredHint(
        "library.search", "library", "library.search",
        "SEARCH YOUR LIBRARY: filter songs, albums, artists and local files as you type.",
    ),
    AnchoredHint(
        "library.sections", "library", "library.sections",
        "SWITCH VIEWS: Songs, Albums, Artists and Local files live behind these pills.",
    ),
    AnchoredHint(
        "library.sync", "library", "library.sync",
        "SYNC: pull fresh songs, albums and metadata from your server.",
    ),
    AnchoredHint(
        "library.queue", "library", "library.queue",
        "UP NEXT: open and reorder the playback queue.",
    ),
    // Now Playing
    AnchoredHint(
        "player.action.edit", "now_playing", "player.action.edit",
        "EDIT TAGS: edit metadata on local files right from Now Playing.",
    ),
    AnchoredHint(
        "player.action.download", "now_playing", "player.action.download",
        "SAVE OFFLINE: download or cache this song in your chosen format.",
    ),
    AnchoredHint(
        "player.action.playlist", "now_playing", "player.action.playlist",
        "PLAYLIST: add this song to any of your playlists.",
    ),
    AnchoredHint(
        "player.action.more", "now_playing", "player.action.more",
        "MORE: shuffle, repeat, visualizer, layout and audio options live here.",
    ),
    AnchoredHint(
        "player.ring", "now_playing", "player.ring",
        "EQUALIZER: tap the ring badge to open the EQ.",
    ),
    // YouTube Music
    AnchoredHint(
        "youtube.library", "youtube", "youtube.library",
        "YT MUSIC LIBRARY: playlists, liked music and albums from your Google account.",
    ),
    AnchoredHint(
        "youtube.search", "youtube", "youtube.search",
        "SEARCH YT MUSIC: results play in the same queue as the rest of your music.",
    ),
    AnchoredHint(
        "youtube.refresh", "youtube", "youtube.refresh",
        "REFRESH: reload your YouTube Music library.",
    ),
    AnchoredHint(
        "youtube.menu", "youtube", "youtube.menu",
        "MENU: reload, open settings or jump to music.youtube.com.",
    ),
    // Settings
    AnchoredHint(
        "settings.top", "settings", "settings.top",
        "SETTINGS: server, appearance, playback and audio live here — changes save as you move.",
    ),
    AnchoredHint(
        "settings.equalizer", "settings", "settings.equalizer",
        "EQUALIZER: open the ten-band matte EQ with curve, presets and preamp.",
    ),
    AnchoredHint(
        "settings.hints", "settings", "settings.hints",
        "APP HINTS: turn these bubbles off or replay them anytime.",
    ),
    AnchoredHint(
        "settings.welcome", "settings", "settings.welcome",
        "WELCOME SCREEN: replay the first-run setup for servers, folders or YouTube Music.",
    ),
    // Search
    AnchoredHint(
        "search.input", "search", "search.input",
        "UNIVERSAL SEARCH: server songs and YouTube Music results in one place.",
    ),
)

private data class PlacedHint(
    val index: Int,
    val hint: AnchoredHint,
    val x: Dp,
    val y: Dp,
    val width: Dp,
    val height: Dp,
    val anchor: Rect,
)

/**
 * Hosts the first-run hints across the whole app. Watches the live [HintAnchors] map for
 * the current screen, picks up to three random unseen hints for that screen, and remembers
 * the screen as toured once the bubbles are dismissed (or skipped via EXIT HINTS/Back).
 */
@Composable
fun ContextualHintsHost(
    hints: HintSettings,
    active: Boolean,
    onScreenSeen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val anchors by HintAnchors.anchors.collectAsStateWithLifecycle()
    val random = remember { Random(System.nanoTime()) }
    var dismissedLocal by remember { mutableStateOf(setOf<String>()) }
    var selectedScreen by remember { mutableStateOf<String?>(null) }
    var selectedHints by remember { mutableStateOf<List<AnchoredHint>>(emptyList()) }

    val groups = remember(anchors) {
        HintCatalog.groupBy { it.screen }
            .mapValues { (_, list) -> list.filter { anchors.containsKey(it.anchorId) } }
            .filterValues { it.isNotEmpty() }
    }
    val candidate = if (active && hints.enabled) {
        groups.entries
            .filter { it.key !in hints.visitedScreens && it.key !in dismissedLocal }
            .maxByOrNull { it.value.size }
            ?.key
    } else {
        null
    }

    LaunchedEffect(candidate, active, hints.enabled) {
        if (!active || !hints.enabled) {
            selectedHints = emptyList()
            selectedScreen = null
            return@LaunchedEffect
        }
        if (candidate == null) return@LaunchedEffect
        // Let navigation settle so old screen anchors are removed before picking.
        delay(240)
        val available = HintCatalog.filter {
            it.screen == candidate && anchors.containsKey(it.anchorId)
        }
        if (available.isEmpty()) return@LaunchedEffect
        val count = minOf(available.size, 3)
        selectedScreen = candidate
        selectedHints = available.shuffled(random).take(count)
    }

    if (selectedHints.isNotEmpty()) {
        HintBubblesOverlay(
            hints = selectedHints,
            anchors = anchors,
            modifier = modifier,
            onDismiss = {
                val screen = selectedScreen
                selectedHints = emptyList()
                selectedScreen = null
                if (screen != null) {
                    dismissedLocal = dismissedLocal + screen
                    onScreenSeen(screen)
                }
            },
        )
    }
}

@Composable
private fun HintBubblesOverlay(
    hints: List<AnchoredHint>,
    anchors: Map<String, Rect>,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
) {
    val chrome = LocalChrome.current
    val layoutSeed = remember(hints) { Random(System.nanoTime()).nextInt() }
    var popped by remember(hints) { mutableStateOf(setOf<Int>()) }
    LaunchedEffect(popped.size, hints.size) {
        if (hints.isNotEmpty() && popped.size >= hints.size) {
            delay(180)
            onDismiss()
        }
    }
    BackHandler(onBack = onDismiss)
    val scrimInteraction = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(chrome.base.copy(alpha = 0.58f))
            // Block taps on the app controls underneath; the bubbles and exit pill sit above.
            .clickable(
                interactionSource = scrimInteraction,
                indication = null,
                onClick = {},
            ),
    ) {
        val density = LocalDensity.current.density
        val maxWidthDp = maxWidth.value
        val maxHeightDp = maxHeight.value
        val placed = remember(maxWidthDp, maxHeightDp, anchors, hints, layoutSeed) {
            layoutHints(
                hints = hints,
                anchors = anchors,
                maxWidth = maxWidthDp,
                maxHeight = maxHeightDp,
                density = density,
                seed = layoutSeed,
            )
        }

        // Connector lines and highlight rings underneath the bubbles.
        Canvas(Modifier.fillMaxSize()) {
            val accent = chrome.accent
            placed.forEach { item ->
                if (item.index in popped) return@forEach
                val anchor = item.anchor
                val center = Offset(anchor.center.x, anchor.center.y)
                val bubbleCenter = Offset(
                    x = item.x.toPx() + item.width.toPx() / 2f,
                    y = item.y.toPx() + item.height.toPx() / 2f,
                )
                drawLine(
                    color = accent.copy(alpha = 0.62f),
                    start = bubbleCenter,
                    end = center,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                val pad = 5.dp.toPx()
                val left = anchor.left - pad
                val top = anchor.top - pad
                val width = anchor.width + pad * 2f
                val height = anchor.height + pad * 2f
                val corner = (minOf(width, height) / 2f).coerceAtMost(24.dp.toPx())
                drawRoundRect(
                    color = accent.copy(alpha = 0.12f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(corner, corner),
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.85f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = accent,
                    radius = 4.dp.toPx(),
                    center = center,
                )
            }
        }

        placed.forEach { item ->
            key(item.index) {
                var alive by remember(item.index) { mutableStateOf(true) }
                var entered by remember(item.index) { mutableStateOf(false) }
                LaunchedEffect(item.index) {
                    delay(90L * item.index)
                    entered = true
                }
                val scale by animateFloatAsState(
                    targetValue = if (entered && alive) 1f else if (alive) 0.55f else 0.4f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "glassHintScale",
                )
                val alpha by animateFloatAsState(
                    targetValue = if (entered && alive) 1f else 0f,
                    animationSpec = tween(if (alive) 200 else 120),
                    label = "glassHintAlpha",
                )
                GlassHintBubble(
                    hint = item.hint,
                    modifier = Modifier
                        .offset(x = item.x, y = item.y)
                        .width(item.width)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    onClick = {
                        if (alive) {
                            alive = false
                            popped = popped + item.index
                        }
                    },
                )
            }
        }

        GlassExitPill(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 22.dp),
            onClick = onDismiss,
        )
    }
}

@Composable
private fun GlassHintBubble(
    hint: AnchoredHint,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    val dark = chrome.dark
    val shape = RoundedCornerShape(24.dp)
    val top = if (dark) Color(0xFF2A2C32).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.86f)
    val bottom = if (dark) Color(0xFF1C1D21).copy(alpha = 0.78f) else Color(0xFFF4F5F7).copy(alpha = 0.82f)
    val border = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f)
    Box(
        modifier = modifier
            .semantics { contentDescription = "Hint: ${hint.text}. Tap to dismiss." }
            .shadow(
                elevation = 14.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.20f),
                spotColor = Color.Black.copy(alpha = 0.20f),
            )
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, border, shape)
            .matteGrain(0.04f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(chrome.accent),
                )
                Text(
                    text = "HINT",
                    color = chrome.accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "TAP TO POP",
                    color = chrome.muted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp,
                )
            }
            Text(
                text = hint.text,
                color = chrome.ink,
                fontSize = 14.5.sp,
                lineHeight = 19.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun GlassExitPill(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    val dark = chrome.dark
    val shape = RoundedCornerShape(50)
    val fill = if (dark) {
        Color(0xFF2A2C32).copy(alpha = 0.84f)
    } else {
        Color.White.copy(alpha = 0.86f)
    }
    val border = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f)
    Box(
        modifier = modifier
            .semantics { contentDescription = "Exit hints" }
            .shadow(
                elevation = 12.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.18f),
            )
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .matteGrain(0.04f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "EXIT HINTS",
                color = chrome.ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
            )
            Text(
                text = "✕",
                color = chrome.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Places each random hint near its real anchor without overlapping the other bubbles. */
private fun layoutHints(
    hints: List<AnchoredHint>,
    anchors: Map<String, Rect>,
    maxWidth: Float,
    maxHeight: Float,
    density: Float,
    seed: Int,
): List<PlacedHint> {
    val rng = Random(seed)
    // Generous capsule width and height estimate so the larger readable type never clips
    // or overlaps the anchored control.
    val bubbleWidth = minOf(maxWidth * 0.76f, 316f)
    val gap = 46f
    val topSafe = 52f
    val bottomSafe = maxHeight - 98f
    val placed = mutableListOf<PlacedHint>()
    val occupied = mutableListOf<FloatArray>() // x, y, w, h in dp

    hints.forEachIndexed { index, hint ->
        val rect = anchors[hint.anchorId] ?: return@forEachIndexed
        val left = rect.left / density
        val top = rect.top / density
        val right = rect.right / density
        val bottom = rect.bottom / density
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f
        val lines = ceil(hint.text.length / 27f).toInt().coerceAtLeast(1)
        val bubbleHeight = 66f + lines * 20f
        val jitterX = (rng.nextFloat() - 0.5f) * 26f
        val jitterY = (rng.nextFloat() - 0.5f) * 18f

        val candidates = mutableListOf<Pair<Float, Float>>()
        // Below / above, then corner variants, then sides.
        candidates += (cx - bubbleWidth / 2f + jitterX) to (bottom + gap + jitterY)
        candidates += (cx - bubbleWidth / 2f + jitterX) to (top - gap - bubbleHeight + jitterY)
        candidates += (left - bubbleWidth + 34f) to (bottom + gap * 0.8f)
        candidates += (right - 34f) to (bottom + gap * 0.8f)
        candidates += (left - bubbleWidth + 34f) to (top - gap * 0.8f - bubbleHeight)
        candidates += (right - 34f) to (top - gap * 0.8f - bubbleHeight)
        candidates += (left - bubbleWidth - gap) to (cy - bubbleHeight / 2f)
        candidates += (right + gap) to (cy - bubbleHeight / 2f)
        val shuffled = candidates.shuffled(rng)

        var bestX = 14f
        var bestY = topSafe
        var bestOverlap = Float.MAX_VALUE
        for ((rawX, rawY) in shuffled) {
            val x = rawX.coerceIn(14f, (maxWidth - bubbleWidth - 14f).coerceAtLeast(14f))
            val y = rawY.coerceIn(topSafe, (bottomSafe - bubbleHeight).coerceAtLeast(topSafe))
            var overlap = rectOverlap(
                x, y, bubbleWidth, bubbleHeight,
                left - 4f, top - 4f, right + 4f, bottom + 4f,
            )
            occupied.forEach { other ->
                overlap += rectOverlap(
                    x, y, bubbleWidth, bubbleHeight,
                    other[0], other[1], other[0] + other[2], other[1] + other[3],
                )
            }
            if (overlap < bestOverlap) {
                bestOverlap = overlap
                bestX = x
                bestY = y
            }
            if (overlap <= 0f) break
        }
        occupied += floatArrayOf(bestX - 8f, bestY - 8f, bubbleWidth + 16f, bubbleHeight + 16f)
        placed += PlacedHint(
            index = index,
            hint = hint,
            x = bestX.dp,
            y = bestY.dp,
            width = bubbleWidth.dp,
            height = bubbleHeight.dp,
            anchor = rect,
        )
    }
    return placed
}

private fun rectOverlap(
    x1: Float, y1: Float, w1: Float, h1: Float,
    x2: Float, y2: Float, r2: Float, b2: Float,
): Float {
    val ix = minOf(x1 + w1, r2) - maxOf(x1, x2)
    val iy = minOf(y1 + h1, b2) - maxOf(y1, y2)
    return if (ix > 0f && iy > 0f) ix * iy else 0f
}
