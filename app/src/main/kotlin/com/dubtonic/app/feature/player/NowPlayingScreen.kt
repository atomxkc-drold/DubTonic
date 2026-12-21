package com.dubtonic.app.feature.player

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.media3.common.Player
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.R
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.feature.youtube.DownloadAppsDialog
import com.dubtonic.app.feature.youtube.DownloadAppsPopup
import com.dubtonic.app.feature.youtube.rememberDownloadApps
import com.dubtonic.app.playback.audio.AudioLevelTap
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ConnectionPing
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.SourceWaveRing
import com.dubtonic.app.ui.icons.LyricsStyleIcon
import com.dubtonic.app.ui.icons.DownloadStyleIcon
import com.dubtonic.app.ui.icons.PlaylistStyleIcon
import com.dubtonic.app.ui.icons.MoreStyleIcon
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.theme.PillShape
import kotlin.math.abs
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Full-bleed artwork player.
 *
 * The cover fills the top half and is mirrored, blurred and dimmed underneath so the lower
 * half reads as a reflection of the same image rather than a flat gradient. The controls
 * sit low, directly above a bar visualiser driven by the audio pipeline.
 *
 * Gestures: double-tap the cover to favourite, swipe left/right to skip, pull down to close.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NowPlayingScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenArtist: (String) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val colors by viewModel.colors.collectAsStateWithLifecycle()
    val uiSettings by viewModel.uiSettings.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val track = details?.takeIf { it.isPlayedAs(playback.trackId) }
    val artistProfile by viewModel.artistProfile.collectAsStateWithLifecycle()
    val download by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val downloading = download?.active == true && (
        download?.trackId == playback.trackId ||
            download?.trackId == track?.id
        )
    val localTrack by viewModel.localTrack.collectAsStateWithLifecycle()
    val backdropSave by viewModel.backdropSave.collectAsStateWithLifecycle()
    val outputDevice by viewModel.outputDevice.collectAsStateWithLifecycle()
    val deviceProfiles by viewModel.deviceProfiles.collectAsStateWithLifecycle()
    val audioLink by viewModel.audioLink.collectAsStateWithLifecycle()
    LaunchedEffect(outputDevice.key, outputDevice.isBluetooth) {
        if (!outputDevice.isBluetooth) return@LaunchedEffect
        while (isActive) {
            viewModel.refreshAudioLink()
            delay(3_000L)
        }
    }
    val relatedMix by viewModel.relatedMix.collectAsStateWithLifecycle()
    val relatedNotice by viewModel.relatedNotice.collectAsStateWithLifecycle()
    val lyricsUi by viewModel.lyrics.collectAsStateWithLifecycle()
    val ffmpegVersion by viewModel.ffmpegVersion.collectAsStateWithLifecycle()
    val ffmpegUpdate by viewModel.ffmpegUpdate.collectAsStateWithLifecycle()
    // Resolve lyrics as the track changes so the button can show, before it is tapped, whether
    // this song has words; the same lookup fills the sheet when it opens.
    LaunchedEffect(track?.id) {
        if (track != null) viewModel.prepareLyrics()
    }
    // YouTube Music has no in-app download; the button hands the song to an app the user
    // picked in Settings instead.
    val fromYoutubeMusic = track?.isYoutubeMusic == true ||
        playback.effectiveSource == PlaybackSource.YT_MUSIC
    val youtubeVideoId = track?.youtubeVideoId
        ?: AudioSourceType.youtubeVideoId(playback.trackId)
    val downloadApps = rememberDownloadApps(appSettings.youtube.downloadApps)
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var showTechInfo by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showLinks by remember { mutableStateOf(false) }
    var showRelated by remember { mutableStateOf(false) }
    var showFfmpeg by remember { mutableStateOf(false) }
    var editingLayout by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showDownloadApps by remember { mutableStateOf(false) }
    var showDownloadAppsEditor by remember { mutableStateOf(false) }
    var showOutputList by remember { mutableStateOf(false) }
    var editingOutputKey by remember { mutableStateOf<String?>(null) }
    var pendingImageKey by remember { mutableStateOf<String?>(null) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showFfmpeg) {
        if (showFfmpeg) viewModel.loadFfmpegVersion()
    }
    BackHandler(enabled = editingLayout) { editingLayout = false }
    val savingText = stringResource(R.string.backdrop_saving)
    val savedText = stringResource(R.string.backdrop_saved)
    val failedText = stringResource(R.string.backdrop_save_failed)

    // API 26-28 need the legacy storage permission before Pictures/DubTonic can be written.
    val storagePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.saveBackdropImage() else viewModel.reportBackdropSaveDenied()
    }

    // Battery and codec details need the Bluetooth permission on Android 12+.
    val bluetoothPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) viewModel.refreshOutputDevice() }

    val associateCodec = rememberCodecAssociation { viewModel.refreshAudioLink() }

    val deviceImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        val key = pendingImageKey
        if (uri != null && key != null) viewModel.setOutputDeviceImage(key, uri)
    }

    fun openOutputSheet() {
        val needsBluetooth = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsBluetooth) bluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        viewModel.refreshOutputDevice()
        showOutputList = true
    }

    LaunchedEffect(backdropSave) {
        when (backdropSave) {
            BackdropSaveState.Saving -> saveMessage = savingText
            is BackdropSaveState.Saved -> {
                saveMessage = savedText
                delay(2_600)
                viewModel.dismissBackdropSave()
            }
            BackdropSaveState.Failed -> {
                saveMessage = failedText
                delay(2_600)
                viewModel.dismissBackdropSave()
            }
            BackdropSaveState.Idle -> saveMessage = null
        }
    }
    // Artwork size is a user choice in the overflow menu. Large keeps its rounded card but
    // leaves only a hair of margin, starting at the physical top edge instead of below the
    // status bar; Medium is a comfortable step down; Small keeps a wide margin.
    val artworkSize = appSettings.ui.nowPlayingArtSize
    val artMargin = when (artworkSize) {
        0 -> 34.dp
        2 -> 4.dp
        else -> 14.dp
    }
    val accent = colors.primary
    val useDefaultIcons = appSettings.nowPlayingLayout.useDefaultIcons
    val chrome = LocalChrome.current

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var cardOffset by remember { mutableFloatStateOf(0f) }
    val settleJob = remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val screenHeightPx = with(density) { screenHeightDp.toPx() }
    val dismissThreshold = with(density) { 90.dp.toPx() }
    val flingThreshold = 1_100f

    /**
     * Physics-based settle for the card. Drag updates [cardOffset] directly so the card
     * tracks the finger; on release this springs it home or carries it off screen.
     */
    fun settleCard(
        target: Float,
        spec: AnimationSpec<Float>,
        onSettled: () -> Unit = {},
    ) {
        settleJob.value?.cancel()
        settleJob.value = scope.launch {
            animate(
                initialValue = cardOffset,
                targetValue = target,
                animationSpec = spec,
            ) { value, _ -> cardOffset = value }
            onSettled()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        // Atmosphere under the card. It stays put while the card is pulled down, so the
        // gesture reveals the player's own blurred artwork instead of a black hole behind
        // it. The dim scrim makes the card read as a lifted surface.
        Box(Modifier.fillMaxSize()) {
            ArtworkBackdrop(playback.artworkUri, uiSettings.backdropBlurRadiusDp)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.46f)))
        }
        // The whole player becomes a card: it follows a downward pull, rounds its corners
        // and shrinks away instead of vanishing under a fade. Upward pulls rubber-band a
        // little before the Up Next sheet slides in over it.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pull = (cardOffset / (screenHeightPx * 0.35f)).coerceIn(0f, 1f)
                    val edit = if (editingLayout) 1f else 0f
                    translationY = cardOffset - 18.dp.toPx() * edit
                    val scale = (1f - 0.12f * pull) * (1f - 0.04f * edit)
                    scaleX = scale
                    scaleY = scale
                    shape = RoundedCornerShape(28.dp * pull)
                    clip = true
                    alpha = (1f - 0.30f * pull) * (1f - 0.10f * edit)
                }
                .then(if (editingLayout) Modifier.blur(7.dp) else Modifier)
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    detectDragGestures(
                        onDragStart = { _ ->
                            settleJob.value?.cancel()
                            settleJob.value = null
                            tracker.resetTracking()
                        },
                        onDragEnd = {
                            val velocity = tracker.calculateVelocity()
                            val dx = dragX
                            val dy = dragY
                            val vy = velocity.y
                            dragX = 0f
                            dragY = 0f
                            when {
                                abs(dx) > abs(dy) && abs(dx) > dismissThreshold -> {
                                    cardOffset = 0f
                                    if (dx > 0) viewModel.previous() else viewModel.next()
                                }
                                dy > dismissThreshold || vy > flingThreshold -> {
                                    // A spring carries the card off the bottom edge, then the
                                    // route fades into the screen behind. The station
                                    // atmosphere above means nothing goes black on the way.
                                    settleCard(
                                        target = screenHeightPx * 1.04f,
                                        spec = spring(
                                            dampingRatio = 0.82f,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                        onSettled = onBack,
                                    )
                                }
                                dy < -dismissThreshold || vy < -flingThreshold -> {
                                    // The sheet owns the travelling motion; let the card
                                    // release back while the queue rises over it.
                                    showQueue = true
                                    settleCard(
                                        target = 0f,
                                        spec = tween(220, easing = FastOutSlowInEasing),
                                    )
                                }
                                else -> settleCard(
                                    target = 0f,
                                    spec = spring(
                                        dampingRatio = 0.68f,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            dragX = 0f
                            dragY = 0f
                            settleCard(
                                target = 0f,
                                spec = spring(
                                    dampingRatio = 0.68f,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                        },
                        onDrag = { change, drag ->
                            change.consume()
                            tracker.addPosition(change.uptimeMillis, change.position)
                            dragX += drag.x
                            dragY += drag.y
                            if (abs(dragY) > abs(dragX)) {
                                // Downward follows the finger 1:1; upward is heavily damped
                                // because the queue sheet will do the real travelling.
                                val delta = if (drag.y > 0f) drag.y else drag.y * 0.12f
                                cardOffset = (cardOffset + delta)
                                    .coerceIn(-48f, screenHeightPx)
                            }
                        },
                    )
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        // Single taps belong to the art card; the screen only adds the
                        // double-tap favourite gesture.
                        detectTapGestures(
                            onDoubleTap = { viewModel.toggleFavorite() },
                        )
                    },
            )
            // The backdrop behind the card already covers the screen, so the card does not
            // composite a second full-screen blurred copy of the same cover.

            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.Start,
            ) {
            // A card with rounded corners that ends just above the title. Every size sits
            // below the status bar; Large only trims the side margin so it nearly touches the
            // screen edges.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .statusBarsPadding()
                    .padding(start = artMargin, end = artMargin, top = 2.dp),
            ) {
                AlbumArtCard(
                    artworkUri = playback.artworkUri,
                    fadeFraction = artBottomFade(uiSettings.backdropBlurRadiusDp),
                    favorite = track?.isFavorite == true,
                    onClick = viewModel::playPause,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {

            // Movable Now Playing sections. The order is persisted in
            // AppSettings.nowPlayingLayout and edited from the 3-dot menu.
            val titleSection: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    appSettings.nowPlayingLayout.title.forEach { item ->
                        when (item) {
                            "title" -> {
                    Box(Modifier.weight(1f, fill = false)) {
                        TextPill(
                            text = playback.title.ifBlank { "Nothing playing" },
                            fontSize = 23.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                        )
                    }
                            }
                            "lyrics" -> {
                    // Words found: the button takes the accent colour so availability reads at a
                    // glance. No words (or not looked up yet): it stays neutral glass.
                    val hasLyrics = track != null && lyricsUi.lyrics != null
                    if (useDefaultIcons) {
                        val lyricsFill by animateColorAsState(
                            targetValue = when {
                                hasLyrics -> accent
                                track != null -> Color.White.copy(alpha = 0.12f)
                                else -> Color.White.copy(alpha = 0.05f)
                            },
                            animationSpec = tween(240),
                            label = "lyricsFill",
                        )
                        val lyricsInk by animateColorAsState(
                            targetValue = when {
                                hasLyrics -> colors.onPrimary
                                track != null -> Color.White.copy(alpha = 0.85f)
                                else -> Color.White.copy(alpha = 0.3f)
                            },
                            animationSpec = tween(240),
                            label = "lyricsInk",
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(lyricsFill)
                                .semantics {
                                    contentDescription = if (hasLyrics) {
                                        "Lyrics available"
                                    } else {
                                        "Lyrics"
                                    }
                                }
                                .clickable(enabled = track != null) {
                                    showLyrics = true
                                    viewModel.loadLyrics()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = PlayerIcons.Lyrics,
                                contentDescription = null,
                                tint = lyricsInk,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .then(
                                    if (hasLyrics) {
                                        Modifier.border(1.5.dp, accent, CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    contentDescription = if (hasLyrics) {
                                        "Lyrics available"
                                    } else {
                                        "Lyrics"
                                    }
                                }
                                .clickable(enabled = track != null) {
                                    showLyrics = true
                                    viewModel.loadLyrics()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            LyricsStyleIcon(
                                style = appSettings.nowPlayingLayout.lyricsIconStyle,
                                size = 34.dp,
                            )
                        }
                    }
                            }
                        }
                    }
                }


            Spacer(Modifier.height(8.dp))
            }

            val subtitleSection: @Composable () -> Unit = {
                // The artist · album line is the entry point to both destinations, the same way
                // the queue opens from the control row.
                Box(
                    Modifier.clickable(enabled = track != null) { showLinks = true },
                ) {
                    TextPill(
                        text = subtitle(playback.artist, playback.album),
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(10.dp))
            }

            val badgesSection: @Composable () -> Unit = {
                val bluetoothLink = audioLink?.takeIf { it.fromBluetooth }
                val youtubeTrack = track?.isYoutubeMusic == true
                val hasBluetoothLink = outputDevice.isBluetooth && bluetoothLink != null &&
                    (bluetoothLink.codec != null || bluetoothLink.bitrateKbps != null)
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    appSettings.nowPlayingLayout.badges.forEach { item ->
                        when (item) {
                            "quality" -> {
                                Box(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        when {
                                            track != null -> QualityLine(track, accent)
                                            localTrack != null -> LocalQualityLine(localTrack!!)
                                            playback.isLocalSource ->
                                                com.dubtonic.app.ui.components.SourcePill(
                                                    source = com.dubtonic.app.core.model
                                                        .PlaybackSource.LOCAL,
                                                )
                                        }
                                        // A YouTube Music row already names the service, so
                                        // the link's codec is the useful second half of the
                                        // line. Other sources keep their codec/bitrate badges
                                        // here and the full link line below.
                                        if (youtubeTrack && hasBluetoothLink &&
                                            bluetoothLink != null
                                        ) {
                                            BluetoothLinkInline(link = bluetoothLink)
                                        }
                                    }
                                }
                            }
                            "ring" -> SourceWaveRing(
                                playing = playback.isPlaying,
                                source = playback.effectiveSource,
                                animate = !uiSettings.reducedMotion,
                                modifier = Modifier.size(38.dp),
                                fallbackColor = accent,
                            )
                            "ping" -> if (!youtubeTrack) {
                                ConnectionPing(health = serverHealth)
                            }
                            "info" -> TechInfoButton(
                                enabled = track != null || localTrack != null,
                            ) {
                                showTechInfo = true
                            }
                            "share" -> if (youtubeTrack && track != null) {
                                YoutubeShareButton(enabled = true) {
                                    shareYoutubeTrack(context, track)
                                }
                            }
                        }
                    }
                }

                if (!youtubeTrack && hasBluetoothLink && bluetoothLink != null) {
                    Spacer(Modifier.height(4.dp))
                    // Icons instead of "BT" and the codec name, sized to stay on the text line.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val linkText = Color.White.copy(alpha = 0.55f)
                        val tiny = MaterialTheme.typography.labelSmall
                        val streamRate = track?.sampleRateHz ?: localTrack?.sampleRateHz
                        if (streamRate != null) {
                            Text(
                                text = "SOURCE %.1f kHz".format(streamRate / 1000.0),
                                color = linkText,
                                style = tiny,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                            )
                            Text("·", color = linkText, style = tiny)
                        }
                        BluetoothMark(size = 15.dp)
                        bluetoothLink.codec?.let { codec ->
                            CodecMark(codec = codec, tint = linkText, height = 14.dp)
                        }
                        bluetoothLink.sampleRateHz?.let {
                            Text("·", color = linkText, style = tiny)
                            Text(
                                text = "%.1f kHz".format(it / 1000.0),
                                color = linkText,
                                style = tiny,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                            )
                        }
                        bluetoothLink.bitrateKbps?.let {
                            Text("·", color = linkText, style = tiny)
                            Text(
                                text = (if (bluetoothLink.estimated) "~" else "") + "$it kbps",
                                color = linkText,
                                style = tiny,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }

            val scrubberSection: @Composable () -> Unit = {
                PlaybackProgress(
                    positionMs = viewModel.positionMs,
                    durationMs = playback.durationMs,
                    trackId = playback.trackId,
                    isPlaying = playback.isPlaying,
                    accent = accent,
                    style = if (useDefaultIcons) {
                        "WAVEFORM"
                    } else {
                        appSettings.nowPlayingLayout.seekStyle
                    },
                    onSeek = viewModel::seekToFraction,
                )

                Spacer(Modifier.height(14.dp))
            }

            val actionIds = setOf(
                "ffmpeg", "download", "playlist", "device", "more",
                "mix", "lyrics", "favorite",
            )
            fun favoriteIcon(favorite: Boolean): ImageVector = when {
                !useDefaultIcons &&
                    appSettings.nowPlayingLayout.favoriteStyle == "THUMBS_UP" ->
                    PlayerIcons.ThumbUp
                favorite -> Icons.Filled.Favorite
                else -> Icons.Filled.FavoriteBorder
            }
            val renderAction: @Composable (String) -> Unit = { item ->
                when (item) {
    "ffmpeg" -> {
                        FfmpegQuickAction(
                            description = "FFmpeg settings — hold for related mix",
                            onLongClick = {
                                viewModel.refreshRelatedMix()
                                showRelated = true
                            },
                            onClick = { showFfmpeg = true },
                        )
                                }
    "download" -> {
                        if (useDefaultIcons) {
                            QuickAction(
                                icon = PlayerIcons.Download,
                                description = when {
                                    fromYoutubeMusic -> "Save with another app"
                                    downloading -> "Downloading"
                                    track?.isDownloaded == true -> "Download options"
                                    else -> "Download or cache"
                                },
                                highlighted = downloading || track?.isDownloaded == true,
                                accent = accent,
                                enabled = track != null || fromYoutubeMusic,
                                progress = download
                                    ?.takeIf { downloading && it.isDeterminate }
                                    ?.fraction,
                                onClick = { showDownloadApps = true },
                            )
                        } else {
                            DownloadStyleAction(
                                style = appSettings.nowPlayingLayout.downloadIconStyle,
                                description = when {
                                    fromYoutubeMusic -> "Save with another app"
                                    downloading -> "Downloading"
                                    track?.isDownloaded == true -> "Download options"
                                    else -> "Download or cache"
                                },
                                highlighted = downloading || track?.isDownloaded == true,
                                accent = accent,
                                enabled = track != null || fromYoutubeMusic,
                                progress = download
                                    ?.takeIf { downloading && it.isDeterminate }
                                    ?.fraction,
                                onClick = { showDownloadApps = true },
                            )
                        }
                                }
    "playlist" -> {
                        if (useDefaultIcons) {
                            QuickAction(
                                icon = PlayerIcons.PlaylistAdd,
                                description = "Add to playlist",
                                enabled = track != null,
                                onClick = { showAddToPlaylist = true },
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .graphicsLayer { alpha = if (track != null) 1f else 0.35f }
                                    .semantics { contentDescription = "Add to playlist" }
                                    .clickable(enabled = track != null) {
                                        showAddToPlaylist = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                PlaylistStyleIcon(
                                    style = appSettings.nowPlayingLayout.playlistIconStyle,
                                    size = 46.dp,
                                )
                            }
                        }
                                }
    "device" -> {
                        DeviceQuickAction(
                            device = outputDevice,
                            onClick = ::openOutputSheet,
                            onLongClick = ::openOutputSheet,
                        )
                                }
    "more" -> {
                        Box {
                            if (useDefaultIcons) {
                                QuickAction(
                                    icon = Icons.Filled.MoreVert,
                                    description = "More options",
                                    onClick = { menuOpen = true },
                                )
                            } else {
                                Box(
                                    Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = "More options" }
                                        .clickable { menuOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MoreStyleIcon(
                                        style = appSettings.nowPlayingLayout.moreIconStyle,
                                        size = 46.dp,
                                    )
                                }
                            }
                            NowPlayingMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                artworkUri = playback.artworkUri,
                                backdropBlurRadiusDp = uiSettings.backdropBlurRadiusDp,
                                shuffleEnabled = playback.shuffleEnabled,
                                repeatMode = playback.repeatMode,
                                compatibility = appSettings.playback.audioCompatibilityMode,
                                cellularCodec = appSettings.network.cellularTranscode.codec,
                                artSize = appSettings.ui.nowPlayingArtSize,
                                visualizerEnabled = uiSettings.visualizerEnabled,
                                onShuffle = viewModel::toggleShuffle,
                                onRepeat = viewModel::cycleRepeat,
                                onCompatibility = {
                                    viewModel.setAudioCompatibility(
                                        !appSettings.playback.audioCompatibilityMode
                                    )
                                },
                                onCellularCodec = viewModel::setCellularCodec,
                                onArtSize = viewModel::setArtworkSize,
                                onVisualizer = {
                                    viewModel.setVisualizerEnabled(!uiSettings.visualizerEnabled)
                                },
                                onSaveBackdrop = {
                                    val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                        ) != PackageManager.PERMISSION_GRANTED
                                    if (needsPermission) {
                                        storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    } else {
                                        viewModel.saveBackdropImage()
                                    }
                                },
                                onOpenQueue = { showQueue = true },
                                onOpenSettings = onOpenSettings,
                                onLyrics = {
                                    showLyrics = true
                                    viewModel.loadLyrics()
                                },
                                onEditLayout = {
                                    menuOpen = false
                                    editingLayout = true
                                },
                                canEditMetadata = !track?.localUri.isNullOrBlank(),
                                onEditMetadata = {
                                    val raw = track?.localUri.orEmpty()
                                    val uri = runCatching {
                                        if (raw.startsWith("file:")) {
                                            val path = android.net.Uri.parse(raw).path
                                                ?: error("No file path")
                                            FileProvider.getUriForFile(
                                                context,
                                                "${BuildConfig.APPLICATION_ID}.files",
                                                File(path),
                                            )
                                        } else {
                                            raw.toUri()
                                        }
                                    }.getOrNull()
                                    if (uri == null) {
                                        Toast.makeText(
                                            context,
                                            "Download this song before editing its file",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        val intent = Intent(Intent.ACTION_EDIT)
                                            .setDataAndType(uri, "audio/*")
                                            .addFlags(
                                                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                                            )
                                        val chooser = Intent.createChooser(intent, "Edit metadata")
                                        chooser.addFlags(
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                                        )
                                        runCatching { context.startActivity(chooser) }
                                            .onFailure {
                                                Toast.makeText(
                                                    context,
                                                    "No metadata editor found",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                    }
                                },
                            )
                        }
                                }
                    "mix" -> {
                        QuickAction(
                            icon = PlayerIcons.Sparkle,
                            description = "Start a mix",
                            enabled = track != null,
                            onLongClick = {
                                viewModel.refreshRelatedMix()
                                showRelated = true
                            },
                            onClick = viewModel::queueRelatedMix,
                        )
                    }
                    "lyrics" -> {
                        if (useDefaultIcons) {
                            QuickAction(
                                icon = PlayerIcons.Lyrics,
                                description = "Lyrics",
                                enabled = track != null,
                                onClick = {
                                    showLyrics = true
                                    viewModel.loadLyrics()
                                },
                            )
                        } else {
                            Box(
                                Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .semantics { contentDescription = "Lyrics" }
                                    .clickable(enabled = track != null) {
                                        showLyrics = true
                                        viewModel.loadLyrics()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                LyricsStyleIcon(
                                    style = appSettings.nowPlayingLayout.lyricsIconStyle,
                                    size = 46.dp,
                                )
                            }
                        }
                    }
                    "favorite" -> {
                        val favorite = track?.isFavorite == true
                        QuickAction(
                            icon = favoriteIcon(favorite),
                            description = if (favorite) "Remove from favorites" else "Add to favorites",
                            highlighted = favorite,
                            accent = accent,
                            enabled = track != null,
                            onClick = viewModel::toggleFavorite,
                        )
                    }
                }
            }
            val renderTransport: @Composable (String) -> Unit = { item ->
                when (item) {
    "queue" -> {
                        IconButton(
                            onClick = { showQueue = true },
                            enabled = playback.isConnected,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                PlayerIcons.Queue, "Up next",
                                tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp),
                            )
                        }
                                }
    "prev" -> {
                        IconButton(
                            onClick = viewModel::previous,
                            enabled = playback.isConnected,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(
                                PlayerIcons.SkipPrevious, stringResource(R.string.cd_skip_previous),
                                tint = Color.White, modifier = Modifier.size(34.dp),
                            )
                        }
                                }
    "play" -> {
                        val lightButtons = !LocalChrome.current.dark
                        val playFill = when {
                            lightButtons && playback.isConnected ->
                                Color.White.copy(alpha = if (playback.isPlaying) 0.92f else 0.80f)
                            lightButtons -> Color.White.copy(alpha = 0.45f)
                            playback.isConnected ->
                                Color.White.copy(alpha = if (playback.isPlaying) 0.18f else 0.10f)
                            else -> Color.White.copy(alpha = 0.05f)
                        }
                        Box(
                            Modifier.size(72.dp).clip(CircleShape)
                                .background(playFill)
                        
                                .clickable(enabled = playback.isConnected, onClick = viewModel::playPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (playback.isPlaying) PlayerIcons.Pause else Icons.Filled.PlayArrow,
                                contentDescription = stringResource(
                                    if (playback.isPlaying) R.string.cd_pause else R.string.cd_play,
                                ),
                                tint = when {
                                    lightButtons && playback.isConnected -> Color.Black
                                    lightButtons -> Color.Black.copy(alpha = 0.35f)
                                    playback.isConnected -> Color.White
                                    else -> Color.White.copy(alpha = 0.35f)
                                },
                                modifier = Modifier.size(40.dp),
                            )
                        }
                                }
    "next" -> {
                        IconButton(
                            onClick = viewModel::next,
                            enabled = playback.isConnected,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(
                                PlayerIcons.SkipNext, stringResource(R.string.cd_skip_next),
                                tint = Color.White, modifier = Modifier.size(34.dp),
                            )
                        }
                                }
    "heart" -> {
                        IconButton(
                            onClick = viewModel::toggleFavorite,
                            enabled = track != null,
                            modifier = Modifier.size(48.dp),
                        ) {
                            val favorite = track?.isFavorite == true
                            Icon(
                                imageVector = favoriteIcon(favorite),
                                contentDescription = stringResource(
                                    if (favorite) R.string.cd_unfavorite else R.string.cd_favorite,
                                ),
                                tint = when {
                                    track == null -> Color.White.copy(alpha = 0.30f)
                                    favorite -> accent
                                    else -> Color.White.copy(alpha = 0.85f)
                                },
                                modifier = Modifier.size(24.dp),
                            )
                        }
                                }
                }
            }
            val actionsSection: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    appSettings.nowPlayingLayout.actions.forEach { item ->
                        if (item in actionIds) {
                            renderAction(item)
                        } else {
                            renderTransport(item)
                        }
                    }
                }
                // Comfortable separation between the action row and the transport row.
                Spacer(Modifier.height(12.dp))
            }

            val transportSection: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    appSettings.nowPlayingLayout.transport.forEach { item ->
                        if (item in actionIds) {
                            renderAction(item)
                        } else {
                            renderTransport(item)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            val visualizerSection: @Composable () -> Unit = {
                BeatVisualizer(
                    levelFlow = viewModel.levels,
                    palette = colors,
                    active = playback.isPlaying,
                    enabled = uiSettings.visualizerEnabled,
                    onEnable = { viewModel.setVisualizerEnabled(true) },
                )
                    Spacer(Modifier.height(4.dp))
            }

            val sectionContent: Map<String, @Composable () -> Unit> = mapOf(
                "title" to titleSection,
                "subtitle" to subtitleSection,
                "badges" to badgesSection,
                "scrubber" to scrubberSection,
                "actions" to actionsSection,
                "transport" to transportSection,
                "visualizer" to visualizerSection,
            )
            appSettings.nowPlayingLayout.sections.forEach { section ->
                sectionContent[section]?.invoke()
            }

            }
        }

        // The cover owns the top edge, so the back arrow floats over the artwork.
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp),
        ) {
            val lightBack = !LocalChrome.current.dark
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (lightBack) Color.White.copy(alpha = 0.82f) else Color.Transparent,
                    ),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = if (lightBack) Color.Black else Color.White.copy(alpha = 0.85f),
                )
            }
        }
        }

        AnimatedVisibility(
            visible = editingLayout,
            modifier = Modifier.fillMaxSize(),
            enter = androidx.compose.animation.fadeIn(
                androidx.compose.animation.core.tween(180),
            ) + androidx.compose.animation.slideInVertically(
                animationSpec = androidx.compose.animation.core.tween(240),
            ) { height -> height / 10 },
            exit = androidx.compose.animation.fadeOut(
                androidx.compose.animation.core.tween(160),
            ),
        ) {
            NowPlayingLayoutEditor(
                layout = appSettings.nowPlayingLayout,
                artSize = appSettings.ui.nowPlayingArtSize,
                onLayoutChange = viewModel::setNowPlayingLayout,
                onArtSize = viewModel::setArtworkSize,
                onReset = viewModel::resetNowPlayingLayout,
                onClose = { editingLayout = false },
            )
        }

        val toast = saveMessage ?: relatedNotice
        AnimatedVisibility(
            visible = toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 148.dp),
        ) {
            TextPill(
                text = toast.orEmpty(),
                fontSize = 13.sp,
                color = Color.White,
            )
        }

        if (showTechInfo) {
            if (track != null) {
                TrackTechDialog(track = track, onDismiss = { showTechInfo = false })
            } else {
                localTrack?.let { LocalTechDialog(it) { showTechInfo = false } }
            }
        }

        if (showQueue) {
            QueueSheet(
                state = playback,
                onDismiss = { showQueue = false },
                onPlayIndex = viewModel::playQueueItem,
                onRemove = viewModel::removeQueueItem,
                dark = true,
                backdrop = {
                    ArtworkBackdrop(playback.artworkUri, uiSettings.backdropBlurRadiusDp)
                },
            )

        }

        if (showLyrics) {
            LyricsSheet(
                title = track?.title ?: playback.title,
                artist = track?.artist ?: playback.artist,
                ui = lyricsUi,
                positionMs = viewModel.positionMs,
                onDismiss = { showLyrics = false },
            )
        }
        if (showAddToPlaylist) {
            track?.let { current ->
                AddToPlaylistSheet(
                    trackIds = listOf(current.id),
                    onDismiss = { showAddToPlaylist = false },
                )
            }
        }

        if (showFfmpeg) {
            FfmpegSheet(
                settings = appSettings.downloads,
                song = FfmpegSongFacts(
                    title = track?.title ?: localTrack?.title ?: playback.title,
                    codec = track?.format ?: localTrack?.codec,
                    bitDepth = track?.bitsPerSample ?: localTrack?.bitsPerSample,
                    sampleRateHz = track?.sampleRateHz ?: localTrack?.sampleRateHz,
                    bitrateKbps = track?.bitrateKbps ?: localTrack?.bitrateKbps,
                    channels = track?.channels,
                ),
                available = viewModel.ffmpegAvailable,
                version = ffmpegVersion,
                update = ffmpegUpdate,
                onDismiss = { showFfmpeg = false },
                onConvert = viewModel::setDownloadConversion,
                onCodec = viewModel::setDownloadCodec,
                onBitrate = viewModel::setDownloadBitrate,
                onSampleRate = viewModel::setDownloadSampleRate,
                onChannels = viewModel::setDownloadChannels,
                onBitDepth = viewModel::setDownloadBitDepth,
                onCheckUpdate = viewModel::checkFfmpegUpdate,
            )
        }

        if (showRelated) {
            RelatedMixSheet(
                seedTitle = track?.title ?: playback.title,
                seedArtist = track?.artist ?: playback.artist,
                tracks = relatedMix,
                accent = accent,
                notice = relatedNotice,
                onDismiss = { showRelated = false },
                onPlayFrom = viewModel::playRelatedFrom,
                onPlayNext = viewModel::queueRelatedNext,
                onAddAll = viewModel::addRelatedToQueue,
                onSavePlaylist = viewModel::saveRelatedAsPlaylist,
            )
        }

        if (showOutputList) {
            OutputDeviceListSheet(
                active = outputDevice,
                profiles = deviceProfiles,
                onDismiss = { showOutputList = false },
                onEdit = { key ->
                    showOutputList = false
                    editingOutputKey = key
                },
                onToggleFavorite = viewModel::setOutputFavorite,
                onDelete = viewModel::deleteOutputDevice,
            )
        }

        editingOutputKey?.let { key ->
            val isActive = key == outputDevice.key
            val profile = deviceProfiles.firstOrNull { it.key == key }
            val device = if (isActive) {
                outputDevice
            } else {
                profile?.toDevice()
            }
            if (device != null) {
                val favorite = (if (isActive) {
                    deviceProfiles.firstOrNull { it.key == key }?.favorite
                } else {
                    profile?.favorite
                }) == true
                OutputDeviceSheet(
                    device = device,
                    link = if (isActive) audioLink else null,
                    streamSampleRateHz = track?.sampleRateHz ?: localTrack?.sampleRateHz,
                    connected = isActive,
                    favorite = favorite,
                    onDismiss = { editingOutputKey = null },
                    onRename = { name -> viewModel.renameOutputDevice(key, name) },
                    onPickImage = {
                        pendingImageKey = key
                        deviceImagePicker.launch("image/*")
                    },
                    onClearImage = { viewModel.setOutputDeviceImage(key, null) },
                    onBatteryStyle = { style -> viewModel.setOutputBatteryStyle(key, style) },
                    onBattery = { percent -> viewModel.setOutputBattery(key, percent) },
                    onToggleFavorite = { viewModel.setOutputFavorite(key, !favorite) },
                    onDelete = {
                        editingOutputKey = null
                        viewModel.deleteOutputDevice(key)
                    },
                    onRefreshLink = viewModel::refreshAudioLink,
                    onAssociate = { associateCodec(device.key) },
                )
            }
        }

        // Tapping the artist · album line: pick a destination, each shown with its own art.
        if (showLinks) {
            val linked = track
            if (linked != null) {
                TrackLinkSheet(
                    artistName = playback.artist,
                    albumName = playback.album,
                    artistArt = artistProfile?.heroUrl?.toUri() ?: playback.artworkUri,
                    albumArt = playback.artworkUri,
                    canOpenArtist = !linked.artistId.isNullOrBlank(),
                    canOpenAlbum = !linked.albumId.isNullOrBlank(),
                    onDismiss = { showLinks = false },
                    onOpenArtist = {
                        showLinks = false
                        linked.artistId?.let(onOpenArtist)
                    },
                    onOpenAlbum = {
                        showLinks = false
                        linked.albumId?.let(onOpenAlbum)
                    },
                )
            }
        }

        if (showDownloadApps) {
            val downloaded = track?.isDownloaded == true
            DownloadAppsPopup(
                apps = downloadApps,
                title = track?.title ?: playback.title,
                artist = track?.artist ?: playback.artist,
                videoId = youtubeVideoId,
                onEditApps = {
                    showDownloadApps = false
                    showDownloadAppsEditor = true
                },
                onDismiss = { showDownloadApps = false },
                cacheLabel = if (downloaded) {
                    stringResource(R.string.download_cache_remove)
                } else {
                    stringResource(R.string.download_cache_title)
                },
                cacheCaption = if (downloading) {
                    stringResource(R.string.download_cache_busy)
                } else {
                    stringResource(R.string.download_cache_caption)
                },
                cacheHighlighted = downloaded || downloading,
                cacheBadge = if (downloaded) {
                    stringResource(R.string.download_cache_cached)
                } else {
                    null
                },
                cacheIconStyle = appSettings.nowPlayingLayout.downloadIconStyle,
                onCache = if (
                    !fromYoutubeMusic &&
                    track != null &&
                    (AudioSourceType.SUBSONIC in track.audioSources || !track.isLocal)
                ) {
                    { viewModel.toggleDownload() }
                } else {
                    null
                },
            )
        }

        if (showDownloadAppsEditor) {
            DownloadAppsDialog(
                selected = appSettings.youtube.downloadApps,
                onDismiss = { showDownloadAppsEditor = false },
                onConfirm = { packages ->
                    showDownloadAppsEditor = false
                    viewModel.setDownloadApps(packages)
                },
            )
        }
    }
}

/**
 * Scrubber plus elapsed/total clocks. It subscribes to the position flow on its own, so the
 * twice-a-second tick repaints this row without recomposing the Now Playing chrome.
 */
@Composable
private fun DownloadStyleAction(
    style: String,
    description: String,
    highlighted: Boolean,
    accent: Color,
    enabled: Boolean,
    progress: Float?,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .then(
                if (highlighted) {
                    Modifier.border(2.dp, accent, CircleShape)
                } else {
                    Modifier
                },
            )
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        DownloadStyleIcon(style = style, size = 46.dp)
        if (progress != null) {
            Canvas(Modifier.matchParentSize()) {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2f
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                )
            }
        }
    }
}

@Composable
private fun PlaybackProgress(
    positionMs: StateFlow<Long>,
    durationMs: Long,
    trackId: String,
    isPlaying: Boolean,
    accent: Color,
    style: String,
    onSeek: (Float) -> Unit,
) {
    val position by positionMs.collectAsStateWithLifecycle()
    when (style) {
        "LINE" -> LineScrubber(
            positionMs = position,
            durationMs = durationMs,
            accent = accent,
            onSeek = onSeek,
        )
        "BARS" -> BarsScrubber(
            positionMs = position,
            durationMs = durationMs,
            accent = accent,
            onSeek = onSeek,
        )
        else -> WaveformScrubber(
            trackId = trackId,
            positionMs = position,
            durationMs = durationMs,
            isPlaying = isPlaying,
            accent = accent,
            onSeek = onSeek,
        )
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = clock(position),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = clock(durationMs),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** A clean single-line seekbar, with a draggable thumb. */
@Composable
private fun LineScrubber(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    onSeek: (Float) -> Unit,
) {
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    var widthPx by remember { mutableIntStateOf(1) }
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(30.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    onSeek((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures { change, _ ->
                    onSeek((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f)),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(CircleShape)
                .background(accent),
        )
        val thumbX = with(density) {
            (widthPx * fraction).toDp()
        } - 6.dp
        val maxThumbX = (with(density) { widthPx.toDp() } - 12.dp).coerceAtLeast(0.dp)
        Box(
            Modifier
                .offset(x = thumbX.coerceIn(0.dp, maxThumbX))
                .size(12.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}

/** A bar-based seekbar: each bar is a piece of the track, filled up to the playhead. */
@Composable
private fun BarsScrubber(
    positionMs: Long,
    durationMs: Long,
    accent: Color,
    onSeek: (Float) -> Unit,
) {
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    var widthPx by remember { mutableIntStateOf(1) }
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    onSeek((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures { change, _ ->
                    onSeek((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(36) { index ->
            val barFraction = (index + 1) / 36f
            Box(
                Modifier
                    .weight(1f)
                    .height((6 + (index * 7) % 18).dp)
                    .clip(CircleShape)
                    .background(
                        if (barFraction <= fraction) {
                            accent
                        } else {
                            Color.White.copy(alpha = 0.20f)
                        },
                    ),
            )
        }
    }
}

/** Compact Bluetooth codec/sample/bitrate line that sits beside the YouTube Music pill. */
@Composable
private fun BluetoothLinkInline(link: com.dubtonic.app.playback.AudioLinkFormat) {
    val tint = Color.White.copy(alpha = 0.58f)
    val style = MaterialTheme.typography.labelSmall
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BluetoothMark(size = 13.dp)
        link.codec?.let { codec -> CodecMark(codec = codec, tint = tint, height = 13.dp) }
        link.sampleRateHz?.let { rate ->
            if (link.codec != null) Text("·", color = tint, style = style)
            Text(
                text = "%.1f kHz".format(rate / 1000.0),
                color = tint,
                style = style,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        link.bitrateKbps?.let { kbps ->
            if (link.codec != null || link.sampleRateHz != null) {
                Text("·", color = tint, style = style)
            }
            Text(
                text = (if (link.estimated) "~" else "") + "$kbps kbps",
                color = tint,
                style = style,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}


/** Hands the YouTube Music watch page to any app that takes a share intent. */
private fun shareYoutubeTrack(context: android.content.Context, track: Track) {
    val id = track.youtubeVideoId ?: return
    val url = "https://music.youtube.com/watch?v=$id"
    val text = buildString {
        append(track.title.ifBlank { "YouTube Music" })
        if (track.artist.isNotBlank()) append(" · ").append(track.artist)
        append('\n').append(url)
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
        putExtra(android.content.Intent.EXTRA_SUBJECT, track.title)
    }
    // A share sheet without a host would crash the player; the globe fallback is not worth
    // the interruption, so the click just does nothing.
    runCatching {
        context.startActivity(android.content.Intent.createChooser(send, "Share on YouTube Music"))
    }
}
