package com.dubtonic.app.feature.youtube

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.core.graphics.drawable.toBitmap
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.DownloadStyleIcon
import com.dubtonic.app.ui.theme.PillShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * One app the user can send a YouTube Music song to. The package is what Settings stores;
 * the label is read back from PackageManager when the list is drawn, so a renamed app shows
 * its current name.
 */
data class DownloadApp(
    val packageName: String,
    val label: String,
    /** A known downloader, sorted to the top of the Settings picker. */
    val downloader: Boolean = false,
)

/**
 * Apps installed on this phone that can be opened from the player's download button.
 * Every launchable app is listed, with the common downloaders first; the user decides.
 */
fun installedDownloadApps(context: Context): List<DownloadApp> {
    val manager = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        manager.queryIntentActivities(launcher, 0)
    }
    return resolved.asSequence()
        .mapNotNull { it.activityInfo?.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName }
        .map { info ->
            DownloadApp(
                packageName = info.packageName,
                label = runCatching {
                    manager.getApplicationLabel(info).toString()
                }.getOrDefault(info.packageName),
                downloader = info.packageName in KNOWN_DOWNLOADERS,
            )
        }
        .sortedWith(
            compareBy<DownloadApp>({ if (it.downloader) 0 else 1 }, { it.label.lowercase() }),
        )
        .toList()
}

/** Labels for a stored package list, skipping apps that are no longer installed. */
@Composable
fun rememberDownloadApps(packages: List<String>): List<DownloadApp> {
    val context = LocalContext.current
    return remember(packages) {
        packages.mapNotNull { packageName -> downloadApp(context, packageName) }
    }
}

private fun downloadApp(context: Context, packageName: String): DownloadApp? = runCatching {
    val manager = context.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        manager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        manager.getApplicationInfo(packageName, 0)
    }
    DownloadApp(
        packageName = packageName,
        label = manager.getApplicationLabel(info).toString(),
        downloader = packageName in KNOWN_DOWNLOADERS,
    )
}.getOrNull()

/**
 * Sends the playing song to [packageName]. The intent ladder is deliberately forgiving:
 * a downloader that handles YouTube links gets the song page, one that only accepts shared
 * text gets the URL, one that only searches gets "title artist", and anything else simply
 * opens so the user can paste.
 */
fun launchDownloadApp(
    context: Context,
    packageName: String,
    title: String,
    artist: String,
    videoId: String?,
): Boolean {
    val query = listOf(title, artist)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val urls = buildList {
        if (!videoId.isNullOrBlank()) {
            add("https://music.youtube.com/watch?v=$videoId")
            add("https://www.youtube.com/watch?v=$videoId")
        }
    }

    val candidates = buildList {
        urls.forEach { url ->
            add(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(packageName)
                },
            )
        }
        urls.forEach { url ->
            add(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                    setPackage(packageName)
                },
            )
        }
        if (query.isNotBlank()) {
            add(
                Intent(Intent.ACTION_SEARCH).apply {
                    putExtra(SearchManager.QUERY, query)
                    setPackage(packageName)
                },
            )
        }
    }

    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(context.packageManager) != null) {
            runCatching { context.startActivity(intent) }.onSuccess { return true }
        }
    }

    val launch = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    return runCatching {
        context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}

/** Launcher icon of an installed app, decoded off the main thread and cached per package. */
@Composable
fun AppIcon(
    packageName: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val manager = context.packageManager
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    manager.getApplicationInfo(
                        packageName,
                        PackageManager.ApplicationInfoFlags.of(0),
                    )
                } else {
                    @Suppress("DEPRECATION")
                    manager.getApplicationInfo(packageName, 0)
                }
                manager.getApplicationIcon(info)
                    .toBitmap(width = 96, height = 96)
                    .asImageBitmap()
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(size * 0.30f)
    if (icon != null) {
        androidx.compose.foundation.Image(
            bitmap = icon!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.size(size).clip(shape),
        )
    } else {
        val chrome = LocalChrome.current
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(chrome.ink.copy(alpha = 0.08f)),
        )
    }
}

/**
 * The little folder popup on Now Playing: spring in, a folder flap opening, then the chosen
 * apps popping out one after another. Tapping one leaves the app immediately.
 */
@Composable
fun DownloadAppsPopup(
    apps: List<DownloadApp>,
    title: String,
    artist: String,
    videoId: String?,
    onEditApps: () -> Unit,
    onDismiss: () -> Unit,
    /** When non-null, the popup offers "Cache in folder" above the app grid. */
    cacheLabel: String? = null,
    cacheCaption: String? = null,
    cacheHighlighted: Boolean = false,
    cacheBadge: String? = null,
    cacheIconStyle: String = "BLUE",
    onCache: (() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val pop = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        pop.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.55f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    val shape = RoundedCornerShape(26.dp)

    Popup(
        alignment = Alignment.BottomCenter,
        offset = IntOffset(0, -with(density) { 188.dp.roundToPx() }),
        properties = PopupProperties(
            focusable = true,
            dismissOnClickOutside = true,
            dismissOnBackPress = true,
        ),
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    val appear = pop.value.coerceIn(0f, 1f)
                    alpha = appear
                    val springScale = 0.80f + 0.20f * pop.value
                    scaleX = springScale
                    scaleY = springScale
                    translationY = (1f - appear) * 24.dp.toPx()
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                }
                .widthIn(max = 320.dp)
                    .clip(shape)
                    .background(chrome.base.copy(alpha = 0.97f))
                    .border(1.dp, chrome.ink.copy(alpha = 0.10f), shape)
                    .padding(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FolderGlyph(
                        open = pop.value,
                        tint = chrome.accent,
                        size = 36.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.download_apps_save_with),
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                        )
                        Text(
                            text = if (apps.isEmpty()) {
                                stringResource(R.string.download_apps_none)
                            } else {
                                val song = title.ifBlank {
                                    stringResource(R.string.download_apps_this_song)
                                }
                                "$song \u00B7 ${artist.ifBlank { "YouTube Music" }}"
                            },
                            color = chrome.ink,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onEditApps) {
                        Text(
                            text = stringResource(R.string.download_apps_edit),
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                if (onCache != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (cacheHighlighted) {
                                    chrome.accent.copy(alpha = 0.16f)
                                } else {
                                    chrome.ink.copy(alpha = 0.05f)
                                },
                            )
                            .clickable {
                                onCache()
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .then(
                                    if (cacheHighlighted) {
                                        Modifier.border(1.5.dp, chrome.accent, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            DownloadStyleIcon(style = cacheIconStyle, size = 34.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = cacheLabel ?: stringResource(R.string.download_cache_title),
                                color = chrome.ink,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (cacheCaption != null) {
                                Text(
                                    text = cacheCaption,
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (cacheBadge != null) {
                            Text(
                                text = cacheBadge,
                                color = chrome.accent,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (apps.isEmpty()) {
                    Text(
                        text = stringResource(R.string.download_apps_empty),
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp),
                    )
                    Button(
                        onClick = onEditApps,
                        shape = PillShape,
                        modifier = Modifier.padding(top = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = chrome.accent,
                            contentColor = chrome.accentInk,
                        ),
                    ) {
                        Text(stringResource(R.string.download_apps_choose))
                    }
                } else {
                    apps.take(8).chunked(4).forEachIndexed { rowIndex, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEachIndexed { column, app ->
                                val index = rowIndex * 4 + column
                                val start = index * 0.08f
                                val local = ((pop.value - start) / (1f - start).coerceAtLeast(0.05f))
                                    .coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .width(66.dp)
                                        .graphicsLayer {
                                            alpha = local
                                            translationY = (1f - local) * 18.dp.toPx()
                                            scaleX = 0.82f + 0.18f * local
                                            scaleY = 0.82f + 0.18f * local
                                        }
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            launchDownloadApp(
                                                context = context,
                                                packageName = app.packageName,
                                                title = title,
                                                artist = artist,
                                                videoId = videoId,
                                            )
                                            onDismiss()
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    AppIcon(packageName = app.packageName, size = 44.dp)
                                    Text(
                                        text = app.label,
                                        color = chrome.ink.copy(alpha = 0.85f),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
    }
}

/** The folder in the popup header: the front flap falls open as [open] goes 0 → 1. */
@Composable
private fun FolderGlyph(
    open: Float,
    tint: Color,
    size: Dp,
) {
    Canvas(Modifier.size(size)) {
        val width = this.size.width
        val height = this.size.height
        val back = tint.copy(alpha = 0.26f)
        val tab = tint.copy(alpha = 0.42f)
        val front = tint.copy(alpha = 0.85f)
        // Back panel.
        drawRoundRect(
            color = back,
            topLeft = Offset(0f, height * 0.20f),
            size = Size(width, height * 0.80f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.14f),
        )
        // Tab.
        drawRoundRect(
            color = tab,
            topLeft = Offset(0f, height * 0.10f),
            size = Size(width * 0.46f, height * 0.26f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.10f),
        )
        // Front flap, hinged at its bottom edge so it looks like it is opening.
        rotate(degrees = -16f * open, pivot = Offset(width / 2f, height)) {
            drawRoundRect(
                color = front,
                topLeft = Offset(0f, height * 0.46f),
                size = Size(width, height * 0.54f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.13f),
            )
        }
    }
}

/**
 * Settings → YouTube Music → Download apps. Lists every launchable app on the phone with
 * the known downloaders first, so the user can pick the handful that appear on the player.
 */
@Composable
fun DownloadAppsDialog(
    selected: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<DownloadApp>>(emptyList()) }
    LaunchedEffect(Unit) {
        all = withContext(Dispatchers.IO) { installedDownloadApps(context) }
    }
    var query by remember { mutableStateOf("") }
    var chosen by remember(selected) { mutableStateOf(selected.toSet()) }
    val filtered = remember(all, query) {
        val needle = query.trim().lowercase()
        if (needle.isBlank()) {
            all
        } else {
            all.filter { it.label.lowercase().contains(needle) }
        }
    }
    val shape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 560.dp)
                .clip(shape)
                .background(chrome.base)
                .border(1.dp, chrome.ink.copy(alpha = 0.12f), shape)
                .imePadding()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.download_apps_title).uppercase(),
                        color = chrome.muted,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Text(
                        text = stringResource(R.string.download_apps_caption),
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.download_apps_close),
                        tint = chrome.muted,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                shape = PillShape,
                placeholder = {
                    Text(
                        text = stringResource(R.string.download_apps_search),
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                textStyle = MaterialTheme.typography.bodySmall.copy(color = chrome.ink),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in chosen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PillShape)
                            .clickable {
                                chosen = if (checked) {
                                    chosen - app.packageName
                                } else {
                                    chosen + app.packageName
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(packageName = app.packageName, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                color = chrome.ink,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (app.downloader) {
                                Text(
                                    text = stringResource(R.string.download_apps_downloader),
                                    color = chrome.accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                )
                            }
                        }
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { value ->
                                chosen = if (value) {
                                    chosen + app.packageName
                                } else {
                                    chosen - app.packageName
                                }
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = chrome.accent,
                                checkmarkColor = chrome.accentInk,
                            ),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.download_apps_cancel), color = chrome.muted)
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        onConfirm(all.filter { it.packageName in chosen }.map { it.packageName })
                    },
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = chrome.accent,
                        contentColor = chrome.accentInk,
                    ),
                ) {
                    Text(stringResource(R.string.download_apps_done))
                }
            }
        }
    }
}

/**
 * Downloaders that receive a YouTube link in a useful way; they sort first in the picker.
 * The list is only a hint — every installed app is selectable.
 */
private val KNOWN_DOWNLOADERS = setOf(
    "com.junkfood.seal",              // Seal
    "org.schabi.newpipe",             // NewPipe
    "org.schabi.newpipelegacy",
    "org.polymorphicshade.tubular",   // Tubular
    "com.snaptube.app",
    "com.snaptube.premium",
    "com.vidmate.downloader",
    "com.tubemate.home",
    "com.dv.adm",                     // Advanced Download Manager
    "idm.internet.download.manager",
    "com.aria2android",
    "com.videoder.videoder",
    "com.yourco.youtubedownloader",
    "com.downloader.videodownloader",
    "com.youtubedownloader.free",
    "com.ytd.app",
)
