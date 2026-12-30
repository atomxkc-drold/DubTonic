package com.dubtonic.app.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.domain.settings.EqualizerBand
import com.dubtonic.app.domain.settings.EqualizerSettings
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.MatteHeaderPill
import com.dubtonic.app.ui.components.MatteIconPill
import com.dubtonic.app.ui.components.mattePress
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class EqPreset(val name: String, val gains: List<Float>)

private val EqPresets = listOf(
    EqPreset("Flat", List(10) { 0f }),
    EqPreset("Rock", listOf(4f, 3f, 2f, 0f, -1f, 1f, 2f, 3f, 4f, 4f)),
    EqPreset("Pop", listOf(-1f, 1f, 3f, 4f, 3f, 1f, -1f, -1f, 0f, 1f)),
    EqPreset("Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f)),
    EqPreset("Classical", listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f)),
    EqPreset("Bass Boost", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)),
    EqPreset("Vocal", listOf(-2f, -1f, 0f, 1f, 3f, 4f, 3f, 1f, 0f, -1f)),
    EqPreset("Loudness", listOf(4f, 3f, 1f, 0f, -1f, 0f, 1f, 2f, 3f, 4f)),
)

/**
 * Matte frosted equalizer editor: live response curve, draggable band nodes, vertical
 * faders and one-tap presets. Updates preview through the same settings flow the audio
 * chain already listens to, throttled while a finger is down.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EqualizerSheet(
    settings: EqualizerSettings,
    onEnabledChange: (Boolean) -> Unit,
    onPreampChange: (Float) -> Unit,
    onBandsChange: (List<EqualizerBand>) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    compatibilityBypass: Boolean = false,
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var draftBands by remember { mutableStateOf(settings.bands) }
    var selectedBand by remember { mutableStateOf<Int?>(null) }
    var gestureActive by remember { mutableStateOf(false) }
    var throttleJob by remember { mutableStateOf<Job?>(null) }
    val commitBands by rememberUpdatedState(onBandsChange)
    val currentDraft by rememberUpdatedState(draftBands)

    LaunchedEffect(settings.bands) {
        if (!gestureActive) draftBands = settings.bands
    }

    fun preview(next: List<EqualizerBand>) {
        draftBands = next
        gestureActive = true
        throttleJob?.cancel()
        throttleJob = scope.launch {
            delay(110)
            commitBands(next)
        }
    }

    fun commit(next: List<EqualizerBand>) {
        draftBands = next
        gestureActive = false
        throttleJob?.cancel()
        throttleJob = null
        commitBands(next)
    }

    fun applyPreset(preset: EqPreset) {
        // Picking a preset should be audible straight away, even if the EQ was bypassed.
        if (!settings.enabled) onEnabledChange(true)
        val next = draftBands.mapIndexed { index, band ->
            band.copy(gainDb = preset.gains.getOrElse(index) { 0f })
        }
        commit(next)
    }

    fun updateBand(index: Int, gainDb: Float) {
        // Moving a fader also switches the EQ in, so a drag is never silently ignored.
        if (!settings.enabled) onEnabledChange(true)
        val next = currentDraft.mapIndexed { bandIndex, band ->
            if (bandIndex == index) band.copy(gainDb = gainDb) else band
        }
        selectedBand = index
        preview(next)
    }

    val activePreset = EqPresets.firstOrNull { preset ->
        draftBands.indices.all { index ->
            abs(draftBands[index].gainDb - preset.gains.getOrElse(index) { 0f }) < 0.26f
        }
    }?.name

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        containerColor = Color.Transparent,
        contentColor = chrome.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(chrome.ink.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 760.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MatteHeaderPill(text = "EQUALIZER", dark = chrome.dark)
                        MatteHeaderPill(
                            text = if (settings.enabled && !compatibilityBypass) "ON" else "BYPASSED",
                            dark = chrome.dark,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Parametric EQ",
                        color = chrome.ink,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                MatteIconPill(
                    icon = Icons.Filled.Close,
                    contentDescription = "Close equalizer",
                    onClick = onDismiss,
                    size = 42.dp,
                    contentColor = chrome.ink,
                    dark = chrome.dark,
                )
            }

            SwitchRow(
                title = "Enable equalizer",
                checked = settings.enabled,
                onCheckedChange = onEnabledChange,
                caption = when {
                    compatibilityBypass ->
                        "Audio compatibility mode is ON in Settings → Playback, which bypasses the equalizer. Turn it off to hear the EQ."
                    settings.enabled -> "Ten bands active in the live playback chain."
                    else -> "Bypassed. Picking a preset or moving a fader switches it on automatically."
                },
            )

            // Interactive response curve. Drag vertically on any node to change its gain.
            val shape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(chrome.ink.copy(alpha = 0.06f))
                    .border(1.dp, chrome.ink.copy(alpha = 0.10f), shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "RESPONSE CURVE",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = selectedBand?.let { index ->
                            val band = draftBands.getOrNull(index)
                            if (band == null) "" else "${formatEqHz(band.frequencyHz)} · ${
                                "%+.1f dB".format(band.gainDb)
                            }"
                        } ?: "DRAG A NODE",
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                EqCurve(
                    bands = draftBands,
                    selectedBand = selectedBand,
                    enabled = settings.enabled && !compatibilityBypass,
                    onSelect = { selectedBand = it },
                    onPreviewGain = ::updateBand,
                    onCommit = { index, gain ->
                        updateBand(index, gain)
                        commit(currentDraft)
                    },
                    onDragStateChange = { active ->
                        if (!active) {
                            gestureActive = false
                            val latest = currentDraft
                            throttleJob?.cancel()
                            throttleJob = null
                            commitBands(latest)
                        }
                    },
                )
            }

            // Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EqPresets.forEach { preset ->
                    ChromeChip(
                        label = preset.name,
                        selected = activePreset == preset.name,
                        onClick = { applyPreset(preset) },
                    )
                }
                ChromeChip(
                    label = "Reset",
                    selected = false,
                    onClick = {
                        onReset()
                        draftBands = com.dubtonic.app.domain.settings.DefaultEqualizerBands
                        gestureActive = false
                    },
                )
            }

            // Ten vertical faders in a horizontally scrollable strip.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(chrome.ink.copy(alpha = 0.05f))
                    .padding(vertical = 12.dp),
            ) {
                Text(
                    text = "BANDS",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    draftBands.forEachIndexed { index, band ->
                        BandFader(
                            band = band,
                            selected = selectedBand == index,
                            enabled = settings.enabled && !compatibilityBypass,
                            onPreviewGain = { gain -> updateBand(index, gain) },
                            onCommitGain = { gain ->
                                updateBand(index, gain)
                                commit(rememberCurrentBands(currentDraft, index, gain))
                            },
                            onRelease = {
                                gestureActive = false
                                val latest = currentDraft
                                throttleJob?.cancel()
                                throttleJob = null
                                commitBands(latest)
                            },
                        )
                    }
                }
            }

            SliderRow(
                title = "Preamp",
                value = settings.preampDb,
                valueText = "%+.1f dB".format(settings.preampDb),
                range = -12f..12f,
                onChange = onPreampChange,
                valueFormatter = { "%+.1f dB".format(it) },
            )
            Text(
                text = "Lower the preamp if boosted bands make the signal clip.",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
}

private fun rememberCurrentBands(
    bands: List<EqualizerBand>,
    index: Int,
    gain: Float,
): List<EqualizerBand> = bands.mapIndexed { bandIndex, band ->
    if (bandIndex == index) band.copy(gainDb = gain) else band
}

@Composable
private fun EqCurve(
    bands: List<EqualizerBand>,
    selectedBand: Int?,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    onPreviewGain: (Int, Float) -> Unit,
    onCommit: (Int, Float) -> Unit,
    onDragStateChange: (Boolean) -> Unit,
) {
    val chrome = LocalChrome.current
    val accent = if (enabled) chrome.accent else chrome.muted
    val bandsState by rememberUpdatedState(bands)
    val onPreviewState by rememberUpdatedState(onPreviewGain)
    val onCommitState by rememberUpdatedState(onCommit)
    val onSelectState by rememberUpdatedState(onSelect)
    val onDragState by rememberUpdatedState(onDragStateChange)
    val density = LocalDensity.current

    val bandFrequencies = remember(bands.size) {
        bands.map { it.frequencyHz.coerceAtLeast(20f) }
    }

    fun frequencyFraction(hz: Float): Float {
        val min = 20f
        val max = 20_000f
        return (log10(hz.coerceIn(min, max)) - log10(min)) / (log10(max) - log10(min))
    }

    fun gainAt(fraction: Float): Float {
        if (bandsState.isEmpty()) return 0f
        val positions = bandsState.map { frequencyFraction(it.frequencyHz) }
        if (fraction <= positions.first()) return bandsState.first().gainDb
        if (fraction >= positions.last()) return bandsState.last().gainDb
        for (index in 0 until positions.lastIndex) {
            val left = positions[index]
            val right = positions[index + 1]
            if (fraction in left..right) {
                val span = (right - left).coerceAtLeast(0.0001f)
                val t = ((fraction - left) / span).coerceIn(0f, 1f)
                val eased = (1f - cos(t * Math.PI.toFloat())) * 0.5f
                return bandsState[index].gainDb +
                    (bandsState[index + 1].gainDb - bandsState[index].gainDb) * eased
            }
        }
        return 0f
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(186.dp)
            .semantics {
                contentDescription = "Equalizer response curve. Drag a band node up or down."
            }
            .pointerInput(Unit) {
                val minHz = 20f
                val maxHz = 20_000f
                fun nearestBand(x: Float): Int {
                    val width = size.width.coerceAtLeast(1)
                    val fraction = (x / width).coerceIn(0f, 1f)
                    val hz = minHz * (maxHz / minHz).pow(fraction)
                    var best = 0
                    var bestDistance = Float.MAX_VALUE
                    bandsState.forEachIndexed { index, band ->
                        val distance = abs(log10(band.frequencyHz.coerceAtLeast(20f)) - log10(hz))
                        if (distance < bestDistance) {
                            bestDistance = distance
                            best = index
                        }
                    }
                    return best
                }
                fun gainFor(y: Float): Float {
                    val height = size.height.coerceAtLeast(1).toFloat()
                    val fraction = (y / height).coerceIn(0f, 1f)
                    val raw = 12f - fraction * 24f
                    return (raw * 2f).roundToInt() / 2f
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val index = nearestBand(down.position.x)
                    onSelectState(index)
                    onPreviewState(index, gainFor(down.position.y))
                    onDragState(true)
                    down.consume()
                    var lastY = down.position.y
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        lastY = change.position.y
                        onPreviewState(index, gainFor(lastY))
                        change.consume()
                    }
                    onCommitState(index, gainFor(lastY))
                    onDragState(false)
                }
            },
    ) {
        val width = size.width
        val height = size.height
        val gainRange = 24f
        fun yFor(gain: Float): Float =
            height * (1f - ((gain + 12f) / gainRange).coerceIn(0f, 1f))

        // Grid lines
        listOf(12f, 6f, 0f, -6f, -12f).forEach { gain ->
            drawLine(
                color = if (gain == 0f) {
                    chrome.ink.copy(alpha = 0.22f)
                } else {
                    chrome.ink.copy(alpha = 0.08f)
                },
                start = Offset(0f, yFor(gain)),
                end = Offset(width, yFor(gain)),
                strokeWidth = if (gain == 0f) 1.4.dp.toPx() else 1.dp.toPx(),
            )
        }
        bandFrequencies.forEach { hz ->
            val x = width * frequencyFraction(hz)
            drawLine(
                color = chrome.ink.copy(alpha = 0.06f),
                start = Offset(x, 0f),
                end = Offset(x, height),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Smooth response curve
        val path = Path()
        val fill = Path()
        val samples = 120
        val zeroY = yFor(0f)
        for (index in 0..samples) {
            val fraction = index / samples.toFloat()
            val x = width * fraction
            val y = yFor(gainAt(fraction))
            if (index == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, zeroY)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(width, zeroY)
        fill.close()
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.28f),
                    accent.copy(alpha = 0.03f),
                ),
                startY = 0f,
                endY = height,
            ),
        )
        drawPath(
            path = path,
            color = accent,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
        )

        // Band nodes
        bands.forEachIndexed { index, band ->
            val x = width * frequencyFraction(band.frequencyHz)
            val y = yFor(band.gainDb)
            val selected = selectedBand == index
            val radius = if (selected) 8.dp.toPx() else 5.5.dp.toPx()
            drawCircle(
                color = chrome.base,
                radius = radius + 2.dp.toPx(),
                center = Offset(x, y),
            )
            drawCircle(
                color = accent,
                radius = radius,
                center = Offset(x, y),
            )
            if (selected) {
                drawCircle(
                    color = accent.copy(alpha = 0.35f),
                    radius = radius + 5.dp.toPx(),
                    center = Offset(x, y),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun BandFader(
    band: EqualizerBand,
    selected: Boolean,
    enabled: Boolean,
    onPreviewGain: (Float) -> Unit,
    onCommitGain: (Float) -> Unit,
    onRelease: () -> Unit,
) {
    val chrome = LocalChrome.current
    val accent = if (enabled) chrome.accent else chrome.muted
    val trackHeight = 132.dp
    val trackHeightPx = with(LocalDensity.current) { trackHeight.toPx() }
    val currentGain by rememberUpdatedState(band.gainDb)
    val previewState by rememberUpdatedState(onPreviewGain)
    val commitState by rememberUpdatedState(onCommitGain)
    val releaseState by rememberUpdatedState(onRelease)
    val interaction = remember { MutableInteractionSource() }

    fun gainFor(y: Float): Float {
        val fraction = (y / trackHeightPx).coerceIn(0f, 1f)
        val raw = 12f - fraction * 24f
        return (raw * 2f).roundToInt() / 2f
    }

    Column(
        modifier = Modifier.width(42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "%+.0f".format(band.gainDb),
            color = if (selected) accent else chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(trackHeight)
                .mattePress(interaction, pressedScale = 0.98f)
                .clip(CircleShape)
                .background(
                    if (selected) accent.copy(alpha = 0.12f) else chrome.ink.copy(alpha = 0.04f),
                )
                .border(
                    width = 1.dp,
                    color = if (selected) accent.copy(alpha = 0.55f) else chrome.ink.copy(alpha = 0.10f),
                    shape = CircleShape,
                )
                .semantics {
                    contentDescription = "${formatEqHz(band.frequencyHz)} band, ${
                        "%+.1f".format(band.gainDb)
                    } decibels"
                }
                .pointerInput(Unit) {
                    fun update(y: Float) {
                        previewState(gainFor(y))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        update(down.position.y)
                        down.consume()
                        var lastY = down.position.y
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            lastY = change.position.y
                            update(lastY)
                            change.consume()
                        }
                        commitState(gainFor(lastY))
                        releaseState()
                    }
                },
        ) {
            Canvas(Modifier.fillMaxWidth().height(trackHeight)) {
                val width = size.width
                val height = size.height
                val centerY = height / 2f
                val y = height * (1f - ((band.gainDb + 12f) / 24f).coerceIn(0f, 1f))
                drawLine(
                    color = chrome.ink.copy(alpha = 0.16f),
                    start = Offset(width / 2f, 0f),
                    end = Offset(width / 2f, height),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = accent,
                    start = Offset(width / 2f, centerY),
                    end = Offset(width / 2f, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = accent,
                    radius = 6.dp.toPx(),
                    center = Offset(width / 2f, y),
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = formatEqHz(band.frequencyHz),
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            maxLines = 1,
        )
    }
}

private fun formatEqHz(hz: Float): String =
    if (hz >= 1_000f) {
        val k = hz / 1_000f
        val text = if (k % 1f == 0f) k.toInt().toString() else "%.1f".format(k)
        "$text k"
    } else {
        "${hz.toInt()}"
    }
