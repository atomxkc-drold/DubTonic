package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import com.dubtonic.app.ui.chrome.ChromeDropdown
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalDarkTheme
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.ui.motion.motionBlurScroll
import com.dubtonic.app.ui.motion.trackScrollActivity
import com.dubtonic.app.feature.player.MiniPlayer
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.feature.player.QueueSheet
import com.dubtonic.app.feature.player.ArtworkBackdrop
import com.dubtonic.app.feature.player.isHiResPlayback
import com.dubtonic.app.ui.chrome.BrandMark
import com.dubtonic.app.ui.chrome.StickyBarEstimate
import com.dubtonic.app.ui.chrome.StickyTopBar
import com.dubtonic.app.ui.chrome.HeaderSearchButton
import com.dubtonic.app.ui.chrome.HeaderSmartButton
import com.dubtonic.app.ui.chrome.BrandHeader
import com.dubtonic.app.feature.hints.hintAnchor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.dubtonic.app.ui.chrome.BrandYellow
import com.dubtonic.app.ui.chrome.PillInk
import com.dubtonic.app.ui.chrome.captureStickyBackdrop
import com.dubtonic.app.ui.chrome.rememberStickyBackdropLayer
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.saturate
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.local.toTrack
import com.dubtonic.app.domain.settings.HomeShelf
import com.dubtonic.app.domain.settings.HomeShelfOrder
import com.dubtonic.app.domain.settings.RadioMixMode
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.domain.settings.TimeMachineLens
import com.dubtonic.app.feature.player.sampleRateLabel
import com.dubtonic.app.domain.settings.UndatedTrackMode
import com.dubtonic.app.ui.theme.SpringSpecs
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenLibrary: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
    onOpenYoutube: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSmart: () -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenMix: (mixId: String, seed: Long, index: Int) -> Unit = { _, _, _ -> },
    onOpenSoundPulse: () -> Unit = {},
    onOpenPlaylistMaker: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val fanTracks by viewModel.fanTracks.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val details by playerViewModel.details.collectAsStateWithLifecycle()
    val localTrack by playerViewModel.localTrack.collectAsStateWithLifecycle()
    val serverHealth by playerViewModel.serverHealth.collectAsStateWithLifecycle()
    val outputDevice by playerViewModel.outputDevice.collectAsStateWithLifecycle()
    val audioLink by playerViewModel.audioLink.collectAsStateWithLifecycle()
    val appSettings by playerViewModel.appSettings.collectAsStateWithLifecycle()

    val requestCodecAssociation = com.dubtonic.app.feature.player.rememberCodecAssociation {
        playerViewModel.refreshAudioLink()
    }

    // Keep the card's link pill honest: the codec or DAC rate can change while the screen is
    // open, and a USB DAC can be unplugged straight into a different one.
    LaunchedEffect(outputDevice.isExternal, outputDevice.key) {
        if (!outputDevice.isExternal) return@LaunchedEffect
        while (isActive) {
            playerViewModel.refreshAudioLink()
            delay(4_000L)
        }
    }
    val colors by viewModel.colors.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val mixSeed by viewModel.mixSeed.collectAsStateWithLifecycle()

    // Re-deal the mixes whenever the app is brought back to the foreground, so "entering"
    // the app means a new set of rides, not only a cold start.
    val lifecycleOwner = LocalLifecycleOwner.current
    var seenFirstStart by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                if (seenFirstStart) viewModel.regenerateMix() else seenFirstStart = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val dark = LocalDarkTheme.current
    val chrome = LocalChrome.current
    val mood = remember(clock.hour) { dayMood(clock.hour) }
    val aurora = remember(colors, mood, ui.reducedMotion) {
        auroraFor(colors.primary, colors.secondary, mood, ui.reducedMotion)
    }
    val titleFade = 1f - com.dubtonic.app.ui.chrome.LocalTitleTransparency.current
        .coerceIn(0f, 0.9f)
    val subtitleFade = 1f - com.dubtonic.app.ui.chrome.LocalSubtitleTransparency.current
        .coerceIn(0f, 0.9f)
    val ink = chrome.ink.copy(alpha = chrome.ink.alpha * titleFade)
    val muted = chrome.muted.copy(alpha = chrome.muted.alpha * subtitleFade)
    val base = chrome.base
    val accent = if (dark) aurora.glow else lerp(aurora.glow, Color(0xFF0E2A24), 0.55f)
    // The dial used the soft aurora glow, which reads lavender-grey over the dark wall.
    // Take the most luminous extracted accent and push its saturation so the ring and lens
    // chips wear the playing cover's actual colour.
    val vividAccent = remember(colors, dark) {
        val source = (listOf(colors.primary, colors.secondary) + colors.accents)
            .maxByOrNull { candidate ->
                val hsv = FloatArray(3)
                android.graphics.Color.colorToHSV(candidate.toArgb(), hsv)
                hsv[1] * (0.4f + hsv[2] * 0.6f)
            }
            ?: colors.primary
        val vivid = saturate(source, 1.45f)
        if (dark) vivid else lerp(vivid, Color(0xFF0E2A24), 0.22f)
    }
    // Morph the dial accent with the album instead of snapping between hues.
    val dialAccent by animateColorAsState(
        targetValue = vividAccent,
        animationSpec = if (ui.reducedMotion) snap() else tween(durationMillis = 700),
        label = "dialAccent",
    )
    val motion = remember(ui) { SpringSpecs(ui) }
    val animate = !ui.reducedMotion
    val scroll = rememberScrollState()
    // One album-art colour per section title, so neighbouring pills never share a tint.
    val sectionTints = remember(colors, accent) {
        colors.accents.ifEmpty { listOf(colors.primary, colors.secondary, accent) }
    }
    val stickyBar = ui.scrollBlurMode == ScrollBlurMode.STICKY
    val backdrop = rememberStickyBackdropLayer()
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(StickyBarEstimate) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }

    val local by viewModel.local.collectAsStateWithLifecycle()
    val downloadCount by viewModel.downloadCount.collectAsStateWithLifecycle()
    val downloadBytes by viewModel.downloadBytes.collectAsStateWithLifecycle()
    val streamCacheBytes by viewModel.streamCacheBytes.collectAsStateWithLifecycle()
    val imageBytes by viewModel.imageBytes.collectAsStateWithLifecycle()
    // Storage split: downloads belong to LOCAL; the read-through stream cache is CACHE;
    // SERVER is the remote remainder so the three slices stay exclusive.
    val serverBytes = remember(tracks, downloadBytes, streamCacheBytes) {
        (tracks.filter { it.subsonicId != null }.sumOf { it.sizeBytes ?: 0L } -
            downloadBytes - streamCacheBytes).coerceAtLeast(0L)
    }
    val localBytes = remember(local.tracks, downloadBytes) {
        local.tracks.sumOf { it.sizeBytes } + downloadBytes
    }
    val artwork = remember(tracks) { selectHomeArtwork(tracks).firstOrNull() }
    val playCounts by viewModel.playCounts.collectAsStateWithLifecycle()
    // The dial reads the whole library, server tracks and the folders on this phone alike.
    val localTracks = remember(local.tracks) { local.tracks.map { it.toTrack() } }
    val localArt = remember(local.tracks) {
        local.tracks.mapNotNull { file ->
            val art = file.artworkUri?.let(Uri::parse) ?: return@mapNotNull null
            file.uri to art
        }.toMap()
    }
    val dialTracks = remember(tracks, localTracks) {
        // A file that the index linked to a server song must not appear twice in the dial.
        (tracks + localTracks).distinctBy { it.canonicalId ?: it.id }
    }
    // This phone's plays plus what the server already knows. Max, not sum: the same spin is
    // often both counted here and scrobbled, and doubling it would invent plays.
    val userPlays = remember(playCounts, dialTracks) {
        val merged = playCounts.toMutableMap()
        dialTracks.forEach { track ->
            merged[track.id] = maxOf(merged[track.id] ?: 0, track.serverPlayCount)
        }
        merged
    }
    val buckets by produceState<List<EraBucket>>(
        initialValue = emptyList(),
        dialTracks, ui.timeMachineLens, userPlays,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            eraBuckets(
                tracks = dialTracks,
                lens = ui.timeMachineLens,
                localPlays = userPlays,
            )
        }
    }
    // Covers for the dial: albums per slice, with on-device artwork standing in for theirs.
    // This walks the library once per bucket, so it runs off the composition thread.
    val eraArt by produceState<Map<String, List<EraArtSource>>>(
        initialValue = emptyMap(),
        dialTracks, buckets, ui.timeMachineLens, userPlays, localArt,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buckets.associate { bucket ->
                bucket.id to tracksInEra(
                    tracks = dialTracks,
                    bucket = bucket,
                    lens = ui.timeMachineLens,
                    localPlays = userPlays,
                ).mapNotNull { track ->
                    val art = localArt[track.id] ?: run {
                        val id = track.coverArtId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        viewModel.artUri(id) ?: return@mapNotNull null
                    }
                    EraArtSource(
                        album = track.album.ifBlank { track.title },
                        year = track.year,
                        art = art,
                        format = track.format,
                        bitsPerSample = track.bitsPerSample,
                        sampleRateHz = track.sampleRateHz,
                        genre = track.primaryGenre,
                        plays = userPlays[track.id] ?: 0,
                    )
                }
            }
        }
    }
    // What the dial shows under the ring: a real song from the selected slice and the number
    // that lens is actually about (format/rate for Quality, exact plays for User plays).
    val dialArtFor: (Track) -> Uri? = { track ->
        localArt[track.id] ?: track.coverArtId
            ?.takeIf { it.isNotBlank() }
            ?.let { viewModel.artUri(it) }
    }
    val stacks by produceState<List<VibeStack>>(
        initialValue = emptyList(),
        tracks, mixSeed, ui.radioMixMode, userPlays,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buildVibeStacks(
                tracks = tracks,
                mode = ui.radioMixMode,
                limit = 6,
                minSize = 3,
                seed = mixSeed,
                localPlays = userPlays,
            )
        }
    }
    // A fresh ride every launch: the arc starts from a seeded random track, not the last one.
    val route by produceState<List<Track>>(
        initialValue = emptyList(),
        tracks, mixSeed,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            buildSonicFlow(tracks, seedId = null, maxTracks = 16, seed = mixSeed)
        }
    }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs } }
    var eraStart by rememberSaveable(tracks) { mutableStateOf<String?>(null) }
    // Bumped on every slice tap so tapping the same pill again deals a fresh random song.
    var dialPickNonce by rememberSaveable { mutableStateOf(0) }
    val selectedEra = buckets.firstOrNull { it.id == eraStart } ?: buckets.maxByOrNull { it.count }
    val dialFocus by produceState<DialFocus?>(
        initialValue = null,
        selectedEra, dialTracks, ui.timeMachineLens, userPlays, localArt, dialPickNonce,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            selectedEra?.let { bucket ->
                dialFocusFor(
                    lens = ui.timeMachineLens,
                    bucket = bucket,
                    tracks = tracksInEra(
                        tracks = dialTracks,
                        bucket = bucket,
                        lens = ui.timeMachineLens,
                        localPlays = userPlays,
                    ),
                    plays = userPlays,
                    artFor = dialArtFor,
                    random = Random.Default,
                )
            }
        }
    }

    // Home shelves: user order first, anything unknown appended by SettingsEngine.
    val shelfOrder = remember(ui.homeShelfOrder) {
        ui.homeShelfOrder.mapNotNull { name -> HomeShelf.entries.firstOrNull { it.name == name } }
            .ifEmpty { HomeShelfOrder.Default.mapNotNull { n -> HomeShelf.entries.firstOrNull { it.name == n } } }
    }
    var shelf by rememberSaveable { mutableStateOf(HomeShelf.HISTORY.name) }
    val activeShelf = shelfOrder.firstOrNull { it.name == shelf } ?: shelfOrder.first()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val mixCount by viewModel.mixCount.collectAsStateWithLifecycle()
    val artistGroups by viewModel.homeArtists.collectAsStateWithLifecycle()
    var artistFilter by rememberSaveable { mutableStateOf(ArtistFilter.MOST_PLAYED) }

    // Library covers plus a few on-device files, shuffled into one deck.
    val fanCards = remember(fanTracks, local.tracks) {
        val fromLibrary = fanTracks.map { track ->
            FanCard(
                art = viewModel.artworkFor(track),
                source = if (track.isYoutubeMusic) {
                    com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC
                } else {
                    com.dubtonic.app.core.model.PlaybackSource.SUBSONIC
                },
                onClick = { viewModel.playAlbumFrom(track) },
            )
        }
        val onDevice = local.tracks.shuffled().take(3).map { file ->
            FanCard(
                art = file.artworkUri?.let(Uri::parse),
                source = com.dubtonic.app.core.model.PlaybackSource.LOCAL,
                onClick = { viewModel.playLocalFrom(file.uri) },
            )
        }
        (fromLibrary + onDevice).shuffled()
    }

    val liked = remember(tracks) { tracks.filter { it.isFavorite } }
    val discoverPool = remember(tracks, mixSeed) {
        // "Everything, freshly dealt": a seeded sample of the whole library, so Discover is
        // a different shelf on every launch instead of the same never-played page.
        tracks.shuffled(Random(mixSeed)).take(24)
    }
    // Playlists the server has, plus mixes suggested from what is already here.
    val shelfPlaylists = remember(playlists, stacks, tracks) {
        val own: List<ShelfItem> = playlists.map { playlist ->
            ShelfItem(
                id = playlist.id,
                title = playlist.name,
                subtitle = "${playlist.songCount} tracks",
                art = playlist.coverImagePath?.let { path ->
                    runCatching { Uri.fromFile(java.io.File(path)) }.getOrNull()
                },
                artUris = playlist.coverArtIds.mapNotNull(viewModel::artUri),
                customCoverPath = playlist.coverImagePath,
                source = com.dubtonic.app.core.model.PlaybackSource.SUBSONIC,
                onClick = { onOpenPlaylist(playlist.id) },
            )
        }
        val suggested: List<ShelfItem> = stacks.take(3).map { stack ->
            val lead = stack.trackIds.firstOrNull()?.let { id -> tracks.firstOrNull { it.id == id } }
            ShelfItem(
                id = "suggested-${stack.id}",
                title = stack.title,
                subtitle = "${stack.trackIds.size} tracks · suggested",
                art = viewModel.artUri(stack.coverArtIds.firstOrNull()),
                source = when {
                    lead == null -> com.dubtonic.app.core.model.PlaybackSource.SUBSONIC
                    lead.isLocal -> com.dubtonic.app.core.model.PlaybackSource.LOCAL
                    lead.isYoutubeMusic -> com.dubtonic.app.core.model.PlaybackSource.YT_MUSIC
                    else -> com.dubtonic.app.core.model.PlaybackSource.SUBSONIC
                },
                queue = stack.trackIds,
                onClick = { viewModel.playStack(stack) },
            )
        }
        own + suggested
    }

    val trackItems: (List<Track>) -> List<ShelfItem> = { source ->
        source.map { track ->
            track.toShelfItem(viewModel.artUri(track.coverArtId)) { viewModel.playTrack(track) }
        }
    }

    val shelfItems: (HomeShelf) -> List<ShelfItem> = { target ->
        when (target) {
            HomeShelf.HISTORY -> trackItems(history)
            HomeShelf.FAVORITES -> trackItems(liked)
            HomeShelf.PLAYLISTS -> shelfPlaylists
            HomeShelf.DISCOVER -> trackItems(discoverPool)
        }
    }

    // Shelf accents follow the same ramp the shelves always used.
    val accentFor: (Int) -> Color = remember(aurora, dark) {
        { index ->
            val ramp = listOf(aurora.blobs[0], aurora.blobs[1], aurora.glow, aurora.blobs[2])
            val tint = ramp[index % ramp.size]
            if (dark) tint else lerp(tint, Color(0xFF0E2A24), 0.35f)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(base)) {
        com.dubtonic.app.ui.chrome.ChromeBackdrop(
            artwork = playback.artworkUri,
            primary = colors.primary,
            secondary = colors.secondary,
            blurRadiusDp = ui.blurRadiusDp,
            reducedMotion = ui.reducedMotion,
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().captureStickyBackdrop(backdrop, stickyBar)) {
        // New UI: flat black canvas. Album art stays inside the cards and the player.

        Scaffold(
            containerColor = Color.Transparent,
            // The column below already handles the status bar; letting Scaffold add its own
            // top inset too left a status-bar-sized hole above the brand header.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                sharedTransitionScope.MiniPlayer(
                    state = playback,
                    animatedVisibilityScope = animatedVisibilityScope,
                    onClick = onOpenPlayer,
                    onPlayPause = playerViewModel::playPause,
                    onPrevious = playerViewModel::previous,
                    onNext = playerViewModel::next,
                    onOpenQueue = { showQueue = true },
                    onOpenEqualizer = { showEqualizer = true },
                    onDismiss = playerViewModel::dismissMiniPlayer,
                    format = details?.format ?: localTrack?.codec,
                    hiRes = isHiResPlayback(details, localTrack),
                    serverHealth = serverHealth,
                    animate = animate,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .then(if (stickyBar) Modifier else Modifier.statusBarsPadding())
                    .motionBlurScroll(
                        enabled = ui.scrollBlurMode == ScrollBlurMode.MOTION && !ui.reducedMotion,
                        intensityPercent = ui.motionBlurIntensity,
                    )
                    .trackScrollActivity()
                    .verticalScroll(scroll)
                    .padding(horizontal = 20.dp),
            ) {
                if (stickyBar) {
                    Spacer(Modifier.height(barHeight))
                } else {
                    Spacer(Modifier.height(6.dp))

                    BrandHeader(
                        onSettings = onOpenSettings,
                        onSecret = viewModel::playLuckyDip,
                        settingsHintAnchor = "home.settings",
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HeaderSmartButton(
                                    onClick = onOpenSmart,
                                    modifier = Modifier.hintAnchor("home.smart"),
                                )
                                HeaderSearchButton(
                                    onClick = onOpenSearch,
                                    modifier = Modifier.hintAnchor("home.search"),
                                )
                            }
                        },
                    )

                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(ink.copy(alpha = 0.08f)),
                    )
                    Spacer(Modifier.height(16.dp))
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeSectionPill(
                        title = "YOUR MUSIC",
                        hint = "",
                        tint = sectionTints[0 % sectionTints.size],
                        dark = dark,
                        expanded = null,
                        onToggle = null,
                        compact = true,
                        outline = true,
                    )
                    Spacer(Modifier.weight(1f))
                    SpeakerJamMascot(
                        playing = playback.isPlaying,
                        modifier = Modifier.width(92.dp).height(72.dp),
                    )
                }

                Spacer(Modifier.height(10.dp))

                val formatCounts = remember(tracks) {
                    tracks
                        .groupingBy { track ->
                            val format = track.format?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
                            when {
                                format != null -> format
                                // YouTube rows have no codec until a stream resolves; their
                                // source is the honest label, not "UNKNOWN".
                                track.id.startsWith("yt:") -> "YT MUSIC"
                                else -> "UNKNOWN"
                            }
                        }
                        .eachCount()
                }

                CollectionCard(
                    trackCount = tracks.size,
                    playlistCount = shelfPlaylists.size,
                    mixCount = stacks.size + mixCount,
                    localCount = local.total,
                    downloadCount = downloadCount,
                    serverBytes = serverBytes,
                    localBytes = localBytes,
                    cacheBytes = streamCacheBytes,
                    imageBytes = imageBytes,
                    formatCounts = formatCounts,
                    graphStyle = ui.storageGraphStyle,
                    onGraphStyle = viewModel::setStorageGraphStyle,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    showYoutube = appSettings.youtube.enabled,
                    // Bluetooth and USB DACs both get the link pill; the phone's own
                    // speaker and a plain cable have no format worth reporting.
                    outputDevice = outputDevice.takeIf { it.isExternal },
                    outputLink = audioLink,
                    batteryOutline = ui.showBatteryOutline && outputDevice.isBluetooth,
                    onReadOutputLink = when {
                        // Bluetooth may need the Android association before its codec reads.
                        outputDevice.isBluetooth -> {
                            { requestCodecAssociation(outputDevice.key) }
                        }
                        // A DAC just re-reads its descriptors.
                        outputDevice.isUsb -> {
                            { playerViewModel.refreshAudioLink() }
                        }
                        else -> null
                    },
                    onOpenLibrary = {
                        viewModel.setLibraryFilter("ALL")
                        onOpenLibrary()
                    },
                    onOpenLocalLibrary = {
                        viewModel.setLibraryFilter("ALL")
                        onOpenLocalLibrary()
                    },
                    onOpenYoutube = onOpenYoutube,
                    onClearCache = viewModel::clearStreamCache,
                    onOpenSettings = onOpenSettings,
                )

                Spacer(Modifier.height(26.dp))

                AlbumFan(
                    cards = fanCards,
                    ink = ink,
                    accent = accent,
                    animate = animate,
                )

                Spacer(Modifier.height(12.dp))

                HomeQuickActions(
                    albumTint = colors.primary,
                    base = base,
                    ink = ink,
                    accent = accent,
                    enabled = tracks.isNotEmpty() && playback.isConnected,
                    onShuffleAll = viewModel::shuffleAll,
                    onOpenSoundPulse = onOpenSoundPulse,
                    onOpenPlaylistMaker = onOpenPlaylistMaker,
                )

                Spacer(Modifier.height(22.dp))

                HomeShelfPages(
                    shelves = shelfOrder,
                    selected = activeShelf,
                    modes = ui.homeShelfModes,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    content = shelfItems,
                    tintFor = viewModel::colorFor,
                    onSelect = { shelf = it.name },
                    onReorder = { order -> viewModel.setHomeShelfOrder(order.map { it.name }) },
                    onModeChange = { target, mode -> viewModel.setHomeShelfMode(target.name, mode) },
                    onPlayAll = { _, items -> viewModel.playTracksByIds(items.flatMap { it.queue }) },
                    onCreatePlaylist = onCreatePlaylist,
                )

                Spacer(Modifier.height(22.dp))

                val hasArtists = artistGroups.mostPlayed.isNotEmpty() ||
                    artistGroups.favourites.isNotEmpty() ||
                    artistGroups.notListened.isNotEmpty()
                if (hasArtists) {
                    HomeSectionPill(
                        title = "FEATURED ARTISTS",
                        hint = "",
                        tint = sectionTints[3 % sectionTints.size],
                        dark = dark,
                        expanded = null,
                        onToggle = null,
                    )
                    Spacer(Modifier.height(14.dp))
                    HomeArtistRail(
                        groups = artistGroups,
                        filter = artistFilter,
                        onFilter = { artistFilter = it },
                        colorFor = viewModel::colorFor,
                        base = base,
                        ink = ink,
                        muted = muted,
                        accent = accent,
                        motion = motion,
                        onOpenArtist = onOpenArtist,
                    )
                    Spacer(Modifier.height(22.dp))
                }

                val topRated by viewModel.topTen.collectAsStateWithLifecycle()
                // Per-artist song counts for the Top 10 meta line, from the same library
                // list the shelves already use.
                val artistSongCounts = remember(tracks) {
                    tracks.groupingBy { it.artist.trim().lowercase() }.eachCount()
                }
                var topRatedOpen by rememberSaveable { mutableStateOf(true) }
                CollapsibleSection(
                    title = "TOP TRACKS",
                    hint = "${topRated.size} TRACKS",
                    expanded = topRatedOpen,
                    onToggle = { topRatedOpen = !topRatedOpen },
                    tint = sectionTints[4 % sectionTints.size],
                    dark = dark,
                    banner = true,
                ) {
                    TopRatedList(
                        tracks = topRated,
                        accent = accent,
                        ink = ink,
                        muted = muted,
                        base = base,
                        playCounts = userPlays,
                        artistSongCounts = artistSongCounts,
                        colorFor = viewModel::colorFor,
                        artworkFor = { track -> viewModel.artworkFor(track) },
                        onPlayFrom = viewModel::playTopRatedFrom,
                    )
                }

                Spacer(Modifier.height(22.dp))

                var sonicFlowOpen by rememberSaveable { mutableStateOf(true) }
                CollapsibleSection(
                    title = "SONIC FLOW",
                    hint = "${tracks.size} TRACKS",
                    expanded = sonicFlowOpen,
                    onToggle = { sonicFlowOpen = !sonicFlowOpen },
                    tint = sectionTints[0 % sectionTints.size],
                    dark = dark,
                ) {
                    SonicFlowCard(
                        route = route,
                        trackCount = tracks.size,
                        totalDurationMs = totalDurationMs,
                        accent = accent,
                        glow = aurora.blobs[1],
                        ink = ink,
                        muted = muted,
                        animate = animate,
                        artworkFor = { track -> viewModel.artworkFor(track) },
                        // The card breathes into the playing track's extracted colour.
                        playingTint = if (playback.hasQueue) colors.primary else aurora.blobs[1],
                        isPlaying = playback.isPlaying,
                        onTogglePlay = playerViewModel::playPause,
                        onClick = {
                            viewModel.playFlow(playback.trackId)
                        },
                    )
                }

                Spacer(Modifier.height(12.dp))

                if (tracks.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    EmptyHint(ink = ink, muted = muted, onOpenSettings = onOpenSettings)
                }

                if (buckets.isNotEmpty()) {
                    Spacer(Modifier.height(30.dp))

                    var timeMachineOpen by rememberSaveable { mutableStateOf(false) }
                    CollapsibleSection(
                        title = "MUSIC DIAL",
                        hint = when (ui.timeMachineLens) {
                            TimeMachineLens.SONG_YEAR -> "${buckets.size} ERAS"
                            TimeMachineLens.USER_PLAYS -> "${buckets.size} COUNTS"
                            TimeMachineLens.QUALITY -> "${buckets.size} GRADES"
                            TimeMachineLens.GENRE -> if (buckets.size == 1) "1 GENRE" else "${buckets.size} GENRES"
                        },
                        expanded = timeMachineOpen,
                        onToggle = {
                            val opening = !timeMachineOpen
                            timeMachineOpen = opening
                            // Opening the section always lands on the quality lens first.
                            if (opening) viewModel.setTimeMachineLens(TimeMachineLens.QUALITY)
                        },
                        tint = sectionTints[1 % sectionTints.size],
                        dark = dark,
                    ) {
                        TimeMachineLensPicker(
                            selected = ui.timeMachineLens,
                            onSelect = viewModel::setTimeMachineLens,
                            accent = dialAccent,
                            ink = ink,
                            muted = muted,
                            albumsVisible = ui.dialAlbumsVisible,
                            onToggleAlbums = {
                                viewModel.setDialAlbumsVisible(!ui.dialAlbumsVisible)
                            },
                        )
                        Spacer(Modifier.height(22.dp))
                        Box(
                            Modifier.pointerInput(ui.timeMachineLens) {
                                var travelled = 0f
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        val order = TimeMachineLens.entries
                                        val index = order.indexOf(ui.timeMachineLens)
                                        when {
                                            travelled > 70f && index > 0 ->
                                                viewModel.setTimeMachineLens(order[index - 1])
                                            travelled < -70f && index < order.lastIndex ->
                                                viewModel.setTimeMachineLens(order[index + 1])
                                        }
                                        travelled = 0f
                                    },
                                    onHorizontalDrag = { change, drag ->
                                        change.consume()
                                        travelled += drag
                                    },
                                )
                            },
                        ) {
                        EraDial(
                            buckets = buckets,
                            selected = selectedEra,
                            accent = dialAccent,
                            ink = ink,
                            muted = muted,
                            animate = animate,
                            motion = ui.timeMachineMotion,
                            showAlbums = ui.dialAlbumsVisible,
                            eraArt = eraArt,
                            focus = dialFocus,
                            lens = ui.timeMachineLens,
                            spinSensitivity = ui.ringSpinSensitivity,
                            onSelect = {
                                eraStart = it.id
                                dialPickNonce++
                            },
                            onPlay = viewModel::playEra,
                        )
                        }
                    }
                }

                if (tracks.isNotEmpty()) {
                    Spacer(Modifier.height(34.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HomeSectionPill(
                            title = "RADIO FROM YOUR SHELF",
                            hint = if (stacks.isEmpty()) "" else "${stacks.size} MIXES",
                            tint = sectionTints[2 % sectionTints.size],
                            dark = dark,
                            expanded = null,
                            onToggle = null,
                            modifier = Modifier.weight(1f),
                        )
                        ChromeDropdown(
                            selected = ui.radioMixMode,
                            options = RadioMixMode.entries.map { mode -> mode to mode.label },
                            onSelect = viewModel::setRadioMixMode,
                            contentDescription = "Radio mix grouping",
                            modifier = Modifier.width(112.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    if (stacks.isNotEmpty()) {
                        VibeStackRail(
                            stacks = stacks,
                            artworkFor = viewModel::artUri,
                            accentFor = accentFor,
                            ink = ink,
                            muted = muted,
                            motion = motion,
                            onOpen = { stack, index -> onOpenMix(stack.id, mixSeed, index) },
                            onPlay = viewModel::playStack,
                        )
                    } else {
                        Text(
                            text = "No mixes for this grouping yet.",
                            color = muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }


                Spacer(Modifier.height(30.dp))
                Spacer(Modifier.height(24.dp))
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
                BrandHeader(
                    onSettings = onOpenSettings,
                    onSecret = viewModel::playLuckyDip,
                    settingsHintAnchor = "home.settings",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                HeaderSmartButton(
                                    onClick = onOpenSmart,
                                    modifier = Modifier.hintAnchor("home.smart"),
                                )
                                HeaderSearchButton(
                                    onClick = onOpenSearch,
                                    modifier = Modifier.hintAnchor("home.search"),
                                )
                            }
                        },
                )
            }
        }

        if (showQueue) {
            QueueSheet(
                state = playback,
                onDismiss = { showQueue = false },
                onPlayIndex = playerViewModel::playQueueItem,
                onRemove = playerViewModel::removeQueueItem,
                backdrop = { ArtworkBackdrop(playback.artworkUri, 30) },
            )
        }
        if (showEqualizer) {
            com.dubtonic.app.feature.player.EqualizerHost(
                viewModel = playerViewModel,
                onDismiss = { showEqualizer = false },
            )
        }
    }
}

/**
 * Picks the one song the dial reports for [bucket] and formats it for that lens. Quality
 * shows the deepest file in the slice, Genre and Song year show the most-played belonging
 * to it, and User plays shows the track with the exact count that slice stands for.
 */
private fun dialFocusFor(
    lens: TimeMachineLens,
    bucket: EraBucket,
    tracks: List<Track>,
    plays: Map<String, Int>,
    artFor: (Track) -> Uri?,
    random: Random = Random.Default,
): DialFocus? {
    if (tracks.isEmpty()) return null
    // Every slice deals one song at random, including Quality, Genre, Year and Plays.
    val flag = tracks.random(random)

    val format = flag.format?.uppercase()?.takeIf { it.isNotBlank() }
    val depth = flag.bitsPerSample?.let { "$it-bit" }
    val rate = flag.sampleRateHz?.takeIf { it > 0 }?.let { sampleRateLabel(it) }
    val kbps = flag.bitrateKbps?.takeIf { it > 0 }?.let { "$it kbps" }
    val tech = when (lens) {
        TimeMachineLens.QUALITY ->
            listOfNotNull(format, depth, rate, kbps).joinToString(" · ")
        TimeMachineLens.GENRE ->
            listOfNotNull(format, depth, rate).joinToString(" · ")
        TimeMachineLens.SONG_YEAR ->
            listOfNotNull(format, rate).joinToString(" · ")
        TimeMachineLens.USER_PLAYS ->
            listOfNotNull(format, depth, rate).joinToString(" · ")
    }.ifBlank { "Format unknown" }

    val percent = (bucket.share * 100f).roundToInt().coerceIn(0, 100)
    val slice = "${bucket.count} ${if (bucket.count == 1) "track" else "tracks"} · $percent%"
    val exactPlays = plays[flag.id] ?: 0
    val meta = when (lens) {
        TimeMachineLens.USER_PLAYS ->
            "${exactPlays} ${if (exactPlays == 1) "play" else "plays"} · $slice"
        TimeMachineLens.QUALITY ->
            "$slice · ${flag.album.ifBlank { "Unknown album" }}"
        TimeMachineLens.GENRE ->
            "$slice · ${flag.primaryGenre ?: bucket.label}"
        TimeMachineLens.SONG_YEAR ->
            "$slice · ${flag.year?.toString() ?: bucket.label}"
    }
    return DialFocus(
        title = flag.title,
        subtitle = listOf(flag.artist, flag.album)
            .filter { it.isNotBlank() }
            .joinToString(" · "),
        tech = tech,
        meta = meta,
        art = artFor(flag),
    )
}


