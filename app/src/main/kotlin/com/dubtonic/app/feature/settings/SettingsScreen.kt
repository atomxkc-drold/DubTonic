package com.dubtonic.app.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import com.dubtonic.app.domain.stream.CustomStreamKind
import com.dubtonic.app.domain.stream.CustomStreamLink
import com.dubtonic.app.ui.components.StreamLinkIcon
import androidx.core.content.ContextCompat
import androidx.compose.foundation.shape.CircleShape
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.feature.player.DeviceAvatar
import com.dubtonic.app.feature.player.OutputDeviceListSheet
import com.dubtonic.app.feature.player.OutputDeviceSheet
import com.dubtonic.app.feature.player.rememberCodecAssociation
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.dubtonic.app.ui.motion.motionBlurScroll
import com.dubtonic.app.ui.motion.trackScrollActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.R
import com.dubtonic.app.data.local.LocalLibraryState
import com.dubtonic.app.core.model.ServerHealthGrade
import com.dubtonic.app.domain.settings.AlbumColorMode
import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.BuiltInTheme
import com.dubtonic.app.domain.settings.ThemePreset
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.MetadataProvider
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.domain.settings.SettingsSectionKeys
import com.dubtonic.app.domain.stream.StreamPlatform
import com.dubtonic.app.domain.settings.TimeMachineMotion
import com.dubtonic.app.ui.chrome.BrandMark
import com.dubtonic.app.ui.chrome.BuiltInThemeSpec
import com.dubtonic.app.ui.chrome.BuiltInThemes
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import com.dubtonic.app.ui.chrome.mattePalette
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.ChromeDropdown
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.ui.chrome.ChromePanel
import com.dubtonic.app.ui.chrome.ChromeTheme
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.chrome.chromeFieldColors
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.SpringSpecs
import com.dubtonic.app.ui.theme.statusBad
import com.dubtonic.app.ui.theme.statusGood
import com.dubtonic.app.ui.icons.ThemeIcons
import com.dubtonic.app.ui.icons.YtMusicMark
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.dubtonic.app.feature.youtube.DownloadAppsDialog
import com.dubtonic.app.feature.youtube.YoutubeCookiesDialog
import com.dubtonic.app.feature.youtube.YoutubeSignInScreen

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenYoutube: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val identity = com.dubtonic.app.ui.chrome.LocalLibraryIdentity.current
    val local by viewModel.local.collectAsStateWithLifecycle()
    val health by viewModel.serverHealth.collectAsStateWithLifecycle()
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { picked -> if (picked != null) viewModel.addLocalFolder(picked) }

    val outputDevice by viewModel.outputDevice.collectAsStateWithLifecycle()
    val deviceProfiles by viewModel.deviceProfiles.collectAsStateWithLifecycle()
    val deviceLink by viewModel.audioLink.collectAsStateWithLifecycle()
    val streamSampleRate by viewModel.streamSampleRateHz.collectAsStateWithLifecycle()
    val cacheMessage by viewModel.cacheMessage.collectAsStateWithLifecycle()
    val favoriteMessage by viewModel.favoriteMessage.collectAsStateWithLifecycle()
    val themePalette by viewModel.themePalette.collectAsStateWithLifecycle()
    val backdropSaving by viewModel.backdropSaving.collectAsStateWithLifecycle()
    val backdropMessage by viewModel.backdropMessage.collectAsStateWithLifecycle()
    val youtubeConnected by viewModel.youtubeConnected.collectAsStateWithLifecycle()
    val youtubeAccount by viewModel.youtubeAccount.collectAsStateWithLifecycle()
    val youtubeMessage by viewModel.youtubeMessage.collectAsStateWithLifecycle()
    var showYoutubeCookies by remember { mutableStateOf(false) }
    var showYoutubeSignIn by remember { mutableStateOf(false) }
    var showDownloadApps by remember { mutableStateOf(false) }
    var credentialTarget by remember { mutableStateOf<CredentialTarget?>(null) }
    var showSavePreset by remember { mutableStateOf(false) }
    var showDeviceList by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var editingDeviceKey by remember { mutableStateOf<String?>(null) }
    var showStreamAppPicker by remember { mutableStateOf(false) }
    var showStreamLinkDialog by remember { mutableStateOf(false) }
    var editingStreamLink by remember { mutableStateOf<CustomStreamLink?>(null) }
    var pendingDeviceImageKey by remember { mutableStateOf<String?>(null) }
    var lightThemesOpen by rememberSaveable { mutableStateOf(false) }
    var darkThemesOpen by rememberSaveable { mutableStateOf(false) }
    val deviceImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val key = pendingDeviceImageKey
        if (uri != null && key != null) viewModel.setDeviceImage(key, uri)
    }
    val associateCodec = rememberCodecAssociation { viewModel.refreshAudioLink() }
    val customBackgroundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) viewModel.setCustomBackgroundImage(uri) }

    // A folder added by path is read straight from disk, which needs the audio permission
    // on every API level; the SAF picker above needs none.
    val context = LocalContext.current
    var pendingPath by remember { mutableStateOf<String?>(null) }
    val audioPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val path = pendingPath
        pendingPath = null
        // Add it even when denied: the row then says "no files found" and a later rescan
        // after granting the permission in system settings picks the folder up.
        path?.let(viewModel::addLocalPath)
    }
    val addLocalPath: (String) -> Unit = { path ->
        if (path.isNotBlank()) {
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            if (ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.addLocalPath(path)
            } else {
                pendingPath = path
                audioPermission.launch(permission)
            }
        }
    }
    val settings = state.settings
    val motion = remember(settings.ui) { SpringSpecs(settings.ui) }
    val stickyBar = settings.ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    // Measured rather than assumed, so large font scales still clear the pinned bar.
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }

    BackHandler { onBack() }
    ChromeTheme {
        val chrome = LocalChrome.current
        fun isOpen(key: String): Boolean = key !in settings.ui.collapsedSettingsSections
        val serverHint = when {
            !state.server.configured -> "OFFLINE"
            health.grade == ServerHealthGrade.OFFLINE -> "OFFLINE"
            health.grade == ServerHealthGrade.DISABLED -> "PRIVATE"
            health.grade == ServerHealthGrade.UNKNOWN -> "CHECKING…"
            else -> "CONNECTED ✓"
        }
        val serverHintColor = when {
            !state.server.configured || health.grade == ServerHealthGrade.DISABLED -> chrome.muted
            health.grade == ServerHealthGrade.OFFLINE -> statusBad(chrome.dark)
            health.grade == ServerHealthGrade.UNKNOWN -> chrome.muted
            else -> statusGood(chrome.dark)
        }
        Box(modifier = Modifier.fillMaxSize().background(chrome.base)) {
            Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
                ChromeBackdrop(reducedMotion = settings.ui.reducedMotion)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .motionBlurScroll(
                            enabled = settings.ui.scrollBlurMode == ScrollBlurMode.MOTION &&
                                !settings.ui.reducedMotion,
                            intensityPercent = settings.ui.motionBlurIntensity,
                        )
                        .trackScrollActivity()
                        // Keep the last field above the keyboard instead of behind it.
                        .imePadding()
                        .then(if (stickyBar) Modifier else Modifier.statusBarsPadding()),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = (if (stickyBar) barHeight else 0.dp) + 8.dp,
                        bottom = 8.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!stickyBar) {
                        item {
                            ChromeTopBar(
                                title = "Settings",
                                kicker = "Music server",
                                onBack = onBack,
                                username = identity.title.ifBlank {
                                    state.server.username.takeIf { it.isNotBlank() }
                                },
                                action = {
                                    ThemeModeSwitch(
                                        current = settings.ui.themeMode,
                                        onSelect = viewModel::setThemeMode,
                                    )
                                },
                            )
                        }
                    }

                item {
                    Box(Modifier.hintAnchor("settings.top")) {
                        ChromePanel(contentAlpha = 0.10f) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BrandMark(size = 52.dp)
                                Column(Modifier.padding(start = 14.dp)) {
                                    Text(
                                        text = "DUBTONIC",
                                        color = chrome.ink,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing,
                                    )
                                    Text(
                                        text = "All your music · the wall, the dial and the flow",
                                        color = chrome.muted,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsSectionHeader(
                        index = "01",
                        title = "SERVER",
                        hint = serverHint,
                        hintColor = serverHintColor,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.SERVER),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.SERVER) },
                    )
                }
                if (isOpen(SettingsSectionKeys.SERVER)) {
                    item {
                        ServerCard(
                            server = state.server,
                            syncing = state.syncing,
                            hasLibrary = state.libraryTracks > 0,
                            syncMessage = state.syncMessage,
                            motion = motion,
                            health = health,
                            onConnect = viewModel::connect,
                            onDisconnect = viewModel::disconnect,
                            onSync = viewModel::syncLibrary,
                            onRefreshHealth = viewModel::refreshServerHealth,
                            onDismiss = viewModel::dismissServerMessage,
                            selectedFolderIds = settings.library.musicFolderIds,
                            onFolderSelection = viewModel::setMusicFolderIds,
                        )
                    }
                }

                item {
                    SettingsSectionHeader(
                        index = "02",
                        title = "LOCAL FILES",
                        hint = when {
                            local.scanning -> "SCANNING"
                            local.total > 0 -> "${local.total} SONGS"
                            else -> "NOT SET"
                        },
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.LOCAL),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.LOCAL) },
                    )
                }
                if (isOpen(SettingsSectionKeys.LOCAL)) {
                    item {
                    LocalFilesCard(
                        local = local,
                        onAddFolder = { folderPicker.launch(null) },
                        onAddPath = addLocalPath,
                        onRemoveFolder = viewModel::removeLocalFolder,
                        onRescan = viewModel::rescanLocal,
                        onPlayAll = { viewModel.playLocal() },
                        onPlayCodec = { codec -> viewModel.playLocal(codec) },
                    )
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "03",
                        title = "APPEARANCE",
                        hint = "LIVE",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.APPEARANCE),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.APPEARANCE) },
                    )
                }
                if (isOpen(SettingsSectionKeys.APPEARANCE)) {
                    item {
                        ChromePanel {
                            Text(
                                text = "BUILT-IN THEMES",
                                color = chrome.muted,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                            )
                            Text(
                                text = "Recolors the app and its shadows. Layout, shapes and motion stay exactly the same.",
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(8.dp))
                            BuiltInThemeRow(
                                name = "Matte Frost",
                                tagline = "The original adaptive gloss glass in light and dark.",
                                swatches = mattePalette(LocalDarkTheme.current).let { p ->
                                    listOf(p.base, p.accent, p.ink, p.muted)
                                },
                                selected = settings.ui.builtInTheme == BuiltInTheme.MATTE_FROST,
                                onClick = {
                                    viewModel.applyBuiltInTheme(BuiltInTheme.MATTE_FROST)
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                            ThemeGroupSection(
                                title = stringResource(R.string.settings_light_themes),
                                specs = BuiltInThemes.All.filter { !it.dark },
                                selectedTheme = settings.ui.builtInTheme,
                                expanded = lightThemesOpen,
                                onToggle = { lightThemesOpen = !lightThemesOpen },
                                onSelect = viewModel::applyBuiltInTheme,
                            )
                            Spacer(Modifier.height(8.dp))
                            ThemeGroupSection(
                                title = stringResource(R.string.settings_dark_themes),
                                specs = BuiltInThemes.All.filter { it.dark },
                                selectedTheme = settings.ui.builtInTheme,
                                expanded = darkThemesOpen,
                                onToggle = { darkThemesOpen = !darkThemesOpen },
                                onSelect = viewModel::applyBuiltInTheme,
                            )
                        }
                    }
                    item {
                        ChromePanel {
                            SettingsPanelLabel(stringResource(R.string.settings_group_library_identity))
                            Spacer(Modifier.height(6.dp))
                            LibraryIdentitySettings(settings = settings, viewModel = viewModel)
                            Spacer(Modifier.height(12.dp))
                            SettingsPanelLabel(
                                "ALBUM COLOR",
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        ChromeDropdown(
                            selected = settings.ui.albumColorMode,
                            options = listOf(
                                AlbumColorMode.MUTED to "Muted",
                                AlbumColorMode.VIBRANT to "Vibrant",
                                AlbumColorMode.MONOCHROME to "Monochrome",
                            ),
                            onSelect = viewModel::setAlbumColorMode,
                            contentDescription = "Album color",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        )
                        SwitchRow(
                            title = "Blurred album art background",
                            checked = settings.ui.albumArtBackground,
                            onCheckedChange = viewModel::setAlbumArtBackground,
                            caption = "Paint the playing album, heavily blurred, behind every screen.",
                        )
                        SliderRow(
                            title = "Blur radius",
                            value = settings.ui.blurRadiusDp.toFloat(),
                            valueText = "${settings.ui.blurRadiusDp} dp",
                            range = 0f..100f,
                            onChange = viewModel::setBlur,
                            valueFormatter = { "${it.toInt()} dp" },
                        )
                    }
                }
                    item {
                        ChromePanel {
                            SettingsPanelLabel(stringResource(R.string.settings_group_shadows_pulse))
                            Spacer(Modifier.height(6.dp))
                        SwitchRow(
                            title = "Device battery outline",
                            checked = settings.ui.showBatteryOutline,
                            onCheckedChange = viewModel::setShowBatteryOutline,
                            caption = "Glowing outline on the Bluetooth chip: green, orange below 25%, red below 10%, gold when the device reports no battery.",
                        )
                        SliderRow(
                            title = "Shadow amount",
                            value = settings.ui.shadowScale,
                            valueText = "${(settings.ui.shadowScale * 100).roundToInt()}%",
                            range = 0f..2f,
                            onChange = viewModel::setShadowScale,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        SwitchRow(
                            title = "Pulse",
                            checked = settings.ui.pulseShadows,
                            onCheckedChange = viewModel::setPulseShadows,
                            caption = "Every shadow in the app swells and brightens with the beat of the playing track, then settles between hits.",
                        )
                        if (settings.ui.pulseShadows) {
                            SliderRow(
                                title = "Pulse depth",
                                value = settings.ui.pulseStrength,
                                valueText = "${(settings.ui.pulseStrength * 100).roundToInt()}%",
                                range = 0f..1f,
                                onChange = viewModel::setPulseStrength,
                                valueFormatter = { "${(it * 100).roundToInt()}%" },
                            )
                        }
                        Text(
                            text = "SHADOW COLOR",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                null to "Auto",
                                0xFF000000.toInt() to "Black",
                                0xFF5F6368.toInt() to "Grey",
                                0xFF1A73E8.toInt() to "Blue",
                                0xFF7C4DFF.toInt() to "Violet",
                                0xFF00A96B.toInt() to "Green",
                                0xFFFFC21A.toInt() to "Gold",
                                0xFFE53935.toInt() to "Red",
                                0xFFFFFFFF.toInt() to "White",
                            ).forEach { (argb, label) ->
                                val selected = settings.ui.shadowTintArgb == argb
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(
                                                argb?.let { Color(it) }
                                                    ?: chrome.ink.copy(alpha = 0.18f),
                                            )
                                            .border(
                                                2.dp,
                                                if (selected) chrome.accent
                                                else chrome.ink.copy(alpha = 0.15f),
                                                CircleShape,
                                            )
                                            .clickable { viewModel.setShadowTint(argb) },
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = label,
                                        color = chrome.muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 9.sp,
                                    )
                                }
                            }
                        }
                    }
                }
                    item {
                        ChromePanel {
                            SettingsPanelLabel(
                                stringResource(R.string.settings_group_light_transparency_scale),
                            )
                            Spacer(Modifier.height(6.dp))
                        Text(
                            text = "LIGHT THEME",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        SliderRow(
                            title = "Background white",
                            value = settings.ui.lightBackgroundWhite,
                            valueText = "${(settings.ui.lightBackgroundWhite * 100).roundToInt()}%",
                            range = 0f..1f,
                            onChange = viewModel::setLightBackgroundWhite,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        Text(
                            text = "Lifts the light canvas from soft grey to paper white. " +
                                "Cards stay white with black text, mirroring the dark theme.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        Text(
                            text = "TRANSPARENCY",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                        SliderRow(
                            title = "Backgrounds",
                            value = settings.ui.backgroundTransparency,
                            valueText = "${(settings.ui.backgroundTransparency * 100).roundToInt()}%",
                            range = 0f..0.9f,
                            onChange = viewModel::setBackgroundTransparency,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        SliderRow(
                            title = "Pill transparency",
                            value = settings.ui.pillTransparency,
                            valueText = "${(settings.ui.pillTransparency * 100).roundToInt()}%",
                            range = 0f..0.9f,
                            onChange = viewModel::setPillTransparency,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        SliderRow(
                            title = "Pill blur",
                            value = settings.ui.pillBlurDp.toFloat(),
                            valueText = "${settings.ui.pillBlurDp} dp",
                            range = 0f..40f,
                            onChange = viewModel::setPillBlur,
                            valueFormatter = { "${it.roundToInt()} dp" },
                        )
                        SliderRow(
                            title = "UI scale",
                            value = settings.ui.uiScale,
                            valueText = "${(settings.ui.uiScale * 100).roundToInt()}%",
                            range = 0.80f..1.20f,
                            steps = 7,
                            onChange = viewModel::setUiScale,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        SliderRow(
                            title = "Animation scale",
                            value = settings.ui.animationScale,
                            valueText = "%.2f×".format(settings.ui.animationScale),
                            range = 0.25f..2f,
                            onChange = viewModel::setAnimationScale,
                            valueFormatter = { "%.2f×".format(it) },
                        )
                        SwitchRow(
                            title = "Reduce motion",
                            checked = settings.ui.reducedMotion,
                            onCheckedChange = viewModel::setReducedMotion,
                        )
                    }
                }
                    item {
                        ChromePanel {
                            SettingsPanelLabel(stringResource(R.string.settings_group_ambient_motion))
                            Spacer(Modifier.height(6.dp))
                        SliderRow(
                            title = "Tint intensity",
                            value = settings.ui.tintIntensity,
                            valueText = "%.0f%%".format(settings.ui.tintIntensity * 100),
                            range = 0f..1f,
                            steps = 19,
                            onChange = viewModel::setTintIntensity,
                            valueFormatter = { "%.0f%%".format(it * 100) },
                        )
                        SliderRow(
                            title = "Backdrop blur",
                            value = settings.ui.backdropBlurRadiusDp.toFloat(),
                            valueText = "${settings.ui.backdropBlurRadiusDp} dp",
                            range = 0f..100f,
                            onChange = { viewModel.setBackdropBlurRadiusDp(it.toInt()) },
                            valueFormatter = { "${it.toInt()} dp" },
                        )
                        SliderRow(
                            title = "Ring spin sensitivity",
                            value = settings.ui.ringSpinSensitivity,
                            valueText = "%.2f×".format(settings.ui.ringSpinSensitivity),
                            range = 0.25f..3f,
                            onChange = viewModel::setRingSpinSensitivity,
                            valueFormatter = { "%.2f×".format(it) },
                        )
                        Text(
                            text = "MUSIC DIAL ART",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                        ChromeDropdown(
                            selected = settings.ui.timeMachineMotion,
                            options = listOf(
                                TimeMachineMotion.ORBIT to "Orbit",
                                TimeMachineMotion.OFF to "Off",
                            ),
                            onSelect = viewModel::setTimeMachineMotion,
                            contentDescription = "Music dial art",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.settings_scroll_blur).uppercase(),
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                        )
                        ChromeDropdown(
                            selected = settings.ui.scrollBlurMode,
                            options = listOf(
                                ScrollBlurMode.OFF to stringResource(R.string.settings_scroll_blur_off),
                                ScrollBlurMode.MOTION to stringResource(R.string.settings_scroll_blur_motion),
                                ScrollBlurMode.STICKY to stringResource(R.string.settings_scroll_blur_sticky),
                            ),
                            onSelect = viewModel::setScrollBlurMode,
                            contentDescription = "Scroll blur",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.settings_scroll_blur_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        if (settings.ui.scrollBlurMode == ScrollBlurMode.MOTION) {
                            SliderRow(
                                title = "Motion blur strength",
                                value = settings.ui.motionBlurIntensity.toFloat(),
                                valueText = "${settings.ui.motionBlurIntensity}%",
                                range = 0f..100f,
                                steps = 19,
                                onChange = viewModel::setMotionBlurIntensity,
                                valueFormatter = { "${it.toInt()}%" },
                            )
                        }
                    }
                }
                item {
                    AlbumBackdropsCard(
                        backdrops = settings.ui.albumBackdrops,
                        appliedId = settings.ui.appBackdropId,
                        liveArtwork = settings.ui.albumArtBackground,
                        saving = backdropSaving,
                        message = backdropMessage,
                        onSave = viewModel::saveCurrentAlbumBackdrop,
                        onApply = viewModel::applyAlbumBackdrop,
                        onUseLive = viewModel::useLiveAlbumArt,
                        onUseFlat = viewModel::useFlatAlbumBackdrop,
                        onDelete = viewModel::deleteAlbumBackdrop,
                    )
                }
                item {
                    ChromePanel {
                        Text(
                            text = "CUSTOM BACKGROUND",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.height(6.dp))
                        val customPath = settings.ui.customBackgroundPath
                        if (!customPath.isNullOrBlank() && File(customPath).isFile) {
                            AsyncImage(
                                model = File(customPath),
                                contentDescription = "Custom background preview",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            text = "Your own image behind every screen. Takes priority over saved album backdrops; Now Playing keeps its album art backdrop. Blur and tint apply live.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        SliderRow(
                            title = "Background tint",
                            value = settings.ui.customBackgroundTint,
                            valueText = "${(settings.ui.customBackgroundTint * 100).roundToInt()}%",
                            range = 0f..0.85f,
                            onChange = viewModel::setCustomBackgroundTint,
                            valueFormatter = { "${(it * 100).roundToInt()}%" },
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChromeChip(
                                label = if (customPath.isNullOrBlank()) "Choose image" else "Change image",
                                selected = false,
                                onClick = { customBackgroundPicker.launch("image/*") },
                            )
                            if (!customPath.isNullOrBlank()) {
                                ChromeChip(
                                    label = "Remove",
                                    selected = false,
                                    onClick = viewModel::clearCustomBackgroundImage,
                                )
                            }
                        }
                    }
                }
                item {
                    ChromePanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "THEME PRESETS",
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Text(
                                    text = "Save this look, with or without its album colours.",
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            OutlinedButton(
                                onClick = { showSavePreset = true },
                                shape = PillShape,
                            ) {
                                Text("Save current", color = chrome.ink)
                            }
                        }
                        if (settings.ui.themePresets.isEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "No presets saved yet.",
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            Spacer(Modifier.height(10.dp))
                            settings.ui.themePresets.asReversed().forEach { preset ->
                                ThemePresetRow(
                                    preset = preset,
                                    applied = settings.ui.appliedThemePresetId == preset.id,
                                    onApply = { viewModel.applyThemePreset(preset.id) },
                                    onDelete = { viewModel.deleteThemePreset(preset.id) },
                                )
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
                item {
                    ChromePanel {
                        Text(
                            text = "SYSTEM BARS",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.height(6.dp))
                        SystemBarChoiceRow(
                            title = "Status bar",
                            selected = settings.systemBars.statusBar,
                            onSelect = viewModel::setStatusBarVisibility,
                        )
                        Spacer(Modifier.height(10.dp))
                        SystemBarChoiceRow(
                            title = "Navigation bar",
                            selected = settings.systemBars.navigationBar,
                            onSelect = viewModel::setNavigationBarVisibility,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Hide either bar everywhere, show it only on Now Playing, or hide it only there.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "04",
                        title = "LISTS",
                        hint = "LAYOUTS",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.LISTS),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.LISTS) },
                    )
                }
                if (isOpen(SettingsSectionKeys.LISTS)) {
                    item {
                        ChromePanel {
                            Text(
                                text = "Every list outside Home",
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "Pick how songs, artists, albums, playlists, local files/downloads and mixes are drawn. Pills is the default.",
                                color = chrome.muted,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
                            )
                            AppListCategory.All.forEach { category ->
                                val selectedLayout =
                                    settings.ui.listLayouts.layoutFor(category)
                                Column(Modifier.padding(vertical = 7.dp)) {
                                    Text(
                                        text = category.label.uppercase(),
                                        color = chrome.ink,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                    ChromeDropdown(
                                        selected = selectedLayout,
                                        options = AppListLayout.All.map { it to it.label },
                                        onSelect = { option ->
                                            viewModel.setListLayout(category, option)
                                        },
                                        contentDescription = "${category.label} layout",
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (selectedLayout == AppListLayout.GRID) {
                                        val gridColumns =
                                            settings.ui.listLayouts.gridColumnsFor(category)
                                        Row(
                                            modifier = Modifier.padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = "GRID SIZE",
                                                color = chrome.muted,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                            )
                                            ChromeDropdown(
                                                selected = gridColumns,
                                                options = listOf(
                                                    2 to "2×2",
                                                    3 to "3×3",
                                                    4 to "4×4",
                                                ),
                                                onSelect = { columns ->
                                                    viewModel.setListGridColumns(
                                                        category,
                                                        columns,
                                                    )
                                                },
                                                contentDescription = "${category.label} grid size",
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsSectionHeader(
                        index = "05",
                        title = "PLAYBACK",
                        hint = "BUFFERING",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.PLAYBACK),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.PLAYBACK) },
                    )
                }
                if (isOpen(SettingsSectionKeys.PLAYBACK)) {
                    item {
                    ChromePanel {
                        SliderRow(
                            title = "WiFi buffer ceiling",
                            value = settings.playback.wifiBuffer.targetBufferMb.toFloat(),
                            valueText = "${settings.playback.wifiBuffer.targetBufferMb} MB",
                            range = 8f..512f,
                            onChange = viewModel::setWifiBufferMb,
                            valueFormatter = { "${it.toInt()} MB" },
                        )
                        SliderRow(
                            title = "WiFi minimum buffer",
                            value = settings.playback.wifiBuffer.minBufferMs / 1_000f,
                            valueText = "${settings.playback.wifiBuffer.minBufferMs / 1_000}s",
                            range = 5f..120f,
                            onChange = viewModel::setWifiMinBufferSeconds,
                            valueFormatter = { "${it.toInt()}s" },
                        )
                        SliderRow(
                            title = "Cellular buffer ceiling",
                            value = settings.playback.cellularBuffer.targetBufferMb.toFloat(),
                            valueText = "${settings.playback.cellularBuffer.targetBufferMb} MB",
                            range = 8f..256f,
                            onChange = viewModel::setCellularBufferMb,
                            valueFormatter = { "${it.toInt()} MB" },
                        )
                        SliderRow(
                            title = "Crossfade",
                            value = settings.playback.crossfadeMs.toFloat(),
                            valueText = "${settings.playback.crossfadeMs} ms",
                            range = 0f..15_000f,
                            steps = 29,
                            onChange = viewModel::setCrossfadeMs,
                            valueFormatter = { "${it.toInt()} ms" },
                        )
                        Text(
                            text = "Fades the tail out and the next track in. The two songs " +
                                "do not overlap on a single player.",
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        // Gapless playback is always on in ExoPlayer; no toggle needed.
                        SwitchRow(
                            title = "Skip silence",
                            checked = settings.playback.skipSilence,
                            onCheckedChange = viewModel::setSkipSilence,
                        )
                        SwitchRow(
                            title = "Audio compatibility mode",
                            caption = "Bypasses the app's equalizer, ReplayGain and effect chain. " +
                                "Applies immediately.",
                            checked = settings.playback.audioCompatibilityMode,
                            onCheckedChange = viewModel::setAudioCompatibilityMode,
                        )
                        SwitchRow(
                            title = "Pause when headphones unplug",
                            checked = settings.playback.pauseOnHeadphonesDisconnect,
                            onCheckedChange = viewModel::setPauseOnHeadphonesDisconnect,
                        )
                        SwitchRow(
                            title = "Restore last queue on launch",
                            checked = settings.playback.resumeQueueOnStart,
                            onCheckedChange = viewModel::setResumeQueueOnStart,
                        )
                        Text(
                            text = "SWIPE RIGHT",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
                        )
                        ChromeDropdown(
                            selected = settings.ui.swipeRightAction,
                            options = listOf(
                                com.dubtonic.app.domain.settings.SwipeRightAction.QUEUE to
                                    "Add to queue",
                                com.dubtonic.app.domain.settings.SwipeRightAction.PLAY_NEXT to
                                    "Play next",
                            ),
                            onSelect = viewModel::setSwipeRightAction,
                            contentDescription = "Swipe right action",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Applies to every song list: the right swipe runs the chosen " +
                                "queue action.",
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(top = 8.dp),
                        )

                        Text(
                            text = "Buffer changes apply after the app restarts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "06",
                        title = "AUDIO",
                        hint = "DSP",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.AUDIO),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.AUDIO) },
                    )
                }
                if (isOpen(SettingsSectionKeys.AUDIO)) {
                    item {
                    ChromePanel {
                        SwitchRow(
                            title = "ReplayGain",
                            checked = settings.playback.replayGain.enabled,
                            onCheckedChange = viewModel::setReplayGainEnabled,
                        )
                        if (settings.playback.replayGain.enabled) {
                            ChromeDropdown(
                                selected = settings.playback.replayGain.mode,
                                options = listOf(
                                    com.dubtonic.app.domain.settings.ReplayGainMode.TRACK to
                                        "Track",
                                    com.dubtonic.app.domain.settings.ReplayGainMode.ALBUM to
                                        "Album",
                                ),
                                onSelect = viewModel::setReplayGainMode,
                                contentDescription = "ReplayGain mode",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            )
                            SliderRow(
                                title = "ReplayGain preamp",
                                value = settings.playback.replayGain.preampDb,
                                valueText = "%+.1f dB".format(
                                    settings.playback.replayGain.preampDb,
                                ),
                                range = -15f..15f,
                                onChange = viewModel::setReplayGainPreamp,
                                valueFormatter = { "%+.1f dB".format(it) },
                            )
                        }
                        SwitchRow(
                            title = "Parametric EQ",
                            checked = settings.playback.equalizer.enabled,
                            onCheckedChange = viewModel::setEqualizerEnabled,
                        )
                        SwitchRow(
                            title = "Visualizer",
                            checked = settings.ui.visualizerEnabled,
                            onCheckedChange = viewModel::setVisualizerEnabled,
                        )
                        Text(
                            text = if (settings.ui.visualizerEnabled) {
                                "Spectrum follows the audio chain."
                            } else {
                                "Off. The analyser is bypassed, the bars stay flat."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                        SliderRow(
                            title = "EQ preamp",
                            value = settings.playback.equalizer.preampDb,
                            valueText = "%+.1f dB".format(settings.playback.equalizer.preampDb),
                            range = -12f..12f,
                            onChange = viewModel::setEqualizerPreamp,
                            valueFormatter = { "%+.1f dB".format(it) },
                        )
                        OutlinedButton(
                            onClick = { showEqualizer = true },
                            shape = PillShape,
                            modifier = Modifier.hintAnchor("settings.equalizer"),
                        ) {
                            Text(
                                if (settings.playback.equalizer.enabled) "Open equalizer"
                                else "Open equalizer (bypassed)",
                                color = chrome.ink,
                            )
                        }
                    }
                }
                item {
                    ChromePanel {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PillShape)
                                .clickable { showDeviceList = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DeviceAvatar(device = outputDevice, size = 42.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Output devices",
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${deviceProfiles.size} saved · " +
                                        outputDevice.displayName,
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = chrome.muted,
                            )
                        }
                    }
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "07",
                        title = "LIBRARY AND CACHE",
                        hint = "${settings.library.syncIntervalMinutes} MIN",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.LIBRARY),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.LIBRARY) },
                    )
                }
                if (isOpen(SettingsSectionKeys.LIBRARY)) {
                    item {
                    ChromePanel {
                        SliderRow(
                            title = "Sync interval",
                            value = settings.library.syncIntervalMinutes.toFloat(),
                            valueText = "${settings.library.syncIntervalMinutes} min",
                            range = 15f..1_440f,
                            onChange = viewModel::setSyncIntervalMinutes,
                            valueFormatter = { "${it.toInt()} min" },
                        )
                        SwitchRow(
                            title = "Sync on WiFi only",
                            checked = settings.library.syncOnWifiOnly,
                            onCheckedChange = viewModel::setSyncOnWifiOnly,
                        )
                        SwitchRow(
                            title = "Privacy & Telemetry Kill-Switch",
                            checked = settings.ui.privacyKillSwitch,
                            onCheckedChange = viewModel::setPrivacyKillSwitch,
                            caption = "Blocks every network request, including your own " +
                                "server, while on. Cached artwork and on-device files still play.",
                        )
                        SwitchRow(
                            title = stringResource(R.string.settings_online_artist_art),
                            checked = settings.artwork.onlineArtistArtwork,
                            onCheckedChange = viewModel::setOnlineArtistArtwork,
                            caption = stringResource(R.string.settings_online_artist_art_caption),
                        )
                        if (settings.artwork.onlineArtistArtwork) {
                            Text(
                                text = stringResource(R.string.settings_metadata_provider).uppercase(),
                                color = chrome.muted,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                            )
                            ChromeDropdown(
                                selected = settings.artwork.metadataProvider,
                                options = listOf(
                                    MetadataProvider.AUDIODB to "TheAudioDB",
                                    MetadataProvider.MUSICBRAINZ to "MusicBrainz",
                                    MetadataProvider.LASTFM to "Last.fm",
                                ),
                                onSelect = viewModel::setMetadataProvider,
                                contentDescription = "Metadata provider",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            when (settings.artwork.metadataProvider) {
                                MetadataProvider.AUDIODB -> ChromeChip(
                                    label = "Set TheAudioDB key",
                                    selected = false,
                                    onClick = { credentialTarget = CredentialTarget.AUDIODB },
                                )
                                MetadataProvider.LASTFM -> ChromeChip(
                                    label = "Set Last.fm key",
                                    selected = false,
                                    onClick = { credentialTarget = CredentialTarget.LASTFM },
                                )
                                MetadataProvider.MUSICBRAINZ -> Unit
                            }
                            Text(
                                text = stringResource(
                                    when (settings.artwork.metadataProvider) {
                                        MetadataProvider.AUDIODB ->
                                            R.string.settings_metadata_provider_audiodb
                                        MetadataProvider.MUSICBRAINZ ->
                                            R.string.settings_metadata_provider_musicbrainz
                                        MetadataProvider.LASTFM ->
                                            R.string.settings_metadata_provider_lastfm
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = chrome.muted,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        SwitchRow(
                            title = "Scrobble to ListenBrainz",
                            checked = settings.ui.scrobbleListenBrainz,
                            onCheckedChange = viewModel::setListenBrainzScrobbling,
                            caption = "Sends a playing-now and a listen for every track to ListenBrainz.",
                        )
                        ChromeChip(
                            label = "ListenBrainz token",
                            selected = false,
                            onClick = { credentialTarget = CredentialTarget.LISTENBRAINZ },
                            onLongClick = { credentialTarget = CredentialTarget.LISTENBRAINZ },
                        )
                        SwitchRow(
                            title = "Smart Offline Buffer",
                            checked = settings.ui.smartOfflineBuffer,
                            onCheckedChange = viewModel::setSmartOfflineBuffer,
                        )
                        SwitchRow(
                            title = "Download favourites",
                            checked = settings.ui.downloadFavorites,
                            onCheckedChange = viewModel::setDownloadFavorites,
                            caption = "Keeps starred songs on this phone and downloads new " +
                                "favourites as you star them.",
                        )
                        if (favoriteMessage != null) {
                            Text(
                                text = favoriteMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = chrome.muted,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        SliderRow(
                            title = "Image cache",
                            value = settings.cache.imageDiskMb.toFloat(),
                            valueText = cacheLabel(settings.cache.imageDiskMb),
                            range = 64f..2_048f,
                            onChange = viewModel::setImageCacheMb,
                            valueFormatter = { cacheLabel(it.toInt()) },
                        )
                        SliderRow(
                            title = "Audio cache",
                            value = settings.cache.audioCacheMb.toFloat(),
                            valueText = cacheLabel(settings.cache.audioCacheMb),
                            range = 128f..32_768f,
                            onChange = viewModel::setAudioCacheMb,
                            valueFormatter = { cacheLabel(it.toInt()) },
                        )
                        SliderRow(
                            title = "Cache age",
                            value = settings.cache.maxAgeDays.toFloat(),
                            valueText = "${settings.cache.maxAgeDays} days",
                            range = 1f..365f,
                            onChange = viewModel::setCacheMaxAgeDays,
                            valueFormatter = { "${it.toInt()} days" },
                        )
                        Text(
                            text = "Image cache size takes effect the next time the app starts; " +
                                "audio cache and age limits apply immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = chrome.muted,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::cleanCaches,
                            shape = PillShape,
                        ) {
                            Text("Clear caches", color = chrome.ink)
                        }
                        Text(
                            text = cacheMessage ?: "Clears the artwork and HTTP caches, then trims " +
                                "downloads to the size and age limits above.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Hidden songs",
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (settings.library.hiddenTrackKeys.isEmpty()) {
                                        "Long-press a song in Library or use its menu to hide it."
                                    } else {
                                        "${settings.library.hiddenTrackKeys.size} hidden · " +
                                            "long-press in Library or use the menu to hide more."
                                    },
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (settings.library.hiddenTrackKeys.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = viewModel::restoreHiddenSongs,
                                    shape = PillShape,
                                ) {
                                    Text("Restore all", color = chrome.ink)
                                }
                            }
                        }
                    }
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "08",
                        title = "OFFLINE AUDIO",
                        hint = "FFMPEG",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.DOWNLOADS),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.DOWNLOADS) },
                    )
                }
                if (isOpen(SettingsSectionKeys.DOWNLOADS)) {
                    item {
                        ChromePanel {
                            FfmpegOptionControls(
                                settings = settings.downloads,
                                available = viewModel.ffmpegAvailable,
                                onConvert = viewModel::setDownloadConversion,
                                onCodec = viewModel::setDownloadCodec,
                                onBitrate = viewModel::setDownloadBitrate,
                                onSampleRate = viewModel::setDownloadSampleRate,
                                onChannels = viewModel::setDownloadChannels,
                                onBitDepth = viewModel::setDownloadBitDepth,
                            )
                        }
                    }
                }

                item {
                    SettingsSectionHeader(
                        index = "09",
                        title = "NETWORK",
                        hint = "STREAMING",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.NETWORK),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.NETWORK) },
                    )
                }
                if (isOpen(SettingsSectionKeys.NETWORK)) {
                    item {
                    ChromePanel {
                        SwitchRow(
                            title = "Allow server streaming on cellular",
                            checked = settings.network.allowMeteredStreaming,
                            onCheckedChange = viewModel::setAllowMeteredStreaming,
                        )
                        SwitchRow(
                            title = "Prefer downloaded copies",
                            checked = settings.network.preferLocalCopy,
                            onCheckedChange = viewModel::setPreferLocalCopy,
                        )
                        SwitchRow(
                            title = "WiFi streams original",
                            checked = !settings.network.wifiTranscode.enabled,
                            onCheckedChange = viewModel::setWifiOriginal,
                        )
                        Text(
                            text = "CELLULAR CODEC",
                            color = chrome.muted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                        )
                        ChromeDropdown(
                            selected = settings.network.cellularTranscode.codec,
                            options = listOf(
                                AudioCodec.ORIGINAL to "Original",
                                AudioCodec.OPUS to "Opus",
                                AudioCodec.MP3 to "MP3",
                                AudioCodec.AAC to "AAC",
                                AudioCodec.FLAC to "FLAC",
                            ),
                            onSelect = viewModel::setCellularCodec,
                            contentDescription = "Cellular codec",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val codec = settings.network.cellularTranscode.codec
                        SliderRow(
                            title = "Cellular bitrate",
                            value = if (codec.isLossless) {
                                0f
                            } else {
                                settings.network.cellularTranscode.maxBitrateKbps.toFloat()
                            },
                            valueText = when (codec) {
                                AudioCodec.ORIGINAL -> "Source / original"
                                AudioCodec.FLAC, AudioCodec.WAV -> "Lossless, no cap"
                                else -> "${settings.network.cellularTranscode.maxBitrateKbps} kbps"
                            },
                            range = if (codec.isLossless) {
                                0f..1f
                            } else {
                                codec.minBitrateKbps.toFloat()..codec.maxBitrateKbps.toFloat()
                            },
                            onChange = viewModel::setCellularBitrate,
                            enabled = !codec.isLossless,
                            valueFormatter = if (codec.isLossless) {
                                null
                            } else {
                                { value: Float -> "${value.toInt()} kbps" }
                            },
                        )
                        if (codec == AudioCodec.FLAC) {
                            Text(
                                text = "FLAC is requested without a bitrate cap. The server may " +
                                    "still pick its own downsample format for very large files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = chrome.muted,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
                    }

                item {
                    SettingsSectionHeader(
                        index = "10",
                        title = "MUSIC STREAM LINKS",
                        hint = "ARTIST PAGES",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.STREAM_LINKS),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.STREAM_LINKS) },
                    )
                }
                if (isOpen(SettingsSectionKeys.STREAM_LINKS)) {
                    item {
                        ChromePanel {
                            SwitchRow(
                                title = "Show streaming icons",
                                checked = settings.streamLinks.enabled,
                                onCheckedChange = viewModel::setStreamLinksEnabled,
                                caption = "Icons under Play all on artist pages. Tap one for the artist's popular songs, profile, albums or playlists.",
                            )
                            if (settings.streamLinks.enabled) {
                                StreamPlatform.entries.forEach { platform ->
                                    Spacer(Modifier.height(8.dp))
                                    SwitchRow(
                                        title = platform.label,
                                        checked = platform in settings.streamLinks.platforms,
                                        onCheckedChange = { viewModel.toggleStreamPlatform(platform, it) },
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "CUSTOM LINKS",
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 1.2.sp,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Pick any installed app or make a service with your own image and link. Custom links open from artist pages.",
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                settings.streamLinks.customLinks.forEach { link ->
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        StreamLinkIcon(
                                            link = link,
                                            size = 38.dp,
                                            fallbackInk = chrome.ink,
                                            fallbackBackground = chrome.ink.copy(alpha = 0.10f),
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = link.label,
                                                color = chrome.ink,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = if (link.kind == CustomStreamKind.APP) {
                                                    "App shortcut · ${link.target}"
                                                } else {
                                                    link.target
                                                },
                                                color = chrome.muted,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (link.kind == CustomStreamKind.WEB) {
                                            IconButton(
                                                onClick = {
                                                    editingStreamLink = link
                                                    showStreamLinkDialog = true
                                                },
                                                modifier = Modifier.size(34.dp),
                                            ) {
                                                Icon(
                                                    Icons.Filled.Edit,
                                                    contentDescription = "Edit custom link",
                                                    tint = chrome.muted,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteCustomStreamLink(link.id) },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Delete custom link",
                                                tint = chrome.muted,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ChromeChip(
                                        label = "Add app",
                                        selected = false,
                                        onClick = { showStreamAppPicker = true },
                                    )
                                    ChromeChip(
                                        label = "Add custom service",
                                        selected = false,
                                        onClick = {
                                            editingStreamLink = null
                                            showStreamLinkDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SettingsSectionHeader(
                        index = "11",
                        title = "YOUTUBE MUSIC",
                        hint = "GOOGLE",
                        hintColor = chrome.muted,
                        motion = motion,
                        expanded = isOpen(SettingsSectionKeys.YOUTUBE),
                        onToggle = { viewModel.toggleSettingsSection(SettingsSectionKeys.YOUTUBE) },
                        logo = { YtMusicMark(size = 15.dp) },
                    )
                }
                if (isOpen(SettingsSectionKeys.YOUTUBE)) {
                    item {
                        ChromePanel {
                            SwitchRow(
                                title = stringResource(R.string.settings_youtube),
                                checked = settings.youtube.enabled,
                                onCheckedChange = viewModel::setYoutubeEnabled,
                                caption = stringResource(R.string.settings_youtube_caption),
                            )
                            if (settings.youtube.enabled) {
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = if (youtubeConnected) {
                                            "Signed in as ${youtubeAccount ?: "YouTube Music"}"
                                        } else {
                                            "Not signed in. Public search works; your library and playlists need cookies."
                                        },
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (youtubeConnected) {
                                            statusGood(chrome.dark)
                                        } else {
                                            chrome.muted
                                        },
                                    )
                                    Button(
                                        onClick = onOpenYoutube,
                                        shape = PillShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFE50914)
                                                .pillOpacity(LocalPillTransparency.current),
                                            contentColor = Color.White,
                                        ),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_youtube_open),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                youtubeMessage?.let { message ->
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = chrome.muted,
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        border = null,
                                        onClick = { showYoutubeSignIn = true },
                                        shape = PillShape,
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = chrome.ink,
                                        ),
                                    ) {
                                        Text(
                                            text = if (youtubeConnected) {
                                                "Replace sign-in"
                                            } else {
                                                "Sign in"
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                    if (youtubeConnected) {
                                        OutlinedButton(
                                            border = null,
                                            onClick = viewModel::clearYoutubeAccount,
                                            shape = PillShape,
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = chrome.ink,
                                            ),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.settings_youtube_clear),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.settings_youtube_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = chrome.muted,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.download_apps_title)
                                            .uppercase(),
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
                                OutlinedButton(
                                    border = null,
                                    onClick = { showDownloadApps = true },
                                    shape = PillShape,
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = chrome.ink,
                                    ),
                                ) {
                                    Text(
                                        text = if (settings.youtube.downloadApps.isEmpty()) {
                                            stringResource(R.string.download_apps_choose)
                                        } else {
                                            stringResource(
                                                R.string.download_apps_selected,
                                                settings.youtube.downloadApps.size,
                                            )
                                        },
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Changes save as you move. Nothing here leaves the phone.",
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                    )
                    Box(Modifier.hintAnchor("settings.hints")) {
                        SwitchRow(
                            title = "App hints",
                            checked = settings.hints.enabled,
                            onCheckedChange = viewModel::setHintsEnabled,
                            caption = "Show glass hints once on each screen as you explore.",
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = viewModel::replayWelcome,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .hintAnchor("settings.welcome"),
                        ) {
                            Text(
                                text = "Show welcome screen",
                                color = chrome.accent,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                        TextButton(
                            onClick = viewModel::resetHints,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .hintAnchor("settings.replay_hints"),
                        ) {
                            Text(
                                text = "Replay hints",
                                color = chrome.accent,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                item { SettingsQuote() }

                item { SettingsFooter() }

                item { Spacer(Modifier.height(32.dp)) }
                }

                if (showStreamAppPicker) {
                    StreamAppPickerDialog(
                        onDismiss = { showStreamAppPicker = false },
                        onPick = { app ->
                            viewModel.saveCustomStreamLink(
                                id = null,
                                label = app.label,
                                kind = CustomStreamKind.APP,
                                target = app.packageName,
                                iconUri = null,
                            )
                            showStreamAppPicker = false
                        },
                    )
                }

                if (showStreamLinkDialog) {
                    CustomStreamLinkDialog(
                        initial = editingStreamLink,
                        onDismiss = {
                            showStreamLinkDialog = false
                            editingStreamLink = null
                        },
                        onSave = { label, template, iconUri ->
                            viewModel.saveCustomStreamLink(
                                id = editingStreamLink?.id,
                                label = label,
                                kind = CustomStreamKind.WEB,
                                target = template,
                                iconUri = iconUri,
                            )
                            showStreamLinkDialog = false
                            editingStreamLink = null
                        },
                    )
                }

                if (showYoutubeCookies) {
                    YoutubeCookiesDialog(
                        onDismiss = {
                            showYoutubeCookies = false
                            viewModel.dismissYoutubeMessage()
                        },
                        onSave = { raw ->
                            showYoutubeCookies = false
                            viewModel.importYoutubeCookies(raw)
                        },
                    )
                }

                if (showYoutubeSignIn) {
                    YoutubeSignInScreen(
                        onDismiss = { showYoutubeSignIn = false },
                        onSignedIn = { raw ->
                            showYoutubeSignIn = false
                            viewModel.importYoutubeCookies(raw)
                        },
                        onPasteInstead = {
                            showYoutubeSignIn = false
                            showYoutubeCookies = true
                        },
                    )
                }

                if (showDownloadApps) {
                    DownloadAppsDialog(
                        selected = settings.youtube.downloadApps,
                        onDismiss = { showDownloadApps = false },
                        onConfirm = { packages ->
                            showDownloadApps = false
                            viewModel.setYoutubeDownloadApps(packages)
                        },
                    )
                }

                credentialTarget?.let { target ->
                    ServiceCredentialDialog(
                        target = target,
                        current = when (target) {
                            CredentialTarget.LASTFM -> settings.ui.lastFmApiKey
                            CredentialTarget.AUDIODB -> settings.ui.audioDbKey
                            CredentialTarget.LISTENBRAINZ -> settings.ui.listenBrainzToken
                        },
                        onDismiss = { credentialTarget = null },
                        onSave = { value ->
                            viewModel.setServiceCredential(target.key, value)
                        },
                    )
                }

                if (showSavePreset) {
                    SaveThemePresetDialog(
                        defaultName = "Theme ${settings.ui.themePresets.size + 1}",
                        palette = themePalette,
                        onDismiss = { showSavePreset = false },
                        onSave = { name, includeColors ->
                            showSavePreset = false
                            viewModel.saveThemePreset(name, includeColors)
                        },
                    )
                }

                if (showEqualizer) {
                    EqualizerSheet(
                        settings = settings.playback.equalizer,
                        onEnabledChange = viewModel::setEqualizerEnabled,
                        onPreampChange = viewModel::setEqualizerPreamp,
                        onBandsChange = viewModel::setEqualizerBands,
                        onReset = viewModel::resetEqualizerBands,
                        onDismiss = { showEqualizer = false },
                        compatibilityBypass = settings.playback.audioCompatibilityMode,
                    )
                }

                if (showDeviceList) {
                    OutputDeviceListSheet(
                        active = outputDevice,
                        profiles = deviceProfiles,
                        onDismiss = { showDeviceList = false },
                        onEdit = { key ->
                            showDeviceList = false
                            editingDeviceKey = key
                        },
                        onToggleFavorite = viewModel::setDeviceFavorite,
                        onDelete = viewModel::deleteDevice,
                    )
                }

                editingDeviceKey?.let { key ->
                    val isActive = key == outputDevice.key
                    val profile = deviceProfiles.firstOrNull { it.key == key }
                    val device = if (isActive) outputDevice else profile?.toDevice()
                    if (device != null) {
                        val favorite = (if (isActive) {
                            deviceProfiles.firstOrNull { it.key == key }?.favorite
                        } else {
                            profile?.favorite
                        }) == true
                        OutputDeviceSheet(
                            device = device,
                            link = if (isActive) deviceLink else null,
                            streamSampleRateHz = if (isActive) streamSampleRate else null,
                            connected = isActive,
                            favorite = favorite,
                            onDismiss = { editingDeviceKey = null },
                            onRename = { name -> viewModel.renameDevice(key, name) },
                            onPickImage = {
                                pendingDeviceImageKey = key
                                deviceImagePicker.launch("image/*")
                            },
                            onClearImage = { viewModel.setDeviceImage(key, null) },
                            onBatteryStyle = { style ->
                                viewModel.setDeviceBatteryStyle(key, style)
                            },
                            onBattery = { percent -> viewModel.setDeviceBattery(key, percent) },
                            onToggleFavorite = { viewModel.setDeviceFavorite(key, !favorite) },
                            onDelete = {
                                editingDeviceKey = null
                                viewModel.deleteDevice(key)
                            },
                            onRefreshLink = viewModel::refreshAudioLink,
                            onAssociate = { associateCodec(device.key) },
                        )
                    }
                }
            }

            if (stickyBar) {
                StickyTopBar(
                    backdrop = backdrop,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onGloballyPositioned { coordinates ->
                            val measured = with(density) { coordinates.size.height.toDp() }
                            if (measured != barHeight) barHeight = measured
                        },
                ) {
                    ChromeTopBar(
                        title = "Settings",
                        kicker = "Music server",
                        onBack = onBack,
                        username = identity.title.ifBlank {
                            state.server.username.takeIf { it.isNotBlank() }
                        },
                        modifier = Modifier.padding(horizontal = 20.dp),
                        action = {
                            ThemeModeSwitch(
                                current = settings.ui.themeMode,
                                onSelect = viewModel::setThemeMode,
                            )
                        },
                    )
                }
            }
        }
    }
}


/**
 * Theme mode pill in the Settings header, styled like the reference toggle rows: the mode
 * label sits on the left and the sun / moon / automatic glyph sits inside a themed
 * capsule on the right. Each tap cycles Light Mode -> Dark Mode -> Automatic and applies it.
 */
@Composable
private fun ThemeModeSwitch(
    current: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val selected = current.uppercase().takeIf { it == "LIGHT" || it == "DARK" } ?: "SYSTEM"
    val modes = listOf(
        Triple("LIGHT", "Light Mode", ThemeIcons.Sun),
        Triple("DARK", "Dark Mode", ThemeIcons.Moon),
        Triple("SYSTEM", "Automatic", ThemeIcons.Auto),
    )
    val index = modes.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val (_, label, icon) = modes[index]
    val next = modes[(index + 1) % modes.size].first

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.10f))
            .clickable { onSelect(next) }
            .semantics { contentDescription = "Theme mode: $label. Tap to change." }
            .padding(start = 14.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            color = chrome.ink,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .height(28.dp)
                .clip(CircleShape)
                .background(chrome.accent)
                .padding(horizontal = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = chrome.accentInk,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Custom library title and image. Blank title and no image fall back to the server's values. */
@Composable
private fun LibraryIdentitySettings(
    settings: AppSettings,
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    runCatching {
                        val out = File(context.filesDir, "library-image-${System.currentTimeMillis()}.img")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            out.outputStream().use { input.copyTo(it) }
                        }
                        out.absolutePath
                    }.getOrNull()
                }
                if (path != null) viewModel.setLibraryImagePath(path)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChromeTextField(
            value = settings.ui.libraryTitle,
            onValueChange = viewModel::setLibraryTitle,
            placeholder = "Library title (blank uses the server's name)",
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChromeChip(
                label = "Choose image",
                selected = false,
                onClick = { pickImage.launch("image/*") },
            )
            if (settings.ui.libraryImagePath != null) {
                ChromeChip(
                    label = "Use server image",
                    selected = false,
                    onClick = { viewModel.setLibraryImagePath(null) },
                )
            }
        }
    }
}

@Composable
private fun ThemePresetRow(
    preset: ThemePreset,
    applied: Boolean,
    onApply: () -> Unit,
    onDelete: () -> Unit,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(chrome.ink.copy(alpha = 0.05f))
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val colors = preset.colors
        if (colors == null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(chrome.ink.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "A",
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(colors.primary, colors.secondary, colors.background).forEach { argb ->
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color(argb.toInt())),
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = preset.name,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (colors != null) "Album art colours" else "Dynamic colours",
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
        if (applied) {
            Text(
                text = "APPLIED",
                color = chrome.accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        } else {
            ChromeChip(label = "Apply", selected = false, onClick = onApply)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Delete preset",
                tint = chrome.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SaveThemePresetDialog(
    defaultName: String,
    palette: AlbumColors,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    val chrome = LocalChrome.current
    var name by remember { mutableStateOf(defaultName) }
    var includeColors by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save theme preset") },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChromeTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    label = "Name",
                    placeholder = "Theme preset name",
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Include album art colours",
                            color = chrome.ink,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = if (includeColors) {
                                "Pins the palette showing now."
                            } else {
                                "Keeps following each album."
                            },
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(checked = includeColors, onCheckedChange = { includeColors = it })
                }
                if (includeColors) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            palette.primary,
                            palette.secondary,
                            palette.background,
                            palette.onPrimary,
                        ).forEach { color ->
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, includeColors) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
    )
}

/** Cache sizes read in GB once they pass a gigabyte; MB below that. */
internal fun cacheLabel(mb: Int): String =
    if (mb >= 1024) "%.1f GB".format(mb / 1024.0) else "$mb MB"

@Composable
private fun SystemBarChoiceRow(
    title: String,
    selected: com.dubtonic.app.domain.settings.BarVisibility,
    onSelect: (com.dubtonic.app.domain.settings.BarVisibility) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = LocalChrome.current.ink,
            style = MaterialTheme.typography.bodyMedium,
        )
        ChromeDropdown(
            selected = selected,
            options = com.dubtonic.app.domain.settings.BarVisibility.entries.map {
                it to it.label
            },
            onSelect = onSelect,
            contentDescription = title,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private data class LaunchableApp(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
)

private fun launchableApps(context: Context): List<LaunchableApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching { pm.queryIntentActivities(intent, 0) }
        .getOrDefault(emptyList())
        .mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = runCatching { info.loadLabel(pm)?.toString() }
                .getOrNull().orEmpty().trim().ifBlank { pkg }
            LaunchableApp(
                packageName = pkg,
                label = label,
                icon = runCatching { info.loadIcon(pm) }.getOrNull(),
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun StreamAppPickerDialog(
    onDismiss: () -> Unit,
    onPick: (LaunchableApp) -> Unit,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val apps = remember { launchableApps(context) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter {
            it.label.contains(query.trim(), ignoreCase = true) ||
                it.packageName.contains(query.trim(), ignoreCase = true)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
        title = { Text("Choose an app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("Search apps") },
                    shape = CircleShape,
                    colors = chromeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (filtered.isEmpty()) {
                        Text(
                            text = "No matching apps.",
                            color = chrome.muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                    filtered.forEach { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(app) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val bitmap = remember(app.packageName) {
                                runCatching {
                                    app.icon?.toBitmap(96, 96)?.asImageBitmap()
                                }.getOrNull()
                            }
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape),
                                )
                            } else {
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(chrome.ink.copy(alpha = 0.10f)),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    color = chrome.ink,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = app.packageName,
                                    color = chrome.muted,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun CustomStreamLinkDialog(
    initial: CustomStreamLink?,
    onDismiss: () -> Unit,
    onSave: (label: String, template: String, iconUri: Uri?) -> Unit,
) {
    val chrome = LocalChrome.current
    var label by remember(initial?.id) { mutableStateOf(initial?.label.orEmpty()) }
    var template by remember(initial?.id) { mutableStateOf(initial?.target.orEmpty()) }
    var pickedIcon by remember(initial?.id) { mutableStateOf<Uri?>(null) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pickedIcon = uri
    }
    val valid = label.isNotBlank() && template.isNotBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
        title = { Text(if (initial == null) "New custom service" else "Edit custom service") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (pickedIcon != null) {
                        AsyncImage(
                            model = pickedIcon,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(CircleShape),
                        )
                    } else {
                        StreamLinkIcon(
                            link = CustomStreamLink(
                                id = initial?.id ?: "preview",
                                label = label.ifBlank { "?" },
                                kind = CustomStreamKind.WEB,
                                target = template,
                                iconPath = initial?.iconPath,
                            ),
                            size = 44.dp,
                            fallbackInk = chrome.ink,
                            fallbackBackground = chrome.ink.copy(alpha = 0.10f),
                        )
                    }
                    ChromeChip(
                        label = if (pickedIcon == null && initial?.iconPath == null) {
                            "Choose image"
                        } else {
                            "Change image"
                        },
                        selected = false,
                        onClick = { imagePicker.launch("image/*") },
                    )
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(48) },
                    singleLine = true,
                    placeholder = { Text("Service name") },
                    shape = CircleShape,
                    colors = chromeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it.take(2_048) },
                    singleLine = true,
                    placeholder = { Text("https://example.com/search?q={artist}") },
                    shape = CircleShape,
                    colors = chromeFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Use {artist} where the artist name should go. Without it the link opens as written.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (valid) onSave(label.trim(), template.trim(), pickedIcon) },
                enabled = valid,
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SettingsPanelLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    Text(
        text = text,
        color = chrome.muted,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        modifier = modifier,
    )
}

@Composable
private fun ThemeGroupSection(
    title: String,
    specs: List<BuiltInThemeSpec>,
    selectedTheme: BuiltInTheme,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelect: (BuiltInTheme) -> Unit,
) {
    val chrome = LocalChrome.current
    val active = specs.firstOrNull { it.theme == selectedTheme }
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "theme-group-chevron",
    )
    val shape = RoundedCornerShape(18.dp)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    chrome.ink.copy(alpha = 0.05f).pillOpacity(LocalPillTransparency.current),
                )
                .clickable(onClick = onToggle)
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = chrome.ink,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = active?.name?.uppercase() ?: stringResource(R.string.settings_theme_count, specs.size),
                color = if (active != null) chrome.accent else chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        chrome.ink.copy(alpha = 0.08f).pillOpacity(LocalPillTransparency.current),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.cd_collapse_section else R.string.cd_expand_section,
                    ),
                    tint = chrome.muted,
                    modifier = Modifier.size(16.dp).rotate(chevron),
                )
            }
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            BuiltInThemeGrid(
                specs = specs,
                selectedTheme = selectedTheme,
                onSelect = onSelect,
            )
        }
    }
}

@Composable
private fun BuiltInThemeGrid(
    specs: List<BuiltInThemeSpec>,
    selectedTheme: BuiltInTheme,
    onSelect: (BuiltInTheme) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        specs.chunked(2).forEach { rowSpecs ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowSpecs.forEach { spec ->
                    BuiltInThemeTile(
                        modifier = Modifier.weight(1f),
                        spec = spec,
                        selected = selectedTheme == spec.theme,
                        onClick = { onSelect(spec.theme) },
                    )
                }
                if (rowSpecs.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun BuiltInThemeTile(
    spec: BuiltInThemeSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) chrome.accent.copy(alpha = 0.16f)
                else chrome.ink.copy(alpha = 0.05f),
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) chrome.accent.copy(alpha = 0.45f) else Color.Transparent,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(spec.swatches.getOrElse(0) { chrome.base })
                .border(
                    width = 1.dp,
                    color = chrome.ink.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                ),
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                spec.swatches.drop(1).take(3).forEach { swatch ->
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.35f),
                                shape = CircleShape,
                            ),
                    )
                }
            }
            if (selected) {
                Text(
                    text = stringResource(R.string.theme_active),
                    color = chrome.accentInk,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(chrome.accent)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = spec.name,
            color = chrome.ink,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = spec.tagline,
            color = chrome.muted,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BuiltInThemeRow(
    spec: BuiltInThemeSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    BuiltInThemeRow(
        name = spec.name,
        tagline = spec.tagline,
        swatches = spec.swatches,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun BuiltInThemeRow(
    name: String,
    tagline: String,
    swatches: List<Color>,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) chrome.accent.copy(alpha = 0.16f)
                else chrome.ink.copy(alpha = 0.05f),
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) chrome.accent.copy(alpha = 0.45f) else Color.Transparent,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(swatches.getOrElse(0) { chrome.base })
                .border(
                    width = 1.dp,
                    color = chrome.ink.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                swatches.drop(1).take(3).forEach { swatch ->
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.35f),
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                color = chrome.ink,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tagline,
                color = chrome.muted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.theme_active),
                color = chrome.accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
