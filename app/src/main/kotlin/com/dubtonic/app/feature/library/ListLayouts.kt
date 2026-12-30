package com.dubtonic.app.feature.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.ListLayoutSettings
import com.dubtonic.app.feature.player.PlayingBars
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.pillOpacity

/** Per-category list layouts from Settings, provided once at the navigation root. */
val LocalListLayouts = staticCompositionLocalOf { ListLayoutSettings() }

@Composable
internal fun listLayoutFor(category: AppListCategory): AppListLayout =
    LocalListLayouts.current.layoutFor(category)

@Composable
internal fun listGridColumnsFor(category: AppListCategory): Int =
    LocalListLayouts.current.gridColumnsFor(category)

/** Number of items a row holds for a layout: 2 for Cards, 2–4 for Grid, 1 otherwise. */
internal fun columnCount(layout: AppListLayout, gridColumns: Int): Int = when (layout) {
    AppListLayout.CARDS -> 2
    AppListLayout.GRID -> gridColumns.coerceIn(
        ListLayoutSettings.MIN_GRID_COLUMNS,
        ListLayoutSettings.MAX_GRID_COLUMNS,
    )
    else -> 1
}

/**
 * LazyColumn item index for an item at [itemIndex] in the source list. Card and grid
 * layouts chunk several items into one lazy row, so a grid tile's scroll target is its
 * containing row, not the raw item position.
 */
fun listRowIndexFor(
    itemIndex: Int,
    layout: AppListLayout,
    gridColumns: Int = ListLayoutSettings.DEFAULT_GRID_COLUMNS,
): Int {
    if (itemIndex <= 0) return 0
    val columns = columnCount(layout, gridColumns)
    return if (columns <= 1) itemIndex else itemIndex / columns
}

/**
 * Emits [items] into a LazyColumn in the chosen layout. Cards and Grid are chunked into
 * equal-width rows so every screen can keep its own header items and LazyColumn, instead of
 * swapping to a second scrolling container.
 */
fun <T> LazyListScope.listLayoutItems(
    items: List<T>,
    layout: AppListLayout,
    gridColumns: Int = ListLayoutSettings.DEFAULT_GRID_COLUMNS,
    itemKey: (T) -> Any,
    itemContent: @Composable (item: T, layout: AppListLayout) -> Unit,
) {
    if (items.isEmpty()) return
    val columns = columnCount(layout, gridColumns)
    if (columns <= 1) {
        items(
            count = items.size,
            key = { index -> itemKey(items[index]) },
        ) { index -> itemContent(items[index], layout) }
        return
    }
    val rows = items.chunked(columns)
    items(
        count = rows.size,
        key = { index -> rows[index].joinToString("|") { itemKey(it).toString() } },
    ) { index ->
        val row = rows[index]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 4) 6.dp else 10.dp),
        ) {
            row.forEach { item ->
                Box(Modifier.weight(1f)) {
                    itemContent(item, layout)
                }
            }
            repeat(columns - row.size) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun listSurface(alpha: Float = 1f): androidx.compose.ui.graphics.Color {
    val fill = PillBase.pillOpacity(LocalPillTransparency.current)
    return if (alpha >= 1f) fill else fill.copy(alpha = fill.alpha * alpha)
}

@Composable
internal fun ListPlayBadge(
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
) {
    val chrome = LocalChrome.current
    FilledIconButton(
        onClick = onPlay,
        modifier = modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = chrome.accent,
            contentColor = chrome.accentInk,
        ),
    ) {
        Icon(
            imageVector = Icons.Filled.PlayArrow,
            contentDescription = "Play",
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

/**
 * Compact list row: 34 dp artwork, one title line and one small subtitle line, minimal
 * padding. Meant for long libraries scanned quickly.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactListRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    playing: Boolean = false,
    leading: @Composable () -> Unit,
    badge: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(listSurface())
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    PlayingBars()
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = title,
                    color = if (playing) chrome.accent else chrome.ink,
                    style = MaterialTheme.typography.titleSmall,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = chrome.ink.copy(alpha = 0.58f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null) {
            Spacer(Modifier.width(6.dp))
            badge()
        }
        if (trailing != null) {
            Spacer(Modifier.width(2.dp))
            trailing()
        }
    }
}

/**
 * Detailed list row: larger artwork, three text levels and room for badges/actions. Still
 * a full-width list row, distinct from the taller raised Detailed Card.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailedListRow(
    title: String,
    subtitle: String?,
    detail: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    playing: Boolean = false,
    leading: @Composable () -> Unit,
    badge: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(listSurface())
            .border(
                width = 1.dp,
                color = chrome.ink.copy(alpha = 0.08f),
                shape = RoundedCornerShape(22.dp),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) { leading() }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    PlayingBars()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    color = if (playing) chrome.accent else chrome.ink,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null) {
                    Spacer(Modifier.width(6.dp))
                    badge()
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = chrome.ink.copy(alpha = 0.68f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    color = chrome.ink.copy(alpha = 0.52f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/** Small raised card: square artwork on top, title and one subtitle line below. */
@Composable
fun ListCard(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    playing: Boolean = false,
    onPlay: (() -> Unit)? = null,
    artShape: Shape = RoundedCornerShape(16.dp),
    art: @Composable (Modifier) -> Unit,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(listSurface())
            .border(
                width = 1.dp,
                color = chrome.ink.copy(alpha = 0.06f),
                shape = RoundedCornerShape(22.dp),
            )
            .combinedClickableCompat(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            art(Modifier.fillMaxSize().clip(artShape))
            if (onPlay != null) {
                ListPlayBadge(
                    onPlay = onPlay,
                    size = 28.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp),
                )
            }
            if (playing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(chrome.base.copy(alpha = 0.82f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    PlayingBars()
                }
            }
        }
        Spacer(Modifier.size(7.dp))
        Text(
            text = title,
            color = if (playing) chrome.accent else chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = chrome.ink.copy(alpha = 0.6f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/**
 * Detailed card: wider raised surface with larger artwork (88 dp), title, subtitle,
 * metadata line and action slot.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListDetailedCard(
    title: String,
    subtitle: String?,
    detail: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    playing: Boolean = false,
    leading: @Composable () -> Unit,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(listSurface())
            .border(
                width = 1.dp,
                color = chrome.ink.copy(alpha = 0.10f),
                shape = RoundedCornerShape(26.dp),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) { leading() }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    PlayingBars()
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = title,
                    color = if (playing) chrome.accent else chrome.ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = chrome.ink.copy(alpha = 0.70f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    color = chrome.ink.copy(alpha = 0.55f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/** Grid tile: square artwork with a one-line caption below, no card surface. */
@Composable
fun ListGridTile(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    playing: Boolean = false,
    onPlay: (() -> Unit)? = null,
    showSubtitle: Boolean = true,
    artShape: Shape = RoundedCornerShape(16.dp),
    art: @Composable (Modifier) -> Unit,
) {
    val chrome = LocalChrome.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickableCompat(onClick = onClick)
            .padding(bottom = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            art(Modifier.fillMaxSize().clip(artShape))
            if (onPlay != null) {
                ListPlayBadge(
                    onPlay = onPlay,
                    size = 26.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                )
            }
            if (playing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(chrome.base.copy(alpha = 0.82f))
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                ) {
                    PlayingBars()
                }
            }
        }
        Spacer(Modifier.size(5.dp))
        Text(
            text = title,
            color = if (playing) chrome.accent else chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (showSubtitle && !subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = chrome.ink.copy(alpha = 0.58f),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier =
    this.then(Modifier.clip(RoundedCornerShape(18.dp)).combinedClickable(onClick = onClick))
