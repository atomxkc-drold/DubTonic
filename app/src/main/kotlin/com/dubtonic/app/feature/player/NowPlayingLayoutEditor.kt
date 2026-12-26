package com.dubtonic.app.feature.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.sin
import com.dubtonic.app.domain.settings.NowPlayingLayout
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.DownloadStyleIcon
import com.dubtonic.app.ui.icons.LyricsStyleIcon
import com.dubtonic.app.ui.icons.MoreStyleIcon
import com.dubtonic.app.ui.icons.PlaylistStyleIcon
import com.dubtonic.app.ui.theme.PillShape
import kotlin.math.roundToInt

private val SectionCardHeight = 104.dp
private val SectionGap = 10.dp
private val ChipWidth = 54.dp
private val ChipGap = 6.dp

/**
 * The Now Playing layout studio.
 *
 * Everything is intentionally constrained: cards are a vertical stack, and chips inside a
 * card are a single horizontal row. A drop always snaps to one of those slots, so the
 * result keeps the screen's spacing instead of becoming a free canvas.
 */
@Composable
internal fun NowPlayingLayoutEditor(
    layout: NowPlayingLayout,
    artSize: Int,
    onLayoutChange: (NowPlayingLayout) -> Unit,
    onArtSize: (Int) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val chrome = LocalChrome.current
    val density = LocalDensity.current
    val appear = remember { Animatable(0f) }
    var draggedSection by remember { mutableStateOf<String?>(null) }
    var sectionDragY by remember { mutableFloatStateOf(0f) }
    var draggedItem by remember { mutableStateOf<String?>(null) }
    var draggedGroup by remember { mutableStateOf<String?>(null) }
    var itemDragX by remember { mutableFloatStateOf(0f) }
    var itemDragY by remember { mutableFloatStateOf(0f) }
    var showActionPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        appear.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    val sectionStepPx = with(density) { (SectionCardHeight + SectionGap).toPx() }
    val chipStepPx = with(density) { (ChipWidth + ChipGap).toPx() }

    fun commitSectionDrag(section: String) {
        val from = layout.sections.indexOf(section)
        if (from < 0) return
        val shift = (sectionDragY / sectionStepPx).roundToInt()
        val to = (from + shift).coerceIn(0, layout.sections.lastIndex)
        if (to != from) {
            val next = layout.sections.toMutableList().apply { add(to, removeAt(from)) }
            onLayoutChange(layout.copy(sections = next))
        }
        draggedSection = null
        sectionDragY = 0f
    }

    fun moveControl(fromGroup: String, toGroup: String, item: String) {
        if (item == "more") return
        val sourceList = if (fromGroup == "actions") layout.actions else layout.transport
        if (item !in sourceList) return
        val targetList = (if (toGroup == "actions") layout.actions else layout.transport)
            .toMutableList()
        val source = sourceList.toMutableList().apply { remove(item) }
        targetList.add(item)
        if (targetList.size > 5) {
            // Keep both rows at five: the oldest item in the destination falls back into
            // the source row. More is pinned and is never displaced.
            val index = targetList.indexOfFirst { it != "more" && it != item }
            if (index >= 0) source.add(targetList.removeAt(index))
        }
        val actions = if (fromGroup == "actions") source else targetList
        val transport = if (fromGroup == "actions") targetList else source
        onLayoutChange(layout.copy(actions = actions, transport = transport))
    }

    fun commitItemDrag(group: String, item: String) {
        val verticalThreshold = with(density) { 58.dp.toPx() }
        if (group == "actions" && itemDragY > verticalThreshold) {
            moveControl("actions", "transport", item)
            draggedItem = null
            draggedGroup = null
            itemDragX = 0f
            itemDragY = 0f
            return
        }
        if (group == "transport" && itemDragY < -verticalThreshold) {
            moveControl("transport", "actions", item)
            draggedItem = null
            draggedGroup = null
            itemDragX = 0f
            itemDragY = 0f
            return
        }
        val current = when (group) {
            "title" -> layout.title
            "badges" -> layout.badges
            "actions" -> layout.actions
            else -> layout.transport
        }
        val from = current.indexOf(item)
        if (from < 0) return
        val shift = (itemDragX / chipStepPx).roundToInt()
        val to = (from + shift).coerceIn(0, current.lastIndex)
        if (to != from) {
            val next = current.toMutableList().apply { add(to, removeAt(from)) }
            onLayoutChange(
                when (group) {
                    "title" -> layout.copy(title = next)
                    "badges" -> layout.copy(badges = next)
                    "actions" -> layout.copy(actions = next)
                    else -> layout.copy(transport = next)
                },
            )
        }
        draggedItem = null
        draggedGroup = null
        itemDragX = 0f
        itemDragY = 0f
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = appear.value.coerceIn(0f, 1f)
                alpha = p
                translationY = (1f - p) * 28.dp.toPx()
            }
            .background(chrome.base.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Swallow stray taps/drags in the gaps so the lifted player behind cannot be pulled.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        )
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "EDIT LAYOUT",
                        color = chrome.ink,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                    )
                    Text(
                        text = "Drag cards up or down, and chips inside their row. Every drop " +
                            "snaps to a slot — nothing floats free.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                TextButton(onClick = onReset) {
                    Text("Reset", color = chrome.muted)
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = onClose,
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = chrome.accent,
                        contentColor = chrome.accentInk,
                    ),
                ) {
                    Text("Done")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(SectionGap),
            ) {
                ArtSizeCard(
                    artSize = artSize,
                    onArtSize = onArtSize,
                    appear = appear.value,
                    index = 0,
                )

                LooksCard(
                    layout = layout,
                    onLayoutChange = onLayoutChange,
                    appear = appear.value,
                    index = 1,
                )

                layout.sections.forEachIndexed { index, section ->
                    val wave = waveProgress(appear.value, index + 2)
                    LayoutCard(
                        section = section,
                        layout = layout,
                        dragging = draggedSection == section,
                        dragOffset = if (draggedSection == section) sectionDragY else 0f,
                        wave = wave,
                        draggedItem = draggedItem,
                        draggedGroup = draggedGroup,
                        itemDragX = itemDragX,
                        itemDragY = itemDragY,
                        onSectionDragStart = {
                            draggedSection = section
                            sectionDragY = 0f
                        },
                        onSectionDrag = { amount -> sectionDragY += amount },
                        onSectionDragEnd = { commitSectionDrag(section) },
                        onSectionDragCancel = {
                            draggedSection = null
                            sectionDragY = 0f
                        },
                        onItemDragStart = { group, item ->
                            draggedGroup = group
                            draggedItem = item
                            itemDragX = 0f
                            itemDragY = 0f
                        },
                        onItemDrag = { x, y ->
                            itemDragX += x
                            itemDragY += y
                        },
                        onItemDragEnd = { group, item -> commitItemDrag(group, item) },
                        onItemDragCancel = {
                            draggedGroup = null
                            draggedItem = null
                            itemDragX = 0f
                            itemDragY = 0f
                        },
                        onAddAction = if (section == "actions") {
                            { showActionPicker = true }
                        } else {
                            null
                        },
                    )
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showActionPicker) {
        ActionPickerDialog(
            selected = layout.actions,
            onDismiss = { showActionPicker = false },
            onPick = { item ->
                showActionPicker = false
                val updated = layout.actions.toMutableList()
                if (updated.size >= 5) {
                    val removable = updated.indexOfLast { it != "more" }
                    if (removable >= 0) updated.removeAt(removable)
                }
                updated.add(item)
                onLayoutChange(
                    layout.copy(
                        actions = updated,
                        transport = layout.transport - item,
                    ),
                )
            },
        )
    }
}

private fun waveProgress(appear: Float, index: Int): Float =
    ((appear - index * 0.055f) / 0.72f).coerceIn(0f, 1f)

@Composable
private fun LayoutCard(
    section: String,
    layout: NowPlayingLayout,
    dragging: Boolean,
    dragOffset: Float,
    wave: Float,
    draggedItem: String?,
    draggedGroup: String?,
    itemDragX: Float,
    itemDragY: Float,
    onSectionDragStart: () -> Unit,
    onSectionDrag: (Float) -> Unit,
    onSectionDragEnd: () -> Unit,
    onSectionDragCancel: () -> Unit,
    onItemDragStart: (String, String) -> Unit,
    onItemDrag: (Float, Float) -> Unit,
    onItemDragEnd: (String, String) -> Unit,
    onItemDragCancel: () -> Unit,
    onAddAction: (() -> Unit)?,
) {
    val chrome = LocalChrome.current
    val accent = chrome.accent
    val shape = RoundedCornerShape(22.dp)
    val title = when (section) {
        "title" -> "TITLE ROW"
        "subtitle" -> "ARTIST · ALBUM"
        "badges" -> "BADGES & STATUS"
        "scrubber" -> when (layout.seekStyle) {
            "LINE" -> "LINE SEEK"
            "BARS" -> "BAR SEEK"
            "DOTS" -> "DOT SEEK"
            "STEPS" -> "STEP SEEK"
            "WAVY" -> "WAVY SEEK"
            else -> "WAVEFORM"
        }
        "actions" -> "QUICK ACTIONS"
        "transport" -> "TRANSPORT"
        else -> "VISUALIZER"
    }
    val hint = when (section) {
        "title" -> "title + lyrics"
        "subtitle" -> "links to artist and album"
        "badges" -> "quality, latency, info"
        "scrubber" -> "seek bar and clocks"
        "actions" -> "edit · save · playlist · output · more"
        "transport" -> "queue · prev · play · next · heart"
        else -> "beat spectrum"
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(SectionCardHeight)
            .zIndex(if (dragging) 2f else 0f)
            .graphicsLayer {
                val lift = if (dragging) dragOffset else 0f
                translationY = (1f - wave) * 22.dp.toPx() + lift
                val scale = 0.94f + 0.06f * wave + if (dragging) 0.02f else 0f
                scaleX = scale
                scaleY = scale
                alpha = wave
            }
            .clip(shape)
            .background(chrome.ink.copy(alpha = if (dragging) 0.08f else 0.045f))
            .drawBehind {
                drawRoundRect(
                    color = accent.copy(alpha = if (dragging) 0.85f else 0.30f),
                    style = Stroke(
                        width = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f)),
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx()),
                )
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(section) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onSectionDragStart() },
                            onDragEnd = { onSectionDragEnd() },
                            onDragCancel = { onSectionDragCancel() },
                            onDrag = { change, amount ->
                                change.consume()
                                onSectionDrag(amount.y)
                            },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DragGrip(tint = accent)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = chrome.ink,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = hint,
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                }
                if (onAddAction != null) {
                    Text(
                        text = "+ ADD",
                        color = accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        modifier = Modifier
                            .clickable { onAddAction() }
                            .padding(end = 8.dp),
                    )
                }
                Text(
                    text = if (dragging) "MOVING" else "HOLD TO MOVE",
                    color = if (dragging) accent else chrome.muted.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            when (section) {
                "title" -> {
                    DraggableChips(
                        group = "title",
                        items = layout.title,
                        labels = mapOf("title" to "TITLE", "lyrics" to "LYRICS"),
                        draggedItem = draggedItem,
                        draggedGroup = draggedGroup,
                        dragX = itemDragX,
                        dragY = itemDragY,
                        onStart = onItemDragStart,
                        onDrag = onItemDrag,
                        onEnd = onItemDragEnd,
                        onCancel = onItemDragCancel,
                    )
                }
                "actions" -> {
                    DraggableChips(
                        group = "actions",
                        items = layout.actions,
                        labels = mapOf(
                            "edit" to "EDIT",
                            "ffmpeg" to "LYRICS",
                            "lyrics" to "LYRICS",
                            "download" to "SAVE",
                            "playlist" to "PLAYLIST",
                            "device" to "OUTPUT",
                            "more" to "MORE",
                            "mix" to "MIX",
                            "favorite" to "FAVORITE",
                        ),
                        draggedItem = draggedItem,
                        draggedGroup = draggedGroup,
                        dragX = itemDragX,
                        dragY = itemDragY,
                        onStart = onItemDragStart,
                        onDrag = onItemDrag,
                        onEnd = onItemDragEnd,
                        onCancel = onItemDragCancel,
                    )
                }
                "transport" -> {
                    DraggableChips(
                        group = "transport",
                        items = layout.transport,
                        labels = mapOf(
                            "queue" to "QUEUE",
                            "prev" to "PREV",
                            "play" to "PLAY",
                            "next" to "NEXT",
                            "heart" to "HEART",
                        ),
                        draggedItem = draggedItem,
                        draggedGroup = draggedGroup,
                        dragX = itemDragX,
                        dragY = itemDragY,
                        onStart = onItemDragStart,
                        onDrag = onItemDrag,
                        onEnd = onItemDragEnd,
                        onCancel = onItemDragCancel,
                    )
                }
                "badges" -> {
                    DraggableChips(
                        group = "badges",
                        items = layout.badges,
                        labels = mapOf(
                            "quality" to "QUALITY",
                            "ring" to "RING",
                            "ping" to "PING",
                            "info" to "INFO",
                            "share" to "SHARE",
                        ),
                        draggedItem = draggedItem,
                        draggedGroup = draggedGroup,
                        dragX = itemDragX,
                        dragY = itemDragY,
                        onStart = onItemDragStart,
                        onDrag = onItemDrag,
                        onEnd = onItemDragEnd,
                        onCancel = onItemDragCancel,
                    )
                }
                "scrubber" -> ScrubberPreview(layout.seekStyle)
                "visualizer" -> SpectrumPreview()
                else -> PreviewPill("ARTIST · ALBUM")
            }
        }
    }
}

@Composable
private fun DraggableChips(
    group: String,
    items: List<String>,
    labels: Map<String, String>,
    draggedItem: String?,
    draggedGroup: String?,
    dragX: Float,
    dragY: Float,
    onStart: (String, String) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onEnd: (String, String) -> Unit,
    onCancel: () -> Unit,
) {
    val chrome = LocalChrome.current
    Row(horizontalArrangement = Arrangement.spacedBy(ChipGap)) {
        items.forEach { item ->
            val active = draggedGroup == group && draggedItem == item
            Box(
                modifier = Modifier
                    .width(ChipWidth)
                    .height(40.dp)
                    .zIndex(if (active) 1f else 0f)
                    .graphicsLayer {
                        translationX = if (active) dragX else 0f
                        translationY = if (active) dragY else 0f
                        scaleX = if (active) 1.06f else 1f
                        scaleY = if (active) 1.06f else 1f
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (active) {
                            chrome.accent.copy(alpha = 0.24f)
                        } else {
                            chrome.ink.copy(alpha = 0.055f)
                        },
                    )
                    .border(
                        1.dp,
                        if (active) chrome.accent.copy(alpha = 0.8f) else chrome.ink.copy(alpha = 0.10f),
                        RoundedCornerShape(14.dp),
                    )
                    .pointerInput(group, item) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onStart(group, item) },
                            onDragEnd = { onEnd(group, item) },
                            onDragCancel = onCancel,
                            onDrag = { change, amount ->
                                change.consume()
                                onDrag(amount.x, amount.y)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labels[item] ?: item.uppercase(),
                    color = if (active) chrome.accent else chrome.ink,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PreviewPill(text: String) {
    val chrome = LocalChrome.current
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
        )
    }
}

@Composable
private fun ScrubberPreview(style: String) {
    when (style) {
        "LINE" -> {
            val chrome = LocalChrome.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(0.58f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(chrome.accent),
                )
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(chrome.accent),
                )
                Box(
                    Modifier
                        .weight(0.42f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(chrome.ink.copy(alpha = 0.16f)),
                )
            }
        }
        "BARS" -> {
            val chrome = LocalChrome.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(36) { index ->
                    val fraction = (index + 1) / 36f
                    Box(
                        Modifier
                            .weight(1f)
                            .height((6 + (index * 7) % 18).dp)
                            .clip(CircleShape)
                            .background(
                                if (fraction <= 0.58f) chrome.accent
                                else chrome.ink.copy(alpha = 0.20f),
                            ),
                    )
                }
            }
        }
        "DOTS" -> {
            val chrome = LocalChrome.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                repeat(26) { index ->
                    val active = (index + 0.5f) / 26f <= 0.58f
                    Box(
                        Modifier
                            .size(if (active) 8.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) chrome.accent else chrome.ink.copy(alpha = 0.22f),
                            ),
                    )
                }
            }
        }
        "STEPS" -> {
            val chrome = LocalChrome.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                repeat(30) { index ->
                    val fraction = (index + 1) / 30f
                    Box(
                        Modifier
                            .weight(1f)
                            .height((6 + index * 22 / 29).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if (fraction <= 0.58f) chrome.accent
                                else chrome.ink.copy(alpha = 0.18f),
                            ),
                    )
                }
            }
        }
        "WAVY" -> {
            val chrome = LocalChrome.current
            Canvas(Modifier.fillMaxWidth().height(32.dp).padding(top = 4.dp)) {
                val mid = size.height / 2f
                val amp = size.height * 0.24f
                val path = Path()
                for (index in 0..96) {
                    val t = index / 96f
                    val x = size.width * t
                    val y = mid + sin(t * 4.5f * 2f * PI.toFloat()) * amp
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = chrome.ink.copy(alpha = 0.28f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
                clipRect(right = size.width * 0.58f) {
                    drawPath(
                        path = path,
                        color = chrome.accent,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
        else -> WavePreview()
    }
}

@Composable
private fun WavePreview() {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(28) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height((6 + (index * 7) % 14).dp)
                    .clip(CircleShape)
                    .background(chrome.ink.copy(alpha = 0.28f)),
            )
        }
    }
}

@Composable
private fun SpectrumPreview() {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(36) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height((4 + (index * 11) % 18).dp)
                    .background(
                        chrome.accent.copy(alpha = 0.18f + 0.35f * ((index % 5) / 5f)),
                        CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun ArtSizeCard(
    artSize: Int,
    onArtSize: (Int) -> Unit,
    appear: Float,
    index: Int,
) {
    val chrome = LocalChrome.current
    val wave = waveProgress(appear, index)
    Box(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .graphicsLayer {
                translationY = (1f - wave) * 22.dp.toPx()
                val scale = 0.94f + 0.06f * wave
                scaleX = scale
                scaleY = scale
                alpha = wave
            }
            .clip(RoundedCornerShape(22.dp))
            .background(chrome.ink.copy(alpha = 0.045f))
            .border(1.dp, chrome.ink.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "ALBUM ART",
                    color = chrome.ink,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "FIXED · SIZE",
                    color = chrome.muted.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "SMALL", 1 to "MEDIUM", 2 to "LARGE").forEach { (size, label) ->
                    val selected = artSize == size
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(
                                if (selected) chrome.accent else chrome.ink.copy(alpha = 0.06f),
                            )
                            .clickable { onArtSize(size) }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (selected) chrome.accentInk else chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DragGrip(tint: androidx.compose.ui.graphics.Color) {
    androidx.compose.foundation.Canvas(Modifier.size(12.dp, 18.dp)) {
        val dot = 1.1.dp.toPx()
        val gap = 4.dp.toPx()
        for (row in 0..2) {
            for (col in 0..1) {
                drawCircle(
                    color = tint.copy(alpha = 0.55f),
                    radius = dot,
                    center = androidx.compose.ui.geometry.Offset(
                        x = if (col == 0) gap else size.width - gap,
                        y = gap + row * (size.height - gap * 2f) / 2f,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LooksCard(
    layout: NowPlayingLayout,
    onLayoutChange: (NowPlayingLayout) -> Unit,
    appear: Float,
    index: Int,
) {
    val chrome = LocalChrome.current
    val wave = waveProgress(appear, index)
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = (1f - wave) * 22.dp.toPx()
                val scale = 0.94f + 0.06f * wave
                scaleX = scale
                scaleY = scale
                alpha = wave
            }
            .clip(RoundedCornerShape(22.dp))
            .background(chrome.ink.copy(alpha = 0.045f))
            .border(1.dp, chrome.ink.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "LOOKS",
                color = chrome.ink,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "SEEKBAR + ICONS",
                color = chrome.muted.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "SEEKBAR",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                modifier = Modifier.width(58.dp),
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    "WAVEFORM" to "Waveform",
                    "LINE" to "Line",
                    "BARS" to "Bars",
                    "DOTS" to "Dots",
                    "STEPS" to "Steps",
                    "WAVY" to "Wavy",
                ).forEach { (value, label) ->
                    LookChip(
                        label = label,
                        selected = layout.seekStyle == value,
                        onClick = { onLayoutChange(layout.copy(seekStyle = value)) },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "TRANSPORT",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                modifier = Modifier.width(58.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ARC" to "Arc ring",
                    "CLASSIC" to "Classic row",
                ).forEach { (value, label) ->
                    LookChip(
                        label = label,
                        selected = layout.transportStyle == value,
                        onClick = { onLayoutChange(layout.copy(transportStyle = value)) },
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "FAVORITE",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.sp,
                modifier = Modifier.width(58.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "HEART" to "Heart",
                    "THUMBS_UP" to "Thumbs up",
                ).forEach { (value, label) ->
                    LookChip(
                        label = label,
                        selected = layout.favoriteStyle == value,
                        onClick = { onLayoutChange(layout.copy(useDefaultIcons = false, favoriteStyle = value)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GlyphChoicesRow(
    label: String,
    styles: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    glyph: @Composable (String) -> Unit,
) {
    val chrome = LocalChrome.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            modifier = Modifier.width(58.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            styles.forEach { style ->
                val isSelected = selected == style
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, chrome.accent, CircleShape)
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(style) },
                    contentAlignment = Alignment.Center,
                ) {
                    glyph(style)
                }
            }
        }
    }
}

@Composable
private fun LookChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val chrome = LocalChrome.current
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (selected) chrome.accent else chrome.ink.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            color = if (selected) chrome.accentInk else chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun ActionPickerDialog(
    selected: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    val labels = mapOf(
        "edit" to "Edit metadata",
        "ffmpeg" to "Lyrics",
        "download" to "Save / download",
        "playlist" to "Add to playlist",
        "device" to "Output device",
        "mix" to "Start a mix",
        "lyrics" to "Lyrics",
        "queue" to "Up next",
        "favorite" to "Favorite",
        "prev" to "Previous",
        "play" to "Play / pause",
        "next" to "Next",
        "heart" to "Heart",
    )
    val available = NowPlayingLayout.ControlCatalog
        .filter { it !in selected && it != "more" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add an action") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "The row keeps five. Adding one replaces the last action that " +
                        "is not More.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                available.forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(item) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = labels[item] ?: item.replaceFirstChar { it.uppercase() },
                            color = chrome.ink,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (available.isEmpty()) {
                    Text(
                        text = "All actions are already in the row.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
    )
}
