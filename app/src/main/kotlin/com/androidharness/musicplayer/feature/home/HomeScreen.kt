package com.androidharness.musicplayer.feature.home

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.androidharness.musicplayer.ui.motion.motionBlurScroll
import com.androidharness.musicplayer.feature.player.MiniPlayer
import com.androidharness.musicplayer.feature.player.PlayerViewModel
import com.androidharness.musicplayer.ui.chrome.BrandMark
import com.androidharness.musicplayer.ui.chrome.SectionLabel
import com.androidharness.musicplayer.ui.chrome.SubsonicBrandHeader
import com.androidharness.musicplayer.ui.chrome.BrandYellow
import com.androidharness.musicplayer.ui.chrome.PillInk
import com.androidharness.musicplayer.ui.icons.PlayerIcons
import com.androidharness.musicplayer.ui.theme.PillShape
import com.androidharness.musicplayer.core.model.Track
import com.androidharness.musicplayer.data.settings.HomeShelf
import com.androidharness.musicplayer.data.settings.HomeShelfOrder
import com.androidharness.musicplayer.data.settings.TimeMachineLens
import com.androidharness.musicplayer.data.settings.UndatedTrackMode
import com.androidharness.musicplayer.ui.theme.SpringSpecs

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenLibrary: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    playerViewModel: PlayerViewModel = hiltViewModel(),
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val fanTracks by viewModel.fanTracks.collectAsStateWithLifecycle()
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val colors by viewModel.colors.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val clock by viewModel.clock.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    val dark = isSystemInDarkTheme()
    val mood = remember(clock.hour) { dayMood(clock.hour) }
    // While a track plays the kicker reports on its artist instead of the clock; a new
    // song usually lands on a different fact, so the top line keeps moving.
    val artistLine = remember(playback.artist, playback.trackId, tracks) {
        artistKicker(playback.artist, playback.trackId, tracks)
    }
    val aurora = remember(colors, mood, ui.reducedMotion) {
        auroraFor(colors.primary, colors.secondary, mood, ui.reducedMotion)
    }
    val ink = if (dark) Color(0xFFF4F2EB) else Color(0xFF101613)
    val muted = if (dark) Color(0xFFB5BBB4) else Color(0xFF59625C)
    val base = if (dark) Color(0xFF0B0F0E) else Color(0xFFF3F2EE)
    val accent = if (dark) aurora.glow else lerp(aurora.glow, Color(0xFF0E2A24), 0.55f)
    val motion = remember(ui) { SpringSpecs(ui) }
    val animate = !ui.reducedMotion
    val scroll = rememberScrollState()

    val artwork = remember(tracks) { selectHomeArtwork(tracks).firstOrNull() }
    val playCounts by viewModel.playCounts.collectAsStateWithLifecycle()
    val buckets = remember(tracks, ui.timeMachineLens, ui.undatedTrackMode, playCounts, ui.globalStreamsOptIn) {
        eraBuckets(
            tracks = tracks,
            lens = ui.timeMachineLens,
            undatedMode = ui.undatedTrackMode,
            localPlays = playCounts,
        )
    }
    // Covers for the dial: up to a few albums per slice, including the undated pile.
    val eraArt = remember(tracks, buckets, ui.timeMachineLens, playCounts) {
        buckets.associate { bucket ->
            bucket.id to tracksInEra(
                tracks = tracks,
                bucket = bucket,
                lens = ui.timeMachineLens,
                localPlays = playCounts,
            ).mapNotNull { track ->
                val id = track.coverArtId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val art = viewModel.artUri(id) ?: return@mapNotNull null
                EraArtSource(
                    album = track.album.ifBlank { track.title },
                    year = track.year,
                    art = art,
                )
            }
        }
    }
    val stacks = remember(tracks) { buildVibeStacks(tracks, limit = 6, minSize = 3) }
    // The persisted seed reopens the arc where the last ride started.
    val route = remember(tracks, ui.lastSonicFlowTrackId) {
        buildSonicFlow(tracks, seedId = ui.lastSonicFlowTrackId, maxTracks = 16)
    }
    var eraStart by rememberSaveable(tracks) { mutableStateOf<String?>(null) }
    val selectedEra = buckets.firstOrNull { it.id == eraStart } ?: buckets.maxByOrNull { it.count }
    val undatedCount = remember(tracks) { undatedTracks(tracks).size }

    // Home shelves: user order first, anything unknown appended by SettingsEngine.
    val shelfOrder = remember(ui.homeShelfOrder) {
        ui.homeShelfOrder.mapNotNull { name -> HomeShelf.entries.firstOrNull { it.name == name } }
            .ifEmpty { HomeShelfOrder.Default.mapNotNull { n -> HomeShelf.entries.firstOrNull { it.name == n } } }
    }
    var shelf by rememberSaveable { mutableStateOf(HomeShelf.HISTORY.name) }
    val activeShelf = shelfOrder.firstOrNull { it.name == shelf } ?: shelfOrder.first()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val neverPlayed by viewModel.neverPlayed.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val local by viewModel.local.collectAsStateWithLifecycle()

    // Library covers plus a few on-device files, shuffled into one deck.
    val fanCards = remember(fanTracks, local.tracks) {
        val fromLibrary = fanTracks.map { track ->
            FanCard(
                art = viewModel.artworkFor(track),
                local = false,
                onClick = { viewModel.playAlbumFrom(track) },
            )
        }
        val onDevice = local.tracks.shuffled().take(3).map { file ->
            FanCard(
                art = file.artworkUri?.let(Uri::parse),
                local = true,
                onClick = { viewModel.playLocalFrom(file.uri) },
            )
        }
        (fromLibrary + onDevice).shuffled()
    }

    val liked = remember(tracks) { tracks.filter { it.isFavorite } }
    val discoverPool = remember(neverPlayed, tracks) {
        neverPlayed.ifEmpty { tracks.shuffled().take(24) }
    }
    // Playlists the server has, plus mixes suggested from what is already here.
    val shelfPlaylists = remember(playlists, stacks) {
        val own: List<ShelfItem> = playlists.map { playlist ->
            ShelfItem(
                id = playlist.id,
                title = playlist.name,
                subtitle = "${playlist.songCount} tracks",
                onClick = { viewModel.playPlaylist(playlist.id) },
            )
        }
        val suggested: List<ShelfItem> = stacks.take(3).map { stack ->
            ShelfItem(
                id = "suggested-${stack.id}",
                title = stack.title,
                subtitle = "${stack.trackIds.size} tracks · suggested",
                art = viewModel.artUri(stack.coverArtIds.firstOrNull()),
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
        HomeBackdrop(
            spec = aurora,
            artwork = playback.artworkUri ?: viewModel.artUri(artwork?.coverArtId),
            dark = dark,
            blurRadiusDp = ui.blurRadiusDp,
            parallaxPx = scroll.value.toFloat(),
        )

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
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .statusBarsPadding()
                    .motionBlurScroll(
                        enabled = ui.scrollMotionBlur && !ui.reducedMotion,
                        intensityPercent = ui.motionBlurIntensity,
                    )
                    .verticalScroll(scroll)
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(6.dp))

                SubsonicBrandHeader(
                    username = session?.username,
                    onSettings = onOpenSettings,
                )

                Spacer(Modifier.height(24.dp))

                val kickerLine = artistLine?.line ?: moodKicker(mood, clock.hour, clock.minute)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PulseDot(active = animate, color = accent)
                    Spacer(Modifier.size(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (animate) {
                            Crossfade(
                                targetState = kickerLine,
                                animationSpec = tween(durationMillis = 320),
                                label = "kicker",
                            ) { line -> KickerText(line, muted) }
                        } else {
                            KickerText(kickerLine, muted)
                        }
                    }
                    if (artistLine == null) {
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "· ${tracks.size} TRACKS",
                            color = muted.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = mood.headline,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        brush = Brush.linearGradient(
                            listOf(ink, lerp(ink, accent, 0.72f), ink.copy(alpha = 0.85f)),
                        ),
                    ),
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (tracks.isEmpty()) {
                        "Connect your server and sync the library. Then this wall starts breathing."
                    } else {
                        mood.blurb
                    },
                    color = muted,
                    style = MaterialTheme.typography.bodyLarge,
                )

                Spacer(Modifier.height(18.dp))

                if (playback.hasQueue) {
                    NowPlayingStrip(
                        playback = playback,
                        accent = accent,
                        ink = ink,
                        muted = muted,
                        animate = animate,
                        onClick = onOpenPlayer,
                    )
                    Spacer(Modifier.height(16.dp))
                }

                CollectionCard(
                    trackCount = tracks.size,
                    playlistCount = playlists.size,
                    localCount = local.total,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    onOpenLibrary = {
                        viewModel.setLibraryFilter("ALL")
                        onOpenLibrary()
                    },
                    onOpenLocalLibrary = {
                        viewModel.setLibraryFilter("LOCAL")
                        onOpenLibrary()
                    },
                )

                Spacer(Modifier.height(26.dp))

                AlbumFan(
                    cards = fanCards,
                    ink = ink,
                    accent = accent,
                    animate = animate,
                )

                Spacer(Modifier.height(18.dp))

                HomeShelfPages(
                    shelves = shelfOrder,
                    selected = activeShelf,
                    modes = ui.homeShelfModes,
                    accent = accent,
                    ink = ink,
                    muted = muted,
                    content = shelfItems,
                    onSelect = { shelf = it.name },
                    onReorder = { order -> viewModel.setHomeShelfOrder(order.map { it.name }) },
                    onModeChange = { target, mode -> viewModel.setHomeShelfMode(target.name, mode) },
                    onPlayAll = { _, items -> viewModel.playTracksByIds(items.flatMap { it.queue }) },
                )

                Spacer(Modifier.height(22.dp))

                var sonicFlowOpen by rememberSaveable { mutableStateOf(true) }
                CollapsibleSection(
                    title = "SONIC FLOW",
                    hint = "${tracks.size} TRACKS",
                    expanded = sonicFlowOpen,
                    onToggle = { sonicFlowOpen = !sonicFlowOpen },
                    accent = accent,
                    ink = ink,
                    muted = muted,
                ) {
                    SonicFlowCard(
                        route = route,
                        trackCount = tracks.size,
                        totalDurationMs = tracks.sumOf { it.durationMs },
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
                            viewModel.playFlow(
                                playback.trackId.ifBlank { ui.lastSonicFlowTrackId.orEmpty() },
                            )
                        },
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = viewModel::shuffleAll,
                        enabled = tracks.isNotEmpty() && playback.isConnected,
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ink,
                            contentColor = base,
                        ),
                    ) {
                        Icon(
                            PlayerIcons.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.size(9.dp))
                        Text("Shuffle all", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onOpenLibrary,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
                    ) {
                        Text("Library")
                    }
                }

                if (tracks.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    EmptyHint(ink = ink, muted = muted, onOpenSettings = onOpenSettings)
                }

                if (buckets.isNotEmpty()) {
                    Spacer(Modifier.height(30.dp))

                    var timeMachineOpen by rememberSaveable { mutableStateOf(false) }
                    CollapsibleSection(
                        index = "01",
                        title = "TIME MACHINE",
                        hint = "${buckets.size} ${if (ui.timeMachineLens == TimeMachineLens.SONG_YEAR) "ERAS" else "GROUPS"}",
                        expanded = timeMachineOpen,
                        onToggle = { timeMachineOpen = !timeMachineOpen },
                        accent = accent,
                        ink = ink,
                        muted = muted,
                    ) {
                        TimeMachineLensPicker(
                            selected = ui.timeMachineLens,
                            globalStreamsOptIn = ui.globalStreamsOptIn,
                            onSelect = viewModel::setTimeMachineLens,
                            onToggleGlobalStreams = viewModel::setGlobalStreamsOptIn,
                            accent = accent,
                            ink = ink,
                            muted = muted,
                        )
                        Spacer(Modifier.height(10.dp))
                        UndatedFilterRow(
                            mode = ui.undatedTrackMode,
                            count = undatedCount,
                            onSelect = viewModel::setUndatedTrackMode,
                            accent = accent,
                            ink = ink,
                            muted = muted,
                        )
                        Spacer(Modifier.height(12.dp))
                        EraDial(
                            buckets = buckets,
                            selected = selectedEra,
                            accent = accent,
                            ink = ink,
                            muted = muted,
                            animate = animate,
                            motion = ui.timeMachineMotion,
                            eraArt = eraArt,
                            spinSensitivity = ui.ringSpinSensitivity,
                            onSelect = { eraStart = it.id },
                            onPlay = viewModel::playEra,
                        )
                    }
                }

                if (stacks.isNotEmpty()) {
                    Spacer(Modifier.height(34.dp))
                    SectionLabel(
                        index = "02",
                        title = "RADIO FROM YOUR SHELF",
                        hint = "${stacks.size} MIXES",
                        accent = accent,
                        muted = muted,
                    )
                    Spacer(Modifier.height(14.dp))
                    VibeStackRail(
                        stacks = stacks,
                        artworkFor = viewModel::artUri,
                        accentFor = accentFor,
                        ink = ink,
                        muted = muted,
                        motion = motion,
                        onPlay = viewModel::playStack,
                    )
                }

                Spacer(Modifier.height(30.dp))
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Ring lens selector: what the dial groups by. Global Streams stays opt-in and cache-only. */
@Composable
private fun TimeMachineLensPicker(
    selected: TimeMachineLens,
    globalStreamsOptIn: Boolean,
    onSelect: (TimeMachineLens) -> Unit,
    onToggleGlobalStreams: (Boolean) -> Unit,
    accent: Color,
    ink: Color,
    muted: Color,
) {
    Column(Modifier.fillMaxWidth()) {
        KickerText("LENS", muted)
        Spacer(Modifier.height(7.dp))
        LazyRowForLenses(
            selected = selected,
            onSelect = onSelect,
            accent = accent,
            ink = ink,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(ink.copy(alpha = 0.06f))
                .clickable { onToggleGlobalStreams(!globalStreamsOptIn) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Global Streams (opt-in)",
                    color = ink,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = if (globalStreamsOptIn) {
                        "Cached server play counts only. No lookup runs."
                    } else {
                        "Off. Nothing is fetched and the dial stays local."
                    },
                    color = muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                text = if (globalStreamsOptIn) "ON" else "OFF",
                color = if (globalStreamsOptIn) accent else muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LazyRowForLenses(
    selected: TimeMachineLens,
    onSelect: (TimeMachineLens) -> Unit,
    accent: Color,
    ink: Color,
) {
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(TimeMachineLens.entries.toList()) { lens ->
            val active = lens == selected
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (active) accent else ink.copy(alpha = 0.08f))
                    .border(
                        1.dp,
                        if (active) Color.Transparent else ink.copy(alpha = 0.14f),
                        RoundedCornerShape(13.dp),
                    )
                    .clickable { onSelect(lens) }
                    .padding(horizontal = 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = lens.label,
                    color = if (active) Color(0xFF0B0F0E) else ink,
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** Undated ("??") tracks: hide them, fold them into one slice, or inspect only them. */
@Composable
private fun UndatedFilterRow(
    mode: UndatedTrackMode,
    count: Int,
    onSelect: (UndatedTrackMode) -> Unit,
    accent: Color,
    ink: Color,
    muted: Color,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KickerText("UNDATED", muted)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$count TRACKS",
                color = muted.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UndatedChip("Hide", mode == UndatedTrackMode.HIDDEN, accent, ink) {
                onSelect(UndatedTrackMode.HIDDEN)
            }
            UndatedChip("Include", mode == UndatedTrackMode.INCLUDED, accent, ink) {
                onSelect(UndatedTrackMode.INCLUDED)
            }
            UndatedChip("Only ??", mode == UndatedTrackMode.ONLY, accent, ink) {
                onSelect(UndatedTrackMode.ONLY)
            }
        }
    }
}

@Composable
private fun UndatedChip(
    label: String,
    selected: Boolean,
    accent: Color,
    ink: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) accent else ink.copy(alpha = 0.08f))
            .border(
                1.dp,
                if (selected) Color.Transparent else ink.copy(alpha = 0.14f),
                RoundedCornerShape(13.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFF0B0F0E) else ink,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun KickerText(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun EmptyHint(ink: Color, muted: Color, onOpenSettings: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ink.copy(alpha = 0.07f))
            .border(1.dp, ink.copy(alpha = 0.12f), shape)
            .clickable(onClick = onOpenSettings)
            .padding(18.dp),
    ) {
        Text(
            text = "NO LIBRARY YET",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Add your Subsonic server in settings to fill the dial, the mixes and the flow.",
            color = ink,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "OPEN SETTINGS",
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CollectionCard(
    trackCount: Int,
    playlistCount: Int,
    localCount: Int,
    accent: Color,
    ink: Color,
    muted: Color,
    onOpenLibrary: () -> Unit,
    onOpenLocalLibrary: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ink.copy(alpha = 0.06f))
            .border(1.dp, ink.copy(alpha = 0.12f), shape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                PlayerIcons.Queue,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                text = "YOUR COLLECTION",
                color = muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            // The rule under the heading.
            Box(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth(0.72f)
                    .height(1.dp)
                    .background(ink.copy(alpha = 0.14f))
            )
            Spacer(Modifier.height(10.dp))
            Text(
                // Everything the app can play: the server library plus the folders on disk.
                text = "Songs - ${trackCount + localCount}",
                color = ink,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Playlist - $playlistCount",
                color = ink,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Spacer(Modifier.width(10.dp))

        CollectionPill(
            label = "LOCAL",
            count = localCount,
            background = Color.Transparent,
            contentColor = ink,
            borderColor = ink.copy(alpha = 0.24f),
            onClick = onOpenLocalLibrary,
        )

        Spacer(Modifier.width(8.dp))

        CollectionPill(
            label = "SUBSONIC",
            count = trackCount,
            background = BrandYellow,
            contentColor = PillInk,
            borderColor = Color.Transparent,
            onClick = onOpenLibrary,
        )
    }
}

/** Two-line pill: the source name over its song count. */
@Composable
private fun CollectionPill(
    label: String,
    count: Int,
    background: Color,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(PillShape)
            .background(background)
            .border(1.dp, borderColor, PillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = if (count == 1) "1 song" else "$count songs",
            color = contentColor.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/**
 * Section header that folds its content away. The chevron turns as it opens, and the
 * summary hint stays visible while collapsed so the page still says what is inside.
 */
@Composable
private fun CollapsibleSection(
    title: String,
    hint: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    accent: Color,
    ink: Color,
    muted: Color,
    index: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (index != null) {
                Text(
                    text = index,
                    color = accent,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = title,
                color = ink,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = hint,
                color = muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = muted,
                modifier = Modifier.rotate(if (expanded) 180f else 0f).size(20.dp),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(12.dp))
                content()
            }
        }
    }
}
