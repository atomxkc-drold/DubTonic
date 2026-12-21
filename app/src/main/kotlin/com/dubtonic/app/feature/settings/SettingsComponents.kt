package com.dubtonic.app.feature.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.R
import com.dubtonic.app.core.model.ServerHealth
import com.dubtonic.app.core.model.ServerHealthGrade
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.chromeFieldColors
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.SpringSpecs
import com.dubtonic.app.ui.theme.inkOn
import com.dubtonic.app.ui.theme.statusBad
import com.dubtonic.app.ui.theme.statusFair
import com.dubtonic.app.ui.theme.statusGood
import kotlin.math.roundToInt

/** Library-sync action blue and its brighter edge, straight from the design brief. */
private val SyncBlue = Color(0xFF1447FF)
private val SyncBlueEdge = Color(0xFF2B61FB)

/** Readable label for the blue fill; `inkOn` picks the app's near-white on this luminance. */
private val SyncBlueInk = inkOn(SyncBlue)

@Composable
internal fun ServerCard(
    server: ServerUiState,
    syncing: Boolean,
    hasLibrary: Boolean,
    syncMessage: String?,
    motion: SpringSpecs,
    health: ServerHealth,
    onConnect: (String, String, String) -> Unit,
    onDisconnect: () -> Unit,
    onSync: () -> Unit,
    onRefreshHealth: () -> Unit,
    onDismiss: () -> Unit,
    selectedFolderIds: List<String>,
    onFolderSelection: (List<String>) -> Unit,
) {
    val chrome = LocalChrome.current
    var baseUrl by remember(server.baseUrl) { mutableStateOf(server.baseUrl) }
    var username by remember(server.username) { mutableStateOf(server.username) }
    var password by remember { mutableStateOf("") }

    ChromePanel(shape = RoundedCornerShape(24.dp)) {
        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Server URL") },
                            placeholder = { Text("https://music.example.com") },
                            singleLine = true,
                            shape = PillShape,
                            colors = chromeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            shape = PillShape,
                            colors = chromeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            shape = PillShape,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = chromeFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                        onClick = {
                            onConnect(baseUrl, username, password)
                            password = ""
                        },
                        enabled = !server.busy && baseUrl.isNotBlank() && username.isNotBlank(),
                        shape = PillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                            contentColor = chrome.accentInk,
                        ),
                    ) {
                        Text(if (server.configured) "Reconnect" else "Connect")
                    }
                    if (server.configured) {
                        OutlinedButton(
                            border = null,
                            onClick = onDisconnect,
                            shape = PillShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = chrome.ink),
                        ) {
                            Text("Disconnect")
                        }
                    }
                    if (server.busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(20.dp),
                            color = chrome.accent,
                            strokeWidth = 2.dp,
                        )
                    }
        }
        if (server.configured) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "SERVER RESPONSE",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                ServerHealthPill(health = health, onRefresh = onRefreshHealth)
            }
            Spacer(Modifier.height(8.dp))
            ServerFacts(server)
            if (server.musicFolders.size > 1) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "MUSIC FOLDERS",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = "Sync only these server folders. Picking one removes the " +
                        "duplicate albums your server exposes from a second folder.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val selected = selectedFolderIds.toSet()
                    ChromeChip(
                        label = "All folders",
                        selected = selected.isEmpty(),
                        onClick = { onFolderSelection(emptyList()) },
                    )
                    server.musicFolders.forEach { folder ->
                        ChromeChip(
                            label = folder.name,
                            selected = folder.id in selected,
                            onClick = {
                                val next = if (folder.id in selected) {
                                    selected - folder.id
                                } else {
                                    selected + folder.id
                                }
                                onFolderSelection(next.toList())
                            },
                        )
                    }
                }
            } else if (server.musicFolders.size == 1) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "One server folder. Duplicate tracks from overlapping paths " +
                        "are merged automatically.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Spacer(Modifier.height(12.dp))
            SyncLibraryPill(
                hasLibrary = hasLibrary,
                syncing = syncing,
                enabled = !server.busy,
                motion = motion,
                onSync = onSync,
            )
            if (syncMessage != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = syncMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        server.message?.let { message ->
            Spacer(Modifier.height(10.dp))
            val messageColor = when (server.messageKind) {
                ServerMessageKind.SUCCESS -> statusGood(chrome.dark)
                ServerMessageKind.ERROR -> statusBad(chrome.dark)
                ServerMessageKind.INFO -> chrome.muted
                ServerMessageKind.NONE -> chrome.accent
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = messageColor,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                            border = null,
                            onClick = onDismiss,
                            shape = PillShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = chrome.ink),
                        ) {
                            Text("Dismiss")
                        }
        }
    }
}

/**
 * What the server reports about itself after a ping: OpenSubsonic / app version, the API
 * version it negotiated, the music folders it exposes and the last library scan. All
 * read-only; nothing here writes to the server.
 */
@Composable
private fun ServerFacts(server: ServerUiState) {
    val chrome = LocalChrome.current
    val facts = buildList {
        val name = listOf(server.serverType, server.serverVersion)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (name.isNotBlank()) add(name.uppercase())
        if (server.openSubsonic) add("OPENSUBSONIC")
        if (server.apiVersion.isNotBlank()) add("API ${server.apiVersion}")
        server.scanCount?.let { add("$it FILES") }
    }
    if (facts.isNotEmpty()) {
        Text(
            text = facts.joinToString("  ·  "),
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (server.folders.isNotEmpty()) {
        Spacer(Modifier.height(2.dp))
        Text(
            text = "LIBRARIES · ${server.folders.joinToString(", ")}",
            color = chrome.muted.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    val scan = when {
        server.scanning -> "SCANNING…"
        server.lastScanMs > 0 -> "LAST SCAN " + java.time.Instant.ofEpochMilli(server.lastScanMs)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toString()
        else -> null
    }
    if (scan != null) {
        Spacer(Modifier.height(2.dp))
        Text(
            text = scan,
            color = chrome.muted.copy(alpha = 0.8f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}


/**
 * Full-width sync action under the account buttons. The label flips from Sync to Re-sync
 * once Room holds tracks, so the button keeps telling the truth after a restart. Motion is
 * the app's spring press plus a turning glyph and a thin sweep while the sync runs; with
 * Reduce motion on, the glyph stands still and the label swaps without a crossfade.
 */
@Composable
internal fun SyncLibraryPill(
    hasLibrary: Boolean,
    syncing: Boolean,
    enabled: Boolean,
    motion: SpringSpecs,
    onSync: () -> Unit,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !syncing
    val scale by animateFloatAsState(
        targetValue = if (pressed && active) 0.96f else 1f,
        animationSpec = motion.snappy(),
        label = "sync-press",
    )
    val label = when {
        syncing -> stringResource(R.string.settings_syncing)
        hasLibrary -> stringResource(R.string.settings_resync)
        else -> stringResource(R.string.settings_sync)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .scale(scale)
            .clip(PillShape)
            .background(
                if (active || syncing) {
                    SyncBlue
                } else {
                    // Solid, muted blue instead of a see-through fill.
                    SyncBlue.copy(alpha = 0.45f).compositeOver(chrome.base)
                },
            )
            
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = active,
                role = Role.Button,
                onClickLabel = stringResource(R.string.cd_sync_library),
                onClick = onSync,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (syncing) {
                SpinningRefresh(reducedMotion = motion.reducedMotion)
            } else {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = SyncBlueInk,
                    modifier = Modifier.size(18.dp),
                )
            }
            Crossfade(
                targetState = label,
                animationSpec = motion.gentle(),
                label = "sync-label",
            ) { text ->
                Text(
                    text = text,
                    color = SyncBlueInk,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing,
                )
            }
        }
        if (syncing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = SyncBlueInk.copy(alpha = 0.85f),
                trackColor = Color.Transparent,
            )
        }
    }
}

/** Continuous turn of the refresh glyph, only composed while a sync is running. */
@Composable
private fun SpinningRefresh(reducedMotion: Boolean) {
    if (reducedMotion) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            tint = SyncBlueInk,
            modifier = Modifier.size(18.dp),
        )
        return
    }
    val angle = rememberInfiniteTransition(label = "sync-spin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing),
        ),
        label = "sync-angle",
    )
    Icon(
        imageVector = Icons.Filled.Refresh,
        contentDescription = null,
        tint = SyncBlueInk,
        // Rotation is a draw-layer property, so the spin never recomposes the settings row.
        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = angle.value },
    )
}


/**
 * Folders granted through the system picker. The card shows what was found per container
 * and total, with an indeterminate bar while the trees are being walked.
 */
@Composable
internal fun LocalFilesCard(
    local: LocalLibraryState,
    onAddFolder: () -> Unit,
    onAddPath: (String) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescan: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayCodec: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    var pathDraft by remember { mutableStateOf("") }
    ChromePanel {
        if (local.folders.isEmpty()) {
            Text(
                text = "Play files stored on this phone. Pick a folder and DubTonic plays it " +
                    "straight from storage — FLAC, MP3, M4A, ALAC, WAV, OGG and anything else " +
                    "the device can decode.",
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        local.folders.forEach { folder ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = folder.name,
                    color = chrome.ink,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { onRemoveFolder(folder.uri) },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove ${folder.name}",
                        tint = chrome.muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onAddFolder,
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                    contentColor = chrome.accentInk,
                ),
            ) {
                Text(if (local.folders.isEmpty()) "Add folder" else "Add another")
            }
            if (local.folders.isNotEmpty()) {
                OutlinedButton(
                    border = null,
                    onClick = onRescan,
                    shape = PillShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = chrome.ink),
                ) {
                    Text("Rescan")
                }
            }
            if (local.total > 0) {
                OutlinedButton(
                    border = null,
                    onClick = onPlayAll,
                    shape = PillShape,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = chrome.ink),
                ) {
                    Text("Play all")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = "ADD A FOLDER BY PATH",
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = pathDraft,
                onValueChange = { pathDraft = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                shape = PillShape,
                placeholder = {
                    Text(
                        text = "/Music/SpotifFlac",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                textStyle = MaterialTheme.typography.bodySmall,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = chrome.accent,
                    unfocusedBorderColor = chrome.ink.copy(alpha = 0.22f),
                    focusedTextColor = chrome.ink,
                    unfocusedTextColor = chrome.ink,
                    cursorColor = chrome.accent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
            )
            Button(
                onClick = {
                    onAddPath(pathDraft.trim())
                    pathDraft = ""
                },
                shape = PillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = chrome.accent.pillOpacity(LocalPillTransparency.current),
                    contentColor = chrome.accentInk,
                ),
            ) {
                Text("Add path")
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("/Music/SpotifFlac", "/Music", "/Download").forEach { suggestion ->
                ChromeChip(
                    label = suggestion,
                    selected = false,
                    onClick = { onAddPath(suggestion) },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "A path like /Music/SpotifFlac is read under internal storage. The system " +
                "folder picker above also works and needs no permission.",
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
        )

        when {
            local.scanning -> {
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = chrome.accent,
                    trackColor = chrome.ink.copy(alpha = 0.12f),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Loading songs… ${local.found} found",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            local.total > 0 -> {
                Spacer(Modifier.height(12.dp))
                local.byCodec.forEach { (codec, count) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayCodec(codec) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = codec,
                            color = chrome.ink,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (count == 1) "1 song" else "$count songs",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }

            local.folders.isNotEmpty() -> {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "No audio files found in the chosen folders yet.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SliderRow(
    title: String,
    value: Float,
    valueText: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onChange: (Float) -> Unit,
    enabled: Boolean = true,
    valueFormatter: ((Float) -> String)? = null,
) {
    val chrome = LocalChrome.current
    var draft by remember(value) { mutableStateOf(value.coerceIn(range)) }

    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = chrome.ink, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text(
                valueFormatter?.invoke(draft) ?: valueText,
                color = if (enabled) chrome.accent else chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        Slider(
            value = draft,
            onValueChange = { raw -> draft = snapToStep(raw, range, steps) },
            enabled = enabled,
            onValueChangeFinished = { onChange(draft) },
            colors = SliderDefaults.colors(
                thumbColor = chrome.accent,
                activeTrackColor = chrome.accent,
                inactiveTrackColor = chrome.ink.copy(alpha = 0.16f),
                activeTickColor = chrome.accentInk.copy(alpha = 0.4f),
                inactiveTickColor = chrome.ink.copy(alpha = 0.25f),
            ),
            thumb = {
                GlassSliderThumb(
                    accent = chrome.accent,
                    accentInk = chrome.accentInk,
                    enabled = enabled,
                )
            },
            track = { state ->
                GlassSliderTrack(
                    value = state.value,
                    range = range,
                    steps = steps,
                    accent = chrome.accent,
                    accentInk = chrome.accentInk,
                    muted = chrome.muted,
                    enabled = enabled,
                )
            },
            valueRange = range,
            modifier = Modifier.fillMaxWidth().height(38.dp),
        )
    }
}

/** Discrete sliders still snap when Material's step API is not available on this overload. */
private fun snapToStep(
    raw: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
): Float {
    if (steps <= 0) return raw.coerceIn(range)
    val stepSize = (range.endInclusive - range.start) / (steps + 1)
    if (stepSize <= 0f) return raw.coerceIn(range)
    val index = ((raw - range.start) / stepSize).roundToInt()
    return (range.start + index * stepSize).coerceIn(range)
}

/**
 * Slider visuals live below the Material component: the track is a glass capsule and the
 * thumb is a spring-loaded accent bead, while Slider keeps focus, keyboard and TalkBack
 * behaviour intact. [draft] updates every frame; DataStore only hears the final value.
 */
@Composable
private fun GlassSliderTrack(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    accentInk: Color,
    muted: Color,
    enabled: Boolean,
) {
    val start = range.start
    val end = range.endInclusive
    val fraction = if (end > start) ((value - start) / (end - start)).coerceIn(0f, 1f) else 0f
    val active = if (enabled) accent else muted.copy(alpha = 0.35f)
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val trackHeight = 9.dp.toPx()
        val radius = CornerRadius(trackHeight / 2f)
        val top = (size.height - trackHeight) / 2f
        val width = size.width
        drawRoundRect(
            color = muted.copy(alpha = 0.16f),
            topLeft = Offset(0f, top),
            size = Size(width, trackHeight),
            cornerRadius = radius,
        )
        if (fraction > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(active.copy(alpha = 0.72f), active),
                ),
                topLeft = Offset(0f, top),
                size = Size(width * fraction, trackHeight),
                cornerRadius = radius,
            )
        }
        if (steps > 0) {
            val dots = steps + 2
            for (index in 0 until dots) {
                val x = width * index / (dots - 1).toFloat()
                val played = x <= width * fraction
                drawCircle(
                    color = if (played) accentInk.copy(alpha = 0.55f) else muted.copy(alpha = 0.45f),
                    radius = 1.4.dp.toPx(),
                    center = Offset(x, size.height / 2f),
                )
            }
        }
    }
}

@Composable
private fun GlassSliderThumb(
    accent: Color,
    accentInk: Color,
    enabled: Boolean,
) {
    val fill = if (enabled) accent else accent.copy(alpha = 0.35f)
    val scale by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.86f,
        animationSpec = tween(160),
        label = "slider-thumb-scale",
    )
    Box(
        modifier = Modifier.size(30.dp).scale(scale),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).background(fill.copy(alpha = 0.16f), CircleShape))
        Box(
            modifier = Modifier
                .size(21.dp)
                .background(fill, CircleShape)
                ,
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(5.dp).background(accentInk.copy(alpha = 0.85f), CircleShape))
        }
    }
}

/** Small status pill: coloured dot, millisecond reading and a manual refresh. */
@Composable
internal fun ServerHealthPill(
    health: ServerHealth,
    onRefresh: () -> Unit,
) {
    val chrome = LocalChrome.current
    val color = when (health.grade) {
        ServerHealthGrade.GOOD -> statusGood(chrome.dark)
        ServerHealthGrade.FAIR -> statusFair(chrome.dark)
        ServerHealthGrade.POOR, ServerHealthGrade.OFFLINE -> statusBad(chrome.dark)
        ServerHealthGrade.DISABLED, ServerHealthGrade.UNKNOWN -> chrome.muted
    }
    val text = when {
        health.millis != null -> "${health.millis} ms"
        health.grade == ServerHealthGrade.OFFLINE -> stringResource(R.string.connection_offline)
        health.grade == ServerHealthGrade.DISABLED -> stringResource(R.string.connection_private)
        else -> stringResource(R.string.connection_checking)
    }
    Row(
        modifier = Modifier
            .clip(PillShape)
            // A server readout, not decoration: solid fill so the ping stays legible.
            .background(chrome.ink.copy(alpha = 0.06f).compositeOver(chrome.base))
            .clickable(role = Role.Button, onClick = onRefresh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(
            text = text,
            color = if (health.millis != null) color else chrome.ink.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.cd_refresh_server_ping),
            tint = chrome.muted,
            modifier = Modifier.size(13.dp),
        )
    }
}

/** Folded/unfolded group header. Kept separate from Home's SectionLabel on purpose. */
@Composable
internal fun SettingsSectionHeader(
    index: String,
    title: String,
    hint: String?,
    hintColor: Color,
    expanded: Boolean,
    motion: SpringSpecs,
    onToggle: () -> Unit,
    /** Optional brand mark drawn before the title. */
    logo: (@Composable () -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    val background by animateColorAsState(
        targetValue = if (chrome.dark) {
            if (expanded) {
                com.dubtonic.app.ui.chrome.CharcoalGlass.copy(alpha = 0.94f)
            } else {
                com.dubtonic.app.ui.chrome.CharcoalGlass.copy(alpha = 0.86f)
            }
        } else {
            if (expanded) chrome.ink.copy(alpha = 0.095f) else chrome.ink.copy(alpha = 0.055f)
        },
        animationSpec = motion.gentle(),
        label = "settings-header-bg",
    )
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motion.snappy(),
        label = "settings-header-chevron",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(background.pillOpacity(LocalPillTransparency.current))
            
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(
                    if (expanded) R.string.cd_collapse_section else R.string.cd_expand_section,
                ),
                onClick = onToggle,
            )
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = index,
            color = chrome.accent,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
        logo?.invoke()
        Text(
            text = title,
            color = chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hint != null) {
            Text(
                text = hint,
                color = hintColor,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(chrome.ink.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = chrome.muted,
                modifier = Modifier.size(17.dp).rotate(chevron),
            )
        }
    }
}

/** The one remaining quote, deliberately a quiet footer rather than a home feature. */
@Composable
internal fun SettingsQuote() {
    val chrome = LocalChrome.current
    ChromePanel(contentAlpha = 0.045f) {
        Text(
            text = stringResource(R.string.settings_quote_label),
            color = chrome.muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_quote_text),
            color = chrome.ink.copy(alpha = 0.90f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settings_quote_author),
            color = chrome.muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The app footer: build identity, device note and the project's GitHub handle. */
@Composable
internal fun SettingsFooter() {
    val chrome = LocalChrome.current
    val uriHandler = LocalUriHandler.current
    val version = BuildConfig.VERSION_NAME.substringBefore("-").ifBlank { "1.5.0" }
    ChromePanel(contentAlpha = 0.045f) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.footer_kc),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "DubTonic v$version",
                    color = chrome.ink,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Made 100% on a Samsung Galaxy S25",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "(Using AntiGem, Ollama, and Deepseek v4.1 Flash)",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            runCatching {
                                uriHandler.openUri(
                                    "https://github.com/atomxkc-drold?tab=repositories",
                                )
                            }
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.footer_github),
                        contentDescription = "GitHub repositories",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Text(
                        text = "Atomxkc-Droid",
                        color = chrome.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                    )
                }
                Row(
                    modifier = Modifier
                        .padding(top = 5.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            runCatching {
                                uriHandler.openUri("https://github.com/atomxkc-drold/OmniDex")
                            }
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.footer_omnidex),
                        contentDescription = "OmniDex",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Text(
                        text = "{OmniDex}",
                        color = chrome.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 9.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ServiceIcon(R.drawable.footer_antigem, "AntiGem")
            Spacer(Modifier.width(7.dp))
            ServiceIcon(R.drawable.footer_ollama, "Ollama")
            Spacer(Modifier.width(7.dp))
            ServiceIcon(R.drawable.footer_deepseek, "DeepSeek")
        }
    }
}

@Composable
private fun ServiceIcon(res: Int, description: String) {
    Image(
        painter = painterResource(res),
        contentDescription = description,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(7.dp)),
    )
}

@Composable
internal fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    caption: String? = null,
    enabled: Boolean = true,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = chrome.ink,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (caption != null) {
                Text(
                    caption,
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 2.dp, end = 12.dp),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = chrome.accentInk,
                checkedTrackColor = chrome.accent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = chrome.muted,
                uncheckedTrackColor = chrome.ink.copy(alpha = 0.12f),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

/**
 * Ten-band parametric EQ editor. Only gain moves here: frequency, Q and the two shelf ends
 * keep the defaults the audio processor was designed around.
 */
@Composable
internal fun EqualizerDialog(
    bands: List<com.dubtonic.app.domain.settings.EqualizerBand>,
    onGainChange: (Int, Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val chrome = LocalChrome.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
        title = { Text("Parametric EQ", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                bands.forEachIndexed { index, band ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatBandHz(band.frequencyHz),
                            color = chrome.ink,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "%+.1f dB".format(band.gainDb),
                            color = chrome.muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                        )
                    }
                    Slider(
                        value = band.gainDb,
                        onValueChange = { onGainChange(index, it) },
                        valueRange = -12f..12f,
                        steps = 47,
                        colors = SliderDefaults.colors(
                            thumbColor = chrome.accent,
                            activeTrackColor = chrome.accent,
                            inactiveTrackColor = chrome.ink.copy(alpha = 0.12f),
                        ),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = chrome.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onReset) {
                Text("Flat", color = chrome.muted)
            }
        },
    )
}

private fun formatBandHz(hz: Float): String =
    if (hz >= 1_000f) {
        val k = hz / 1_000f
        val text = if (k % 1f == 0f) k.toInt().toString() else "%.1f".format(k)
        "$text kHz"
    } else {
        "${hz.toInt()} Hz"
    }
