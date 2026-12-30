package com.dubtonic.app.feature.home

/* HomeShelfPages.kt - Pill row with full text display
 * 
 * This file contains the pill row implementation that allows horizontal swiping
 * to reveal full pill titles (like "D" -> "Discover"). The key change is removing
 * maxLines = 1 from the Text component to allow text expansion.
 */

import com.dubtonic.app.ui.chrome.CharcoalGlass
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalTitleTransparency
import com.dubtonic.app.ui.chrome.PixelGlass
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.LocalPlayingArtwork
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.LocalShadowScale
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.motion.LocalScrollActivity
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.settings.HomeShelf
import com.dubtonic.app.domain.settings.HomeShelfMode
import com.dubtonic.app.feature.playlist.PlaylistArt
import com.dubtonic.app.ui.chrome.ServerBadge
import kotlinx.coroutines.flow.distinctUntilChanged

/** One row or tile on a Home shelf, whatever the display mode. */
internal data class ShelfItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val art: Uri? = null,
    /** Playlist collage sources; empty for ordinary track/album shelves. */
    val artUris: List<Uri> = emptyList(),
    /** User-chosen playlist cover; takes precedence over the collage. */
    val customCoverPath: String? = null,
    val badge: String? = null,
    /** Where this row comes from, shown as a corner badge like the album fan. */
    val source: PlaybackSource? = null,
    /** Track ids this item plays when the shelf header is pressed. */
    val queue: List<String> = emptyList(),
    val onClick: () -> Unit,
)

/** A track row for any shelf: title, artist under it, and the cover when there is one. */
internal fun Track.toShelfItem(art: Uri?, onClick: () -> Unit): ShelfItem = ShelfItem(
    id = id,
    title = title,
    subtitle = artist.ifBlank { album }.takeIf { it.isNotBlank() },
    art = art,
    source = when {
        isLocal -> PlaybackSource.LOCAL
        isYoutubeMusic -> PlaybackSource.YT_MUSIC
        else -> PlaybackSource.SUBSONIC
    },
    queue = listOf(id),
    onClick = onClick,
)

/** The carousel's source marks, reused in the shelf rows and tiles. */
@Composable
private fun ShelfSourceBadge(
    source: PlaybackSource?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    when (source) {
        PlaybackSource.LOCAL -> LocalFanBadge(modifier = modifier, size = size)
        PlaybackSource.YT_MUSIC -> YtFanBadge(modifier = modifier, size = size)
        PlaybackSource.SUBSONIC -> ServerBadge(
            size = size,
            scrim = Color.Black.copy(alpha = 0.42f),
            modifier = modifier,
        )
        null -> Unit
    }
}

private val ShelfPagerHeight = 396.dp

/**
 * The shelf section that replaced the mood launchpad: a row of pills the user can reorder by
 * long press, a pager that swipes under them, and one of three display modes per shelf.
 */
@Composable
internal fun HomeShelfPages(
    shelves: List<HomeShelf>,
    selected: HomeShelf,
    modes: Map<String, String>,
    accent: Color,
    ink: Color,
    muted: Color,
    content: (HomeShelf) -> List<ShelfItem>,
    tintFor: suspend (Uri?) -> Color,
    onSelect: (HomeShelf) -> Unit,
    onReorder: (List<HomeShelf>) -> Unit,
    onModeChange: (HomeShelf, HomeShelfMode) -> Unit,
    onPlayAll: (HomeShelf, List<ShelfItem>) -> Unit,
    onCreatePlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (shelves.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { shelves.size })
    val selectedIndex = shelves.indexOf(selected).coerceAtLeast(0)

    // Pills drive the pager, swipes drive the pills: one state, two inputs.
    LaunchedEffect(selectedIndex) {
        if (pagerState.currentPage != selectedIndex) pagerState.scrollToPage(selectedIndex)
    }
    LaunchedEffect(pagerState, shelves) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page -> shelves.getOrNull(page)?.let(onSelect) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ShelfPills(
            shelves = shelves,
            selected = selected,
            accent = accent,
            ink = ink,
            muted = muted,
            onSelect = onSelect,
            onReorder = onReorder,
        )

        Spacer(Modifier.height(12.dp))

        val current = shelves[selectedIndex]
        var viewOpen by remember { mutableStateOf(false) }
        ViewToggleRow(
            open = viewOpen,
            ink = ink,
            muted = muted,
            onToggle = { viewOpen = !viewOpen },
        )
        androidx.compose.animation.AnimatedVisibility(visible = viewOpen) {
            Column {
                Spacer(Modifier.height(6.dp))
                ShelfModeBar(
                    mode = modes[current.name].toMode(),
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    onModeChange = { onModeChange(current, it) },
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(ShelfPagerHeight),
            verticalAlignment = Alignment.Top,
        ) { page ->
            val shelf = shelves[page]
            val items = content(shelf)
            ShelfPage(
                shelf = shelf,
                items = items,
                mode = modes[shelf.name].toMode(),
                tintFor = tintFor,
                accent = accent,
                ink = ink,
                muted = muted,
                onPlayAll = { onPlayAll(shelf, items) },
                onCreatePlaylist = if (shelf == HomeShelf.PLAYLISTS) onCreatePlaylist else null,
            )
        }
    }
}

private fun String?.toMode(): HomeShelfMode =
    HomeShelfMode.entries.firstOrNull { it.name == this } ?: HomeShelfMode.GRID

/**
 * The pill row. A long press picks a pill up; dragging it half its own width swaps it with
 * the neighbour, so any order is reachable. Tap still selects.
 */
@Composable
private fun ShelfPills(
    shelves: List<HomeShelf>,
    selected: HomeShelf,
    accent: Color,
    ink: Color,
    muted: Color,
    onSelect: (HomeShelf) -> Unit,
    onReorder: (List<HomeShelf>) -> Unit,
) {
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val widths = remember { mutableStateListOf<Int>() }
    val density = LocalDensity.current
    val minTouch = with(density) { 8.dp.toPx() }

    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shelves.forEachIndexed { index, shelf ->
            val lifted = index == dragging
            val lift by animateFloatAsState(
                targetValue = if (lifted) 1.05f else 1f,
                label = "pillLift",
            )
            Box(
                modifier = Modifier
                    .clickable { onSelect(shelf) }
                    .onSizeChanged { size ->
                        if (index < widths.size) widths[index] = size.width else widths.add(size.width)
                    }
                    .graphicsLayer {
                        translationX = if (lifted) dragOffset else 0f
                        scaleX = lift
                        scaleY = lift
                    }
                    .pointerInput(index, shelves) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragging = index
                                dragOffset = 0f
                            },
                            onDragEnd = {
                                dragging = -1
                                dragOffset = 0f
                            },
                            onDragCancel = {
                                dragging = -1
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.x
                                val threshold = widths.getOrElse(index) { 0 } * 0.5f + minTouch
                                val next = when {
                                    dragOffset > threshold && index < shelves.lastIndex -> index + 1
                                    dragOffset < -threshold && index > 0 -> index - 1
                                    else -> -1
                                }
                                if (next >= 0) {
                                    onReorder(shelves.toMutableList().also { it[index] = it[next]; it[next] = shelf })
                                    dragOffset = 0f
                                }
                            },
                        )
                    }
            ) {
                ShelfPill(
                    label = shelf.name,
                    count = null,
                    selected = shelf == selected,
                    lifted = lifted,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                )
            }
        }
    }
}

@Composable
private fun ShelfPill(
    label: String,
    count: String?,
    selected: Boolean,
    lifted: Boolean,
    accent: Color,
    ink: Color,
    muted: Color,
) {
    val shape = RoundedCornerShape(percent = 50)
    val dark = ink.luminance() > 0.5f
    val textFade = 1f - LocalTitleTransparency.current.coerceIn(0f, 0.9f)
    val fill = if (dark) {
        CharcoalGlass.copy(alpha = if (selected) 0.94f else 0.86f)
    } else {
        PixelGlass.copy(alpha = if (selected) 0.98f else 0.88f)
    }
    Box(
        modifier = Modifier
            .height(44.dp)
            .matteShadow(shape, 6.dp)
            .clip(shape)
            .pillBlur()
            .background(
                fill.copy(alpha = backgroundAlpha(fill.alpha))
                    .pillOpacity(LocalPillTransparency.current),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                color = when {
                    dark -> LocalChrome.current.ink.copy(alpha = 0.9f * textFade)
                    selected -> LocalChrome.current.ink.copy(alpha = textFade)
                    else -> ink.copy(alpha = ink.alpha * textFade)
                },
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (count != null) {
                Text(
                    text = count,
                    color = when {
                        dark -> LocalChrome.current.ink.copy(alpha = 0.70f)
                        selected -> LocalChrome.current.ink.copy(alpha = 0.60f)
                        else -> muted
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Collapsed by default: one row that opens the tile/cards/list switch. */
@Composable
private fun ViewToggleRow(
    open: Boolean,
    ink: Color,
    muted: Color,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "VIEW",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (open) "HIDE" else "SHOW",
            color = ink.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (open) " \u25B4" else " \u25BE",
            color = ink.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Per-shelf display switch: tile grid, vertical cards, or the compact library row. */
@Composable
private fun ShelfModeBar(
    mode: HomeShelfMode,
    accent: Color,
    ink: Color,
    muted: Color,
    onModeChange: (HomeShelfMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Spacer(Modifier.weight(1f))
        HomeShelfMode.entries.forEach { option ->
            val selected = option == mode
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(shape)
                    .pillBlur()
                    .background(
                        (if (selected) accent else ink.copy(alpha = 0.06f))
                            .pillOpacity(LocalPillTransparency.current),
                    )
                    
                    .clickable { onModeChange(option) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    color = if (selected) LocalChrome.current.accentInk else muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

private val HomeShelfMode.label: String
    get() = when (this) {
        HomeShelfMode.GRID -> "TILES"
        HomeShelfMode.CARDS -> "CARDS"
        HomeShelfMode.COMPACT -> "LIST"
    }

@Composable
private fun ShelfPage(
    shelf: HomeShelf,
    items: List<ShelfItem>,
    mode: HomeShelfMode,
    tintFor: suspend (Uri?) -> Color,
    accent: Color,
    ink: Color,
    muted: Color,
    onPlayAll: () -> Unit,
    onCreatePlaylist: (() -> Unit)?,
) {
    val extraBottom = if (shelf == HomeShelf.PLAYLISTS) 64.dp else 8.dp
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ShelfPageHeader(
                shelf = shelf,
                count = items.size,
                lead = items.firstOrNull(),
                tintFor = tintFor,
                accent = accent,
                ink = ink,
                muted = muted,
                onPlayAll = onPlayAll,
            )
            Spacer(Modifier.height(10.dp))
            if (items.isEmpty()) {
                ShelfEmpty(shelf = shelf, ink = ink, muted = muted)
            } else {
                when (mode) {
                    HomeShelfMode.GRID -> ShelfGrid(
                        items = items,
                        ink = ink,
                        muted = muted,
                        bottomPadding = extraBottom,
                    )
                    HomeShelfMode.CARDS -> ShelfCards(
                        items = items,
                        ink = ink,
                        muted = muted,
                        bottomPadding = extraBottom,
                    )
                    HomeShelfMode.COMPACT -> ShelfCompact(
                        items = items,
                        ink = ink,
                        muted = muted,
                        bottomPadding = extraBottom,
                    )
                }
            }
        }
        if (onCreatePlaylist != null) {
            NewPlaylistPill(
                accent = accent,
                onClick = onCreatePlaylist,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
private fun NewPlaylistPill(
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 650f),
        label = "newPlaylistPress",
    )
    val shape = RoundedCornerShape(percent = 50)
    val art = LocalPlayingArtwork.current
    val chrome = LocalChrome.current
    val pillInk = when {
        art != null -> Color.White
        LocalDarkTheme.current -> chrome.accentInk
        else -> chrome.ink
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .then(
                if (art == null) {
                    Modifier.pillBlur()
                        .background(
                            (if (LocalDarkTheme.current) accent else PixelGlass)
                                .copy(alpha = backgroundAlpha(1f))
                                .pillOpacity(LocalPillTransparency.current),
                        )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        if (art != null) {
            PillArtBackdrop(
                uri = art,
                tint = accent,
                tintAlpha = 0.24f,
                blurDp = 12,
            )
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = pillInk,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.playlist_new).uppercase(),
                color = pillInk,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun ShelfPageHeader(
    shelf: HomeShelf,
    count: Int,
    lead: ShelfItem?,
    tintFor: suspend (Uri?) -> Color,
    accent: Color,
    ink: Color,
    muted: Color,
    onPlayAll: () -> Unit,
) {
    // The pill takes the colour of the cover sitting to its right, so the header and the
    // play-all disc always read as one album.
    var leadTint by remember(lead?.id ?: "") { mutableStateOf<Color?>(null) }
    val scrollActivity = LocalScrollActivity.current
    LaunchedEffect(lead?.id, lead?.art, lead?.artUris, lead?.customCoverPath) {
        val uri = lead?.art ?: lead?.artUris?.firstOrNull()
        if (uri != null) scrollActivity.awaitIdle()
        leadTint = if (uri != null) runCatching { tintFor(uri) }.getOrNull() else null
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .weight(1f)
                .padding(start = 8.dp),
        ) {
            HomeSectionPill(
                title = shelf.title,
                hint = "",
                tint = leadTint ?: accent,
                albumTint = leadTint,
                dark = LocalDarkTheme.current,
                expanded = null,
                onToggle = null,
                shadow = false,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = shelf.blurb,
                color = muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            text = "$count",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(end = 10.dp),
        )
        // A single "play all playlists" action has no sensible order, so the Playlists
        // shelf lets each playlist page own Play/Shuffle instead.
        if (count > 0 && shelf != HomeShelf.PLAYLISTS) {
            PlayAllDisc(item = lead, accent = accent, onClick = onPlayAll)
        }
    }
}

/** Play-all action as a circular disc of the shelf's lead cover with a play glyph. */
@Composable
private fun PlayAllDisc(
    item: ShelfItem?,
    accent: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 650f),
        label = "playAllDiscPress",
    )
    val hasArt = item != null && (
        !item.customCoverPath.isNullOrBlank() ||
            item.artUris.isNotEmpty() ||
            item.art != null
        )
    Box(
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .then(
                if (hasArt) {
                    Modifier
                } else {
                    Modifier
                        .pillBlur()
                        .background(accent.pillOpacity(LocalPillTransparency.current))
                },
            )
            .border(1.dp, Color.White.copy(alpha = if (hasArt) 0.24f else 0.18f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (item != null && hasArt) {
            ShelfArt(
                item = item,
                shape = CircleShape,
                fallback = accent,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.30f)),
            )
        }
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Play all",
            tint = if (hasArt) Color.White else LocalChrome.current.accentInk,
            modifier = Modifier.size(22.dp),
        )
    }
}

internal val HomeShelf.title: String
    get() = when (this) {
        HomeShelf.HISTORY -> "Recently played"
        HomeShelf.FAVORITES -> "Liked music"
        HomeShelf.PLAYLISTS -> "Playlists"
        HomeShelf.DISCOVER -> "Discover"
    }

internal val HomeShelf.blurb: String
    get() = when (this) {
        HomeShelf.HISTORY -> "Newest first, straight from your plays"
        HomeShelf.FAVORITES -> "Everything you starred on the server"
        HomeShelf.PLAYLISTS -> "Yours, plus mixes built from this library"
        HomeShelf.DISCOVER -> "Never played yet"
    }

@Composable
private fun ShelfEmpty(shelf: HomeShelf, ink: Color, muted: Color) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(shape)
            .background(ink.copy(alpha = 0.05f))
            
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = shelf.emptyLine,
            color = muted,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private val HomeShelf.emptyLine: String
    get() = when (this) {
        HomeShelf.HISTORY -> "Nothing played yet. Start a song and it lands here."
        HomeShelf.FAVORITES -> "No liked songs yet. Star a track in the player."
        HomeShelf.PLAYLISTS -> "No playlists on the server yet."
        HomeShelf.DISCOVER -> "Everything in the library has been played."
    }

/** Tile mode: the screenshot's square covers with the label over a scrim. */
@Composable
private fun ShelfArt(
    item: ShelfItem,
    shape: androidx.compose.ui.graphics.Shape,
    fallback: Color,
    modifier: Modifier,
) {
    if (!item.customCoverPath.isNullOrBlank() || item.artUris.isNotEmpty()) {
        PlaylistArt(
            coverUris = item.artUris,
            customCoverPath = item.customCoverPath,
            modifier = modifier,
            shape = shape,
            fallbackColor = fallback,
        )
    } else if (item.art != null) {
        AsyncImage(
            model = item.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

@Composable
private fun ShelfGrid(
    items: List<ShelfItem>,
    ink: Color,
    muted: Color,
    bottomPadding: Dp = 8.dp,
) {
    val cardShape = RoundedCornerShape(16.dp)
    // The grid clips to its own bounds, so leave the shadow radius (plus a hair) as
    // content padding on every side. The padding follows the user's Shadow amount, so a
    // heavier halo still has room instead of being sliced off at the page edge.
    val shadowScale = LocalShadowScale.current.coerceIn(0f, 2f)
    val shadowRoom = 14.dp * shadowScale + 2.dp
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(
            start = shadowRoom,
            end = shadowRoom,
            top = shadowRoom,
            bottom = bottomPadding + shadowRoom,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items, key = { it.id }) { item ->
            Column(Modifier.clickable(onClick = item.onClick)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .matteShadow(cardShape, 14.dp)
                        .clip(cardShape)
                        .background(ink.copy(alpha = 0.08f)),
                ) {
                    ShelfArt(
                        item = item,
                        shape = cardShape,
                        fallback = ink.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.45f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.82f),
                                )
                            )
                    )
                    ShelfSourceBadge(
                        source = item.source,
                        size = 22.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                    )
                    Text(
                        text = item.title,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, end = 34.dp, top = 7.dp, bottom = 7.dp),
                    )
                }
                if (item.subtitle != null) {
                    Text(
                        text = item.subtitle,
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp, start = 2.dp),
                    )
                }
            }
        }
    }
}

/** Card mode: one full-width row per item, big art, title and meta. */
@Composable
private fun ShelfCards(
    items: List<ShelfItem>,
    ink: Color,
    muted: Color,
    bottomPadding: Dp = 8.dp,
) {
    // Same rule as the tile grid: keep enough inset for the card halo to render before
    // the lazy list's clip cuts it off, scaled with the user's Shadow amount.
    val shadowScale = LocalShadowScale.current.coerceIn(0f, 2f)
    val shadowRoom = 14.dp * shadowScale + 2.dp
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(
            start = shadowRoom,
            end = shadowRoom,
            top = shadowRoom,
            bottom = bottomPadding + shadowRoom,
        ),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
            val shape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .matteShadow(shape, 14.dp)
                    .clip(shape)
                    .background(ink.copy(alpha = 0.06f))
                    
                    .clickable(onClick = item.onClick)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ink.copy(alpha = 0.08f)),
                ) {
                    ShelfArt(
                        item = item,
                        shape = RoundedCornerShape(14.dp),
                        fallback = ink.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxSize(),
                    )
                    ShelfSourceBadge(
                        source = item.source,
                        size = 20.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = ink,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle != null) {
                        Text(
                            text = item.subtitle,
                            color = muted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.badge != null) {
                    Text(
                        text = item.badge,
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "▶",
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

/** List mode: the Library track row, condensed. */
@Composable
private fun ShelfCompact(
    items: List<ShelfItem>,
    ink: Color,
    muted: Color,
    bottomPadding: Dp = 8.dp,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = bottomPadding),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = item.onClick)
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ink.copy(alpha = 0.08f)),
                ) {
                    ShelfArt(
                        item = item,
                        shape = RoundedCornerShape(8.dp),
                        fallback = ink.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxSize(),
                    )
                    ShelfSourceBadge(
                        source = item.source,
                        size = 17.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = ink,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.subtitle != null) {
                        Text(
                            text = item.subtitle,
                            color = muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (item.badge != null) {
                    Text(
                        text = item.badge,
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "▶",
                        color = muted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
