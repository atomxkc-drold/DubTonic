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
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.res.painterResource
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
import java.io.File
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.R
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.LocalTrack
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.feature.hints.hintAnchor
import com.dubtonic.app.feature.metadata.MetadataEditorSheet
import com.dubtonic.app.feature.playlist.AddToPlaylistSheet
import com.dubtonic.app.feature.youtube.DownloadAppsDialog
import com.dubtonic.app.feature.youtube.DownloadAppsPopup
import com.dubtonic.app.feature.youtube.YoutubeVideoPlayerSheet
import com.dubtonic.app.feature.youtube.rememberDownloadApps
import com.dubtonic.app.playback.audio.AudioLevelTap
import com.dubtonic.app.ui.chrome.AmbientTopWash
import com.dubtonic.app.ui.chrome.BrandBlue
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.ConnectionPing
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.YtMusicPlayButton
import com.dubtonic.app.ui.components.SourceWaveRing
import com.dubtonic.app.ui.icons.LyricsStyleIcon
import com.dubtonic.app.ui.icons.DownloadStyleIcon
import com.dubtonic.app.ui.icons.PlaylistStyleIcon
import com.dubtonic.app.ui.icons.MoreStyleIcon
import com.dubtonic.app.ui.icons.PlayerIcons
import com.dubtonic.app.ui.image.AlbumColors
import com.dubtonic.app.ui.theme.PillShape
import androidx.compose.runtime.State
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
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
    val editableUri = track?.localUri?.takeIf { it.isNotBlank() } ?: localTrack?.uri
    val editableCodec = track?.format?.takeIf { it.isNotBlank() } ?: localTrack?.codec.orEmpty()
    val editableArtwork = track?.coverArtId?.takeIf { it.isNotBlank() } ?: localTrack?.artworkUri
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
    // Prefer the patched ad-free YouTube app (Morphe/ReVanced, backed by microG) for video
    // playback when it is installed; fall back to the in-app IFrame sheet otherwise.
    val patchedYoutubePackage = remember(context) {
        listOf("app.morphe.android.youtube", "app.revanced.android.youtube").firstOrNull { pkg ->
            runCatching {
                context.packageManager.getPackageInfo(pkg, 0).applicationInfo?.enabled == true
            }.getOrDefault(false)
        }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var showTechInfo by remember { mutableStateOf(false) }
    var showAddToPlaylist by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showLinks by remember { mutableStateOf(false) }
    var showRelated by remember { mutableStateOf(false) }
    var showFfmpeg by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showMetadataEditor by remember { mutableStateOf(false) }
    var editingLayout by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showVideoPlayer by remember { mutableStateOf(false) }
    var audioPausedForVideo by remember { mutableStateOf(false) }
    val externalVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (audioPausedForVideo && !viewModel.playback.value.isPlaying) {
            audioPausedForVideo = false
            viewModel.playPause()
        } else {
            audioPausedForVideo = false
        }
    }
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
    BackHandler(enabled = !editingLayout) { onBack() }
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
    val statusBarVisible = appSettings.systemBars.statusBar.visibleOn(nowPlaying = true)
    val navBarVisible = appSettings.systemBars.navigationBar.visibleOn(nowPlaying = true)
    // Size presets keep a square 1:1 cover with the exact same inset on all four sides;
    // only the corner radius scales with the card.
    val artMargin = when (artworkSize) {
        0 -> 40.dp
        2 -> 0.dp
        else -> 16.dp
    }
    val artCorner = when (artworkSize) {
        0 -> 20.dp
        2 -> 36.dp
        else -> 28.dp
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
            AmbientTopWash(
                primary = colors.primary,
                secondary = colors.secondary,
                modifier = Modifier.fillMaxSize(),
            )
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
            // Rounded 1:1 artwork is aligned to the top edge so it completely covers the
            // status bar area (no status-bar inset or top margin). Side/bottom margins
            // still follow the size preset; Large has no margins at all.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = artMargin,
                        end = artMargin,
                        top = 0.dp,
                        bottom = artMargin,
                    ),
            ) {
                val side = maxWidth
                AlbumArtCard(
                    artworkUri = playback.artworkUri,
                    fadeFraction = artBottomFade(uiSettings.backdropBlurRadiusDp),
                    favorite = track?.isFavorite == true,
                    onClick = viewModel::playPause,
                    modifier = Modifier.size(side),
                    cornerRadius = artCorner,
                )
                // YouTube video shortcut overlaid on the lower-right corner of the cover for
                // YouTube Music tracks: the dark "Watch on YouTube" badge in dark mode and the
                // light "YouTube" badge in light mode.
                if (youtubeVideoId != null) {
                    val badgePainter = painterResource(
                        if (chrome.dark) R.drawable.yt_music_badge_dark else R.drawable.yt_music_badge_light,
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp)
                            .clickable {
                                val seconds = (viewModel.positionMs.value / 1000L)
                                    .coerceAtLeast(0L)
                                if (playback.isPlaying) {
                                    viewModel.playPause()
                                    audioPausedForVideo = true
                                }
                                val pkg = patchedYoutubePackage
                                if (pkg != null) {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse("vnd.youtube:$youtubeVideoId?t=$seconds"),
                                    ).apply {
                                        setPackage(pkg)
                                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { externalVideoLauncher.launch(intent) }
                                        .onFailure { showVideoPlayer = true }
                                } else {
                                    showVideoPlayer = true
                                }
                            }
                            .semantics {
                                contentDescription = "Play video on YouTube"
                            },
                    ) {
                        Image(
                            painter = badgePainter,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .height(24.dp)
                                .aspectRatio(
                                    badgePainter.intrinsicSize.width / badgePainter.intrinsicSize.height,
                                ),
                        )
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .then(if (navBarVisible) Modifier.navigationBarsPadding() else Modifier)
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        top = 8.dp,
                        bottom = 0.dp,
                    ),
            ) {

            // Movable Now Playing sections. The order is persisted in
            // AppSettings.nowPlayingLayout and edited from the 3-dot menu.
            val titleSection: @Composable () -> Unit = {
                val lyricsInQuickActions =
                    "lyrics" in appSettings.nowPlayingLayout.actions ||
                        "ffmpeg" in appSettings.nowPlayingLayout.actions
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
                            fontSize = 25.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                        )
                    }
                            }
                            "lyrics" -> if (!lyricsInQuickActions) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .semantics { contentDescription = "Lyrics" }
                                        .clickable(enabled = track != null) {
                                            showLyrics = true
                                            viewModel.loadLyrics()
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.lyrics_scroll_3d),
                                        contentDescription = null,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(38.dp),
                                    )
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
                        fontSize = 15.sp,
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
                                        Image(
                                            painter = painterResource(R.drawable.ffmpeg_pill),
                                            contentDescription = "FFmpeg settings",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .height(22.dp)
                                                .clip(RoundedCornerShape(50))
                                                .clickable(enabled = track != null) {
                                                    showFfmpeg = true
                                                },
                                        )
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
                                modifier = Modifier.size(42.dp).hintAnchor("player.ring"),
                                fallbackColor = accent,
                                onClick = { showEqualizer = true },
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

                Spacer(Modifier.height(2.dp))
            }

            val scrubberSection: @Composable () -> Unit = {
                PlaybackProgress(
                    positionMs = viewModel.positionMs,
                    durationMs = playback.durationMs,
                    trackId = playback.trackId,
                    isPlaying = playback.isPlaying,
                    accent = accent,
                    style = appSettings.nowPlayingLayout.seekStyle,
                    onSeek = viewModel::seekToFraction,
                )

                Spacer(Modifier.height(6.dp))
            }

            val actionIds = setOf(
                "edit", "ffmpeg", "download", "playlist", "device", "more",
                "mix", "lyrics", "favorite",
            )
            fun favoriteIcon(favorite: Boolean): ImageVector = when {
                appSettings.nowPlayingLayout.favoriteStyle == "THUMBS_UP" ->
                    PlayerIcons.ThumbUp
                favorite -> Icons.Filled.Favorite
                else -> Icons.Filled.FavoriteBorder
            }
            val renderAction: @Composable (String) -> Unit = { item ->
                when (item) {
    "edit" -> {
                        QuickAction(
                            icon = Icons.Filled.Edit,
                            description = if (editableUri != null) {
                                "Edit metadata"
                            } else {
                                "Edit metadata (local files only)"
                            },
                            enabled = editableUri != null,
                            onClick = { showMetadataEditor = true },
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
                                    .size(54.dp)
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
                                    size = 54.dp,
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
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .semantics { contentDescription = "More options" }
                                        .clickable { menuOpen = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MoreStyleIcon(
                                        style = appSettings.nowPlayingLayout.moreIconStyle,
                                        size = 54.dp,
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
                                canEditMetadata = editableUri != null,
                                onEditMetadata = { showMetadataEditor = true },
                                transportStyle = appSettings.nowPlayingLayout.transportStyle,
                                onTransportStyle = {
                                    viewModel.setTransportStyle(
                                        if (appSettings.nowPlayingLayout.transportStyle == "ARC") {
                                            "CLASSIC"
                                        } else {
                                            "ARC"
                                        },
                                    )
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
                    "lyrics", "ffmpeg" -> {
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
                                    .size(54.dp)
                                    .semantics { contentDescription = "Lyrics" }
                                    .clickable(enabled = track != null) {
                                        showLyrics = true
                                        viewModel.loadLyrics()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.lyrics_scroll_3d),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(46.dp),
                                )
                            }
                        }
                    }
                    "favorite" -> {
                        val favorite = track?.isFavorite == true
                        val description = if (favorite) "Remove from favorites" else "Add to favorites"
                        if (appSettings.nowPlayingLayout.favoriteStyle == "THUMBS_UP") {
                            ThumbUpQuickAction(
                                favorite = favorite,
                                enabled = track != null,
                                accent = accent,
                                contentDescription = description,
                                onClick = viewModel::toggleFavorite,
                            )
                        } else {
                            QuickAction(
                                icon = favoriteIcon(favorite),
                                description = description,
                                highlighted = favorite,
                                accent = accent,
                                enabled = track != null,
                                onClick = viewModel::toggleFavorite,
                            )
                        }
                    }
                }
            }
            val renderTransport: @Composable (String) -> Unit = { item ->
                when (item) {
    "queue" -> {
                        IconButton(
                            onClick = { showQueue = true },
                            enabled = playback.isConnected,
                            modifier = Modifier.size(52.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.queue_3d_icon),
                                contentDescription = "Up next",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(30.dp)
                                    .graphicsLayer { alpha = if (playback.isConnected) 1f else 0.35f },
                            )
                        }
                                }
    "prev" -> {
                        IconButton(
                            onClick = viewModel::previous,
                            enabled = playback.isConnected,
                            modifier = Modifier.size(60.dp),
                        ) {
                            Icon(
                                PlayerIcons.SkipPrevious, stringResource(R.string.cd_skip_previous),
                                tint = Color.White, modifier = Modifier.size(38.dp),
                            )
                        }
                                }
    "play" -> {
                        YtMusicPlayButton(
                            playing = playback.isPlaying,
                            enabled = playback.isConnected,
                            size = 82.dp,
                            source = playback.effectiveSource
                                ?: com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC,
                            parallax = !appSettings.ui.reducedMotion,
                            onClick = viewModel::playPause,
                        )
                                }
    "next" -> {
                        IconButton(
                            onClick = viewModel::next,
                            enabled = playback.isConnected,
                            modifier = Modifier.size(60.dp),
                        ) {
                            Icon(
                                PlayerIcons.SkipNext, stringResource(R.string.cd_skip_next),
                                tint = Color.White, modifier = Modifier.size(38.dp),
                            )
                        }
                                }
    "heart" -> {
                        IconButton(
                            onClick = viewModel::toggleFavorite,
                            enabled = track != null,
                            modifier = Modifier.size(52.dp),
                        ) {
                            val favorite = track?.isFavorite == true
                            val description = stringResource(
                                if (favorite) R.string.cd_unfavorite else R.string.cd_favorite,
                            )
                            if (appSettings.nowPlayingLayout.favoriteStyle == "THUMBS_UP") {
                                ThumbUpMark(
                                    favorite = favorite,
                                    enabled = track != null,
                                    size = 28.dp,
                                    contentDescription = description,
                                )
                            } else {
                                Icon(
                                    imageVector = favoriteIcon(favorite),
                                    contentDescription = description,
                                    tint = when {
                                        track == null -> Color.White.copy(alpha = 0.30f)
                                        favorite -> accent
                                        else -> Color.White.copy(alpha = 0.85f)
                                    },
                                    modifier = Modifier.size(26.dp),
                                )
                            }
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
                            Box(Modifier.hintAnchor("player.action.$item")) {
                                renderAction(item)
                            }
                        } else {
                            renderTransport(item)
                        }
                    }
                }
                // Comfortable separation between the action row and the transport row.
                Spacer(Modifier.height(12.dp))
            }

            val transportSection: @Composable () -> Unit = {
                if (appSettings.nowPlayingLayout.transportStyle == "ARC") {
                    ArcTransportRow(
                        positionMs = viewModel.positionMs,
                        durationMs = playback.durationMs,
                        isPlaying = playback.isPlaying,
                        connected = playback.isConnected,
                        accent = accent,
                        source = playback.effectiveSource
                            ?: com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC,
                        favorite = track?.isFavorite == true,
                        favoriteEnabled = track != null,
                        favoriteIcon = favoriteIcon(track?.isFavorite == true),
                        thumbsUp = appSettings.nowPlayingLayout.favoriteStyle == "THUMBS_UP",
                        reducedMotion = appSettings.ui.reducedMotion,
                        onQueue = { showQueue = true },
                        onPrevious = viewModel::previous,
                        onPlayPause = viewModel::playPause,
                        onNext = viewModel::next,
                        onFavorite = viewModel::toggleFavorite,
                        onSeek = viewModel::seekToFraction,
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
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
            }

            val visualizerSection: @Composable () -> Unit = {
                BeatVisualizer(
                    levelFlow = viewModel.levels,
                    palette = colors,
                    active = playback.isPlaying,
                    enabled = uiSettings.visualizerEnabled,
                    onEnable = { viewModel.setVisualizerEnabled(true) },
                )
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
            // Title, subtitle, badges and scrubber stack tightly from the top so there are no
            // dead gaps around the waveform. The quick-action row sits in the middle of the
            // flexible space below the waveform, with transport and the visualizer pinned to
            // the bottom edge.
            val sections = appSettings.nowPlayingLayout.sections
            val bodySections = sections.filterNot { it == "visualizer" || it == "transport" }
            val actionIndex = bodySections.indexOf("actions")
            if (actionIndex >= 0) {
                bodySections.take(actionIndex).forEach { section -> sectionContent[section]?.invoke() }
                Spacer(Modifier.weight(1f))
                sectionContent["actions"]?.invoke()
                Spacer(Modifier.weight(1f))
                bodySections.drop(actionIndex + 1).forEach { section -> sectionContent[section]?.invoke() }
            } else {
                bodySections.forEach { section -> sectionContent[section]?.invoke() }
                Spacer(Modifier.weight(1f))
            }
            if ("transport" in sections) transportSection()
            visualizerSection()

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
                artworkUri = playback.artworkUri,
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
        if (showMetadataEditor && editableUri != null) {
            MetadataEditorSheet(
                uri = editableUri,
                codec = editableCodec,
                artworkUri = editableArtwork,
                onDismiss = { showMetadataEditor = false },
            )
        }
        if (showEqualizer) {
            EqualizerHost(
                viewModel = viewModel,
                onDismiss = { showEqualizer = false },
            )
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

        val activeVideoId = youtubeVideoId
        if (showVideoPlayer && activeVideoId != null) {
            YoutubeVideoPlayerSheet(
                videoId = activeVideoId,
                title = track?.title ?: playback.title,
                startSeconds = (viewModel.positionMs.value / 1000L).toFloat(),
                onDismiss = {
                    showVideoPlayer = false
                    if (audioPausedForVideo) {
                        audioPausedForVideo = false
                        if (!playback.isPlaying) viewModel.playPause()
                    }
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
            .size(54.dp)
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
        DownloadStyleIcon(style = style, size = 54.dp)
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
    val timeStyle = MaterialTheme.typography.labelMedium.copy(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = clock(position),
            color = Color.White.copy(alpha = 0.72f),
            style = timeStyle,
            maxLines = 1,
            softWrap = false,
        )
        Box(Modifier.weight(1f)) {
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
                "DOTS" -> DotsScrubber(
                    positionMs = position,
                    durationMs = durationMs,
                    accent = accent,
                    onSeek = onSeek,
                )
                "STEPS" -> StepsScrubber(
                    positionMs = position,
                    durationMs = durationMs,
                    accent = accent,
                    onSeek = onSeek,
                )
                "WAVY" -> WavyScrubber(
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
                    height = 58.dp,
                )
            }
        }
        Text(
            text = clock(durationMs),
            color = Color.White.copy(alpha = 0.72f),
            style = timeStyle,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Poweramp-inspired transport: a large circular play/pause button wrapped in a live
 * progress ring you can tap or drag to seek, flanked by queue, prev, next and favourite.
 */
@Composable
private fun ArcTransportRow(
    positionMs: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    connected: Boolean,
    accent: Color,
    source: com.dubtonic.app.core.model.PlaybackSource,
    favorite: Boolean,
    favoriteEnabled: Boolean,
    favoriteIcon: ImageVector,
    thumbsUp: Boolean,
    reducedMotion: Boolean,
    onQueue: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onFavorite: () -> Unit,
    onSeek: (Float) -> Unit,
) {
    val positionState = positionMs.collectAsStateWithLifecycle()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fit = (maxWidth.value / 308f).coerceAtMost(1f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onQueue,
                enabled = connected,
                modifier = Modifier.size((46f * fit).dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.queue_3d_icon),
                    contentDescription = "Up next",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size((30f * fit).dp)
                        .graphicsLayer { alpha = if (connected) 1f else 0.35f },
                )
            }
            IconButton(
                onClick = onPrevious,
                enabled = connected,
                modifier = Modifier.size((54f * fit).dp),
            ) {
                Icon(
                    PlayerIcons.SkipPrevious,
                    stringResource(R.string.cd_skip_previous),
                    tint = Color.White,
                    modifier = Modifier.size((34f * fit).dp),
                )
            }
            ArcPlayButton(
                positionState = positionState,
                durationMs = durationMs,
                isPlaying = isPlaying,
                enabled = connected,
                accent = accent,
                source = source,
                reducedMotion = reducedMotion,
                ringSize = (108f * fit).dp,
                onPlayPause = onPlayPause,
                onSeek = onSeek,
            )
            IconButton(
                onClick = onNext,
                enabled = connected,
                modifier = Modifier.size((54f * fit).dp),
            ) {
                Icon(
                    PlayerIcons.SkipNext,
                    stringResource(R.string.cd_skip_next),
                    tint = Color.White,
                    modifier = Modifier.size((34f * fit).dp),
                )
            }
            IconButton(
                onClick = onFavorite,
                enabled = favoriteEnabled,
                modifier = Modifier.size((46f * fit).dp),
            ) {
                val description = stringResource(
                    if (favorite) R.string.cd_unfavorite else R.string.cd_favorite,
                )
                if (thumbsUp) {
                    ThumbUpMark(
                        favorite = favorite,
                        enabled = favoriteEnabled,
                        size = (32f * fit).dp,
                        contentDescription = description,
                    )
                } else {
                    Icon(
                        imageVector = favoriteIcon,
                        contentDescription = description,
                        tint = when {
                            !favoriteEnabled -> Color.White.copy(alpha = 0.30f)
                            favorite -> accent
                            else -> Color.White.copy(alpha = 0.85f)
                        },
                        modifier = Modifier.size((24f * fit).dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArcPlayButton(
    positionState: State<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    accent: Color,
    source: com.dubtonic.app.core.model.PlaybackSource,
    reducedMotion: Boolean,
    ringSize: Dp = 108.dp,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
) {
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(durationMs) {
                    fun seekAt(position: Offset) {
                        val radius = size.width / 2f
                        val angle = Math.toDegrees(
                            atan2(
                                (position.y - radius).toDouble(),
                                (position.x - radius).toDouble(),
                            ),
                        ).toFloat() + 90f
                        val normalized = ((angle % 360f) + 360f) % 360f
                        onSeek((normalized / 360f).coerceIn(0f, 1f))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val radius = size.width / 2f
                        val distance = hypot(
                            (down.position.x - radius).toDouble(),
                            (down.position.y - radius).toDouble(),
                        ).toFloat()
                        // Leave the centre disc to the play/pause click.
                        if (distance < radius * 0.42f) return@awaitEachGesture
                        seekAt(down.position)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            seekAt(change.position)
                            change.consume()
                        }
                    }
                },
        ) {
            val stroke = 4.5.dp.toPx()
            val inset = stroke / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = Color.White.copy(alpha = 0.18f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val fraction = if (durationMs > 0L) {
                (positionState.value.toFloat() / durationMs).coerceIn(0f, 1f)
            } else {
                0f
            }
            if (fraction > 0.001f) {
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        YtMusicPlayButton(
            playing = isPlaying,
            onClick = onPlayPause,
            size = ringSize * 0.74f,
            enabled = enabled,
            source = source,
            parallax = !reducedMotion,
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
            .height(32.dp)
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
                .size(width = 4.dp, height = 18.dp)
                .clip(RoundedCornerShape(2.dp))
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
            .height(42.dp)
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

/** A dotted progress trail: dots light up in accent up to the playhead. */
@Composable
private fun DotsScrubber(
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
    val count = 26
    Box(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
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
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            repeat(count) { index ->
                val dotFraction = (index + 0.5f) / count
                val active = dotFraction <= fraction
                Box(
                    Modifier
                        .size(if (active) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) accent else Color.White.copy(alpha = 0.22f),
                        ),
                )
            }
        }
    }
}

/** A staircase seekbar: ascending steps fill in accent up to the playhead. */
@Composable
private fun StepsScrubber(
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
    val count = 30
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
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
        repeat(count) { index ->
            val stepFraction = (index + 1f) / count
            val stepHeight = (6 + index * 22 / (count - 1)).dp
            Box(
                Modifier
                    .weight(1f)
                    .height(stepHeight)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (stepFraction <= fraction) {
                            accent
                        } else {
                            Color.White.copy(alpha = 0.18f)
                        },
                    ),
            )
        }
    }
}

/** Animated sine-wave seekbar: the wave drifts while the accent fills up to the playhead. */
@Composable
private fun WavyScrubber(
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
    val phase = rememberInfiniteTransition(label = "wavySeek").animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_800, easing = LinearEasing),
        ),
        label = "wavyPhase",
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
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
    ) {
        val mid = size.height / 2f
        val amp = size.height * 0.24f
        val cycles = 4.5f
        val animatedPhase = phase.value
        val path = Path()
        val steps = 96
        for (index in 0..steps) {
            val t = index / steps.toFloat()
            val x = size.width * t
            val y = mid + sin(t * cycles * 2f * PI.toFloat() + animatedPhase) * amp
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val stroke = Stroke(
            width = 3.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        drawPath(path = path, color = Color.White.copy(alpha = 0.20f), style = stroke)
        clipRect(right = size.width * fraction) {
            drawPath(path = path, color = accent, style = stroke)
        }
        val headX = size.width * fraction
        val headY = mid + sin(fraction * cycles * 2f * PI.toFloat() + animatedPhase) * amp
        drawCircle(color = accent, radius = 5.dp.toPx(), center = Offset(headX, headY))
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
